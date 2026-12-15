package com.armastay.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StayTagTest {

    @Test
    void fromParamMapsLakeAndSkiAliases() {
        assertEquals(StayTag.LAKE, StayTag.fromParam("озеро"));
        assertEquals(StayTag.LAKE, StayTag.fromParam("լիճ"));
        assertEquals(StayTag.SKI, StayTag.fromParam("лыжи"));
        assertEquals(StayTag.SKI, StayTag.fromParam("դահուկ"));
        assertEquals(StayTag.SPA, StayTag.fromParam("Jermuk"));
        assertNull(StayTag.fromParam(" "));
    }

    @Test
    void fromParamRejectsUnknown() {
        assertThrows(IllegalArgumentException.class, () -> StayTag.fromParam("beach"));
    }
}
