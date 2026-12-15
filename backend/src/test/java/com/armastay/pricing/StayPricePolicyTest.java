package com.armastay.pricing;

import com.armastay.ai.support.StayBudgetCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class StayPricePolicyTest {

    @Test
    void octoberTenToFifteenIsFiveNightsNotSix() {
        StayPricePolicy.StayQuote quote = StayPricePolicy.quote(
                new BigDecimal("150.00"),
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15),
                2
        );

        assertNotNull(quote);
        assertEquals(5, quote.nights());
        assertEquals(5, StayBudgetCalculator.nights(
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15)));
        assertEquals(new BigDecimal("750.00"), quote.subtotal());
        assertEquals(new BigDecimal("750.00"), quote.total());
        assertEquals(BigDecimal.ZERO, quote.discount());
        assertEquals(
                StayBudgetCalculator.estimatedStayTotal(
                        new BigDecimal("150.00"),
                        LocalDate.of(2026, 10, 10),
                        LocalDate.of(2026, 10, 15)),
                quote.total());
    }

    @Test
    void groupDiscountAppliesOnceFromPolicy() {
        StayPricePolicy.StayQuote quote = StayPricePolicy.quote(
                new BigDecimal("150.00"),
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15),
                4
        );

        assertEquals(new BigDecimal("37.50"), quote.discount());
        assertEquals(new BigDecimal("712.50"), quote.total());
    }
}
