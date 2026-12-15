package com.armastay.ai.support;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocationResolverTest {
    private LocationResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new LocationResolver(new CityAliasResolver(), new CityGeoCatalog());
    }

    @Test
    void nearYerevanResolvesCityAndDefaultRadius() {
        LocationResolver.Location location = resolver.resolve("дом около Еревана").orElseThrow();

        assertEquals("NEAR_CITY", location.type());
        assertEquals("Yerevan", location.displayName());
        assertEquals(30.0, location.radiusKm());
    }

    @Test
    void gegharkunikResolvesAllCatalogCities() {
        LocationResolver.Location location = resolver.resolve("область Гегаркуник").orElseThrow();

        assertEquals("MARZ", location.type());
        assertTrue(location.cities().contains("Sevan"));
        assertTrue(location.cities().contains("Gavar"));
    }

    @Test
    void lakeSevanIncludesLakesideCities() {
        LocationResolver.Location location = resolver.resolve("дом у озера Севан").orElseThrow();

        assertEquals("LANDMARK", location.type());
        assertTrue(location.cities().contains("Sevan"));
        assertTrue(location.cities().contains("Martuni"));
        assertTrue(location.cities().contains("Vardenis"));
    }

    @Test
    void misspelledMarzAndGyumriAliasResolve() {
        assertEquals("Gegharkunik",
                resolver.resolve("Геракркуник").orElseThrow().displayName());
        assertEquals("Gyumri",
                resolver.resolve("около Кюмри").orElseThrow().displayName());
    }
}
