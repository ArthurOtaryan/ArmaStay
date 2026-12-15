package com.armastay.pricing;

import com.armastay.entity.CancellationPolicy;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CancellationRefundPolicyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 7, 1);

    @Test
    void stayAlreadyStarted_cannotBeCancelled() {
        assertFalse(CancellationRefundPolicy.forGuest(null, TODAY, TODAY).allowed());
        assertFalse(CancellationRefundPolicy.forGuest(CancellationPolicy.FLEXIBLE, TODAY.minusDays(1), TODAY).allowed());
    }

    @Test
    void hotelRoomAndFlexible_fullRefundUntilDayBefore() {
        assertEquals(100, refund(null, 1));
        assertEquals(100, refund(CancellationPolicy.FLEXIBLE, 1));
    }

    @Test
    void moderate_fullFromFiveDaysThenHalf() {
        assertEquals(100, refund(CancellationPolicy.MODERATE, 5));
        assertEquals(50, refund(CancellationPolicy.MODERATE, 4));
        assertEquals(50, refund(CancellationPolicy.MODERATE, 1));
    }

    @Test
    void strict_fullHalfThenNothing() {
        assertEquals(100, refund(CancellationPolicy.STRICT, 14));
        assertEquals(50, refund(CancellationPolicy.STRICT, 13));
        assertEquals(50, refund(CancellationPolicy.STRICT, 7));
        assertEquals(0, refund(CancellationPolicy.STRICT, 6));
        assertTrue(CancellationRefundPolicy.forGuest(CancellationPolicy.STRICT, TODAY.plusDays(2), TODAY).allowed());
    }

    @Test
    void refundCents_roundsDownAndHandlesEdges() {
        assertEquals(10000L, CancellationRefundPolicy.refundCents(20000L, 50));
        assertEquals(10000L, CancellationRefundPolicy.refundCents(20001L, 50));
        assertEquals(20001L, CancellationRefundPolicy.refundCents(20001L, 100));
        assertEquals(0L, CancellationRefundPolicy.refundCents(20000L, 0));
    }

    private static int refund(CancellationPolicy policy, int daysBefore) {
        return CancellationRefundPolicy.forGuest(policy, TODAY.plusDays(daysBefore), TODAY).refundPercent();
    }
}
