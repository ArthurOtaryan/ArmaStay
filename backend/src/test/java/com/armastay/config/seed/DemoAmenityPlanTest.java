package com.armastay.config.seed;

import com.armastay.amenities.AmenityCatalog;
import com.armastay.entity.MentionStance;
import com.armastay.entity.PropertyKind;
import com.armastay.honesty.HonestyAggregator;
import com.armastay.honesty.HonestyAspect;
import com.armastay.honesty.HonestyProperties;
import com.armastay.honesty.ClaimStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AMN-7: demo amenities are valid catalog ticks and plausible; the heat demo really ends in a flag. */
class DemoAmenityPlanTest {

    private final AmenityCatalog catalog = AmenityCatalog.shared();

    @Test
    void everyPlannedTickIsAValidCatalogEntry() {
        for (String city : List.of("Yerevan", "Gyumri", "Sevan", "Dilijan", "Jermuk", "Areni", "Meghri", "Tatev", "Unknown")) {
            for (PropertyKind kind : PropertyKind.values()) {
                for (long id = 1; id <= 12; id++) {
                    Map<String, String> ticks = DemoAmenityPlan.amenitiesFor(id, kind, city, (int) (id % 2));
                    StringBuilder selection = new StringBuilder();
                    ticks.forEach((code, detail) -> selection.append(code).append(detail == null ? "" : ":" + detail).append(','));
                    assertEquals(ticks.keySet(), catalog.parseSelection(selection.toString()).keySet(), city + " " + kind + " " + id);
                }
            }
        }
    }

    @Test
    void ticksFollowKindAndPlace() {
        Map<String, String> yerevanHotel = DemoAmenityPlan.amenitiesFor(6, PropertyKind.HOTEL, "Yerevan", 0);
        assertEquals("ALL_ROOMS", yerevanHotel.get("AIR_CONDITIONING"));
        assertEquals("PAID", yerevanHotel.get("PARKING"));
        assertTrue(yerevanHotel.containsKey("ELEVATOR"));
        assertTrue(yerevanHotel.containsKey("ARARAT_VIEW"));
        assertFalse(yerevanHotel.containsKey("KITCHEN"));

        Map<String, String> sevanHouse = DemoAmenityPlan.amenitiesFor(5, PropertyKind.HOUSE, "Sevan", 2);
        assertTrue(sevanHouse.containsKey("LAKE_VIEW"));
        assertTrue(sevanHouse.containsKey("KITCHEN"));
        assertTrue(sevanHouse.containsKey("BBQ_GRILL"));
        assertTrue(sevanHouse.containsKey("BACKUP_POWER"));
        assertTrue(sevanHouse.containsKey("CHILD_FRIENDLY"));
        assertFalse(sevanHouse.containsKey("AIR_CONDITIONING"), "cool by the lake");

        Map<String, String> dilijanHouse = DemoAmenityPlan.amenitiesFor(7, PropertyKind.HOUSE, "Dilijan", 0);
        assertTrue(dilijanHouse.containsKey("MOUNTAIN_VIEW"));
        assertTrue(dilijanHouse.containsKey("HEATING"));
        assertEquals(DemoAmenityPlan.amenitiesFor(7, PropertyKind.HOUSE, "Dilijan", 0), dilijanHouse, "deterministic");
    }

    @Test
    void theHeatDemoQuotesAreInTheirReviewsAndGiveAFlag() {
        LocalDate today = LocalDate.of(2026, 11, 28);
        List<HonestyAggregator.Mention> mentions = new java.util.ArrayList<>();
        long id = 1;
        for (DemoAmenitySeeder.HeatReview review : DemoAmenitySeeder.HEAT_REVIEWS) {
            assertTrue(review.text().contains(review.quote()), "a tagger quote is an exact substring: " + review.quote());
            mentions.add(new HonestyAggregator.Mention(id++, review.aspect(), review.stance(), review.quote(), today.minusDays(review.daysAgo())));
        }
        HonestyAggregator.Claim airConditioning = new HonestyAggregator.Claim(HonestyAspect.HEATING_COOLING,
                "Ticked amenity: Air conditioning", "Air conditioning", "AMENITY", List.of("AIR_CONDITIONING"));
        HonestyAggregator.Report report = new HonestyAggregator(new HonestyProperties())
                .aggregate(List.of(airConditioning), mentions, List.of(), today);

        assertEquals(ClaimStatus.CONTRADICTED, report.claims().get(0).status());
        assertTrue(report.hasGuestFlag());
        assertEquals(3, DemoAmenitySeeder.HEAT_REVIEWS.stream().filter(review -> review.stance() == MentionStance.CONTRADICTS).count());
    }
}
