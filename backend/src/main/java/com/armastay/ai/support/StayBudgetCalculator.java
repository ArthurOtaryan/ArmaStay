package com.armastay.ai.support;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Converts a total trip budget into a per-night price cap and stay totals.
 * Hotel nights = days between check-in and check-out (minimum 1).
 */
public final class StayBudgetCalculator {

    private StayBudgetCalculator() {
    }

    public static long nights(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null) {
            return 0;
        }
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        return Math.max(1, nights);
    }

    public static BigDecimal nightlyCap(BigDecimal totalBudget, LocalDate checkIn, LocalDate checkOut) {
        if (totalBudget == null) {
            return null;
        }
        long nights = nights(checkIn, checkOut);
        if (nights < 1) {
            return null;
        }
        return totalBudget.divide(BigDecimal.valueOf(nights), 2, RoundingMode.DOWN);
    }

    public static BigDecimal estimatedStayTotal(BigDecimal nightlyPrice, LocalDate checkIn, LocalDate checkOut) {
        if (nightlyPrice == null) {
            return null;
        }
        long nights = nights(checkIn, checkOut);
        if (nights < 1) {
            return null;
        }
        return nightlyPrice.multiply(BigDecimal.valueOf(nights)).setScale(2, RoundingMode.HALF_UP);
    }
}
