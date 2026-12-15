package com.armastay.db;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingSignal;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.ReviewTrust;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.payment.PaymentCharge;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.BookingSignalRepository;
import com.armastay.repository.ReviewTrustRepository;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.trust.BookingSignalService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** TRU-1 on MySQL: signals through a real booking and payment, cascades, retention, dates of accounts and listings. */
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
@TestPropertySource(properties = "trust.hash-salt=db-test-salt-db-test-salt")
class ReviewTrustDbTest extends MySqlDbTestBase {

    @Autowired
    private IBookingService bookingService;
    @Autowired
    private BookingRepository bookings;
    @Autowired
    private BookingSignalRepository signals;
    @Autowired
    private BookingSignalService signalService;
    @Autowired
    private ReviewTrustRepository trust;
    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private Booking stay(int days) {
        Booking booking = new Booking();
        booking.setCheckInDate(LocalDate.now().plusDays(days));
        booking.setCheckOutDate(LocalDate.now().plusDays(days + 3));
        booking.setNumOfAdults(1);
        return booking;
    }

    private Booking book(Room room, User guest, int days) {
        String code = bookingService.saveBooking(room.getId(), guest.getId(), stay(days)).getBookingConfirmationCode();
        assertNotNull(code);
        return bookings.findByBookingConfirmationCode(code).orElseThrow();
    }

    @Test
    void aBookingAndItsPaymentLeaveHashesThatGoWithTheBooking() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.9");
        request.addHeader("User-Agent", "Firefox");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        Room room = listing("Garni", PropertyKind.HOTEL, "Standard", "50", 40.11, 44.73);
        User guest = guest("signals");

        Booking booking = book(room, guest, 30);
        BookingSignal signal = signals.findById(booking.getId()).orElseThrow();
        assertEquals(64, signal.getIpHash().length());
        assertEquals(64, signal.getDeviceHash().length());

        booking.setPaymentIntentId("pi_trust_" + booking.getId());
        bookings.save(booking);
        long cents = booking.getTotalPrice().movePointRight(2).longValueExact();
        when(paymentProvider.getCharge(booking.getPaymentIntentId()))
                .thenReturn(new PaymentCharge(booking.getPaymentIntentId(), "succeeded", cents, "fp_visa"));
        assertEquals(200, bookingService.confirmPaidBooking(booking.getPaymentIntentId(), guest.getId()).getStatusCode());
        String card = signals.findById(booking.getId()).orElseThrow().getCardFingerprint();
        assertEquals(64, card.length());
        assertTrue(!card.contains("fp_visa"));

        jdbc.update("DELETE FROM bookings WHERE id = ?", booking.getId());
        assertTrue(signals.findById(booking.getId()).isEmpty());
    }

    @Test
    void oldSignalsAreDeletedAndFreshOnesStay() {
        Room room = listing("Garni", PropertyKind.HOTEL, "Standard", "50", 40.11, 44.73);
        User guest = guest("retention");
        Booking old = book(room, guest, 60);
        Booking fresh = book(room, guest, 70);
        signal(old, 366);
        signal(fresh, 364);
        signalService.deleteExpired();
        assertTrue(signals.findById(old.getId()).isEmpty());
        assertTrue(signals.findById(fresh.getId()).isPresent());
    }

    private void signal(Booking booking, int daysAgo) {
        BookingSignal signal = new BookingSignal();
        signal.setBookingId(booking.getId());
        signal.setIpHash("b".repeat(64));
        signal.setCreatedAt(LocalDateTime.now().minusDays(daysAgo));
        signals.save(signal);
    }

    @Test
    void trustRowsRoundTripAndGoWithTheReview() {
        Room room = listing("Garni", PropertyKind.HOUSE, "House", "50", 40.11, 44.73);
        User guest = guest("trust");
        jdbc.update("INSERT INTO reviews (rating, comment, created_at, user_id, room_id) VALUES (1, 'x', NOW(), ?, ?)",
                guest.getId(), room.getId());
        Long reviewId = jdbc.queryForObject("SELECT MAX(id) FROM reviews WHERE room_id = ?", Long.class, room.getId());
        ReviewTrust row = new ReviewTrust();
        row.setReviewId(reviewId);
        row.setClusterId(reviewId);
        row.setWeight(new BigDecimal("0.480"));
        row.setFlags(List.of("NEW_ACCOUNT", "FIRST_STAY"));
        row.setComputedAt(LocalDateTime.now());
        trust.save(row);

        ReviewTrust stored = trust.findByRoomId(room.getId()).get(0);
        assertEquals(List.of("NEW_ACCOUNT", "FIRST_STAY"), stored.getFlags());
        assertEquals(0, new BigDecimal("0.48").compareTo(stored.getWeight()));
        jdbc.update("DELETE FROM reviews WHERE id = ?", reviewId);
        assertTrue(trust.findById(reviewId).isEmpty());
    }

    @Test
    void newAccountsAndApprovedListingsGetADate() {
        assertNotNull(userRepository.findById(guest("dated").getId()).orElseThrow().getCreatedAt());
        assertNotNull(roomRepository.findById(listing("Garni", PropertyKind.HOUSE, "House", "50", 40.11, 44.73).getId())
                .orElseThrow().getApprovedAt());
    }
}
