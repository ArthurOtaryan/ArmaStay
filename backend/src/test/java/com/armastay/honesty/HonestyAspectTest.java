package com.armastay.honesty;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HonestyAspectTest {

    @Test
    void fourteenAspectsEachNamedInThreeLanguages() {
        assertEquals(14, HonestyAspect.values().length);
        for (HonestyAspect aspect : HonestyAspect.values()) {
            for (String lang : new String[]{"en", "ru", "hy"}) {
                assertFalse(aspect.label(lang).isBlank(), aspect + " " + lang);
            }
        }
        assertEquals("Тишина / шум", HonestyAspect.NOISE.label("ru"));
        assertEquals("Տեսարան", HonestyAspect.VIEW.label("hy"));
        assertEquals("Parking", HonestyAspect.PARKING.label(null));
        assertEquals("Parking", HonestyAspect.PARKING.label("de"), "unknown language falls back to English");
    }

    @Test
    void parsesModelValuesAndRejectsAspectsNotOnTheList() {
        assertEquals(HonestyAspect.WIFI, HonestyAspect.parse(" wifi ").orElseThrow());
        assertEquals(HonestyAspect.HEATING_COOLING, HonestyAspect.parse("heating-cooling").orElseThrow());
        assertEquals(HonestyAspect.CHECK_IN, HonestyAspect.parse("check in").orElseThrow());
        assertTrue(HonestyAspect.parse("SWIMMING_POOL").isEmpty());
        assertTrue(HonestyAspect.parse(null).isEmpty());
        assertTrue(Arrays.stream(HonestyAspect.values()).allMatch(a -> a.name().length() <= 30), "fits VARCHAR(30)");
    }
}
