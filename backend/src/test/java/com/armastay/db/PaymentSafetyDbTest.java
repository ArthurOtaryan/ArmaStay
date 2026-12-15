package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.payment.PaymentCharge;
import com.armastay.payment.PaymentRefund;
import com.armastay.payment.PaymentSession;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryRepository;
import com.armastay.routes.ItineraryView;
import com.armastay.routes.RoutePaymentService;
import com.armastay.routes.RouteRequest;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.service.interfaces.IRouteBookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Money and booking bugs of the 2026-12-01 audit, on MySQL: late confirmations, parallel changes, unreadable payments. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class PaymentSafetyDbTest extends MySqlDbTestBase {

    @Autowired
    private IBookingService bookingService;
    @Autowired
    private IRouteBookingService routes;
    @Autowired
    private RoutePaymentService payments;
    @Autowired
    private BookingRepository bookings;
    @Autowired
    private ItineraryRepository itineraries;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbc;

    private static final AtomicInteger INTENT = new AtomicInteger();
    private volatile String chargeStatus;

    @BeforeEach
    void fakeStripe() {
        chargeStatus = "succeeded";
        doAnswer(call -> new PaymentSession("pi_safe_route_" + INTENT.incrementAndGet(), "secret"))
                .when(paymentProvider).createPayment(anyLong(), anyMap());
        doAnswer(call -> new PaymentCharge(call.getArgument(0), chargeStatus, 20000)).when(paymentProvider).getCharge(anyString());
        doAnswer(call -> new PaymentRefund("re_" + call.getArgument(0), 20000L, "succeeded"))
                .when(paymentProvider).refund(anyString());
    }

    private Room house(String city, CancellationPolicy policy, User owner) {
        Room room = listing(city, PropertyKind.HOUSE, "House", "50", 40.2, 44.5);
        room.setMinNights(1);
        room.setCancellationPolicy(policy);
        room.setOwner(owner);
        return roomRepository.save(room);
    }

    private Booking booking(Room room, User guest, BookingStatus status, int daysToCheckIn) {
        Booking booking = new Booking();
        booking.setCheckInDate(LocalDate.now().plusDays(daysToCheckIn));
        booking.setCheckOutDate(booking.getCheckInDate().plusDays(4));
        booking.setNumOfAdults(1);
        booking.setStatus(status);
        booking.setTotalPrice(new BigDecimal("200.00"));
        booking.setCreatedAt(Instant.now());
        booking.setPaymentIntentId("pi_" + UUID.randomUUID());
        booking.setBookingConfirmationCode(UUID.randomUUID().toString().substring(0, 10));
        booking.setRoom(room);
        booking.setUser(guest);
        return bookings.save(booking);
    }

    private Booking read(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow();
    }

    private Long payingRoute(User guest, int daysToCheckIn, CancellationPolicy policy) {
        Room first = house("Yerevan", policy, null);
        Room second = house("Dilijan", policy, null);
        Response held = routes.book(guest, new IRouteBookingService.BookRequest(
                new RouteRequest(LocalDate.now().plusDays(daysToCheckIn), 1, 0,
                        List.of(new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 2)), null, null),
                List.of(first.getId(), second.getId())));
        assertEquals(200, held.getStatusCode(), held.getMessage());
        Long routeId = ((ItineraryView) held.getData()).id();
        Response pay = payments.pay(guest, routeId);
        assertEquals(200, pay.getStatusCode(), pay.getMessage());
        return routeId;
    }

    private String intentOf(Long routeId) {
        return itineraries.findById(routeId).orElseThrow().getPaymentIntentId();
    }

    private void closePaymentWindow(Long routeId) {
        jdbc.update("UPDATE itineraries SET hold_expires_at = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), routeId);
    }

    private List<BookingStatus> legStatuses(Long routeId) {
        return bookings.findAll().stream().filter(booking -> routeId.equals(booking.getItineraryId()))
                .map(Booking::getStatus).toList();
    }

    /** Starts {@code second} while the changes of {@code first} are not committed yet; returns the second result. */
    private <T> T whileUncommitted(Runnable first, Supplier<T> second) throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
            Future<T> other = transaction.execute(status -> {
                first.run();
                Future<T> started = pool.submit(second::get);
                try {
                    started.get(2, TimeUnit.SECONDS); // without a lock it finishes here, on data that is about to change
                } catch (TimeoutException waitsForTheLock) {
                    // expected
                } catch (Exception failure) {
                    throw new IllegalStateException(failure);
                }
                return started;
            });
            return other.get(30, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    // ------------------------------------------------ 1. a decided refund is never replaced by a full one

    @Test
    void aBookingCancelledWithoutARefundKeepsItsMoneyAfterRepeatedRequests() {
        User guest = guest("settled");
        Booking hold = booking(house("Yerevan", CancellationPolicy.STRICT, null), guest, BookingStatus.PENDING_PAYMENT, 3);
        String intent = hold.getPaymentIntentId();
        assertEquals(200, bookingService.confirmPaidBooking(intent, guest.getId()).getStatusCode());
        Response cancelled = bookingService.cancelBooking(hold.getId(), guest.getId(), false);
        assertEquals("Booking cancelled. No refund under the cancellation policy.", cancelled.getMessage());

        assertEquals(200, bookingService.confirmPaidBooking(intent, guest.getId()).getStatusCode());
        assertEquals(200, bookingService.confirmPaidBooking(intent, null).getStatusCode(), "webhook");
        assertEquals(200, bookingService.abandonCheckout(hold.getId(), guest.getId()).getStatusCode());
        verify(paymentProvider, never()).refund(anyString());
        assertEquals(BookingStatus.CANCELLED, read(hold).getStatus());
    }

    @Test
    void aConfirmedRowWithoutAMarkIsStillSettledOnceItIsCancelled() {
        User guest = guest("unmarked");
        Booking stay = booking(house("Yerevan", CancellationPolicy.STRICT, null), guest, BookingStatus.CONFIRMED, 3);
        jdbc.update("UPDATE bookings SET confirmed_at = NULL WHERE id = ?", stay.getId()); // e.g. inserted by a SQL seeder
        bookingService.cancelBooking(stay.getId(), guest.getId(), false);

        bookingService.confirmPaidBooking(stay.getPaymentIntentId(), null);
        verify(paymentProvider, never()).refund(anyString());
    }

    @Test
    void aLatePaymentForAHoldThatWasNeverConfirmedStillGoesBack() {
        User guest = guest("late");
        Booking hold = booking(house("Yerevan", CancellationPolicy.STRICT, null), guest, BookingStatus.PENDING_PAYMENT, 3);
        chargeStatus = "requires_payment_method";
        assertEquals(200, bookingService.abandonCheckout(hold.getId(), guest.getId()).getStatusCode());

        chargeStatus = "succeeded";
        assertEquals(200, bookingService.confirmPaidBooking(hold.getPaymentIntentId(), null).getStatusCode());
        verify(paymentProvider).refund(hold.getPaymentIntentId());
    }

    @Test
    void aRouteCancelledWithoutARefundKeepsItsMoneyAfterAnotherWebhook() {
        User guest = guest("route-settled");
        Long routeId = payingRoute(guest, 1, CancellationPolicy.STRICT);
        String intent = intentOf(routeId);
        assertEquals(200, payments.confirmPaid(intent, guest.getId()).getStatusCode());
        assertEquals(200, payments.cancel(guest, routeId, RoutePaymentService.CancelScope.ALL).getStatusCode());

        assertEquals(200, payments.confirmPaid(intent, guest.getId()).getStatusCode());
        assertEquals(200, payments.confirmPaid(intent, null).getStatusCode(), "webhook");
        verify(paymentProvider, never()).refund(anyString());
        assertEquals(ItineraryStatus.CANCELLED, itineraries.findById(routeId).orElseThrow().getStatus());
    }

    // ------------------------------------------------ 3. parallel changes of one booking

    @Test
    void aConfirmationDoesNotReviveAHoldReleasedWhileItWaitedForStripe() throws Exception {
        User guest = guest("revive");
        Booking hold = booking(house("Yerevan", null, null), guest, BookingStatus.PENDING_PAYMENT, 30);
        String intent = hold.getPaymentIntentId();
        CountDownLatch asked = new CountDownLatch(1);
        CountDownLatch released = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        doAnswer(call -> {
            int number = calls.incrementAndGet();
            if (number == 1) { // the confirmation
                asked.countDown();
                assertTrue(released.await(20, TimeUnit.SECONDS));
            }
            // The second call is the release: the payment has not arrived yet.
            return new PaymentCharge(intent, number == 2 ? "requires_payment_method" : "succeeded", 20000);
        }).when(paymentProvider).getCharge(intent);

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Response> confirmation = pool.submit(() -> bookingService.confirmPaidBooking(intent, null));
            assertTrue(asked.await(20, TimeUnit.SECONDS));
            assertEquals(200, bookingService.abandonCheckout(hold.getId(), guest.getId()).getStatusCode());
            released.countDown();
            assertEquals("Booking is cancelled", confirmation.get(30, TimeUnit.SECONDS).getMessage());
        } finally {
            pool.shutdownNow();
        }
        assertEquals(BookingStatus.CANCELLED, read(hold).getStatus(), "the dates were already given back");
        verify(paymentProvider, times(1)).refund(intent);
    }

    @Test
    void aHostCancellationDuringAGuestCancellationDoesNotRefundAgain() throws Exception {
        User guest = guest("both-guest");
        User host = guest("both-host");
        Booking stay = booking(house("Yerevan", CancellationPolicy.STRICT, host), guest, BookingStatus.CONFIRMED, 3);

        Response second = whileUncommitted(
                () -> assertEquals(200, bookingService.cancelBooking(stay.getId(), guest.getId(), false).getStatusCode()),
                () -> bookingService.cancelByHost(stay.getId(), host.getId()));

        assertEquals(200, second.getStatusCode(), second.getMessage());
        verify(paymentProvider, never()).refund(anyString());
        assertEquals(BookingStatus.CANCELLED, read(stay).getStatus());
    }

    @Test
    void aStayCancelledMeanwhileIsNotMoved() throws Exception {
        User guest = guest("move");
        Booking stay = booking(house("Yerevan", null, null), guest, BookingStatus.CONFIRMED, 30);
        LocalDate checkIn = read(stay).getCheckInDate();

        boolean moved = whileUncommitted(
                () -> assertEquals(200, bookingService.cancelBooking(stay.getId(), guest.getId(), false).getStatusCode()),
                () -> bookingService.moveStay(stay.getId(), checkIn.plusDays(10), checkIn.plusDays(14)));

        assertFalse(moved);
        assertEquals(BookingStatus.CANCELLED, read(stay).getStatus());
        assertEquals(checkIn, read(stay).getCheckInDate());
    }

    @Test
    void anExpiryListedBeforeTheGuestReopenedTheCheckoutLeavesTheNewHold() {
        User guest = guest("reopened");
        Booking one = booking(house("Yerevan", null, null), guest, BookingStatus.PENDING_PAYMENT, 30);
        Booking two = booking(house("Dilijan", null, null), guest, BookingStatus.PENDING_PAYMENT, 30);
        setCreatedAt(one, Instant.now().minusSeconds(3600));
        setCreatedAt(two, Instant.now().minusSeconds(3600));
        // Both are in the list of expired holds. While one is processed, the guest opens the checkout of the other again.
        renewWhenStripeIsAskedAbout(one, two);
        renewWhenStripeIsAskedAbout(two, one);

        bookingService.expireStalePendingPayments();

        assertEquals(1, List.of(read(one), read(two)).stream()
                .filter(booking -> booking.getStatus() == BookingStatus.CANCELLED).count(), "only the hold that stayed old");
    }

    private void renewWhenStripeIsAskedAbout(Booking asked, Booking renewed) {
        doAnswer(call -> {
            setCreatedAt(renewed, Instant.now());
            return new PaymentCharge(asked.getPaymentIntentId(), "requires_payment_method", 20000);
        }).when(paymentProvider).getCharge(asked.getPaymentIntentId());
    }

    private void setCreatedAt(Booking booking, Instant createdAt) {
        TransactionTemplate own = new TransactionTemplate(transactionManager);
        own.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        own.executeWithoutResult(status -> read(booking).setCreatedAt(createdAt));
    }

    @Test
    void aRouteLegIsNotReleasedThroughAbandonAndAnUnlinkedHoldIsReleasedWithItsRoute() {
        User guest = guest("route-abandon");
        Long routeId = payingRoute(guest, 45, null);
        Booking leg = bookings.findAll().stream().filter(one -> routeId.equals(one.getItineraryId())).findFirst().orElseThrow();
        assertEquals(409, bookingService.abandonCheckout(leg.getId(), guest.getId()).getStatusCode());
        assertEquals(BookingStatus.PENDING_PAYMENT, read(leg).getStatus());

        // The process died after saving a hold and before linking it to its leg.
        Booking orphan = booking(house("Sevan", null, null), guest, BookingStatus.PENDING_PAYMENT, 90);
        jdbc.update("UPDATE bookings SET itinerary_id = ?, payment_intent_id = NULL WHERE id = ?", routeId, orphan.getId());
        chargeStatus = "requires_payment_method";
        closePaymentWindow(routeId);
        payments.expirePaying();
        assertEquals(BookingStatus.CANCELLED, read(orphan).getStatus());
    }

    // ------------------------------------------------ 4. Stripe fails while a route payment is being closed

    @Test
    void aRouteStaysHeldWhileItsPaymentCannotBeReadAndIsConfirmedLater() {
        Long routeId = payingRoute(guest("unreadable"), 40, null);
        String intent = intentOf(routeId);
        closePaymentWindow(routeId);
        doAnswer(call -> null).when(paymentProvider).getCharge(intent);

        payments.expirePaying();
        assertEquals(ItineraryStatus.PAYING, itineraries.findById(routeId).orElseThrow().getStatus());
        assertEquals(List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_PAYMENT), legStatuses(routeId));
        verify(paymentProvider, never()).cancelOpenPayment(intent);

        doAnswer(call -> new PaymentCharge(intent, "succeeded", 20000)).when(paymentProvider).getCharge(intent);
        payments.expirePaying();
        assertEquals(List.of(BookingStatus.CONFIRMED, BookingStatus.CONFIRMED), legStatuses(routeId));
        verify(paymentProvider, never()).refund(anyString());
    }

    @Test
    void aPaymentThatSucceedsJustBeforeItIsCancelledKeepsItsStaysAndDoesNotStopOtherRoutes() {
        Long paidLast = payingRoute(guest("just-paid"), 50, null);
        Long unpaid = payingRoute(guest("unpaid"), 60, null);
        String intent = intentOf(paidLast);
        closePaymentWindow(paidLast);
        closePaymentWindow(unpaid);
        chargeStatus = "requires_payment_method";
        doThrow(new IllegalStateException("just succeeded")).when(paymentProvider).cancelOpenPayment(intent);

        payments.expirePaying();
        assertEquals(List.of(BookingStatus.PENDING_PAYMENT, BookingStatus.PENDING_PAYMENT), legStatuses(paidLast));
        assertEquals(ItineraryStatus.CANCELLED, itineraries.findById(unpaid).orElseThrow().getStatus());

        chargeStatus = "succeeded";
        payments.expirePaying();
        assertEquals(List.of(BookingStatus.CONFIRMED, BookingStatus.CONFIRMED), legStatuses(paidLast));
    }

    @Test
    void aMigrationMarksOnlyBookingsThatWereConfirmedOrCancelled() throws Exception {
        User guest = guest("backfill");
        Room room = house("Yerevan", null, null);
        Booking paid = booking(room, guest, BookingStatus.CONFIRMED, 70);
        Booking open = booking(room, guest, BookingStatus.PENDING_PAYMENT, 80);
        jdbc.update("UPDATE bookings SET confirmed_at = NULL WHERE id = ?", paid.getId());
        String sql = new String(getClass().getResourceAsStream("/db/migration/V43__backfill_booking_confirmed_at.sql")
                .readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        jdbc.execute(sql.substring(sql.indexOf("UPDATE")).trim().replace(";", ""));
        Map<Long, Boolean> marked = Map.of(paid.getId(), true, open.getId(), false);
        marked.forEach((id, expected) -> assertEquals(expected, jdbc.queryForObject(
                "SELECT confirmed_at IS NOT NULL FROM bookings WHERE id = ?", Boolean.class, id)));
    }
}
