package com.armastay.routes;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLeg;
import com.armastay.entity.ItineraryLegStatus;
import com.armastay.entity.ItinerarySagaStep;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.SagaStepOutcome;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryLegRepository;
import com.armastay.repository.ItineraryRepository;
import com.armastay.repository.ItinerarySagaStepRepository;
import com.armastay.service.interfaces.IBookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * Holds every leg of a route or none (RTE-4, Saga pattern). Each leg is an unpaid booking created through
 * {@link IBookingService#saveBooking} — the same room lock, overlap, closed-date, capacity and house-rule checks as any
 * booking — each in its own transaction. Legs are held in room_id order, so two sagas that share listings take the
 * locks in the same order and cannot deadlock. If a leg fails, the legs already held are released (compensation).
 * Every step is journalled before and after it runs, so {@link #recover} can finish a saga that stopped half way.
 */
@Service
public class RouteBookingSaga {

    private static final Logger log = LoggerFactory.getLogger(RouteBookingSaga.class);
    static final String STEP_HOLD = "HOLD";
    static final String STEP_RELEASE = "RELEASE";
    static final String STEP_SAGA = "SAGA";

    private final IBookingService bookingService;
    private final BookingRepository bookingRepository;
    private final ItineraryRepository itineraryRepository;
    private final ItineraryLegRepository legRepository;
    private final ItinerarySagaStepRepository journal;
    private final Clock clock;
    private final int holdMinutes;
    private final TransactionTemplate transactions;

    private RouteDemoTrap demoTrap;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setDemoTrap(RouteDemoTrap demoTrap) {
        this.demoTrap = demoTrap;
    }

    public RouteBookingSaga(IBookingService bookingService, BookingRepository bookingRepository,
                            ItineraryRepository itineraryRepository, ItineraryLegRepository legRepository,
                            ItinerarySagaStepRepository journal, Clock clock,
                            @Value("${routes.hold-minutes:14}") int holdMinutes,
                            PlatformTransactionManager transactionManager) {
        this.bookingService = bookingService;
        this.bookingRepository = bookingRepository;
        this.itineraryRepository = itineraryRepository;
        this.legRepository = legRepository;
        this.journal = journal;
        this.clock = clock;
        this.holdMinutes = holdMinutes;
        this.transactions = new TransactionTemplate(transactionManager);
        // Releasing a leg reads the booking again after its lock and must see what others committed meanwhile.
        this.transactions.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    /**
     * A HOLDING route whose hold ran out without payment: under the route's row lock (payment takes the same lock),
     * every leg is released and the route is CANCELLED. False when it was paid or changed meanwhile.
     */
    public boolean expire(Long itineraryId) {
        Boolean expired = transactions.execute(status -> {
            Itinerary locked = itineraryRepository.findByIdForUpdate(itineraryId).orElse(null);
            if (locked == null || locked.getStatus() != ItineraryStatus.HOLDING || locked.getHoldExpiresAt() == null
                    || locked.getHoldExpiresAt().isAfter(LocalDateTime.now(clock))) {
                return false;
            }
            compensate(itineraryId);
            locked.setStatus(ItineraryStatus.CANCELLED);
            locked.setFailureReason("Hold expired without payment");
            itineraryRepository.save(locked);
            write(itineraryId, STEP_SAGA, null, SagaStepOutcome.COMPENSATED, "hold expired");
            return true;
        });
        return Boolean.TRUE.equals(expired);
    }

    /** Runs the hold saga for a DRAFT route. Afterwards the route is HOLDING (all legs held) or FAILED (none held). */
    public Itinerary hold(Long itineraryId) {
        Itinerary itinerary = itineraryRepository.findById(itineraryId).orElseThrow();
        if (itinerary.getStatus() != ItineraryStatus.DRAFT) {
            return itinerary;
        }
        List<ItineraryLeg> legs = legRepository.findByItineraryIdOrderBySeqAsc(itineraryId);
        write(itineraryId, STEP_SAGA, null, SagaStepOutcome.STARTED, "hold " + legs.size() + " legs");
        List<ItineraryLeg> lockOrder = legs.stream()
                .sorted(Comparator.comparing(ItineraryLeg::getRoomId).thenComparing(ItineraryLeg::getSeq))
                .toList();
        try {
            for (ItineraryLeg leg : lockOrder) {
                if (demoTrap != null) {
                    demoTrap.beforeHold(itinerary, leg, legs.size()); // dev rollback scene only
                }
                String failure = holdLeg(itinerary, leg);
                if (failure != null) {
                    return fail(itineraryId, leg.getSeq(), failure);
                }
            }
        } catch (RuntimeException unexpected) {
            log.error("Route {} hold stopped unexpectedly, compensating", itineraryId, unexpected);
            return fail(itineraryId, null, "Hold stopped unexpectedly: " + unexpected.getClass().getSimpleName());
        }
        Itinerary held = itineraryRepository.findById(itineraryId).orElseThrow();
        BigDecimal total = legRepository.findByItineraryIdOrderBySeqAsc(itineraryId).stream()
                .map(ItineraryLeg::getPriceTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        held.setTotalPrice(total);
        held.setStatus(ItineraryStatus.HOLDING);
        held.setHoldExpiresAt(LocalDateTime.now(clock).plusMinutes(holdMinutes));
        held.setFailureReason(null);
        itineraryRepository.save(held);
        write(itineraryId, STEP_SAGA, null, SagaStepOutcome.DONE, "all legs held, total " + total);
        return held;
    }

    /** Null when the leg is held; otherwise the reason it could not be. */
    private String holdLeg(Itinerary itinerary, ItineraryLeg leg) {
        write(itinerary.getId(), STEP_HOLD, leg.getSeq(), SagaStepOutcome.STARTED, "room " + leg.getRoomId());
        Booking request = new Booking();
        request.setCheckInDate(leg.getCheckIn());
        request.setCheckOutDate(leg.getCheckOut());
        request.setNumOfAdults(itinerary.getAdults());
        request.setNumOfChildren(itinerary.getChildren());
        request.setItineraryId(itinerary.getId());
        Response saved = bookingService.saveBooking(leg.getRoomId(), itinerary.getGuestId(), request);
        if (saved == null || saved.getStatusCode() != 200 || saved.getBookingConfirmationCode() == null) {
            String reason = saved == null ? "no answer" : saved.getMessage();
            write(itinerary.getId(), STEP_HOLD, leg.getSeq(), SagaStepOutcome.FAILED, reason);
            return reason == null ? "not available" : reason;
        }
        Booking booking = bookingRepository.findDetailedByConfirmationCode(saved.getBookingConfirmationCode()).orElseThrow();
        leg.setBookingId(booking.getId());
        leg.setPriceTotal(booking.getTotalPrice());
        leg.setStatus(ItineraryLegStatus.HELD);
        legRepository.save(leg);
        write(itinerary.getId(), STEP_HOLD, leg.getSeq(), SagaStepOutcome.DONE,
                "booking " + booking.getId() + " " + booking.getTotalPrice());
        return null;
    }

    private Itinerary fail(Long itineraryId, Integer failedSeq, String reason) {
        compensate(itineraryId);
        Itinerary failed = itineraryRepository.findById(itineraryId).orElseThrow();
        failed.setStatus(ItineraryStatus.FAILED);
        failed.setHoldExpiresAt(null);
        failed.setFailureReason(failedSeq == null ? reason : "Leg " + failedSeq + ": " + reason);
        itineraryRepository.save(failed);
        write(itineraryId, STEP_SAGA, failedSeq, SagaStepOutcome.FAILED, failed.getFailureReason());
        return failed;
    }

    /** Releases every unpaid hold of the route; idempotent (a released leg stays released). */
    public void compensate(Long itineraryId) {
        for (ItineraryLeg leg : legRepository.findByItineraryIdOrderBySeqAsc(itineraryId)) {
            if (leg.getBookingId() == null || leg.getStatus() == ItineraryLegStatus.RELEASED
                    || leg.getStatus() == ItineraryLegStatus.CANCELLED) {
                if (leg.getBookingId() == null && leg.getStatus() == ItineraryLegStatus.PLANNED) {
                    leg.setStatus(ItineraryLegStatus.RELEASED);
                    legRepository.save(leg);
                }
                continue;
            }
            boolean released = bookingService.releaseRouteHold(leg.getBookingId());
            if (released) {
                leg.setStatus(ItineraryLegStatus.RELEASED);
                legRepository.save(leg);
                write(itineraryId, STEP_RELEASE, leg.getSeq(), SagaStepOutcome.COMPENSATED, "booking " + leg.getBookingId());
            } else {
                write(itineraryId, STEP_RELEASE, leg.getSeq(), SagaStepOutcome.FAILED,
                        "booking " + leg.getBookingId() + " is paid or not a route hold");
            }
        }
        // A crash between saving a hold and linking it to its leg leaves a hold no leg knows. The ordinary expiry skips
        // route bookings, so it is released here.
        for (Booking orphan : bookingRepository.findByItineraryIdAndStatus(itineraryId, BookingStatus.PENDING_PAYMENT)) {
            if (bookingService.releaseRouteHold(orphan.getId())) {
                write(itineraryId, STEP_RELEASE, null, SagaStepOutcome.COMPENSATED, "unlinked booking " + orphan.getId());
            }
        }
    }

    /**
     * Finishes sagas that stopped half way (process crash between steps): a route still in DRAFT has an unfinished
     * hold saga, so whatever it holds is released and the route fails. Only sagas started before {@code startedBefore}
     * (at start-up: now; later: a few minutes ago, so a saga still running in another request is left alone).
     */
    public int recover(LocalDateTime startedBefore) {
        int recovered = 0;
        for (Itinerary stuck : itineraryRepository.findByStatusIn(List.of(ItineraryStatus.DRAFT))) {
            boolean started = journal.findByItineraryIdOrderByIdAsc(stuck.getId()).stream()
                    .anyMatch(step -> STEP_SAGA.equals(step.getStep()) && step.getOutcome() == SagaStepOutcome.STARTED
                            && step.getCreatedAt().isBefore(startedBefore));
            if (!started) {
                continue; // created but its saga never began: the request that created it is still running
            }
            log.warn("Route {} saga stopped half way, compensating", stuck.getId());
            fail(stuck.getId(), null, "Booking stopped half way and was undone");
            recovered++;
        }
        return recovered;
    }

    private void write(Long itineraryId, String step, Integer seq, SagaStepOutcome outcome, String detail) {
        ItinerarySagaStep line = new ItinerarySagaStep();
        line.setItineraryId(itineraryId);
        line.setStep(step);
        line.setLegSeq(seq);
        line.setOutcome(outcome);
        line.setDetail(detail == null ? null : detail.length() > 500 ? detail.substring(0, 500) : detail);
        line.setCreatedAt(LocalDateTime.now(clock));
        journal.save(line);
    }
}
