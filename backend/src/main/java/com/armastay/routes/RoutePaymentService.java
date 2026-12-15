package com.armastay.routes;

import com.armastay.dto.Response;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLeg;
import com.armastay.entity.ItineraryLegStatus;
import com.armastay.entity.ItinerarySagaStep;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.Room;
import com.armastay.entity.SagaStepOutcome;
import com.armastay.entity.User;
import com.armastay.payment.MoneyCents;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentProvider;
import com.armastay.payment.PaymentRefund;
import com.armastay.payment.PaymentSession;
import com.armastay.pricing.CancellationRefundPolicy;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryLegRepository;
import com.armastay.repository.ItineraryRepository;
import com.armastay.repository.ItinerarySagaStepRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.service.interfaces.IBookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One payment for the whole route (RTE-5). The amount is the server's total of the held legs, in cents, through the
 * existing {@link PaymentProvider}. After a successful payment every leg is confirmed in one transaction under the
 * route lock and the room locks (room_id order); if any leg cannot be confirmed nothing is confirmed, the money goes
 * back in full and every leg is cancelled. A guest's later cancellation refunds each leg by its own listing's policy,
 * in its own partial refund.
 */
@Service
public class RoutePaymentService {

    private static final Logger log = LoggerFactory.getLogger(RoutePaymentService.class);
    static final int PAYMENT_WINDOW_MINUTES = 14;

    public enum CancelScope { ALL, FIRST, LAST }

    private final ItineraryRepository itineraryRepository;
    private final ItineraryLegRepository legRepository;
    private final BookingRepository bookingRepository;
    private final RoomRepository roomRepository;
    private final ItinerarySagaStepRepository journal;
    private final IBookingService bookingService;
    private final PaymentProvider paymentProvider;
    private final RouteBookingSaga saga;
    private final Clock clock;
    private final TransactionTemplate transactions;

