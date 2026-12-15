package com.armastay.ai.support;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class StayBudgetCalculatorTest {

    @Test
    void nights_usesInclusiveStayWindowAsHotelNights() {
        assertEquals(5, StayBudgetCalculator.nights(
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15)));
        assertEquals(1, StayBudgetCalculator.nights(
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 10)));
    }

    @Test
    void nightlyCap_dividesTotalBudgetByNights() {
        BigDecimal cap = StayBudgetCalculator.nightlyCap(
                new BigDecimal("700"),
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15));

        assertEquals(new BigDecimal("140.00"), cap);
    }

    @Test
    void estimatedStayTotal_multipliesNightlyByNights() {
        BigDecimal total = StayBudgetCalculator.estimatedStayTotal(
                new BigDecimal("149.00"),
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15));

        assertEquals(new BigDecimal("745.00"), total);
    }
}
