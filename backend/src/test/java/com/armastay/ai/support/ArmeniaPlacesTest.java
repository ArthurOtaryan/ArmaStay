package com.armastay.ai.support;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArmeniaPlacesTest {

    @Test
    void findsVillagesByEnglishRussianAndArmenianName() {
        ArmeniaPlaces.Place odzun = ArmeniaPlaces.find("odzun").orElseThrow();
        assertEquals("Lori", odzun.marz());
        assertEquals(odzun, ArmeniaPlaces.find("Одзун").orElseThrow());
        assertEquals(odzun, ArmeniaPlaces.find("Օձուն").orElseThrow());
        assertEquals("Shirak", ArmeniaPlaces.find("Мармашен").orElseThrow().marz());
    }

    @Test
    void sameNameGoesToTheLargerPlace() {
        assertEquals("Kotayk", ArmeniaPlaces.find("Hrazdan").orElseThrow().marz(), "the town, not the Yerevan district");
        assertTrue(ArmeniaPlaces.find("Sevastopol").isEmpty());
    }
}
