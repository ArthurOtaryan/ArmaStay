package com.armastay.events;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);
    private static final LocalDate EVENT_DAY = LocalDate.of(2026, 11, 28);

    private final EventValidator validator = new EventValidator(new CityAliasResolver(), new CityGeoCatalog());

    private static ExtractedEvent event(LocalDate start, LocalDate end, String city) {
        return new ExtractedEvent("Jazz Night", "CONCERT", start, end, city, null, null, "LOCAL", 2, null, 0.9);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Концерт 28.11.2026 в 19:00",
            "JAZZ NIGHT - 28/11/2026 19:00",
            "Ждём вас 28 ноября в Ереване",
            "Join us on November 28th",
            "Sat, 28 Nov, Yerevan",
            "Համերգը տեղի կունենա նոյեմբերի 28-ին",
            "28 նոյեմբերի, ժամը 20:00",
            "Dates: 2026-11-28",
            "Фестиваль 27–28 ноября"
    })
    void acceptsTheDateWrittenInManyLanguagesAndFormats(String text) {
        EventValidator.Result result = validator.validate(event(EVENT_DAY, null, "Ереван"), text, TODAY);

        assertTrue(result.accepted(), text + " → " + result.rejectReason());
        assertEquals("Yerevan", result.city());
        assertEquals(EVENT_DAY, result.endsOn(), "one-day event: end = start");
        assertTrue(result.excerpt().contains("28"));
    }

    @Test
    void dropsADateTheTextNeverMentions() {
        EventValidator.Result result = validator.validate(event(EVENT_DAY, null, "Yerevan"),
                "Concert on 18 November and 8.11.2026, tickets from 280 AMD", TODAY);

        assertEquals(EventValidator.DATE_NOT_IN_SOURCE, result.rejectReason());
    }

    @Test
    void dropsPastUnknownCityAndBackwardsDates() {
        String text = "28.11.2026 and 01.10.2026";
        assertEquals(EventValidator.PAST, validator.validate(
                event(LocalDate.of(2026, 10, 1), null, "Yerevan"), text, TODAY).rejectReason());
        assertEquals(EventValidator.UNKNOWN_CITY, validator.validate(
                event(EVENT_DAY, null, "Tbilisi"), text, TODAY).rejectReason());
        assertEquals(EventValidator.BAD_DATES, validator.validate(
                event(EVENT_DAY, EVENT_DAY.minusDays(2), "Yerevan"), text, TODAY).rejectReason());
    }

    @Test
    void villagesFromGeoNamesCountAsKnownCities() {
        assertTrue(validator.validate(event(EVENT_DAY, null, "Garni"), "28 ноября", TODAY).accepted());
    }
}
