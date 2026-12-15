package com.armastay.ai.support;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** CON-2: dates the chat used to miss — short Russian and Armenian ranges, and one day of an event. */
class StayDatesMultilingualTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private final StayDateRangeResolver resolver = new StayDateRangeResolver(
            Clock.fixed(LocalDate.of(2026, 11, 11).atStartOfDay(ZONE).toInstant(), ZONE));

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "что свободно на 10–12 мая|2027-05-10|2027-05-12",
            "с 10 по 12 мая|2027-05-10|2027-05-12",
            "10-12 May|2027-05-10|2027-05-12",
            "մայիսի 10-12|2027-05-10|2027-05-12",
            "մայիսի 10-ից 12|2027-05-10|2027-05-12",
            "15-ից 17 դեկտեմբեր|2026-12-15|2026-12-17",
            "28-30 ноября 2026|2026-11-28|2026-11-30"
    })
    void ranges(String text, LocalDate checkIn, LocalDate checkOut) {
        StayDateRangeResolver.ResolvedStay stay = resolver.resolve(text).orElseThrow();
        assertEquals(checkIn, stay.checkIn(), text);
        assertEquals(checkOut, stay.checkOut(), text);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "концерт 28 ноября|2026-11-28",
            "a concert on November 28|2026-11-28",
            "Նոյեմբերի 28-ին համերգի եմ գնում|2026-11-28",
            "концерт 5 мая|2027-05-05"
    })
    void oneDay(String text, LocalDate day) {
        assertEquals(day, resolver.singleDate(text).orElseThrow(), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"на 2 ночи", "до 50 долларов", "в ноябре", "5 мая или 7 мая", "квартира 12 мартини"})
    void nothingIsInvented(String text) {
        assertTrue(resolver.singleDate(text).isEmpty(), text);
    }

    @Test
    void aRangeIsNotASingleDate() {
        assertTrue(resolver.singleDate("10–12 мая").isEmpty());
    }
}
