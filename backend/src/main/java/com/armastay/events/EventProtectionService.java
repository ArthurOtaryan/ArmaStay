package com.armastay.events;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Event;
import com.armastay.entity.EventProtectionCase;
import com.armastay.entity.ProtectionCaseKind;
import com.armastay.entity.ProtectionCaseStatus;
import com.armastay.entity.ProtectionChoice;
import com.armastay.entity.User;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentProvider;
import com.armastay.payment.PaymentRefund;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.EventProtectionCaseRepository;
import com.armastay.repository.EventRepository;
import com.armastay.service.EmailService;
import com.armastay.service.hostchat.HostThreadBookingNote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Event-protected bookings (EVP-4): when an admin cancels an event, every protected, confirmed, not-yet-started booking
 * linked to it gets a case — full refund (bypassing the cancellation policy) or keep the booking. Unprotected bookings
 * get a notice that the usual policy applies. Money moves only in {@link #refund}, which locks the case row and checks
 * it first, and Stripe's full refund is idempotent per payment: running anything twice never refunds twice.
 */
@Service
public class EventProtectionService {

    private static final Logger log = LoggerFactory.getLogger(EventProtectionService.class);
    static final int MAX_ATTEMPTS = 5;

    private final EventProtectionCaseRepository caseRepository;
    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final PaymentProvider paymentProvider;
    private final EmailService emailService;
    private final HostThreadBookingNote notes;
    private final com.armastay.service.interfaces.IBookingService bookingService;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final int decideDays;

    public EventProtectionService(EventProtectionCaseRepository caseRepository, BookingRepository bookingRepository,
                                  EventRepository eventRepository, PaymentProvider paymentProvider, EmailService emailService,
                                  HostThreadBookingNote notes, com.armastay.service.interfaces.IBookingService bookingService,
                                  PlatformTransactionManager transactionManager, Clock clock,
                                  @Value("${events.protection.decide-days:7}") int decideDays) {
        this.caseRepository = caseRepository;
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.paymentProvider = paymentProvider;
        this.emailService = emailService;
        this.notes = notes;
        this.bookingService = bookingService;
        this.transactions = new TransactionTemplate(transactionManager);
        // Like new bookings: checks after a lock must see what others committed meanwhile.
        this.transactions.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.clock = clock;
        this.decideDays = decideDays;
    }

    /** What the event cancellation changed: cases opened, unprotected guests told, bookings skipped. */
    public record CancelOutcome(int offered, int notified, int skipped) {
    }

    // ---------------------------------------------------------------- event cancelled

    /** Opens a case per protected booking (once: a second call finds the cases and does nothing). */
    public CancelOutcome onEventCancelled(Long eventId) {
        Event event = eventRepository.findById(eventId).orElse(null);
        if (event == null) {
            return new CancelOutcome(0, 0, 0);
        }
        LocalDate today = LocalDate.now(clock);
        int offered = 0;
        int notified = 0;
        int skipped = 0;
        for (Booking booking : bookingRepository.findByLinkedEventIdAndStatus(eventId, BookingStatus.CONFIRMED)) {
            if (!booking.getCheckInDate().isAfter(today)) {
                skipped++; // the stay has started: nothing to protect any more
                continue;
            }
            if (!booking.isEventProtected()) {
                withBooking(booking.getId(), fresh -> notifyUnprotected(fresh, event));
                notified++;
                continue;
            }
            Boolean opened = transactions.execute(status -> openCancelCase(booking, event, today));
            if (Boolean.TRUE.equals(opened)) {
                offered++;
                withBooking(booking.getId(), fresh -> notifyOffer(fresh, event));
            } else {
                skipped++;
            }
        }
        log.info("Event {} cancelled: {} protection cases offered, {} guests without protection notified, {} skipped",
                eventId, offered, notified, skipped);
        return new CancelOutcome(offered, notified, skipped);
    }

    /** True when a new offer was made; false when the booking already has a case that should not change. */
    private boolean openCancelCase(Booking booking, Event event, LocalDate today) {
        Optional<EventProtectionCase> existing = caseRepository.findByBookingId(booking.getId());
        EventProtectionCase protectionCase;
        if (existing.isPresent()) {
            protectionCase = existing.get();
            // One row per booking: an open reschedule offer, or a stay already moved with the event, becomes a cancellation
            // offer; anything else stays as it ended.
            if (protectionCase.getKind() == ProtectionCaseKind.CANCELLED
                    || (protectionCase.getStatus() != ProtectionCaseStatus.OFFERED && protectionCase.getStatus() != ProtectionCaseStatus.RESOLVED_MOVED)) {
                return false;
            }
            reopen(protectionCase);
        } else {
            protectionCase = new EventProtectionCase();
            protectionCase.setBookingId(booking.getId());
        }
        protectionCase.setEventId(event.getId());
        protectionCase.setKind(ProtectionCaseKind.CANCELLED);
        protectionCase.setOfferedOptions(options(ProtectionChoice.REFUND, ProtectionChoice.KEEP));
        protectionCase.setStatus(ProtectionCaseStatus.OFFERED);
        protectionCase.setDecideBy(decideBy(booking.getCheckInDate(), today));
        caseRepository.save(protectionCase);
        return true;
    }

    /**
     * A case offered again (the event changed once more): the earlier answer is cleared; a price difference refunded at
     * an earlier move is kept in last_error as history, so a later full refund is not mistaken for "already paid back".
     */
    private static void reopen(EventProtectionCase protectionCase) {
        String history = protectionCase.getRefundId() == null ? null
                : "Earlier move refunded " + protectionCase.getRefundAmount() + " (" + protectionCase.getRefundId() + ")";
        protectionCase.setGuestChoice(null);
        protectionCase.setResolvedAt(null);
        protectionCase.setRefundId(null);
        protectionCase.setRefundAmount(null);
        protectionCase.setLastError(history);
    }

    /** min(check-in − 1 day, today + decide-days), never before today. */
    LocalDate decideBy(LocalDate checkIn, LocalDate today) {
        LocalDate dayBefore = checkIn.minusDays(1);
        LocalDate limit = today.plusDays(decideDays);
        LocalDate by = dayBefore.isBefore(limit) ? dayBefore : limit;
        return by.isBefore(today) ? today : by;
    }

    // ---------------------------------------------------------------- event rescheduled (EVP-5)

    /** What the reschedule changed: offers with a move, offers with a refund only, guests told, bookings skipped. */
    public record RescheduleOutcome(int moveOffered, int refundOnly, int notified, int skipped) {
    }

    /**
     * Each protected booking is offered the same stay shifted by as many days as the event moved (same number of
     * nights): MOVE + REFUND when the listing is free on the new dates (checked by BookingService), REFUND only when not.
     */
    public RescheduleOutcome onEventRescheduled(Long eventId, LocalDate previousStartsOn) {
        Event event = eventRepository.findById(eventId).orElse(null);
        if (event == null || previousStartsOn == null) {
            return new RescheduleOutcome(0, 0, 0, 0);
        }
        long shift = java.time.temporal.ChronoUnit.DAYS.between(previousStartsOn, event.getStartsOn());
        LocalDate today = LocalDate.now(clock);
        int move = 0;
        int refundOnly = 0;
        int notified = 0;
        int skipped = 0;
        for (Booking booking : bookingRepository.findByLinkedEventIdAndStatus(eventId, BookingStatus.CONFIRMED)) {
            if (!booking.getCheckInDate().isAfter(today) || shift == 0) {
                skipped++;
                continue;
            }
            if (!booking.isEventProtected()) {
                withBooking(booking.getId(), fresh -> notes.recordEventNote(fresh, "RESCHEDULED_UNPROTECTED", event.getTitle(), null, null));
                notified++;
                continue;
            }
            LocalDate newIn = booking.getCheckInDate().plusDays(shift);
            LocalDate newOut = booking.getCheckOutDate().plusDays(shift);
            boolean free = newIn.isAfter(today) && bookingService.stayIsFree(booking, newIn, newOut);
            Boolean opened = transactions.execute(status -> openRescheduleCase(booking, event, newIn, newOut, free, today));
            if (!Boolean.TRUE.equals(opened)) {
                skipped++;
                continue;
            }
            if (free) {
                move++;
            } else {
                refundOnly++;
            }
            withBooking(booking.getId(), fresh -> notifyRescheduled(fresh, event, newIn, newOut, free));
        }
        log.info("Event {} rescheduled by {} days: {} move offers, {} refund-only offers, {} notified, {} skipped",
                eventId, shift, move, refundOnly, notified, skipped);
        return new RescheduleOutcome(move, refundOnly, notified, skipped);
    }

    private boolean openRescheduleCase(Booking booking, Event event, LocalDate newIn, LocalDate newOut, boolean free, LocalDate today) {
        Optional<EventProtectionCase> existing = caseRepository.findByBookingId(booking.getId());
        EventProtectionCase protectionCase;
        if (existing.isPresent()) {
            protectionCase = existing.get();
            // One row per booking: an open offer or an earlier move is offered again with the newest dates; refunds,
            // closed and kept cases stay as they ended.
            if (protectionCase.getStatus() != ProtectionCaseStatus.OFFERED && protectionCase.getStatus() != ProtectionCaseStatus.RESOLVED_MOVED) {
                return false;
            }
            reopen(protectionCase);
        } else {
            protectionCase = new EventProtectionCase();
            protectionCase.setBookingId(booking.getId());
        }
        protectionCase.setEventId(event.getId());
        protectionCase.setKind(ProtectionCaseKind.RESCHEDULED);
        protectionCase.setOfferedOptions(free ? options(ProtectionChoice.MOVE, ProtectionChoice.REFUND) : options(ProtectionChoice.REFUND));
        protectionCase.setNewCheckIn(newIn);
        protectionCase.setNewCheckOut(newOut);
        protectionCase.setStatus(ProtectionCaseStatus.OFFERED);
        protectionCase.setDecideBy(decideBy(booking.getCheckInDate(), today));
        caseRepository.save(protectionCase);
        return true;
    }

    /**
     * Moves the stay to the offered dates, in one transaction under the case and listing locks: the dates are checked
     * again (someone may have booked them meanwhile — then only a refund is offered). New dates cheaper than what was
     * paid: the difference is refunded (partial refund, idempotent per move at Stripe). Dearer: the stay keeps the
     * price already paid (the host agreed to this rule). A payment failure rolls the move back and marks the case FAILED.
     */
    public EventProtectionCase move(Long caseId) {
        boolean[] movedNow = {false};
        EventProtectionCase result;
        try {
            result = transactions.execute(status -> {
                EventProtectionCase locked = caseRepository.findByIdForUpdate(caseId).orElseThrow();
                if ((locked.getStatus() != ProtectionCaseStatus.OFFERED && locked.getStatus() != ProtectionCaseStatus.FAILED)
                        || !offered(locked).contains(ProtectionChoice.MOVE) || locked.getNewCheckIn() == null) {
                    return locked;
                }
                Booking booking = bookingRepository.findById(locked.getBookingId()).orElse(null);
                if (booking != null) {
                    bookingRepository.lockWithRoom(booking); // the guest or the host may be cancelling it right now
                }
                LocalDateTime now = LocalDateTime.now(clock);
                if (booking == null || booking.getStatus() != BookingStatus.CONFIRMED) {
                    return close(locked, "The booking was already cancelled; nothing was moved", now);
                }
                if (!booking.getCheckInDate().isAfter(LocalDate.now(clock))) {
                    return close(locked, "The stay has started; nothing was moved", now);
                }
                locked.setAttempts(locked.getAttempts() + 1);
                locked.setGuestChoice(ProtectionChoice.MOVE);
                BigDecimal paid = booking.getTotalPrice() == null ? BigDecimal.ZERO : booking.getTotalPrice();
                if (!bookingService.moveStay(booking.getId(), locked.getNewCheckIn(), locked.getNewCheckOut())) {
                    locked.setOfferedOptions(options(ProtectionChoice.REFUND));
                    locked.setGuestChoice(null);
                    locked.setStatus(ProtectionCaseStatus.OFFERED);
                    locked.setLastError("The new dates were taken before the move");
                    return caseRepository.save(locked);
                }
                Booking moved = bookingRepository.findById(booking.getId()).orElseThrow();
                BigDecimal newTotal = bookingService.quoteStay(moved, locked.getNewCheckIn(), locked.getNewCheckOut());
                if (newTotal != null && newTotal.compareTo(paid) < 0) {
                    BigDecimal difference = paid.subtract(newTotal);
                    PaymentRefund refund = partialRefund(moved, difference, paid);
                    locked.setRefundId(refund.id());
                    locked.setRefundAmount(refund.amount() == null ? BigDecimal.ZERO : BigDecimal.valueOf(refund.amount()).movePointLeft(2));
                    moved.setTotalPrice(newTotal);
                    bookingRepository.save(moved);
                }
                locked.setStatus(ProtectionCaseStatus.RESOLVED_MOVED);
                locked.setLastError(null);
                locked.setResolvedAt(now);
                movedNow[0] = true;
                return caseRepository.save(locked);
            });
        } catch (RuntimeException failure) {
            // Everything above was rolled back (dates unchanged); remember the failure for the daily retry.
            result = transactions.execute(status -> {
                EventProtectionCase locked = caseRepository.findByIdForUpdate(caseId).orElseThrow();
                locked.setAttempts(locked.getAttempts() + 1);
                locked.setGuestChoice(ProtectionChoice.MOVE);
                locked.setStatus(ProtectionCaseStatus.FAILED);
                locked.setLastError(truncate(failure.getMessage()));
                return caseRepository.save(locked);
            });
            log.warn("Event protection move failed for case {}: {}", caseId, failure.getMessage());
        }
        if (movedNow[0]) {
            EventProtectionCase done = result;
            withBooking(done.getBookingId(), booking -> notifyMoved(booking, done));
        }
        return result;
    }

    /** The price difference back to the guest; nothing paid through Stripe means nothing to send back. */
    private PaymentRefund partialRefund(Booking booking, BigDecimal difference, BigDecimal priceBefore) {
        String paymentIntentId = booking.getPaymentIntentId();
        long cents = difference.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
        if (paymentIntentId == null || paymentIntentId.isBlank() || cents <= 0) {
            return new PaymentRefund("no-payment-" + booking.getId(), 0L, "none");
        }
        PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
        if (charge == null) {
            throw new IllegalStateException("Could not read payment " + paymentIntentId);
        }
        if (!charge.succeeded()) {
            return new PaymentRefund("not-paid-" + booking.getId(), 0L, charge.status());
        }
        // Every refunded move lowers the price, so the price before it names the move: a retry repeats it, a later move
        // does not, even back to the same dates.
        return paymentProvider.refund(paymentIntentId, Math.min(cents, charge.amountCents()),
                "booking-" + booking.getId() + "-move-from-" + com.armastay.payment.MoneyCents.fromMajor(priceBefore));
    }

    // ---------------------------------------------------------------- guest choice

    /** The guest answers an open offer. REFUND moves money now; KEEP closes the case without money. */
    public Response choose(User guest, Long caseId, String choiceValue) {
        Optional<EventProtectionCase> found = caseRepository.findById(caseId);
        Optional<Booking> booking = found.flatMap(c -> bookingRepository.findById(c.getBookingId()));
        if (found.isEmpty() || booking.isEmpty() || booking.get().getUser() == null
                || guest == null || !booking.get().getUser().getId().equals(guest.getId())) {
            return error(404, "Case not found");
        }
        ProtectionChoice choice;
        try {
            choice = ProtectionChoice.valueOf(String.valueOf(choiceValue).trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            return error(400, "Unknown choice");
        }
        EventProtectionCase protectionCase = found.get();
        if (!offered(protectionCase).contains(choice)) {
            return error(400, "This choice was not offered");
        }
        if (protectionCase.getStatus() != ProtectionCaseStatus.OFFERED) {
            return error(409, "This case is already decided");
        }
        if (choice == ProtectionChoice.REFUND) {
            protectionCase = refund(caseId, ProtectionCaseStatus.RESOLVED_REFUND, ProtectionChoice.REFUND);
        } else if (choice == ProtectionChoice.KEEP) {
            protectionCase = keep(caseId);
        } else {
            protectionCase = move(caseId);
            if (protectionCase.getStatus() == ProtectionCaseStatus.OFFERED) {
                Response taken = error(409, "Those dates were just taken; you can still get a full refund");
                taken.setData(view(protectionCase, bookingRepository.findById(protectionCase.getBookingId()).orElse(booking.get()), null));
                return taken;
            }
        }
        Response response = new Response();
        response.setStatusCode(protectionCase.getStatus() == ProtectionCaseStatus.FAILED ? 502 : 200);
        response.setMessage(protectionCase.getStatus() == ProtectionCaseStatus.FAILED
                ? "It did not go through; it will be retried automatically" : "successful");
        response.setData(view(protectionCase, booking.get(), null));
        return response;
    }

    private EventProtectionCase keep(Long caseId) {
        return transactions.execute(status -> {
            EventProtectionCase locked = caseRepository.findByIdForUpdate(caseId).orElseThrow();
            if (locked.getStatus() != ProtectionCaseStatus.OFFERED) {
                return locked;
            }
            locked.setGuestChoice(ProtectionChoice.KEEP);
            locked.setStatus(ProtectionCaseStatus.RESOLVED_KEPT);
            locked.setResolvedAt(LocalDateTime.now(clock));
            return caseRepository.save(locked);
        });
    }

    // ---------------------------------------------------------------- money

    /**
     * Full refund for the case's booking, at most once. Under the row lock: a case that already has a refund or is
     * finished is returned as it is; a booking no longer CONFIRMED or already started closes the case without money;
     * a provider failure marks the case FAILED (retried by the daily job) and leaves the booking as it was.
     */
    public EventProtectionCase refund(Long caseId, ProtectionCaseStatus success, ProtectionChoice choice) {
        boolean[] paidNow = {false};
        EventProtectionCase result = transactions.execute(status -> {
            EventProtectionCase locked = caseRepository.findByIdForUpdate(caseId).orElseThrow();
            if (locked.getRefundId() != null || (locked.getStatus() != ProtectionCaseStatus.OFFERED
                    && locked.getStatus() != ProtectionCaseStatus.FAILED)) {
                return locked; // already paid back or finished: never twice
            }
            Booking booking = bookingRepository.findById(locked.getBookingId()).orElse(null);
            if (booking != null) {
                bookingRepository.lockWithRoom(booking); // the guest or the host may be cancelling it right now
            }
            LocalDateTime now = LocalDateTime.now(clock);
            if (booking == null || booking.getStatus() != BookingStatus.CONFIRMED) {
                return close(locked, "The booking was already cancelled; no money was moved", now);
            }
            if (!booking.getCheckInDate().isAfter(LocalDate.now(clock))) {
                return close(locked, "The stay has started; no automatic refund", now);
            }
            locked.setAttempts(locked.getAttempts() + 1);
            if (choice != null) {
                locked.setGuestChoice(choice);
            }
            PaymentRefund refund;
            try {
                refund = fullRefund(booking);
            } catch (RuntimeException exception) {
                locked.setStatus(ProtectionCaseStatus.FAILED);
                locked.setLastError(truncate(exception.getMessage()));
                log.warn("Event protection refund failed for case {} (attempt {}): {}", caseId, locked.getAttempts(), exception.getMessage());
                return caseRepository.save(locked);
            }
            locked.setRefundId(refund.id());
            locked.setRefundAmount(refund.amount() == null ? BigDecimal.ZERO
                    : BigDecimal.valueOf(refund.amount()).movePointLeft(2));
            locked.setStatus(success);
            locked.setLastError(null);
            locked.setResolvedAt(now);
            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);
            paidNow[0] = true;
            return caseRepository.save(locked);
        });
        if (paidNow[0]) {
            // Notices only from the call that moved the money (a repeated call returns above without a second notice).
            withBooking(result.getBookingId(), booking -> notifyRefunded(booking, result));
        }
        return result;
    }

    private EventProtectionCase close(EventProtectionCase locked, String reason, LocalDateTime now) {
        locked.setStatus(ProtectionCaseStatus.CLOSED);
        locked.setLastError(reason);
        locked.setResolvedAt(now);
        return caseRepository.save(locked);
    }

    /** Full refund of what was paid; nothing paid (e.g. demo bookings without Stripe) is a refund of 0. */
    private PaymentRefund fullRefund(Booking booking) {
        String paymentIntentId = booking.getPaymentIntentId();
        if (paymentIntentId == null || paymentIntentId.isBlank()) {
            return new PaymentRefund("no-payment-" + booking.getId(), 0L, "none");
        }
        PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
        if (charge == null) {
            throw new IllegalStateException("Could not read payment " + paymentIntentId);
        }
        if (!charge.succeeded()) {
            return new PaymentRefund("not-paid-" + booking.getId(), 0L, charge.status());
        }
        try {
            return paymentProvider.refund(paymentIntentId);
        } catch (RuntimeException exception) {
            String text = (exception.getMessage() + " " + (exception.getCause() == null ? "" : exception.getCause().getMessage())).toLowerCase();
            if (text.contains("already been refunded") || text.contains("charge_already_refunded")) {
                return new PaymentRefund("already-refunded-" + paymentIntentId, charge.amountCents(), "succeeded");
            }
            throw exception;
        }
    }

    // ---------------------------------------------------------------- daily job

    /** Offers past their deadline: a cancelled event refunds by default. FAILED refunds are retried a few times. */
    public int processDue() {
        LocalDate today = LocalDate.now(clock);
        int done = 0;
        for (EventProtectionCase due : caseRepository.findByStatusAndDecideByBefore(ProtectionCaseStatus.OFFERED, today)) {
            // No answer in time: a refund, for a cancelled and for a moved event alike (the safe default for the guest).
            refund(due.getId(), ProtectionCaseStatus.EXPIRED_REFUNDED, null);
            done++;
        }
        for (EventProtectionCase failed : caseRepository.findByStatusAndAttemptsLessThan(ProtectionCaseStatus.FAILED, MAX_ATTEMPTS)) {
            if (failed.getGuestChoice() == ProtectionChoice.MOVE) {
                move(failed.getId());
            } else {
                ProtectionCaseStatus success = failed.getGuestChoice() == ProtectionChoice.REFUND
                        ? ProtectionCaseStatus.RESOLVED_REFUND : ProtectionCaseStatus.EXPIRED_REFUNDED;
                refund(failed.getId(), success, null);
            }
            done++;
        }
        return done;
    }

    // ---------------------------------------------------------------- views

    /** The guest's protection cases with their booking and event (for "My bookings"). */
    public Response myCases(User guest) {
        List<Booking> bookings = bookingRepository.findByUser_IdAndLinkedEventIdIsNotNull(guest.getId());
        Map<Long, Booking> byId = bookings.stream().collect(Collectors.toMap(Booking::getId, b -> b, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (EventProtectionCase protectionCase : caseRepository.findByBookingIdIn(byId.keySet())) {
            Event event = eventRepository.findById(protectionCase.getEventId()).orElse(null);
            rows.add(view(protectionCase, byId.get(protectionCase.getBookingId()), event));
        }
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(rows);
        return response;
    }

    /** Cases on the host's own listings (host side of "My bookings"). */
    public Response hostCases(User host) {
        List<Booking> linked = bookingRepository.findIncomingByOwnerId(host.getId()).stream()
                .filter(booking -> booking.getLinkedEventId() != null).toList();
        Map<Long, Booking> byId = linked.stream().collect(Collectors.toMap(Booking::getId, b -> b, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (EventProtectionCase protectionCase : caseRepository.findByBookingIdIn(byId.keySet())) {
            Event event = eventRepository.findById(protectionCase.getEventId()).orElse(null);
            rows.add(view(protectionCase, byId.get(protectionCase.getBookingId()), event));
        }
        Response response = new Response();
        response.setStatusCode(200);
        response.setMessage("successful");
        response.setData(rows);
        return response;
    }

    /** For the admin's confirmation: how many upcoming confirmed bookings an event change would touch. */
    public Map<String, Object> impact(Long eventId) {
        LocalDate today = LocalDate.now(clock);
        List<Booking> upcoming = bookingRepository.findByLinkedEventIdAndStatus(eventId, BookingStatus.CONFIRMED).stream()
                .filter(booking -> booking.getCheckInDate().isAfter(today)).toList();
        long protectedCount = upcoming.stream().filter(Booking::isEventProtected).count();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("bookings", upcoming.size());
        data.put("protected", protectedCount);
        data.put("unprotected", upcoming.size() - protectedCount);
        return data;
    }

    Map<String, Object> view(EventProtectionCase protectionCase, Booking booking, Event event) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", protectionCase.getId());
        row.put("bookingId", protectionCase.getBookingId());
        row.put("bookingCode", booking == null ? null : booking.getBookingConfirmationCode());
        row.put("checkIn", booking == null ? null : booking.getCheckInDate());
        row.put("checkOut", booking == null ? null : booking.getCheckOutDate());
        row.put("eventId", protectionCase.getEventId());
        if (event != null) {
            row.put("eventTitle", event.getTitle());
            row.put("eventStartsOn", event.getStartsOn());
            row.put("eventEndsOn", event.getEndsOn());
        }
        row.put("kind", protectionCase.getKind().name());
        row.put("options", offered(protectionCase).stream().map(Enum::name).toList());
        row.put("status", protectionCase.getStatus().name());
        row.put("guestChoice", protectionCase.getGuestChoice() == null ? null : protectionCase.getGuestChoice().name());
        row.put("decideBy", protectionCase.getDecideBy());
        row.put("refundAmount", protectionCase.getRefundAmount());
        row.put("newCheckIn", protectionCase.getNewCheckIn());
        row.put("newCheckOut", protectionCase.getNewCheckOut());
        return row;
    }

    // ---------------------------------------------------------------- notices

    /** Notices read the listing and its host, which load lazily: run them in a short read transaction; never fail the caller. */
    private void withBooking(Long bookingId, java.util.function.Consumer<Booking> action) {
        try {
            transactions.executeWithoutResult(status -> bookingRepository.findById(bookingId).ifPresent(booking -> {
                if (booking.getRoom() != null && booking.getRoom().getOwner() != null) {
                    booking.getRoom().getOwner().getEmail(); // load the host now; the e-mail is sent on another thread
                }
                action.accept(booking);
            }));
        } catch (RuntimeException exception) {
            log.warn("Event protection notice for booking {} not sent: {}", bookingId, exception.getMessage());
        }
    }

    private void notifyOffer(Booking booking, Event event) {
        notes.recordEventNote(booking, "CANCELLED_PROTECTED", event.getTitle(), null, null);
        emailService.sendEventProtectionNotice(booking.getUser(), "Событие отменено: можно вернуть деньги полностью", List.of(
                "Событие «" + event.getTitle() + "», ради которого вы бронировали (бронь " + booking.getBookingConfirmationCode()
                        + "), отменено.",
                "Ваша бронь защищена: выберите в «Мои брони» полный возврат или оставьте бронь как есть.",
                "Если не выбрать до " + decideBy(booking.getCheckInDate(), LocalDate.now(clock)) + ", деньги вернутся автоматически."));
        if (booking.getRoom() != null && booking.getRoom().getOwner() != null) {
            emailService.sendEventProtectionNotice(booking.getRoom().getOwner(), "Событие гостя отменено (защита событием)", List.of(
                    "Событие «" + event.getTitle() + "» отменено. Бронь " + booking.getBookingConfirmationCode()
                            + " была защищена: гость может получить полный возврат по правилу, на которое вы согласились."));
        }
    }

    private void notifyUnprotected(Booking booking, Event event) {
        notes.recordEventNote(booking, "CANCELLED_UNPROTECTED", event.getTitle(), null, null);
        emailService.sendEventProtectionNotice(booking.getUser(), "Событие отменено", List.of(
                "Событие «" + event.getTitle() + "», к которому привязана ваша бронь " + booking.getBookingConfirmationCode() + ", отменено.",
                "У этого жилья нет защиты событием: действует обычная политика отмены. Отменить бронь можно в «Мои брони»."));
    }

    private void notifyRescheduled(Booking booking, Event event, LocalDate newIn, LocalDate newOut, boolean free) {
        notes.recordEventNote(booking, free ? "RESCHEDULED_OFFER" : "RESCHEDULED_NO_DATES", event.getTitle(), newIn, newOut);
        emailService.sendEventProtectionNotice(booking.getUser(), "Событие перенесено", free
                ? List.of("Событие «" + event.getTitle() + "» перенесено на " + event.getStartsOn() + ".",
                        "Ваша бронь " + booking.getBookingConfirmationCode() + " защищена: её можно перенести на " + newIn + " — " + newOut
                                + " по уже оплаченной цене или вернуть деньги полностью. Выберите в «Мои брони».")
                : List.of("Событие «" + event.getTitle() + "» перенесено на " + event.getStartsOn() + ".",
                        "Жильё на новые даты занято, поэтому бронь " + booking.getBookingConfirmationCode()
                                + " можно отменить с полным возвратом в «Мои брони»."));
    }

    private void notifyMoved(Booking booking, EventProtectionCase protectionCase) {
        String title = eventRepository.findById(protectionCase.getEventId()).map(Event::getTitle).orElse("");
        notes.recordEventNote(booking, "MOVED", title, booking.getCheckInDate(), booking.getCheckOutDate());
        boolean refunded = protectionCase.getRefundAmount() != null && protectionCase.getRefundAmount().signum() > 0;
        emailService.sendEventProtectionNotice(booking.getUser(), "Бронь перенесена вместе с событием", List.of(
                "Бронь " + booking.getBookingConfirmationCode() + " перенесена на " + booking.getCheckInDate() + " — " + booking.getCheckOutDate() + ".",
                refunded ? "Новые даты дешевле: разница " + protectionCase.getRefundAmount() + " USD возвращена."
                        : "Цена осталась прежней."));
        if (booking.getRoom() != null && booking.getRoom().getOwner() != null) {
            emailService.sendEventProtectionNotice(booking.getRoom().getOwner(), "Бронь перенесена по защите событием", List.of(
                    "Событие «" + title + "» перенесено, бронь " + booking.getBookingConfirmationCode() + " перенесена на "
                            + booking.getCheckInDate() + " — " + booking.getCheckOutDate() + " по правилу защиты событием."));
        }
    }

    private void notifyRefunded(Booking booking, EventProtectionCase protectionCase) {
        String title = eventRepository.findById(protectionCase.getEventId()).map(Event::getTitle).orElse("");
        notes.record(booking);
        notes.recordEventNote(booking, "REFUNDED", title, null, null);
        emailService.sendEventProtectionNotice(booking.getUser(), "Возврат по защите событием", List.of(
                "Бронь " + booking.getBookingConfirmationCode() + " отменена, деньги возвращены полностью"
                        + (protectionCase.getRefundAmount() == null ? "." : ": " + protectionCase.getRefundAmount() + " USD.")));
        if (booking.getRoom() != null && booking.getRoom().getOwner() != null) {
            emailService.sendEventProtectionNotice(booking.getRoom().getOwner(), "Бронь отменена по защите событием", List.of(
                    "Бронь " + booking.getBookingConfirmationCode() + " отменена с полным возвратом: событие «" + title + "» отменено."));
        }
    }

    // ---------------------------------------------------------------- helpers

    static String options(ProtectionChoice... choices) {
        return Arrays.stream(choices).map(choice -> "\"" + choice.name() + "\"").collect(Collectors.joining(",", "[", "]"));
    }

    static List<ProtectionChoice> offered(EventProtectionCase protectionCase) {
        String raw = protectionCase.getOfferedOptions() == null ? "" : protectionCase.getOfferedOptions();
        List<ProtectionChoice> list = new ArrayList<>();
        for (ProtectionChoice choice : ProtectionChoice.values()) {
            if (raw.contains("\"" + choice.name() + "\"")) {
                list.add(choice);
            }
        }
        return list;
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > 500 ? value.substring(0, 500) : value;
    }

    private static Response error(int status, String message) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        return response;
    }
}
