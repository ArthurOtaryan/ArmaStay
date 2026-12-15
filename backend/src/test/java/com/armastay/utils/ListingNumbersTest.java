package com.armastay.utils;

import com.armastay.exception.OurException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ListingNumbersTest {

    @Test
    void canonicalCity_storesOneSpellingPerCity() {
        assertEquals("Yerevan", ListingNumbers.canonicalCity("Ереван"));
        assertEquals("Yerevan", ListingNumbers.canonicalCity("  yerevan "));
        assertEquals("Dilijan", ListingNumbers.canonicalCity("Դիլիջան"));
        assertEquals("Meghri", ListingNumbers.canonicalCity("Meghri"));
    }

    @Test
    void require_matchesTheDatabaseChecks() {
        assertDoesNotThrow(() -> ListingNumbers.require(new BigDecimal("10"), 1, 0));
        assertDoesNotThrow(() -> ListingNumbers.require(null, 2, 1));
        assertEquals(400, assertThrows(OurException.class,
                () -> ListingNumbers.require(BigDecimal.ZERO, 1, 0)).getStatusCode());
        assertThrows(OurException.class, () -> ListingNumbers.require(BigDecimal.TEN, 0, 0));
        assertThrows(OurException.class, () -> ListingNumbers.require(BigDecimal.TEN, 1, -1));
    }
}
