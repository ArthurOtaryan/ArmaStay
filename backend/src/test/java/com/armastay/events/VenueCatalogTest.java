package com.armastay.events;

import com.armastay.ai.support.CityGeoCatalog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VenueCatalogTest {

    private final CityGeoCatalog cities = new CityGeoCatalog();
    private final VenueCatalog catalog = new VenueCatalog(cities);

    @Test
    void everyVenueIsInAKnownTownInsideArmenia() {
        assertTrue(catalog.venues().size() >= 10);
        for (VenueCatalog.Venue venue : catalog.venues()) {
            assertTrue(cities.findProfile(venue.city()).isPresent(), venue.name());
            assertTrue(venue.latitude() > 38.8 && venue.latitude() < 41.3, venue.name());
            assertTrue(venue.longitude() > 43.4 && venue.longitude() < 46.7, venue.name());
        }
    }

    @Test
    void findsVenuesByRussianArmenianAndEnglishNames() {
        assertEquals("Armenian National Opera and Ballet Theatre", catalog.find("Национальный театр оперы и балета", "Yerevan").orElseThrow().name());
        assertEquals("Vazgen Sargsyan Republican Stadium", catalog.find("Հանրապետական մարզադաշտ", null).orElseThrow().name());
        assertEquals(8008, catalog.find("Karen Demirchyan Complex", "Yerevan").orElseThrow().capacity());
        assertTrue(catalog.find("Republic Square", "Gyumri").isEmpty(), "another city's square");
        assertEquals("Aram Khachaturian Concert Hall", catalog.find("Концертный зал им. Арама Хачатуряна", "Yerevan").orElseThrow().name());
    }

    @Test
    void unknownVenueFallsBackToTheCityCentre() {
        VenueCatalog.Location location = catalog.locate("Club 9", "Dilijan").orElseThrow();

        assertTrue(location.approximate());
        assertEquals(cities.findCenter("Dilijan").orElseThrow().latitude(), location.latitude());
        assertFalse(catalog.locate("Yerevan Opera", "Yerevan").orElseThrow().approximate());
        assertTrue(catalog.locate("Club", "Atlantis").isEmpty());
    }
}
