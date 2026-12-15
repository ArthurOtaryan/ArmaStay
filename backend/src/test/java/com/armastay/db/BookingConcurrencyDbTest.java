package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.service.interfaces.IBookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Eight guests press "Book" for the same nights at the same moment. The room row lock
 * (SELECT ... FOR UPDATE in BookingService.saveBooking) must let exactly one through.
 */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class BookingConcurrencyDbTest extends MySqlDbTestBase {

    private static final int GUESTS = 8;

    @Autowired
    private IBookingService bookingService;

    @Autowired
    private BookingRepository bookingRepository;

    /**
     * Guest A's hold expired, so guest B could book the same nights. A pays late; while A's
     * confirmation waits for Stripe, B's stay is committed. A's overlap check must see B.
     * Under MySQL's default REPEATABLE READ the check read a snapshot taken before B committed.
     */
    @Test
    void lateConfirmationSeesAStayCommittedWhileItWaitedForStripe() throws Exception {
        Room room = listing("Jermuk", PropertyKind.HOTEL, "Standard", "90", 39.84, 45.67);
        User guestA = guest("lateA");
        User guestB = guest("fastB");
        LocalDate checkIn = LocalDate.now().plusDays(40);

        Booking lateHold = new Booking();
        lateHold.setCheckInDate(checkIn);
        lateHold.setCheckOutDate(checkIn.plusDays(2));
        lateHold.setNumOfAdults(1);
        lateHold.setNumOfChildren(0);
        lateHold.setStatus(BookingStatus.PENDING_PAYMENT);
        lateHold.setCreatedAt(java.time.Instant.now().minus(java.time.Duration.ofMinutes(30)));
        lateHold.setTotalPrice(new java.math.BigDecimal("180.00"));
        lateHold.setBookingConfirmationCode("LATE" + room.getId());
        lateHold.setPaymentIntentId("pi_late_" + room.getId());
        lateHold.setRoom(room);
        lateHold.setUser(guestA);
        Booking savedHold = bookingRepository.save(lateHold);
        String paymentIntent = savedHold.getPaymentIntentId();

        CountDownLatch insideStripeCall = new CountDownLatch(1);
        CountDownLatch otherStayCommitted = new CountDownLatch(1);
        org.mockito.Mockito.when(paymentProvider.getCharge(paymentIntent)).thenAnswer(invocation -> {
            insideStripeCall.countDown();
            otherStayCommitted.await(20, TimeUnit.SECONDS);
            return new com.armastay.payment.PaymentCharge(paymentIntent, "succeeded", 18000L);
        });
        org.mockito.Mockito.when(paymentProvider.refund(paymentIntent))
                .thenReturn(new com.armastay.payment.PaymentRefund("re_late", 18000L, "succeeded"));

        ExecutorService pool = Executors.newSingleThreadExecutor();
        Future<Response> confirmation = pool.submit(() -> bookingService.confirmPaidBooking(paymentIntent, null));
        assertEquals(true, insideStripeCall.await(20, TimeUnit.SECONDS));

        Booking fastStay = new Booking();
        fastStay.setCheckInDate(checkIn);
        fastStay.setCheckOutDate(checkIn.plusDays(2));
        fastStay.setNumOfAdults(1);
        fastStay.setNumOfChildren(0);
        fastStay.setStatus(BookingStatus.CONFIRMED);
        fastStay.setBookingConfirmationCode("FAST" + room.getId());
        fastStay.setRoom(room);
        fastStay.setUser(guestB);
        bookingRepository.save(fastStay);
        otherStayCommitted.countDown();

        Response result = confirmation.get(30, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(409, result.getStatusCode(), "A must lose the nights: " + result.getMessage());
        assertEquals(BookingStatus.CANCELLED, bookingRepository.findById(savedHold.getId()).orElseThrow().getStatus());
        org.mockito.Mockito.verify(paymentProvider).refund(paymentIntent);
        long confirmed = bookingRepository.findDateOverlaps(room.getId(), checkIn, checkIn.plusDays(2)).stream()
                .filter(booking -> booking.getStatus() == BookingStatus.CONFIRMED)
                .count();
        assertEquals(1, confirmed, "never two confirmed stays on the same nights");
    }

    @Test
    void parallelRequestsForTheSameNightsCreateOneHold() throws Exception {
        Room room = listing("Dilijan", PropertyKind.HOUSE, "House", "90", 40.74, 44.86);
        room.setMinNights(1);
        roomRepository.save(room);
        List<User> guests = new ArrayList<>();
        for (int index = 0; index < GUESTS; index++) {
            guests.add(guest("race" + index));
        }
        LocalDate checkIn = LocalDate.now().plusDays(30);

        ExecutorService pool = Executors.newFixedThreadPool(GUESTS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Response>> results = new ArrayList<>();
        for (User guest : guests) {
            results.add(pool.submit(() -> {
                Booking request = new Booking();
                request.setCheckInDate(checkIn);
                request.setCheckOutDate(checkIn.plusDays(2));
                request.setNumOfAdults(1);
                request.setNumOfChildren(0);
                start.await();
                return bookingService.saveBooking(room.getId(), guest.getId(), request);
            }));
        }
        start.countDown();
        pool.shutdown();
        assertEquals(true, pool.awaitTermination(60, TimeUnit.SECONDS));

        int created = 0;
        int conflicts = 0;
        for (Future<Response> result : results) {
            int status = result.get().getStatusCode();
            if (status == 200) {
                created++;
            } else if (status == 409) {
                conflicts++;
            }
        }
        assertEquals(1, created, "exactly one guest gets the nights");
        assertEquals(GUESTS - 1, conflicts, "everyone else is told the dates are taken");
        long holds = bookingRepository.findDateOverlaps(room.getId(), checkIn, checkIn.plusDays(2)).stream()
                .filter(booking -> booking.getStatus() == BookingStatus.PENDING_PAYMENT)
                .count();
        assertEquals(1, holds);
    }
}
