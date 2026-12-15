package com.armastay.payment;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyCentsTest {

    @Test
    void convertsMajorUnitsToCents() {
        assertEquals(75000L, MoneyCents.fromMajor(new BigDecimal("750.00")));
        assertEquals(71250L, MoneyCents.fromMajor(new BigDecimal("712.50")));
    }
}
