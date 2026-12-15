package com.armastay.pricing;

import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class EventDemandPricingTest {

    private static final LocalDate NIGHT = LocalDate.of(2026, 11, 28);
    private static final double LAT = 40.1881503;
    private static final double LON = 44.4833297;

    private final EventDemandPricing pricing = new EventDemandPricing(new EventImpact(new EventImpactProperties()), 0.5, 0.40, 0.05);

    private static Event at(String title, int popularity, AudienceScope scope, Integer attendance, double lat, double lon) {
        return DemandServiceTest.event(title, NIGHT, popularity, scope, attendance, lat, lon);
    }

    @Test
    void noEventsMeansBasePrice() {
        EventDemandPricing.NightSuggestion none = pricing.forNight(List.of(), LAT, LON, NIGHT, 0.5);

        assertEquals(new BigDecimal("1.00"), none.multiplier());
        assertFalse(none.raisesPrice());
        assertNull(none.mainEvent());
    }

    @Test
    void farEventDoesNothing() {
        Event gyumri = at("Gyumri fest", 5, AudienceScope.INTERNATIONAL, null, 40.79, 43.85);

        assertEquals(new BigDecimal("1.00"), pricing.forNight(List.of(gyumri), LAT, LON, NIGHT, 0.0).multiplier());
    }

    @Test
    void bigEventNextDoorRaisesMoreWhenTheCityIsFull() {
        Event arena = at("Arena", 5, AudienceScope.INTERNATIONAL, 8008, LAT, LON);

        // impact 1.0 × 1.0 × 1.0 × 1 = 1; half free: 0.5 × 1 × 0.75 = 0.375 → 1.375 → rounded to 1.40
        assertEquals(new BigDecimal("1.40"), pricing.forNight(List.of(arena), LAT, LON, NIGHT, 0.5).multiplier());
        // everything free: 0.5 × 1 × 0.5 = 0.25 → 1.25
        assertEquals(new BigDecimal("1.25"), pricing.forNight(List.of(arena), LAT, LON, NIGHT, 1.0).multiplier());
        // nothing free: 0.5 → capped at 0.40
        assertEquals(new BigDecimal("1.40"), pricing.forNight(List.of(arena), LAT, LON, NIGHT, 0.0).multiplier());
        // night after the event: no effect
        assertEquals(new BigDecimal("1.00"), pricing.forNight(List.of(arena), LAT, LON, NIGHT.plusDays(1), 0.0).multiplier());
    }

    @Test
    void severalEventsAddUpButNeverPassTheCap() {
        Event a = at("A", 4, AudienceScope.NATIONAL, null, LAT, LON);
        Event b = at("B", 5, AudienceScope.INTERNATIONAL, 54208, LAT, LON);

        EventDemandPricing.NightSuggestion one = pricing.forNight(List.of(a), LAT, LON, NIGHT, 1.0);
        EventDemandPricing.NightSuggestion both = pricing.forNight(List.of(a, b), LAT, LON, NIGHT, 0.0);

        assertEquals(new BigDecimal("1.15"), one.multiplier(), "0.5 × 0.64 × 0.5 = 0.16 → 1.16 → 1.15");
        assertEquals(new BigDecimal("1.40"), both.multiplier(), "cap");
        assertEquals("B", both.mainEvent().getTitle(), "the event with the larger impact explains the price");
    }

    @Test
    void smallLocalEventRoundsAwayToNoChange() {
        Event club = at("Club", 1, AudienceScope.LOCAL, 200, LAT, LON);

        assertEquals(new BigDecimal("1.00"), pricing.forNight(List.of(club), LAT, LON, NIGHT, 0.0).multiplier());
        assertEquals(new BigDecimal("126.50"), EventDemandPricing.price(new BigDecimal("110.00"), new BigDecimal("1.15")));
    }
}
