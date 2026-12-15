package com.armastay.ai.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.support.StayDateRangeResolver;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/** CON-3: the wording of the evidence, word for word from the tool data, in three languages. */
class ConciergeChatTextTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static final String ROOM = """
            {"id":5,"hotelName":"Quiet Flat","city":"Yerevan","roomPrice":50,"distanceKm":1.8,"pagePath":"/room-details-book/5",
             "priceFairness":{"color":"GREEN","enoughData":true,"deviationPct":0,"reasonCodes":[]},
             "evidence":{"venueKm":1.8,"proofs":[{"aspect":"NOISE","confirmed":4,"total":5}],"usualPrice":true,"protection":true,
                         "cheaper":{"checkIn":"2026-12-10","checkOut":"2026-12-12","saving":40.00}},
             "honestyFlags":[{"aspect":"WIFI","contradicting":3,"total":4}]}""";

    private JsonNode json(String text) throws Exception {
        return mapper.readTree(text);
    }

    @Test
    void theEvidenceLineInThreeLanguages() throws Exception {
        assertEquals("🎵 1,8 км до площадки · 🤫 тишину подтвердили 4 из 5 гостей · 🟢 обычная цена · 🛡 защита событием",
                ConciergeChatText.line(json(ROOM), QueryLanguage.RU).orElseThrow());
        assertEquals("🎵 1.8 km to the venue · 🤫 quiet confirmed by 4 of 5 guests · 🟢 usual price · 🛡 event protection",
                ConciergeChatText.line(json(ROOM), QueryLanguage.EN).orElseThrow());
        assertEquals("🎵 1,8 կմ մինչև վայրը · 🤫 լռությունը հաստատել է 5 հյուրից 4-ը · 🟢 սովորական գին · 🛡 միջոցառման պաշտպանություն",
                ConciergeChatText.line(json(ROOM), QueryLanguage.HY).orElseThrow());
    }

    @Test
    void cheaperDatesAndFlags() throws Exception {
        assertEquals("📅 10.12–12.12 — дешевле на 40 USD, жильё свободно", ConciergeChatText.cheaper(json(ROOM), QueryLanguage.RU).orElseThrow());
        assertTrue(ConciergeChatText.cheaper(json(ROOM.replace("\"2026-12-10\"", "[2026,12,10]")), QueryLanguage.EN).orElseThrow()
                .startsWith("📅 10.12–12.12 — 40 USD cheaper"));
        assertEquals("⚠️ Гости пишут не то, что обещает хозяин: Wi-Fi (3 из 4)", ConciergeChatText.flags(json(ROOM), QueryLanguage.RU).orElseThrow());
    }

    @Test
    void withoutEvidenceNothingIsSaid() throws Exception {
        JsonNode plain = json("{\"id\":1,\"distanceKm\":2.0}");
        for (QueryLanguage language : QueryLanguage.values()) {
            assertTrue(ConciergeChatText.line(plain, language).isEmpty());
            assertTrue(ConciergeChatText.cheaper(plain, language).isEmpty());
            assertTrue(ConciergeChatText.flags(plain, language).isEmpty());
            assertTrue(ConciergeChatText.relaxation(plain, language).isEmpty());
            assertTrue(ConciergeChatText.excluded(plain, language).isEmpty());
            assertTrue(ConciergeChatText.honesty(plain, language).isEmpty());
        }
    }

    @Test
    void theBlockingConditionAndTheExcludedListing() throws Exception {
        JsonNode data = json("""
                {"relaxation":{"field":"confirmedAspects","value":"NOISE","count":5},
                 "excludedContradicted":[{"roomId":9,"name":"Тихая квартира","pagePath":"/room-details-book/9","aspect":"NOISE","contradicting":3,"total":4}]}""");
        assertEquals("По всем условиям сразу ничего нет. Мешает условие «Тишина / шум — подтверждено гостями»: без него вариантов — 5. "
                + "Показать? Напишите «да».", ConciergeChatText.relaxation(data, QueryLanguage.RU).orElseThrow());
        assertTrue(ConciergeChatText.relaxation(data, QueryLanguage.HY).orElseThrow().endsWith("Գրեք «այո»։"));
        assertTrue(ConciergeChatText.relaxation(data, QueryLanguage.EN).orElseThrow().contains("options without it: 5."));
        assertEquals(List.of("🚫 Не предлагаю [Тихая квартира](/room-details-book/9): хозяин обещает («Тишина / шум»), но 3 из 4 гостей пишут иначе."),
                ConciergeChatText.excluded(data, QueryLanguage.RU));
    }

    @Test
    void theHonestyAnswer() throws Exception {
        JsonNode data = json("""
                {"honestyRoomId":9,"hotelName":"Loft","published":true,"honestyIndex":50,
                 "confirmed":[{"aspect":"WIFI","supporting":3,"total":3}],
                 "contradicted":[{"aspect":"NOISE","contradicting":3,"total":4,"quote":"шумно ночью"}],"pagePath":"/room-details-book/9"}""");
        String reply = ConciergeChatText.honesty(data, QueryLanguage.RU).orElseThrow();
        assertEquals("Loft: честность объявления 50 из 100.\n✔ Wi-Fi: подтвердили 3 из 3\n"
                + "⚠️ Тишина / шум: пишут иначе 3 из 4 — «шумно ночью»\n[Открыть](/room-details-book/9)", reply);
        String none = ConciergeChatText.honesty(json("{\"honestyRoomId\":9,\"hotelName\":\"Loft\",\"published\":false}"), QueryLanguage.EN).orElseThrow();
        assertTrue(none.startsWith("Loft: no review check yet"), none);
    }

    @Test
    void theWholeSearchAnswerSaysDistanceAndPriceOnce() {
        DirectSearchFastPath fastPath = new DirectSearchFastPath(new CityAliasResolver(),
                new StayDateRangeResolver(Clock.systemUTC()), mock(AiToolExecutor.class), mapper);
        String reply = fastPath.formatToolRooms("найди тихое", "{\"success\":true,\"data\":{\"rooms\":[" + ROOM + "],\"totalCount\":1}}").orElseThrow();
        assertTrue(reply.contains("🤫 тишину подтвердили 4 из 5 гостей"), reply);
        assertEquals(1, reply.split("🟢", -1).length - 1, reply);
        assertFalse(reply.contains("Расстояние"), reply);

        String empty = fastPath.formatToolRooms("найди тихое", """
                {"success":true,"data":{"rooms":[],"totalCount":0,"locationHasObjects":true,"requestedLocation":"Yerevan",
                 "relaxation":{"field":"fairPriceOnly","value":null,"count":2}}}""").orElseThrow();
        assertEquals("По всем условиям сразу ничего нет. Мешает условие «только обычная цена»: без него вариантов — 2. Показать? Напишите «да».", empty);
    }
}
