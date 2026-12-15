package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class DirectSearchFallbackFormattingTest {
    @Test
    void fallbackReplyNamesRequestedLocationCityAndDistance() {
        DirectSearchFastPath fastPath = new DirectSearchFastPath(
                new CityAliasResolver(),
                new StayDateRangeResolver(Clock.fixed(
                        LocalDate.of(2026, 9, 2).atStartOfDay(ZoneId.of("Asia/Yerevan")).toInstant(),
                        ZoneId.of("Asia/Yerevan"))),
                mock(AiToolExecutor.class),
                new ObjectMapper());

        String reply = fastPath.formatToolRooms(
                "дом в Абовяне",
                """
                {"success":true,"data":{
                  "fallbackSearch":true,"requestedLocation":"Abovyan","fallbackOrigin":"Abovyan",
                  "fallbackRadiusKm":100,"totalCount":1,
                  "rooms":[{"hotelName":"Yerevan House","city":"Yerevan","distanceKm":10.04,
                           "roomPrice":50,"pagePath":"/room-details-book/1"}]}}
                """).orElseThrow();

        assertTrue(reply.startsWith("В Абовян вариантов нет."));
        assertTrue(reply.contains("Yerevan"));
        assertTrue(reply.contains("10.0 км"));
    }
}
