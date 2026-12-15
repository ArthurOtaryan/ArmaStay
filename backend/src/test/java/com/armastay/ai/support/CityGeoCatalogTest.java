package com.armastay.ai.support;

import com.armastay.entity.StayTag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CityGeoCatalogTest {

    private final CityGeoCatalog catalog = new CityGeoCatalog();

    @Test
    void sevanIsGegharkunikLake() {
        CityGeoCatalog.CityProfile sevan = catalog.findProfile("Sevan").orElseThrow();
        assertEquals("Gegharkunik", sevan.marz());
        assertTrue(sevan.stayTags().contains(StayTag.LAKE));
    }

    @Test
    void tsaghkadzorIsKotaykSki() {
        CityGeoCatalog.CityProfile tsaghkadzor = catalog.findProfile("Tsaghkadzor").orElseThrow();
        assertEquals("Kotayk", tsaghkadzor.marz());
        assertTrue(tsaghkadzor.stayTags().contains(StayTag.SKI));
    }

    @Test
    void kotaykAliasResolvesAndListsSkiCity() {
        assertEquals("Kotayk", catalog.resolveMarz("Котайк").orElseThrow());
        assertEquals("Kotayk", catalog.resolveMarz("Կոտայք").orElseThrow());
        assertTrue(catalog.cityNamesFor("Kotayk", StayTag.SKI).contains("Tsaghkadzor"));
        // Every catalogued town on Lake Sevan, not only Sevan itself.
        assertEquals(List.of("Sevan", "Gavar", "Martuni", "Chambarak", "Vardenis"), catalog.cityNamesFor(null, StayTag.LAKE));
    }

    @Test
    void everyTownHasAliasesNamesAndCoordinatesInArmenia() {
        CityAliasResolver aliases = new CityAliasResolver();
        CityGeoCatalog catalog = new CityGeoCatalog();
        assertTrue(catalog.profiles().size() >= 40);
        for (CityGeoCatalog.CityProfile profile : catalog.profiles()) {
            assertEquals(profile.name(), aliases.resolve(profile.name().toLowerCase()), profile.name());
            assertNotEquals(profile.name(), aliases.displayName(profile.name(), QueryLanguage.RU), profile.name());
            assertNotEquals(profile.name(), aliases.displayName(profile.name(), QueryLanguage.HY), profile.name());
            if (CityGeoCatalog.EGYPT.equals(profile.marz())) {
                assertTrue(catalog.findArmenianProfile(profile.name()).isEmpty(), profile.name() + " cannot be a route stop");
                continue;
            }
            assertTrue(profile.latitude() > 38.8 && profile.latitude() < 41.3, profile.name());
            assertTrue(profile.longitude() > 43.4 && profile.longitude() < 46.7, profile.name());
        }
        assertEquals("Ararat", catalog.findProfile("Vedi").orElseThrow().marz());
    }

    @Test
    void egyptIsUnderstoodInThreeLanguages() {
        CityAliasResolver aliases = new CityAliasResolver();
        CityGeoCatalog catalog = new CityGeoCatalog();
        for (String text : new String[]{"отель в Шарм-эль-Шейхе на Новый год", "a hotel in Sharm El Sheikh", "հյուրանոց Շարմ Էլ Շեյխում"}) {
            assertEquals("Sharm El Sheikh", aliases.findCanonicalInText(text).orElse(null), text);
        }
        for (String text : new String[]{"отель в Хургаде", "hotel in Hurghada", "հյուրանոց Հուրգադայում"}) {
            assertEquals("Hurghada", aliases.findCanonicalInText(text).orElse(null), text);
        }
        for (String text : new String[]{"отель в Египте", "Египет", "hotels in Egypt", "հյուրանոց Եգիպտոսում"}) {
            assertEquals(CityGeoCatalog.EGYPT, catalog.resolveMarzInText(text).orElse(null), text);
        }
        assertEquals(java.util.List.of("Sharm El Sheikh", "Hurghada"), catalog.cityNamesFor(CityGeoCatalog.EGYPT, null));
    }
}
