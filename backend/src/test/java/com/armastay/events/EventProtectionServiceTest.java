package com.armastay.events;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Event;
import com.armastay.entity.EventProtectionCase;
import com.armastay.entity.EventStatus;
import com.armastay.entity.ProtectionCaseKind;
import com.armastay.entity.ProtectionCaseStatus;
import com.armastay.entity.ProtectionChoice;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentProvider;
import com.armastay.payment.PaymentRefund;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.EventProtectionCaseRepository;
import com.armastay.repository.EventRepository;
import com.armastay.service.EmailService;
import com.armastay.service.hostchat.HostThreadBookingNote;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** EVP-4: cancelled event → offers, refunds at most once, failures, expiry. In-memory repositories, fixed clock. */
class EventProtectionServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");

    private final Map<Long, EventProtectionCase> cases = new HashMap<>();
    private final List<Booking> bookings = new ArrayList<>();
    private final AtomicLong ids = new AtomicLong(100);
    private PaymentProvider payments;
    private EmailService email;
    private HostThreadBookingNote notes;
    private com.armastay.service.interfaces.IBookingService bookingService;
    private EventProtectionService service;
    private Event event;
    private User guest;

    @BeforeEach
    void setUp() {
        EventProtectionCaseRepository caseRepository = mock(EventProtectionCaseRepository.class);
        when(caseRepository.save(any())).thenAnswer(call -> {
            EventProtectionCase c = call.getArgument(0);
            if (c.getId() == null) {
                c.setId(ids.incrementAndGet());
            }
            cases.put(c.getId(), c);
            return c;
        });
        when(caseRepository.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(cases.get(call.<Long>getArgument(0))));
        when(caseRepository.findByIdForUpdate(anyLong())).thenAnswer(call -> Optional.ofNullable(cases.get(call.<Long>getArgument(0))));
        when(caseRepository.findByBookingId(anyLong())).thenAnswer(call -> cases.values().stream()
                .filter(c -> c.getBookingId().equals(call.getArgument(0))).findFirst());
        when(caseRepository.findByStatusAndDecideByBefore(any(), any())).thenAnswer(call -> cases.values().stream()
                .filter(c -> c.getStatus() == call.getArgument(0) && c.getDecideBy().isBefore(call.getArgument(1))).toList());
        when(caseRepository.findByStatusAndAttemptsLessThan(any(), anyInt())).thenAnswer(call -> cases.values().stream()
                .filter(c -> c.getStatus() == call.getArgument(0) && c.getAttempts() < call.<Integer>getArgument(1)).toList());

        BookingRepository bookingRepository = mock(BookingRepository.class);
        when(bookingRepository.findByLinkedEventIdAndStatus(anyLong(), any())).thenAnswer(call -> bookings.stream()
                .filter(b -> call.getArgument(0).equals(b.getLinkedEventId()) && b.getStatus() == call.getArgument(1)).toList());
        when(bookingRepository.findById(anyLong())).thenAnswer(call -> bookings.stream()
                .filter(b -> b.getId().equals(call.getArgument(0))).findFirst());
        when(bookingRepository.save(any())).thenAnswer(call -> call.getArgument(0));

        event = new Event();
        event.setId(7L);
        event.setTitle("Rock Night");
        event.setStatus(EventStatus.CANCELLED);
        EventRepository eventRepository = mock(EventRepository.class);
        when(eventRepository.findById(7L)).thenReturn(Optional.of(event));

        payments = mock(PaymentProvider.class);
        when(payments.getCharge(anyString())).thenReturn(new PaymentCharge("ch", "succeeded", 20000));
        when(payments.refund(anyString())).thenReturn(new PaymentRefund("re_1", 20000L, "succeeded"));
        email = mock(EmailService.class);
        notes = mock(HostThreadBookingNote.class);
        guest = new User();
        guest.setId(3L);

        bookingService = mock(com.armastay.service.interfaces.IBookingService.class);
        when(bookingService.stayIsFree(any(), any(), any())).thenReturn(true);
        when(bookingService.moveStay(anyLong(), any(), any())).thenAnswer(call -> {
            Booking moved = bookings.stream().filter(b -> b.getId().equals(call.getArgument(0))).findFirst().orElseThrow();
            moved.setCheckInDate(call.getArgument(1));
            moved.setCheckOutDate(call.getArgument(2));
            return true;
        });
        when(bookingService.quoteStay(any(), any(), any())).thenReturn(new BigDecimal("150.00"));
        when(payments.refund(anyString(), anyLong(), anyString())).thenAnswer(call -> new PaymentRefund("re_part", call.getArgument(1), "succeeded"));
        service = new EventProtectionService(caseRepository, bookingRepository, eventRepository, payments, email, notes,
                bookingService, new NoTransactions(), Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE), 7);
    }

    private Booking booking(boolean protectedFlag, int daysToCheckIn) {
        Booking booking = new Booking();
        booking.setId(ids.incrementAndGet());
        booking.setUser(guest);
        booking.setRoom(new Room());
        booking.setBookingConfirmationCode("B" + booking.getId());
        booking.setCheckInDate(TODAY.plusDays(daysToCheckIn));
        booking.setCheckOutDate(TODAY.plusDays(daysToCheckIn + 2));
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setPaymentIntentId("pi_" + booking.getId());
        booking.setTotalPrice(new BigDecimal("200.00"));
        booking.setLinkedEventId(7L);
        booking.setEventProtected(protectedFlag);
        bookings.add(booking);
        return booking;
    }

    private EventProtectionCase caseOf(Booking booking) {
        return cases.values().stream().filter(c -> c.getBookingId().equals(booking.getId())).findFirst().orElse(null);
    }

    @Test
    void cancellingOffersProtectedBookingsOnceAndOnlyTellsTheOthers() {
        Booking protectedSoon = booking(true, 3);
        Booking protectedLater = booking(true, 40);
        Booking unprotected = booking(false, 10);
        Booking started = booking(true, 0);

        EventProtectionService.CancelOutcome first = service.onEventCancelled(7L);
        assertEquals(new EventProtectionService.CancelOutcome(2, 1, 1), first);
        EventProtectionCase soon = caseOf(protectedSoon);
        assertEquals(ProtectionCaseKind.CANCELLED, soon.getKind());
        assertEquals("[\"REFUND\",\"KEEP\"]", soon.getOfferedOptions());
        assertEquals(TODAY.plusDays(2), soon.getDecideBy(), "the day before check-in when that is sooner than 7 days");
        assertEquals(TODAY.plusDays(7), caseOf(protectedLater).getDecideBy());
        assertNull(caseOf(unprotected), "no case without protection");
        assertNull(caseOf(started), "the stay has started");
        verify(notes).recordEventNote(eq(unprotected), eq("CANCELLED_UNPROTECTED"), eq("Rock Night"), any(), any());

        assertEquals(new EventProtectionService.CancelOutcome(0, 1, 3), service.onEventCancelled(7L), "a second run opens nothing new");
        assertEquals(2, cases.size());
        verify(payments, never()).refund(anyString());
    }

    @Test
    void refundChoiceMovesMoneyOnceEvenIfCalledAgain() {
        Booking booking = booking(true, 20);
        service.onEventCancelled(7L);
        Long caseId = caseOf(booking).getId();

        assertEquals(200, service.choose(guest, caseId, "refund").getStatusCode());
        EventProtectionCase done = cases.get(caseId);
        assertEquals(ProtectionCaseStatus.RESOLVED_REFUND, done.getStatus());
        assertEquals("re_1", done.getRefundId());
        assertEquals(new BigDecimal("200.00"), done.getRefundAmount());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());

        assertEquals(409, service.choose(guest, caseId, "REFUND").getStatusCode());
        service.refund(caseId, ProtectionCaseStatus.RESOLVED_REFUND, ProtectionChoice.REFUND);
        service.processDue();
        verify(payments, times(1)).refund("pi_" + booking.getId());
        verify(email, times(1)).sendEventProtectionNotice(eq(guest), eq("Возврат по защите событием"), any());
    }

    @Test
    void aProviderFailureIsRecordedAndRetriedWithoutCancellingTheBookingFirst() {
        Booking booking = booking(true, 20);
        service.onEventCancelled(7L);
        Long caseId = caseOf(booking).getId();
        when(payments.refund(anyString())).thenThrow(new IllegalStateException("Stripe is down"))
                .thenReturn(new PaymentRefund("re_2", 20000L, "succeeded"));

        assertEquals(502, service.choose(guest, caseId, "REFUND").getStatusCode());
        assertEquals(ProtectionCaseStatus.FAILED, cases.get(caseId).getStatus());
        assertEquals(1, cases.get(caseId).getAttempts());
        assertEquals("Stripe is down", cases.get(caseId).getLastError());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus(), "no money back, so the booking stays");

        assertEquals(1, service.processDue());
        assertEquals(ProtectionCaseStatus.RESOLVED_REFUND, cases.get(caseId).getStatus(), "the guest's choice is kept");
        assertEquals("re_2", cases.get(caseId).getRefundId());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
    }

    @Test
    void retriesStopAfterFiveAttempts() {
        Booking booking = booking(true, 20);
        service.onEventCancelled(7L);
        Long caseId = caseOf(booking).getId();
        when(payments.refund(anyString())).thenThrow(new IllegalStateException("Stripe is down"));
        service.choose(guest, caseId, "REFUND");
        for (int day = 0; day < 10; day++) {
            service.processDue();
        }
        assertEquals(EventProtectionService.MAX_ATTEMPTS, cases.get(caseId).getAttempts());
        verify(payments, times(EventProtectionService.MAX_ATTEMPTS)).refund(anyString());
    }

    @Test
    void anAlreadyCancelledOrStartedBookingClosesTheCaseWithoutMoney() {
        Booking cancelled = booking(true, 20);
        Booking soon = booking(true, 1);
        service.onEventCancelled(7L);
        cancelled.setStatus(BookingStatus.CANCELLED);
        soon.setCheckInDate(TODAY);

        service.refund(caseOf(cancelled).getId(), ProtectionCaseStatus.RESOLVED_REFUND, ProtectionChoice.REFUND);
        service.refund(caseOf(soon).getId(), ProtectionCaseStatus.RESOLVED_REFUND, ProtectionChoice.REFUND);

        assertEquals(ProtectionCaseStatus.CLOSED, caseOf(cancelled).getStatus());
        assertEquals(ProtectionCaseStatus.CLOSED, caseOf(soon).getStatus());
        verify(payments, never()).refund(anyString());
    }

    @Test
    void anUnansweredOfferIsRefundedAfterTheDeadline() {
        Booking booking = booking(true, 20);
        service.onEventCancelled(7L);
        EventProtectionCase offer = caseOf(booking);
        offer.setDecideBy(TODAY.minusDays(1));

        service.processDue();
        assertEquals(ProtectionCaseStatus.EXPIRED_REFUNDED, offer.getStatus());
        assertNull(offer.getGuestChoice());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
    }

    @Test
    void keepingTheBookingMovesNoMoneyAndOnlyTheOwnerMayChoose() {
        Booking booking = booking(true, 20);
        service.onEventCancelled(7L);
        Long caseId = caseOf(booking).getId();
        User stranger = new User();
        stranger.setId(99L);

        assertEquals(404, service.choose(stranger, caseId, "REFUND").getStatusCode());
        assertEquals(400, service.choose(guest, caseId, "MOVE").getStatusCode(), "not offered for a cancelled event");
        assertEquals(400, service.choose(guest, caseId, "maybe").getStatusCode());
        assertEquals(200, service.choose(guest, caseId, "KEEP").getStatusCode());
        assertEquals(ProtectionCaseStatus.RESOLVED_KEPT, cases.get(caseId).getStatus());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        service.processDue();
        verify(payments, never()).refund(anyString());
    }

    @Test
    void aBookingPaidWithoutStripeIsCancelledWithAZeroRefund() {
        Booking booking = booking(true, 20);
        booking.setPaymentIntentId(null);
        service.onEventCancelled(7L);
        service.choose(guest, caseOf(booking).getId(), "REFUND");
        assertEquals(ProtectionCaseStatus.RESOLVED_REFUND, caseOf(booking).getStatus());
        assertEquals(0, BigDecimal.ZERO.compareTo(caseOf(booking).getRefundAmount()));
        verify(payments, never()).refund(anyString());
    }

    // ---------------------------------------------------------------- EVP-5: rescheduled events

    private EventProtectionCase reschedule(Booking booking, int shiftDays) {
        event.setStatus(EventStatus.RESCHEDULED);
        event.setStartsOn(TODAY.plusDays(30 + shiftDays));
        service.onEventRescheduled(7L, TODAY.plusDays(30));
        return caseOf(booking);
    }

    @Test
    void freeNewDatesOfferAMoveTakenOnesOnlyARefund() {
        Booking free = booking(true, 20);
        Booking taken = booking(true, 25);
        Booking unprotected = booking(false, 22);
        when(bookingService.stayIsFree(eq(taken), any(), any())).thenReturn(false);

        event.setStatus(EventStatus.RESCHEDULED);
        event.setStartsOn(TODAY.plusDays(37));
        assertEquals(new EventProtectionService.RescheduleOutcome(1, 1, 1, 0), service.onEventRescheduled(7L, TODAY.plusDays(30)));

        EventProtectionCase move = caseOf(free);
        assertEquals(ProtectionCaseKind.RESCHEDULED, move.getKind());
        assertEquals("[\"MOVE\",\"REFUND\"]", move.getOfferedOptions());
        assertEquals(TODAY.plusDays(27), move.getNewCheckIn(), "shifted by the same 7 days");
        assertEquals(TODAY.plusDays(29), move.getNewCheckOut(), "same number of nights");
        assertEquals("[\"REFUND\"]", caseOf(taken).getOfferedOptions());
        assertNull(caseOf(unprotected));
        verify(notes).recordEventNote(eq(unprotected), eq("RESCHEDULED_UNPROTECTED"), any(), any(), any());
        verify(notes).recordEventNote(eq(free), eq("RESCHEDULED_OFFER"), any(), eq(TODAY.plusDays(27)), eq(TODAY.plusDays(29)));
    }

    @Test
    void movingToCheaperDatesRefundsTheDifferenceDearerKeepsThePaidPrice() {
        Booking cheaper = booking(true, 20);
        Booking dearer = booking(true, 40);
        reschedule(cheaper, 7);

        assertEquals(200, service.choose(guest, caseOf(cheaper).getId(), "MOVE").getStatusCode());
        EventProtectionCase moved = caseOf(cheaper);
        assertEquals(ProtectionCaseStatus.RESOLVED_MOVED, moved.getStatus());
        assertEquals(TODAY.plusDays(27), cheaper.getCheckInDate());
        assertEquals(new BigDecimal("150.00"), cheaper.getTotalPrice());
        assertEquals(new BigDecimal("50.00"), moved.getRefundAmount(), "200 paid, 150 on the new dates");
        verify(payments).refund("pi_" + cheaper.getId(), 5000L, "booking-" + cheaper.getId() + "-move-from-20000");
        assertEquals(BookingStatus.CONFIRMED, cheaper.getStatus());

        when(bookingService.quoteStay(any(), any(), any())).thenReturn(new BigDecimal("260.00"));
        assertEquals(200, service.choose(guest, caseOf(dearer).getId(), "MOVE").getStatusCode());
        assertEquals(new BigDecimal("200.00"), dearer.getTotalPrice(), "no extra charge: the host agreed to this rule");
        verify(payments, never()).refund(eq("pi_" + dearer.getId()), anyLong(), anyString());
        verify(payments, never()).refund(anyString());
    }

    @Test
    void datesTakenJustBeforeTheMoveLeaveOnlyARefund() {
        Booking booking = booking(true, 20);
        Long caseId = reschedule(booking, 7).getId();
        org.mockito.Mockito.doReturn(false).when(bookingService).moveStay(anyLong(), any(), any()); // another guest booked them first

        assertEquals(409, service.choose(guest, caseId, "MOVE").getStatusCode());
        EventProtectionCase offer = cases.get(caseId);
        assertEquals(ProtectionCaseStatus.OFFERED, offer.getStatus());
        assertEquals("[\"REFUND\"]", offer.getOfferedOptions());
        assertEquals(TODAY.plusDays(20), booking.getCheckInDate(), "the stay did not move");
        assertEquals(200, service.choose(guest, caseId, "REFUND").getStatusCode());
        assertEquals(ProtectionCaseStatus.RESOLVED_REFUND, cases.get(caseId).getStatus());
    }

    @Test
    void aFailedDifferenceRefundIsRetriedAsAMove() {
        Booking booking = booking(true, 20);
        Long caseId = reschedule(booking, 7).getId();
        when(payments.refund(anyString(), anyLong(), anyString())).thenThrow(new IllegalStateException("Stripe is down"))
                .thenReturn(new PaymentRefund("re_retry", 5000L, "succeeded"));

        assertEquals(502, service.choose(guest, caseId, "MOVE").getStatusCode());
        assertEquals(ProtectionCaseStatus.FAILED, cases.get(caseId).getStatus());
        assertEquals(ProtectionChoice.MOVE, cases.get(caseId).getGuestChoice());

        service.processDue();
        assertEquals(ProtectionCaseStatus.RESOLVED_MOVED, cases.get(caseId).getStatus());
        assertEquals("re_retry", cases.get(caseId).getRefundId());
    }

    @Test
    void aRetriedMoveRepeatsItsRefundAndALaterMoveWithTheSameDifferenceIsANewOne() {
        Booking booking = booking(true, 20);
        Long caseId = reschedule(booking, 7).getId();
        String payment = "pi_" + booking.getId();
        when(payments.refund(anyString(), anyLong(), anyString())).thenThrow(new IllegalStateException("Stripe is down"))
                .thenAnswer(call -> new PaymentRefund("re_part", call.getArgument(1), "succeeded"));
        service.choose(guest, caseId, "MOVE");
        service.processDue();
        verify(payments, times(2)).refund(payment, 5000L, "booking-" + booking.getId() + "-move-from-20000");

        event.setStartsOn(TODAY.plusDays(44));
        service.onEventRescheduled(7L, TODAY.plusDays(37));
        when(bookingService.quoteStay(any(), any(), any())).thenReturn(new BigDecimal("100.00"));
        assertEquals(200, service.choose(guest, caseId, "MOVE").getStatusCode());
        verify(payments).refund(payment, 5000L, "booking-" + booking.getId() + "-move-from-15000");
        assertEquals(new BigDecimal("100.00"), booking.getTotalPrice());
    }

    @Test
    void noAnswerToAMoveOfferMeansARefund() {
        Booking booking = booking(true, 20);
        EventProtectionCase offer = reschedule(booking, 7);
        offer.setDecideBy(TODAY.minusDays(1));
        service.processDue();
        assertEquals(ProtectionCaseStatus.EXPIRED_REFUNDED, offer.getStatus());
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
    }

    @Test
    void anEventMovedAndThenCancelledOffersTheRemainingRefund() {
        Booking booking = booking(true, 20);
        Long caseId = reschedule(booking, 7).getId();
        service.choose(guest, caseId, "MOVE");
        assertEquals("re_part", cases.get(caseId).getRefundId());

        event.setStatus(EventStatus.CANCELLED);
        service.onEventCancelled(7L);
        EventProtectionCase reopened = cases.get(caseId);
        assertEquals(ProtectionCaseKind.CANCELLED, reopened.getKind());
        assertEquals(ProtectionCaseStatus.OFFERED, reopened.getStatus());
        assertNull(reopened.getRefundId());
        assertEquals("Earlier move refunded 50.00 (re_part)", reopened.getLastError());

        assertEquals(200, service.choose(guest, caseId, "REFUND").getStatusCode());
        assertEquals(ProtectionCaseStatus.RESOLVED_REFUND, cases.get(caseId).getStatus());
        verify(payments).refund("pi_" + booking.getId());
    }

    static class NoTransactions extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }
}
