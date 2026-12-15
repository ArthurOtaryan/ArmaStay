package com.armastay.ai.support;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class StayDateRangeResolverTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private static final LocalDate TODAY = LocalDate.of(2026, 9, 2);

    private StayDateRangeResolver resolver;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        resolver = new StayDateRangeResolver(clock);
    }

    @Test
    void resolve_novemberRangeWithoutSpacesAroundDash() {
        var stay = resolver.resolve("Find a room near Sevan available november 15-november30").orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 15), stay.checkIn());
        assertEquals(LocalDate.of(2026, 11, 30), stay.checkOut());
    }

    @Test
    void resolve_novemberRangeWithTo() {
        var stay = resolver.resolve("november 15 to november 30").orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 15), stay.checkIn());
        assertEquals(LocalDate.of(2026, 11, 30), stay.checkOut());
    }

    @Test
    void resolve_sameMonthDayDay() {
        var stay = resolver.resolve("rooms 10-15 October please").orElseThrow();

        assertEquals(LocalDate.of(2026, 10, 10), stay.checkIn());
        assertEquals(LocalDate.of(2026, 10, 15), stay.checkOut());
    }

    @Test
    void resolve_russianRange() {
        var stay = resolver.resolve("Найди номер с 15 по 30 ноября").orElseThrow();

        assertEquals(LocalDate.of(2026, 11, 15), stay.checkIn());
        assertEquals(LocalDate.of(2026, 11, 30), stay.checkOut());
    }

    @Test
    void resolve_pastMonthUsesNextYear() {
        var stay = resolver.resolve("15-20 January").orElseThrow();

        assertEquals(LocalDate.of(2027, 1, 15), stay.checkIn());
        assertEquals(LocalDate.of(2027, 1, 20), stay.checkOut());
    }

    @Test
    void resolve_incompleteMonthOnly_empty() {
        assertTrue(resolver.resolve("rooms in November near Sevan").isEmpty());
    }

    @Test
    void hintFor_includesIsoDates() {
        String hint = resolver.hintFor("november 15-november30").orElseThrow();

        assertTrue(hint.contains("checkInDate=2026-11-15"));
        assertTrue(hint.contains("checkOutDate=2026-11-30"));
    }
}
