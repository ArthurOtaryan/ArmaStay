package com.armastay.amenities;

import com.armastay.honesty.HonestyAspect;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AmenityCatalogTest {

    private final AmenityCatalog catalog = AmenityCatalog.shared();

    @Test
    void catalogHasAboutFortyAmenitiesWithThreeLanguagesAndIcons() {
        assertTrue(catalog.all().size() >= 30 && catalog.all().size() <= 45, "size " + catalog.all().size());
        Set<String> codes = new HashSet<>(catalog.codes());
        assertEquals(catalog.all().size(), codes.size(), "codes are unique");
        Set<String> categories = new HashSet<>();
        catalog.categories().forEach(category -> categories.add(category.code()));
        assertEquals(Set.of("BASICS", "KITCHEN", "BATHROOM", "OUTDOOR", "SAFETY", "RULES", "ACCESSIBILITY", "LOCAL"), categories);
        for (AmenityCatalog.Amenity amenity : catalog.all()) {
            assertTrue(amenity.icon().startsWith("fa-"), amenity.code());
            assertFalse(amenity.label("en").isBlank());
            assertFalse(amenity.label("ru").isBlank());
            assertFalse(amenity.label("hy").isBlank());
            assertTrue(categories.contains(amenity.category()));
        }
        Set<Integer> popular = new HashSet<>();
        catalog.all().forEach(amenity -> assertTrue(popular.add(amenity.popular()), "popular rank repeats: " + amenity.code()));
    }

    @Test
    void theAmenitiesFromTheTaskAreAllThere() {
        for (String code : List.of("WIFI", "AIR_CONDITIONING", "HEATING", "HOT_WATER_24H", "WASHING_MACHINE",
                "KITCHEN", "FRIDGE", "STOVE", "KETTLE", "DISHES", "HAIR_DRYER", "TOWELS", "PARKING", "GARDEN", "BALCONY",
                "BBQ_GRILL", "MOUNTAIN_VIEW", "LAKE_VIEW", "FIRE_EXTINGUISHER", "FIRST_AID_KIT", "PETS_ALLOWED",
                "SMOKING_ALLOWED", "CHILD_FRIENDLY", "ELEVATOR", "STEP_FREE", "BACKUP_POWER", "TONIR", "ARARAT_VIEW")) {
            assertTrue(catalog.find(code).isPresent(), code);
        }
    }

    @Test
    void honestyAspectsFollowTheMapping() {
        assertEquals(HonestyAspect.WIFI, aspect("WIFI"));
        assertEquals(HonestyAspect.HEATING_COOLING, aspect("AIR_CONDITIONING"));
        assertEquals(HonestyAspect.HEATING_COOLING, aspect("HEATING"));
        assertEquals(HonestyAspect.PARKING, aspect("PARKING"));
        assertEquals(HonestyAspect.KITCHEN_EQUIPMENT, aspect("KITCHEN"));
        assertEquals(HonestyAspect.VIEW, aspect("ARARAT_VIEW"));
        assertEquals(HonestyAspect.BREAKFAST_FOOD, aspect("BREAKFAST"));
        assertNull(aspect("TONIR"), "no matching aspect: not checked");
        assertNull(aspect("FIRE_EXTINGUISHER"));
    }

    @Test
    void keyAmenitiesHaveAbsenceTexts() {
        List<String> key = catalog.all().stream().filter(AmenityCatalog.Amenity::key).map(AmenityCatalog.Amenity::code).toList();
        assertEquals(List.of("WIFI", "AIR_CONDITIONING", "HEATING", "PARKING"), key);
        assertEquals("Нет кондиционера", catalog.find("AIR_CONDITIONING").orElseThrow().absent().get("ru"));
    }

    @Test
    void selectionIsValidatedAndOrdered() {
        Map<String, String> parsed = catalog.parseSelection(" parking:free , WIFI:100,KITCHEN");
        assertEquals(List.of("WIFI", "KITCHEN", "PARKING"), List.copyOf(parsed.keySet()));
        assertEquals("100", parsed.get("WIFI"));
        assertEquals("FREE", parsed.get("PARKING"));
        assertNull(parsed.get("KITCHEN"));
        assertTrue(catalog.parseSelection("").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> catalog.parseSelection("JACUZZI_ON_MARS"));
        assertThrows(IllegalArgumentException.class, () -> catalog.parseSelection("WIFI,WIFI"));
        assertThrows(IllegalArgumentException.class, () -> catalog.parseSelection("WIFI:fast"));
        assertThrows(IllegalArgumentException.class, () -> catalog.parseSelection("WIFI:0"));
        assertThrows(IllegalArgumentException.class, () -> catalog.parseSelection("PARKING:MAYBE"));
        assertThrows(IllegalArgumentException.class, () -> catalog.parseSelection("KITCHEN:BIG"));
        assertEquals("ONE_ROOM", catalog.parseSelection("AIR_CONDITIONING:one-room").get("AIR_CONDITIONING"));
    }

    @Test
    void detailTextIsLocalized() {
        AmenityCatalog.Amenity parking = catalog.find("PARKING").orElseThrow();
        assertEquals("бесплатная", parking.detailText("FREE", "ru"));
        assertEquals("100 Mbit/s", catalog.find("WIFI").orElseThrow().detailText("100", "en"));
        assertNull(parking.detailText(null, "en"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "найди квартиру в Ереване с кондиционером и парковкой | AIR_CONDITIONING,PARKING",
            "дом в Дилижане с Wi-Fi | WIFI",
            "Երևանում բնակարան կայանատեղիով | PARKING",
            "house in Sevan with wifi, a kitchen and a bbq | WIFI,KITCHEN,BBQ_GRILL",
            "with AC and free parking please | AIR_CONDITIONING,PARKING",
            "с балконом, мангалом и видом на Арарат | BALCONY,BBQ_GRILL,ARARAT_VIEW",
            "օդորակիչով և վայֆայով տուն | WIFI,AIR_CONDITIONING",
            "можно с собакой, нужен генератор | PETS_ALLOWED,BACKUP_POWER",
            "вход без ступенек и лифт | ELEVATOR,STEP_FREE"
    })
    void textMatchFindsAmenities(String text, String expected) {
        assertEquals(Set.of(expected.split(",")), catalog.match(text).wanted());
    }

    @Test
    void negationIsNotAWish() {
        AmenityCatalog.TextMatch match = catalog.match("квартира без парковки, но с Wi-Fi");
        assertEquals(Set.of("WIFI"), match.wanted());
        assertEquals(Set.of("PARKING"), match.negated());
        assertEquals(Set.of("SMOKING_ALLOWED"), catalog.match("non-smoking room").negated());
        assertTrue(catalog.match("Ереван на двоих").isEmpty());
        assertTrue(catalog.match("Ararat province, near Sevan lake").isEmpty(), "places are not views");
        assertTrue(catalog.match("феноменальный вид").isEmpty(), "фен only as a whole word");
    }

    @Test
    void viewHasAllThreeLanguagesForTheFrontend() {
        Map<String, Object> view = catalog.view();
        List<?> amenities = (List<?>) view.get("amenities");
        assertEquals(catalog.all().size(), amenities.size());
        Map<?, ?> wifi = (Map<?, ?>) amenities.get(0);
        assertEquals("WIFI", wifi.get("code"));
        assertEquals(Set.of("en", "ru", "hy"), ((Map<?, ?>) wifi.get("labels")).keySet());
        assertEquals("number", ((Map<?, ?>) wifi.get("detail")).get("type"));
    }

    private HonestyAspect aspect(String code) {
        return catalog.find(code).orElseThrow().aspect();
    }
}
