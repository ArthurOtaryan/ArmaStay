package com.armastay.honesty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.amenities.AmenityCatalog;
import com.armastay.entity.MentionStance;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AMN-6: a ticked amenity is a promise; contradictions are judged by the same aggregator and thresholds. */
class AmenityHonestyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 28);
    private final AmenityCatalog catalog = AmenityCatalog.shared();
    private final HonestyAggregator aggregator = new HonestyAggregator(new HonestyProperties());

    private static HonestyAggregator.Mention mention(long review, HonestyAspect aspect, MentionStance stance, String quote) {
        return new HonestyAggregator.Mention(review, aspect, stance, quote, TODAY.minusDays(10));
    }

    @Test
    void ticksBecomeOnePromisePerAspectAndUncheckableOnesAreLeftOut() {
        List<HonestyAggregator.Claim> claims = AmenityPromises.claims(catalog,
                Set.of("HEATING", "AIR_CONDITIONING", "WIFI", "TONIR", "FIRE_EXTINGUISHER", "KITCHEN", "KETTLE", "PARKING"));

        assertEquals(List.of(HonestyAspect.WIFI, HonestyAspect.HEATING_COOLING, HonestyAspect.PARKING, HonestyAspect.KITCHEN_EQUIPMENT),
                claims.stream().map(HonestyAggregator.Claim::aspect).toList());
        HonestyAggregator.Claim climate = claims.get(1);
        assertEquals(AmenityPromises.SOURCE, climate.source());
        assertEquals(List.of("AIR_CONDITIONING", "HEATING"), climate.amenities());
        assertEquals("Air conditioning, Heating", climate.sourceQuote());
        assertTrue(AmenityPromises.claims(catalog, Set.of("TONIR", "BBQ_GRILL")).isEmpty());
    }

    @Test
    void complaintsAboutHeatContradictATickedAirConditioner() {
        List<HonestyAggregator.Claim> claims = AmenityPromises.claims(catalog, Set.of("AIR_CONDITIONING"));
        HonestyAggregator.Report report = aggregator.aggregate(claims, List.of(
                mention(1, HonestyAspect.HEATING_COOLING, MentionStance.CONTRADICTS, "кондиционера не было, жара"),
                mention(2, HonestyAspect.HEATING_COOLING, MentionStance.CONTRADICTS, "the AC did not work"),
                mention(3, HonestyAspect.HEATING_COOLING, MentionStance.SUPPORTS, "кондиционер есть")), List.of(), TODAY);

        HonestyAggregator.ClaimResult result = report.claims().get(0);
        assertEquals(ClaimStatus.CONTRADICTED, result.status());
        assertTrue(result.visibleToGuests());
        assertTrue(result.fromAmenity());
        assertEquals("Хозяин отметил удобство «Кондиционер». 2 из 3 гостей пишут иначе.", HonestyReportService.warning(result, "ru"));
        assertEquals("The host ticked the amenity “Air conditioning”. 2 of 3 guests say otherwise.", HonestyReportService.warning(result, "en"));
        assertTrue(HonestyReportService.warning(result, "hy").contains("Օդորակիչ"));
    }

    @Test
    void sameThresholdsAsDescriptionPromises() {
        List<HonestyAggregator.Claim> wifi = AmenityPromises.claims(catalog, Set.of("WIFI"));
        HonestyAggregator.Report oneComplaint = aggregator.aggregate(wifi, List.of(
                mention(1, HonestyAspect.WIFI, MentionStance.CONTRADICTS, "Wi-Fi не работал")), List.of(), TODAY);
        assertEquals(ClaimStatus.NO_DATA, oneComplaint.claims().get(0).status(), "one angry review is not enough");

        HonestyAggregator.Report split = aggregator.aggregate(wifi, List.of(
                mention(1, HonestyAspect.WIFI, MentionStance.CONTRADICTS, "Wi-Fi не работал"),
                mention(2, HonestyAspect.WIFI, MentionStance.SUPPORTS, "fast wifi"),
                mention(3, HonestyAspect.WIFI, MentionStance.SUPPORTS, "интернет отличный")), List.of(), TODAY);
        assertEquals(ClaimStatus.DISPUTED, split.claims().get(0).status());
        assertFalse(split.hasGuestFlag());
    }

    @Test
    void aDescriptionPromiseOfTheSameAspectKeepsItsExactQuote() {
        List<HonestyAggregator.Claim> claims = new java.util.ArrayList<>();
        claims.add(new HonestyAggregator.Claim(HonestyAspect.WIFI, "fast Wi-Fi", "fast Wi-Fi for video calls"));
        claims.addAll(AmenityPromises.claims(catalog, Set.of("WIFI", "PARKING")));

        HonestyAggregator.Report report = aggregator.aggregate(claims, List.of(), List.of(), TODAY);

        assertEquals(2, report.claims().size());
        assertEquals(HonestyAggregator.DESCRIPTION, report.claims().get(0).source());
        assertEquals("fast Wi-Fi for video calls", report.claims().get(0).sourceQuote());
        assertEquals(AmenityPromises.SOURCE, report.claims().get(1).source());
    }

    @Test
    void reportsStoredBeforeAmenitiesStillRead() throws Exception {
        String old = """
                {"descriptionHash":"x","honestyIndex":null,"unpromised":[],"claims":[{"aspect":"NOISE","claimText":"quiet",
                 "sourceQuote":"quiet street","status":"CONFIRMED","supporting":2,"contradicting":0,"weightedSupport":2.0,
                 "weightedContradiction":0.0,"contradictingQuotes":[],"dismissed":false,"visibleToGuests":false,"hostReply":null}]}
                """;
        HonestyReportService.StoredReport stored = new ObjectMapper().findAndRegisterModules()
                .readValue(old, HonestyReportService.StoredReport.class);
        assertEquals(HonestyAggregator.DESCRIPTION, stored.claims().get(0).source());
        assertTrue(stored.claims().get(0).amenities().isEmpty());

        String roundTrip = new ObjectMapper().findAndRegisterModules().writeValueAsString(
                new HonestyReportService.StoredReport("x", null, List.of(aggregator.aggregate(
                        AmenityPromises.claims(catalog, Set.of("PARKING")), List.of(), List.of(), TODAY).claims().get(0)), List.of()));
        assertTrue(roundTrip.contains("\"source\":\"AMENITY\""));
        assertTrue(roundTrip.contains("\"amenities\":[\"PARKING\"]"));
    }

    @Test
    void hostAndAdminRowsShowTheTickInTheirLanguage() {
        HonestyAggregator.ClaimResult parking = aggregator.aggregate(AmenityPromises.claims(catalog, Set.of("PARKING")),
                List.of(), List.of(), TODAY).claims().get(0);
        java.util.Map<String, Object> row = HonestyReportService.claimRows(List.of(parking), "ru").get(0);
        assertEquals("Парковка", row.get("sourceQuote"));
        assertEquals("AMENITY", row.get("source"));
    }
}
