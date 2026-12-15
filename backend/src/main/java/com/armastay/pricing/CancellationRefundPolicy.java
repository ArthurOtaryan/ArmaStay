package com.armastay.pricing;

import com.armastay.entity.CancellationPolicy;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * How much of a paid stay a guest gets back when they cancel.
 * Days are counted from the guest's cancel date to the check-in date (Asia/Yerevan).
 *
 * <ul>
 *   <li>Hotel rooms (no policy) and FLEXIBLE: full refund until the day before check-in.</li>
 *   <li>MODERATE: full refund 5+ days before check-in, 50% after that.</li>
 *   <li>STRICT: full refund 14+ days before, 50% 7–13 days before, nothing later.</li>
 *   <li>On or after the check-in day the guest can no longer cancel online.</li>
 * </ul>
 * Admins override this and always refund in full.
 */
public final class CancellationRefundPolicy {

    public static final int MODERATE_FULL_REFUND_DAYS = 5;
    public static final int STRICT_FULL_REFUND_DAYS = 14;
    public static final int STRICT_HALF_REFUND_DAYS = 7;

    private CancellationRefundPolicy() {
    }

    public static Decision forGuest(CancellationPolicy policy, LocalDate checkIn, LocalDate today) {
        if (checkIn == null || today == null) {
            return Decision.refused("Booking dates are missing");
        }
        long daysBefore = ChronoUnit.DAYS.between(today, checkIn);
        if (daysBefore < 1) {
            return Decision.refused("The stay has already started and can no longer be cancelled online");
        }
        if (policy == null || policy == CancellationPolicy.FLEXIBLE) {
            return Decision.refund(100);
        }
        if (policy == CancellationPolicy.MODERATE) {
            return Decision.refund(daysBefore >= MODERATE_FULL_REFUND_DAYS ? 100 : 50);
        }
        if (daysBefore >= STRICT_FULL_REFUND_DAYS) {
            return Decision.refund(100);
        }
        return Decision.refund(daysBefore >= STRICT_HALF_REFUND_DAYS ? 50 : 0);
    }

    public static long refundCents(long paidCents, int refundPercent) {
        if (paidCents <= 0 || refundPercent <= 0) {
            return 0L;
        }
        if (refundPercent >= 100) {
            return paidCents;
        }
        return paidCents * refundPercent / 100;
    }

    public record Decision(boolean allowed, int refundPercent, String reason) {
        static Decision refund(int percent) {
            return new Decision(true, percent, null);
        }

        static Decision refused(String reason) {
            return new Decision(false, 0, reason);
        }
    }
}
