package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLegStatus;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentRefund;
import com.armastay.payment.PaymentSession;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryLegRepository;
import com.armastay.repository.ItineraryRepository;
import com.armastay.routes.ItineraryView;
import com.armastay.routes.RoutePaymentService;
import com.armastay.routes.RouteRequest;
import com.armastay.service.interfaces.IRouteBookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** RTE-5 on MySQL: one payment, all legs confirmed or a full refund, expiry, per-policy partial refunds in cents. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class RoutePaymentDbTest extends MySqlDbTestBase {

    @Autowired
    private IRouteBookingService routes;

    @Autowired
    private RoutePaymentService payments;

    @Autowired
    private ItineraryRepository itineraries;

    @Autowired
    private ItineraryLegRepository legs;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private JdbcTemplate jdbc;

    private static final AtomicInteger DAY = new AtomicInteger();
    private static final AtomicInteger INTENT = new AtomicInteger();
    private final Map<String, Long> amounts = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile String chargeStatus = "succeeded";

    @BeforeEach
    void fakeStripe() {
        chargeStatus = "succeeded";
        doAnswer(call -> {
            String intent = "pi_route_" + INTENT.incrementAndGet();
            amounts.put(intent, call.getArgument(0));
            return new PaymentSession(intent, "secret");
        }).when(paymentProvider).createPayment(anyLong(), anyMap());
        doAnswer(call -> new PaymentCharge(call.getArgument(0), chargeStatus, amounts.get(call.<String>getArgument(0))))
                .when(paymentProvider).getCharge(anyString());
        doAnswer(call -> new PaymentRefund("re_full_" + call.getArgument(0), 30000L, "succeeded"))
                .when(paymentProvider).refund(anyString());
        doAnswer(call -> new PaymentRefund("re_part_" + call.getArgument(0), call.getArgument(1), "succeeded"))
                .when(paymentProvider).refund(anyString(), anyLong(), anyString());
    }

    private Room house(String city, CancellationPolicy policy) {
        Room room = listing(city, PropertyKind.HOUSE, "Apartment", "50", 40.2, 44.5);
        room.setMinNights(1);
        room.setMaxAdults(4);
        room.setMaxCapacity(6);
        room.setCancellationPolicy(policy);
        return roomRepository.save(room);
    }

    private Long heldRoute(User guest, LocalDate start, Room... stays) {
        List<RouteRequest.Leg> stops = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        for (Room stay : stays) {
            stops.add(new RouteRequest.Leg(stay.getCity(), 2));
            ids.add(stay.getId());
        }
        Response response = routes.book(guest, new IRouteBookingService.BookRequest(
                new RouteRequest(start, 2, 0, stops, null, null), ids));
        assertEquals(200, response.getStatusCode(), response.getMessage());
        return ((ItineraryView) response.getData()).id();
    }

    private static LocalDate freshStart() {
        return LocalDate.now().plusDays(60 + DAY.getAndAdd(10));
    }

    private List<Booking> routeBookings(Long routeId) {
        return bookings.findAll().stream().filter(booking -> routeId.equals(booking.getItineraryId())).toList();
    }

    private String startPayment(User guest, Long routeId) {
        Response pay = payments.pay(guest, routeId);
        assertEquals(200, pay.getStatusCode(), pay.getMessage());
        return (String) ((Map<?, ?>) pay.getData()).get("paymentIntentId");
    }

    @Test
    void onePaymentConfirmsEveryLegAndASecondWebhookChangesNothing() {
        User guest = guest("pay-ok");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Dilijan", null), house("Sevan", null));
        Response pay = payments.pay(guest, routeId);
        Map<?, ?> data = (Map<?, ?>) pay.getData();
        assertEquals(30000L, data.get("amountCents"), "3 legs × 2 nights × 50 USD, in cents, from the server");
        verify(paymentProvider).createPayment(eq(30000L), eq(Map.of("itineraryId", String.valueOf(routeId),
                "kind", "route", "amountCents", "30000")));
        String intent = (String) data.get("paymentIntentId");
        assertEquals(ItineraryStatus.PAYING, itineraries.findById(routeId).orElseThrow().getStatus());
        assertTrue(payments.isRoutePayment(intent));

        assertEquals(200, payments.confirmPaid(intent, guest.getId()).getStatusCode());
        assertEquals(200, payments.confirmPaid(intent, null).getStatusCode(), "webhook after the client");
        assertEquals(ItineraryStatus.CONFIRMED, itineraries.findById(routeId).orElseThrow().getStatus());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CONFIRMED));
        assertTrue(legs.findByItineraryIdOrderBySeqAsc(routeId).stream().allMatch(leg -> leg.getStatus() == ItineraryLegStatus.CONFIRMED));
        verify(paymentProvider, never()).refund(anyString());
        assertEquals(409, payments.pay(guest, routeId).getStatusCode(), "a confirmed route is not paid twice");
    }

    @Test
    void aPaymentThatArrivesAfterTheWindowClosedIsRefundedInFullOnce() {
        User guest = guest("pay-late");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Gyumri", null));
        String intent = startPayment(guest, routeId);

        chargeStatus = "requires_payment_method";
        jdbc.update("UPDATE itineraries SET hold_expires_at = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), routeId);
        assertTrue(payments.expirePaying() >= 1);
        verify(paymentProvider).cancelOpenPayment(intent);
        assertEquals(ItineraryStatus.CANCELLED, itineraries.findById(routeId).orElseThrow().getStatus());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED));

        chargeStatus = "succeeded"; // the guest's bank was slow: the money did arrive
        assertEquals(409, payments.confirmPaid(intent, null).getStatusCode());
        assertEquals(200, payments.confirmPaid(intent, null).getStatusCode(), "a repeated webhook");
        verify(paymentProvider, times(1)).refund(intent);
        Itinerary route = itineraries.findById(routeId).orElseThrow();
        assertEquals(ItineraryStatus.COMPENSATED, route.getStatus());
        assertTrue(routeBookings(routeId).stream().noneMatch(booking -> booking.getStatus() == BookingStatus.CONFIRMED));
    }

    @Test
    void aLegTakenBeforeConfirmationConfirmsNothingAndRefundsEverything() {
        User guest = guest("pay-taken");
        Room yerevan = house("Yerevan", null);
        Room dilijan = house("Dilijan", null);
        LocalDate start = freshStart();
        Long routeId = heldRoute(guest, start, yerevan, dilijan);
        String intent = startPayment(guest, routeId);
        // Someone else's confirmed stay appears on leg 2 (e.g. an admin booked it by hand while the guest paid).
        jdbc.update("INSERT INTO bookings (check_in_date, check_out_date, num_of_adults, num_of_children, total_num_of_guest, "
                        + "booking_confirmation_code, total_price, status, created_at, room_id, user_id, event_protected) "
                        + "VALUES (?, ?, 1, 0, 1, ?, 100, 'CONFIRMED', NOW(), ?, ?, FALSE)",
                start.plusDays(2), start.plusDays(4), "TAKEN" + System.nanoTime() % 1_000_000_000, dilijan.getId(),
                guest("intruder").getId());

        assertEquals(409, payments.confirmPaid(intent, guest.getId()).getStatusCode());
        verify(paymentProvider, times(1)).refund(intent);
        assertEquals(ItineraryStatus.COMPENSATED, itineraries.findById(routeId).orElseThrow().getStatus());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED),
                "leg 1 was not left confirmed: the confirmation rolled back as a whole");
    }

    @Test
    void cancellingRefundsEachLegByItsOwnPolicy() {
        User guest = guest("pay-cancel");
        LocalDate start = LocalDate.now().plusDays(10); // legs start in 10, 12 and 14 days
        Long routeId = heldRoute(guest, start, house("Yerevan", CancellationPolicy.STRICT),
                house("Dilijan", CancellationPolicy.MODERATE), house("Sevan", CancellationPolicy.FLEXIBLE));
        String intent = startPayment(guest, routeId);
        assertEquals(200, payments.confirmPaid(intent, guest.getId()).getStatusCode());

        Response quote = payments.cancellationQuote(guest, routeId, RoutePaymentService.CancelScope.ALL);
        assertEquals(25000L, ((Map<?, ?>) quote.getData()).get("refundCents"),
                "STRICT 10 days before → 50% of 100, MODERATE 12 days → 100%, FLEXIBLE → 100%");

        Response cancelled = payments.cancel(guest, routeId, RoutePaymentService.CancelScope.ALL);
        assertEquals(200, cancelled.getStatusCode(), cancelled.getMessage());
        verify(paymentProvider, times(1)).refund(intent, 5000L, "route-" + routeId + "-cancel-leg-1");
        verify(paymentProvider, times(1)).refund(intent, 10000L, "route-" + routeId + "-cancel-leg-2");
        verify(paymentProvider, times(1)).refund(intent, 10000L, "route-" + routeId + "-cancel-leg-3");
        verify(paymentProvider, never()).refund(intent);
        assertEquals(ItineraryStatus.CANCELLED, itineraries.findById(routeId).orElseThrow().getStatus());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED));
        assertEquals(409, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.ALL).getStatusCode(), "only once");
    }

    @Test
    void aRetryAfterALostAnswerRepeatsTheRefundOfTheFirstLegEvenWhenItCancelsTheWholeRoute() {
        User guest = guest("pay-lost");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Dilijan", null));
        String intent = startPayment(guest, routeId);
        payments.confirmPaid(intent, guest.getId());
        String firstLeg = "route-" + routeId + "-cancel-leg-1";
        // Stripe made the refund, but its answer never arrived.
        doAnswer(call -> {
            throw new IllegalStateException("Failed to refund payment");
        }).when(paymentProvider).refund(intent, 10000L, firstLeg);
        assertEquals(502, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.FIRST).getStatusCode());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CONFIRMED));

        doAnswer(call -> new PaymentRefund("re_first", 10000L, "succeeded")).when(paymentProvider).refund(intent, 10000L, firstLeg);
        assertEquals(200, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.ALL).getStatusCode());
        verify(paymentProvider, times(2)).refund(intent, 10000L, firstLeg); // the same Stripe key: one refund
        verify(paymentProvider, times(1)).refund(intent, 10000L, "route-" + routeId + "-cancel-leg-2");
        verify(paymentProvider, never()).refund(intent);
    }

    @Test
    void aRepeatedClickOnCancelFirstDoesNotCancelTheNextLeg() {
        User guest = guest("pay-double");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Dilijan", null), house("Sevan", null));
        payments.confirmPaid(startPayment(guest, routeId), guest.getId());

        assertEquals(200, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.FIRST, List.of(1)).getStatusCode());
        assertEquals(409, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.FIRST, List.of(1)).getStatusCode());
        assertEquals(List.of(ItineraryLegStatus.CANCELLED, ItineraryLegStatus.CONFIRMED, ItineraryLegStatus.CONFIRMED),
                legs.findByItineraryIdOrderBySeqAsc(routeId).stream().map(leg -> leg.getStatus()).toList());
    }

    @Test
    void aPaymentOfAnotherAmountConfirmsNothingAndGoesBack() {
        User guest = guest("pay-amount");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Dilijan", null));
        String intent = startPayment(guest, routeId);
        amounts.put(intent, 100L);

        assertEquals(409, payments.confirmPaid(intent, null).getStatusCode());
        verify(paymentProvider, times(1)).refund(intent);
        assertEquals(ItineraryStatus.COMPENSATED, itineraries.findById(routeId).orElseThrow().getStatus());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED));
    }

    @Test
    void anAlreadyRefundedAnswerInsideTheCauseStillFinishesTheCompensation() {
        User guest = guest("pay-cause");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Dilijan", null));
        String intent = startPayment(guest, routeId);
        amounts.put(intent, 100L);
        doAnswer(call -> {
            throw new IllegalStateException("Failed to refund payment", new RuntimeException("charge_already_refunded"));
        }).when(paymentProvider).refund(intent);

        assertEquals(409, payments.confirmPaid(intent, null).getStatusCode());
        assertEquals(ItineraryStatus.COMPENSATED, itineraries.findById(routeId).orElseThrow().getStatus());
    }

    @Test
    void onlyTheFirstOrLastLegCanBeCancelledOnItsOwn() {
        User guest = guest("pay-edge");
        Long routeId = heldRoute(guest, freshStart(), house("Yerevan", null), house("Dilijan", null), house("Sevan", null));
        String intent = startPayment(guest, routeId);
        payments.confirmPaid(intent, guest.getId());

        assertEquals(200, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.LAST).getStatusCode());
        verify(paymentProvider).refund(intent, 10000L, "route-" + routeId + "-cancel-leg-3");
        assertEquals(ItineraryStatus.CONFIRMED, itineraries.findById(routeId).orElseThrow().getStatus(), "two legs remain");
        assertEquals(List.of(ItineraryLegStatus.CONFIRMED, ItineraryLegStatus.CONFIRMED, ItineraryLegStatus.CANCELLED),
                legs.findByItineraryIdOrderBySeqAsc(routeId).stream().map(leg -> leg.getStatus()).toList());

        assertEquals(200, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.FIRST).getStatusCode());
        verify(paymentProvider).refund(intent, 10000L, "route-" + routeId + "-cancel-leg-1"); // the same sum, its own refund
        assertEquals(List.of(ItineraryLegStatus.CANCELLED, ItineraryLegStatus.CONFIRMED, ItineraryLegStatus.CANCELLED),
                legs.findByItineraryIdOrderBySeqAsc(routeId).stream().map(leg -> leg.getStatus()).toList(),
                "the middle stay is never cancelled alone — it became the only one, so it goes with ALL");
        assertEquals(404, payments.cancel(guest("not-owner"), routeId, RoutePaymentService.CancelScope.ALL).getStatusCode());
    }
}