    public RoutePaymentService(ItineraryRepository itineraryRepository, ItineraryLegRepository legRepository,
                               BookingRepository bookingRepository, RoomRepository roomRepository,
                               ItinerarySagaStepRepository journal, IBookingService bookingService,
                               PaymentProvider paymentProvider, RouteBookingSaga saga, Clock clock,
                               PlatformTransactionManager transactionManager) {
        this.itineraryRepository = itineraryRepository;
        this.legRepository = legRepository;
        this.bookingRepository = bookingRepository;
        this.roomRepository = roomRepository;
        this.journal = journal;
        this.bookingService = bookingService;
        this.paymentProvider = paymentProvider;
        this.saga = saga;
        this.clock = clock;
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    /** Starts the one payment of a HOLDING route: renews every leg hold, then one PaymentIntent for the total. */
    public Response pay(User guest, Long itineraryId) {
        Itinerary route = owned(guest, itineraryId);
        if (route == null) {
            return reply(404, "Route not found", null);
        }
        if (route.getStatus() == ItineraryStatus.PAYING && route.getPaymentIntentId() != null) {
            return reply(409, "Payment for this route is already started", null);
        }
        if (route.getStatus() != ItineraryStatus.HOLDING) {
            return reply(409, "Only a held route can be paid (now " + route.getStatus() + ")", null);
        }
        if (route.getHoldExpiresAt() != null && route.getHoldExpiresAt().isBefore(LocalDateTime.now(clock))) {
            saga.expire(itineraryId);
            return reply(409, "The hold has run out — plan the route again", null);
        }
        // Renew every leg's hold under its room lock; a leg whose nights were taken meanwhile fails the route now,
        // before any money is taken.
        for (ItineraryLeg leg : legsInLockOrder(itineraryId)) {
            if (!bookingService.renewRouteHold(leg.getBookingId())) {
                Itinerary failed = failBeforePayment(itineraryId, leg.getSeq());
                return reply(409, failed == null ? "The route changed meanwhile — plan it again" : failed.getFailureReason(), null);
            }
        }
        long amountCents = MoneyCents.fromMajor(route.getTotalPrice());
        if (amountCents < 1) {
            return reply(409, "Invalid route total", null);
        }
        PaymentSession session;
        try {
            session = paymentProvider.createPayment(amountCents, Map.of(
                    "itineraryId", String.valueOf(itineraryId),
                    "kind", "route",
                    "amountCents", String.valueOf(amountCents)));
        } catch (RuntimeException exception) {
            log.error("Could not create the payment for route {}", itineraryId, exception);
            return reply(502, "Payment service is unavailable, try again", null);
        }
        Boolean started = transactions.execute(status -> {
            Itinerary locked = itineraryRepository.findByIdForUpdate(itineraryId).orElseThrow();
            if (locked.getStatus() != ItineraryStatus.HOLDING) {
                return false;
            }
            locked.setPaymentIntentId(session.paymentIntentId());
            locked.setStatus(ItineraryStatus.PAYING);
            locked.setHoldExpiresAt(LocalDateTime.now(clock).plusMinutes(PAYMENT_WINDOW_MINUTES));
            itineraryRepository.save(locked);
            write(itineraryId, "PAY", null, SagaStepOutcome.STARTED, "intent " + session.paymentIntentId() + " " + amountCents);
            return true;
        });
        if (!Boolean.TRUE.equals(started)) {
            paymentProvider.cancelOpenPayment(session.paymentIntentId());
            return reply(409, "The route changed meanwhile — plan it again", null);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("clientSecret", session.clientSecret());
        data.put("paymentIntentId", session.paymentIntentId());
        data.put("amountCents", amountCents);
        data.put("totalPrice", route.getTotalPrice());
        return reply(200, "successful", data);
    }

    /** True when this PaymentIntent pays a route (the webhook asks before the single-booking path). */
    public boolean isRoutePayment(String paymentIntentId) {
        return paymentIntentId != null && itineraryRepository.findByPaymentIntentId(paymentIntentId).isPresent();
    }

    /**
     * After Stripe says the payment succeeded (client or webhook; repeated calls are harmless): confirm every leg or
     * none. A paid route that can no longer be confirmed (hold ran out, a leg was taken) is refunded in full.
     */
    public Response confirmPaid(String paymentIntentId, Long guestId) {
        Itinerary route = paymentIntentId == null ? null : itineraryRepository.findByPaymentIntentId(paymentIntentId).orElse(null);
        if (route == null || (guestId != null && !route.getGuestId().equals(guestId))) {
            return reply(404, "Route not found", null);
        }
        if (route.getStatus() == ItineraryStatus.CONFIRMED) {
            return reply(200, "Route confirmed", null);
        }
        if (route.getStatus() == ItineraryStatus.COMPENSATED) {
            return reply(200, "Route was refunded", null);
        }
        if (wasConfirmed(route.getId())) {
            // Cancelled after payment: each leg was refunded by its policy. Only a payment for a route that was never
            // confirmed goes back in full.
            return reply(200, "Route is cancelled", null);
        }
        PaymentCharge charge = paymentProvider.getCharge(paymentIntentId);
        if (charge == null) {
            return reply(502, "Could not read the payment, try again", null);
        }
        if (!charge.succeeded()) {
            return reply(402, "The payment has not succeeded yet", null);
        }
        if (charge.amountCents() != MoneyCents.fromMajor(route.getTotalPrice())) {
            return compensatePaid(route.getId(), paymentIntentId, "The payment did not match the route total — the money is returned")
                    ? reply(409, "The payment does not match the route total — it is refunded", null)
                    : reply(200, "Route is already settled", null);
        }
        Boolean confirmed = transactions.execute(status -> {
            Itinerary locked = itineraryRepository.findByIdForUpdate(route.getId()).orElseThrow();
            if (locked.getStatus() == ItineraryStatus.CONFIRMED) {
                return true;
            }
            if (locked.getStatus() != ItineraryStatus.PAYING) {
                return false;
            }
            for (ItineraryLeg leg : legsInLockOrder(locked.getId())) {
                if (!bookingService.confirmRouteLeg(leg.getBookingId())) {
                    status.setRollbackOnly(); // nothing of this route is confirmed
                    return false;
                }
            }
            for (ItineraryLeg leg : legRepository.findByItineraryIdOrderBySeqAsc(locked.getId())) {
                leg.setStatus(ItineraryLegStatus.CONFIRMED);
                legRepository.save(leg);
            }
            locked.setStatus(ItineraryStatus.CONFIRMED);
            locked.setHoldExpiresAt(null);
            itineraryRepository.save(locked);
            write(locked.getId(), "PAY", null, SagaStepOutcome.DONE, "all legs confirmed");
            return true;
        });
        if (Boolean.TRUE.equals(confirmed)) {
            if (bookingSignals != null) {
                // One card paid for every stay of the route (TRU-1).
                legRepository.findByItineraryIdOrderBySeqAsc(route.getId())
                        .forEach(leg -> bookingSignals.onPaid(leg.getBookingId(), charge.cardFingerprint()));
            }
            return reply(200, "Route confirmed", null);
        }
        if (!compensatePaid(route.getId(), paymentIntentId, "A stay could not be confirmed after payment — the money is returned")) {
            return reply(200, "Route is already settled", null); // another request finished it meanwhile
        }
        return reply(409, "A stay could not be confirmed — the whole payment is refunded", null);
    }

    /** Optional so hand-built tests work without the review trust layer. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.armastay.trust.BookingSignalService bookingSignals;

    /** Paid but not confirmable: refund everything once, cancel every leg, COMPENSATED. False when already settled. */
    private boolean compensatePaid(Long itineraryId, String paymentIntentId, String reason) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            Itinerary locked = itineraryRepository.findByIdForUpdate(itineraryId).orElseThrow();
            if (locked.getStatus() == ItineraryStatus.COMPENSATED || locked.getStatus() == ItineraryStatus.CONFIRMED
                    || wasConfirmed(itineraryId)) {
                return false;
            }
            PaymentRefund refund = fullRefund(paymentIntentId);
            for (ItineraryLeg leg : legRepository.findByItineraryIdOrderBySeqAsc(itineraryId)) {
                if (leg.getBookingId() != null) {
                    bookingService.cancelRouteLeg(leg.getBookingId());
                }
                leg.setStatus(ItineraryLegStatus.CANCELLED);
                legRepository.save(leg);
            }
            locked.setStatus(ItineraryStatus.COMPENSATED);
            locked.setHoldExpiresAt(null);
            locked.setFailureReason(reason);
            itineraryRepository.save(locked);
            write(itineraryId, "REFUND", null, SagaStepOutcome.COMPENSATED,
                    "full refund " + (refund == null ? "none" : refund.id()));
            return true;
        }));
    }

    /** The journal keeps this after a cancellation, when the route's status no longer shows it was paid. */
    private boolean wasConfirmed(Long itineraryId) {
        return journal.findByItineraryIdOrderByIdAsc(itineraryId).stream()
                .anyMatch(step -> "PAY".equals(step.getStep()) && step.getOutcome() == SagaStepOutcome.DONE);
    }

    private PaymentRefund fullRefund(String paymentIntentId) {
        try {
            return paymentProvider.refund(paymentIntentId);
        } catch (RuntimeException exception) {
            // The provider wraps Stripe's answer, so the text can be in the cause.
            String text = (exception.getMessage() + " " + (exception.getCause() == null ? "" : exception.getCause().getMessage()))
                    .toLowerCase(Locale.ROOT);
            if (text.contains("already been refunded") || text.contains("charge_already_refunded")) {
                return null; // a repeated compensation: the money is already back
            }
            throw exception;
        }
    }

    /**
     * PAYING routes past their payment window: a payment that did succeed is confirmed (late webhook), otherwise the
     * open payment is cancelled and every leg released. Returns how many routes were settled.
     */
    public int expirePaying() {
        int settled = 0;
        for (Itinerary route : itineraryRepository.findByStatusInAndHoldExpiresAtBefore(
                List.of(ItineraryStatus.PAYING), LocalDateTime.now(clock))) {
            try {
                if (expireOnePaying(route)) {
                    settled++;
                }
            } catch (RuntimeException exception) {
                // For example Stripe is down or the payment is still being processed. The other routes go on.
                log.error("Could not close the payment of route {}, trying again next time", route.getId(), exception);
            }
        }
        return settled;
    }

    private boolean expireOnePaying(Itinerary route) {
        if (route.getPaymentIntentId() != null) {
            PaymentCharge charge = paymentProvider.getCharge(route.getPaymentIntentId());
            if (charge == null) {
                log.error("Route {} stays open until its payment can be read", route.getId());
                return false; // it may be paid: releasing the stays now would keep the money without them
            }
            if (charge.succeeded()) {
                confirmPaid(route.getPaymentIntentId(), null);
                return true;
            }
            paymentProvider.cancelOpenPayment(route.getPaymentIntentId());
        }
        transactions.executeWithoutResult(status -> {
            Itinerary locked = itineraryRepository.findByIdForUpdate(route.getId()).orElseThrow();
            if (locked.getStatus() != ItineraryStatus.PAYING) {
                return;
            }
            saga.compensate(locked.getId());
            locked.setStatus(ItineraryStatus.CANCELLED);
            locked.setFailureReason("Payment did not arrive in time");
            itineraryRepository.save(locked);
            write(locked.getId(), "PAY", null, SagaStepOutcome.COMPENSATED, "payment window closed");
        });
        return true;
    }

    /** What a cancellation would refund now, per leg and in total (cents), without changing anything. */
    public Response cancellationQuote(User guest, Long itineraryId, CancelScope scope) {
        Itinerary route = owned(guest, itineraryId);
        if (route == null) {
            return reply(404, "Route not found", null);
        }
        Plan plan = cancellationPlan(route, scope);
        return plan.error != null ? reply(plan.status, plan.error, null) : reply(200, "successful", plan.toMap());
    }

    /**
     * Cancels the whole confirmed route, or only its first or last leg (a middle leg would break the chain: the guest
     * would have nowhere to sleep between two stays). The refund is the sum over the cancelled legs of each listing's
     * policy, sent as one partial refund per leg: a retry repeats the same refunds even when it cancels other legs too.
     */
    public Response cancel(User guest, Long itineraryId, CancelScope scope) {
        return cancel(guest, itineraryId, scope, null);
    }

    /**
     * @param quotedLegs the legs the guest saw in the quote, or null. After "first" was cancelled, a second click would
     *                   mean the next leg; with the quoted legs it is refused instead.
     */
    public Response cancel(User guest, Long itineraryId, CancelScope scope, List<Integer> quotedLegs) {
        try {
            return cancelInTransaction(guest, itineraryId, scope, quotedLegs);
        } catch (IllegalStateException refundError) {
            log.error("Refund failed, route {} stays confirmed", itineraryId, refundError);
            return reply(502, "Could not refund the payment. Nothing was cancelled, try again", null);
        }
    }

    private Response cancelInTransaction(User guest, Long itineraryId, CancelScope scope, List<Integer> quotedLegs) {
        Itinerary route = owned(guest, itineraryId);
        if (route == null) {
            return reply(404, "Route not found", null);
        }
        Response[] result = new Response[1];
        transactions.executeWithoutResult(status -> {
            Itinerary locked = itineraryRepository.findByIdForUpdate(itineraryId).orElseThrow();
            Plan plan = cancellationPlan(locked, scope);
            if (plan.error != null) {
                result[0] = reply(plan.status, plan.error, null);
                return;
            }
            if (quotedLegs != null && !quotedLegs.equals(plan.legs.stream().map(ItineraryLeg::getSeq).toList())) {
                result[0] = reply(409, "The route changed meanwhile — check the refund again", null);
                return;
            }
            List<String> refunds = new ArrayList<>();
            for (Map<String, Object> line : plan.perLeg) {
                long cents = (Long) line.get("refundCents");
                if (cents > 0) {
                    refunds.add(paymentProvider.refund(locked.getPaymentIntentId(), cents,
                            "route-" + itineraryId + "-cancel-leg-" + line.get("seq")).id());
                }
            }
            for (ItineraryLeg leg : plan.legs) {
                bookingService.cancelRouteLeg(leg.getBookingId());
                leg.setStatus(ItineraryLegStatus.CANCELLED);
                legRepository.save(leg);
            }
            boolean whole = legRepository.findByItineraryIdOrderBySeqAsc(itineraryId).stream()
                    .allMatch(leg -> leg.getStatus() == ItineraryLegStatus.CANCELLED);
            if (whole) {
                locked.setStatus(ItineraryStatus.CANCELLED);
            }
            itineraryRepository.save(locked);
            write(itineraryId, "CANCEL", null, SagaStepOutcome.DONE,
                    scope + " refund " + plan.refundCents + " cents " + String.join(", ", refunds));
            Map<String, Object> data = plan.toMap();
            data.put("routeStatus", locked.getStatus().name());
            result[0] = reply(200, "Cancelled", data);
        });
        return result[0];
    }

    private static final class Plan {
        int status;
        String error;
        List<ItineraryLeg> legs = new ArrayList<>();
        List<Map<String, Object>> perLeg = new ArrayList<>();
        long refundCents;

        Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("legs", perLeg);
            map.put("refundCents", refundCents);
            map.put("refund", BigDecimal.valueOf(refundCents, 2));
            return map;
        }
    }

    private Plan cancellationPlan(Itinerary route, CancelScope scope) {
        Plan plan = new Plan();
        if (route.getStatus() != ItineraryStatus.CONFIRMED) {
            plan.status = 409;
            plan.error = "Only a confirmed route can be cancelled";
            return plan;
        }
        List<ItineraryLeg> active = legRepository.findByItineraryIdOrderBySeqAsc(route.getId()).stream()
                .filter(leg -> leg.getStatus() == ItineraryLegStatus.CONFIRMED).toList();
        if (active.isEmpty()) {
            plan.status = 409;
            plan.error = "Nothing left to cancel";
            return plan;
        }
        CancelScope effective = scope == null ? CancelScope.ALL : scope;
        if (effective != CancelScope.ALL && active.size() == 1) {
            effective = CancelScope.ALL;
        }
        plan.legs = switch (effective) {
            case ALL -> active;
            case FIRST -> List.of(active.get(0));
            case LAST -> List.of(active.get(active.size() - 1));
        };
        LocalDate today = LocalDate.now(clock);
        for (ItineraryLeg leg : plan.legs) {
            Room room = roomRepository.findById(leg.getRoomId()).orElse(null);
            CancellationRefundPolicy.Decision decision = CancellationRefundPolicy.forGuest(
                    room == null ? null : room.getCancellationPolicy(), leg.getCheckIn(), today);
            if (!decision.allowed()) {
                plan.status = 409;
                plan.error = "Leg " + leg.getSeq() + ": " + decision.reason();
                return plan;
            }
            long paidCents = MoneyCents.fromMajor(leg.getPriceTotal());
            long refundCents = CancellationRefundPolicy.refundCents(paidCents, decision.refundPercent());
            plan.refundCents += refundCents;
            Map<String, Object> line = new LinkedHashMap<>();
            line.put("seq", leg.getSeq());
            line.put("policy", room == null || room.getCancellationPolicy() == null ? "FLEXIBLE" : room.getCancellationPolicy().name());
            line.put("refundPercent", decision.refundPercent());
            line.put("paidCents", paidCents);
            line.put("refundCents", refundCents);
            plan.perLeg.add(line);
        }
        return plan;
    }

    /** Null when another request (a second "Pay") has changed the route meanwhile: then nothing is touched. */
    private Itinerary failBeforePayment(Long itineraryId, int seq) {
        return transactions.execute(status -> {
            Itinerary failed = itineraryRepository.findByIdForUpdate(itineraryId).orElseThrow();
            if (failed.getStatus() != ItineraryStatus.HOLDING) {
                return null;
            }
            saga.compensate(itineraryId);
            failed.setStatus(ItineraryStatus.FAILED);
            failed.setHoldExpiresAt(null);
            failed.setFailureReason("Leg " + seq + ": the dates were taken while you were choosing");
            itineraryRepository.save(failed);
            write(itineraryId, "PAY", seq, SagaStepOutcome.FAILED, failed.getFailureReason());
            return failed;
        });
    }

    private List<ItineraryLeg> legsInLockOrder(Long itineraryId) {
        return legRepository.findByItineraryIdOrderBySeqAsc(itineraryId).stream()
                .sorted(Comparator.comparing(ItineraryLeg::getRoomId).thenComparing(ItineraryLeg::getSeq))
                .toList();
    }

    private Itinerary owned(User guest, Long itineraryId) {
        Itinerary route = itineraryId == null ? null : itineraryRepository.findById(itineraryId).orElse(null);
        return route == null || guest == null || !route.getGuestId().equals(guest.getId()) ? null : route;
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

    private static Response reply(int status, String message, Object data) {
        Response response = new Response();
        response.setStatusCode(status);
        response.setMessage(message);
        response.setData(data);
        return response;
    }
}
