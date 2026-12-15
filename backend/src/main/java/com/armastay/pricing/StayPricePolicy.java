package com.armastay.pricing;

import com.armastay.ai.support.StayBudgetCalculator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/**
 * Single guest-discount and stay-total policy for bookings.
 * Nights come from {@link StayBudgetCalculator} so booking price matches AI budget.
 */
public final class StayPricePolicy {

    public static final int GROUP_DISCOUNT_AFTER_GUESTS = 4;
    public static final BigDecimal GROUP_DISCOUNT_RATE = new BigDecimal("0.05");

    private StayPricePolicy() {
    }

    public static StayQuote quote(
            BigDecimal nightlyPrice,
            LocalDate checkIn,
            LocalDate checkOut,
            int totalGuests
    ) {
        long nights = StayBudgetCalculator.nights(checkIn, checkOut);
        BigDecimal subtotal = StayBudgetCalculator.estimatedStayTotal(nightlyPrice, checkIn, checkOut);
        if (subtotal == null) {
            return null;
        }

        BigDecimal discount = BigDecimal.ZERO;
        if (totalGuests >= GROUP_DISCOUNT_AFTER_GUESTS) {
            discount = subtotal.multiply(GROUP_DISCOUNT_RATE).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);
        return new StayQuote(nights, subtotal, discount, total);
    }

    /**
     * Quote from the price of each night (base price, or base × the multiplier the host accepted).
     * Same rounding and group discount as the uniform quote; with equal nights the result is identical.
     */
    public static StayQuote quote(List<BigDecimal> nightlyPrices, int totalGuests) {
        if (nightlyPrices == null || nightlyPrices.isEmpty() || nightlyPrices.stream().anyMatch(price -> price == null)) {
            return null;
        }
        BigDecimal subtotal = nightlyPrices.stream().reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discount = BigDecimal.ZERO;
        if (totalGuests >= GROUP_DISCOUNT_AFTER_GUESTS) {
            discount = subtotal.multiply(GROUP_DISCOUNT_RATE).setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal total = subtotal.subtract(discount).setScale(2, RoundingMode.HALF_UP);
        return new StayQuote(nightlyPrices.size(), subtotal, discount, total);
    }

    public record StayQuote(long nights, BigDecimal subtotal, BigDecimal discount, BigDecimal total) {
    }
}
