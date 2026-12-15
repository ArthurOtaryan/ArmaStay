package com.armastay.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookingStatusTest {

    @Test
    void confirmedOccupiesDates() {
        assertTrue(BookingStatus.CONFIRMED.occupiesDates(Instant.now(), Instant.now()));
    }

    @Test
    void cancelledDoesNotOccupyDates() {
        assertFalse(BookingStatus.CANCELLED.occupiesDates(Instant.now(), Instant.now()));
    }

    @Test
    void freshPendingOccupiesDates() {
        Instant now = Instant.parse("2026-09-18T06:00:00Z");
        assertTrue(BookingStatus.PENDING_PAYMENT.occupiesDates(now.minus(java.time.Duration.ofMinutes(5)), now));
    }

    @Test
    void pendingOlderThanFifteenMinutesDoesNotOccupy() {
        Instant now = Instant.parse("2026-09-18T06:00:00Z");
        assertFalse(BookingStatus.PENDING_PAYMENT.occupiesDates(
                now.minus(java.time.Duration.ofMinutes(16)),
                now));
    }
}
