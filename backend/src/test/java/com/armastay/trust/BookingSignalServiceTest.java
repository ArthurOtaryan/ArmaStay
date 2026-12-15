package com.armastay.trust;

import com.armastay.entity.BookingSignal;
import com.armastay.payment.PaymentCharge;
import com.armastay.repository.BookingSignalRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** TRU-1: only salted hashes are stored, nothing without a salt, and a failure never reaches the booking. */
class BookingSignalServiceTest {

    private static final String SALT = "unit-test-salt-unit-test-salt";
    private final BookingSignalRepository repository = mock(BookingSignalRepository.class);
    private final TrustProperties properties = new TrustProperties();
    private SignalHasher hasher;
    private BookingSignalService service;

    @BeforeEach
    void setUp() {
        properties.setHashSalt(SALT);
        hasher = new SignalHasher(properties);
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new BookingSignalService(repository, hasher, properties, transactions,
                Clock.system(ZoneId.of("Asia/Yerevan")));
        when(repository.findById(any())).thenReturn(Optional.empty());
    }

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void request(String ip, String agent) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        request.addHeader("User-Agent", agent);
        request.addHeader("Accept-Language", "hy-AM");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private BookingSignal saved() {
        ArgumentCaptor<BookingSignal> captor = ArgumentCaptor.forClass(BookingSignal.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void storesOnlyHashes() {
        request("203.0.113.7", "Firefox/140");
        service.onBookingCreated(5L);
        BookingSignal signal = saved();
        assertEquals(5L, signal.getBookingId());
        assertTrue(signal.getIpHash().matches("[0-9a-f]{64}") && signal.getDeviceHash().matches("[0-9a-f]{64}"));
        assertNull(signal.getCardFingerprint());
        assertFalse(signal.toString().contains(signal.getIpHash()), "not even the hash goes to a log");
    }

    @Test
    void theSameValueMatchesOnlyWithTheSameKindAndSalt() {
        assertEquals(hasher.hash("ip", "10.0.0.1"), hasher.hash("ip", " 10.0.0.1 "));
        assertNotEquals(hasher.hash("ip", "x"), hasher.hash("device", "x"));
        String before = hasher.hash("ip", "10.0.0.1");
        properties.setHashSalt("another-salt-another-salt");
        assertNotEquals(before, hasher.hash("ip", "10.0.0.1"));
    }

    @Test
    void nothingIsStoredWithoutASaltOrWhenSwitchedOffOrOutsideARequest() {
        service.onBookingCreated(1L);
        request("203.0.113.7", "Firefox");
        properties.setHashSalt("short");
        service.onBookingCreated(1L);
        service.onPaid(1L, "fp_1");
        properties.setHashSalt(SALT);
        properties.setEnabled(false);
        service.onBookingCreated(1L);
        properties.setEnabled(true);
        service.onPaid(1L, null);
        verify(repository, never()).save(any());
    }

    @Test
    void theCardIsAddedToTheSameRow() {
        BookingSignal existing = new BookingSignal();
        existing.setBookingId(5L);
        existing.setIpHash("a".repeat(64));
        existing.setCreatedAt(LocalDateTime.now());
        when(repository.findById(5L)).thenReturn(Optional.of(existing));
        service.onPaid(5L, "fp_card");
        BookingSignal signal = saved();
        assertEquals("a".repeat(64), signal.getIpHash());
        assertEquals(hasher.hash("card", "fp_card"), signal.getCardFingerprint());
    }

    @Test
    void aDatabaseFailureDoesNotBreakTheBooking() {
        request("203.0.113.7", "Firefox");
        when(repository.save(any())).thenThrow(new IllegalStateException("down"));
        assertDoesNotThrow(() -> service.onBookingCreated(5L));
        assertDoesNotThrow(() -> service.onPaid(5L, "fp"));
    }

    @Test
    void theFingerprintIsNotInTheChargeText() {
        assertFalse(new PaymentCharge("pi_1", "succeeded", 100, "fp_secret").toString().contains("fp_secret"));
        assertNull(new PaymentCharge("pi_1", "succeeded", 100).cardFingerprint());
    }
}
