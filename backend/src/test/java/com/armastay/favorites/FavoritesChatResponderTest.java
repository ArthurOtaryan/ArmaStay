package com.armastay.favorites;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.ai.tools.DirectSearchFastPath.FastSearchAnswer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** FAV-6: recognising the request and wording the answer in three languages, without the model. */
class FavoritesChatResponderTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private static final String CARDS = """
            {"success":true,"data":{%s"favorites":[
             {"title":"Quiet Loft","city":"Yerevan","available":true,"roomId":5,"roomPrice":45.00,"avgRating":4.25,"reviewCount":4,
              "priceDrop":15.00,"changes":["Появился флаг: гости пишут, что шумно"],"pagePath":"/room-details-book/5"%s},
             {"title":"Busy Flat","city":"Gyumri","available":true,"roomId":6,"roomPrice":30,"changes":[],"pagePath":"/room-details-book/6"%s},
             {"title":"Gone House","city":"Sevan","available":false}],"count":3}}""";

    private final AiToolExecutor tools = mock(AiToolExecutor.class);
    private final FavoritesChatResponder responder = responder(true);

    private FavoritesChatResponder responder(boolean enabled) {
        return new FavoritesChatResponder(tools, new StayDateRangeResolver(
                Clock.fixed(LocalDate.of(2026, 11, 30).atStartOfDay(ZONE).toInstant(), ZONE)), new ObjectMapper(), enabled);
    }

    private static String cards(boolean dated) {
        return dated ? CARDS.formatted("\"checkInDate\":\"2027-05-10\",\"checkOutDate\":\"2027-05-12\",",
                ",\"freeOnDates\":true", ",\"freeOnDates\":false") : CARDS.formatted("", "", "");
    }

    @ParameterizedTest
    @ValueSource(strings = {"покажи моё избранное", "что из избранного свободно на 10–12 мая", "мои сохранённые варианты",
            "show my favorites", "which of my favourites are free?", "my saved places", "իմ նախընտրածները",
            "նախընտրածներից որն է ազատ մայիսի 10-12"})
    void recognised(String text) {
        assertTrue(responder.looksLikeFavorites(text), text);
        assertFalse(responder(false).looksLikeFavorites(text), "switched off");
    }

    @ParameterizedTest
    @ValueSource(strings = {"найди квартиру в Ереване", "my favourite city is Gyumri", "Yerevan is my favorite, find a hotel",
            "сохрани условия", "избранники судьбы", "գտիր բնակարան Երևանում"})
    void notRecognised(String text) {
        assertFalse(responder.looksLikeFavorites(text), text);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "что из избранного свободно на 10–12 мая|ru", "which of my favorites are free 10-12 May|en",
            "նախընտրածներից որն է ազատ մայիսի 10-12|hy"})
    void datesAndLanguageReachTheTool(String text, String lang) {
        when(tools.executeAsJson(eq(AiToolNames.LIST_MY_FAVORITES), anyString())).thenReturn(cards(true));
        FastSearchAnswer answer = responder.answer(text).orElseThrow();
        ArgumentCaptor<String> arguments = ArgumentCaptor.forClass(String.class);
        verify(tools).executeAsJson(eq(AiToolNames.LIST_MY_FAVORITES), arguments.capture());
        assertEquals("{\"lang\":\"" + lang + "\",\"checkInDate\":\"2027-05-10\",\"checkOutDate\":\"2027-05-12\"}", arguments.getValue());
        assertTrue(answer.reply().contains("10.05–12.05") && answer.reply().contains("Quiet Loft"), answer.reply());
        assertNull(answer.arguments(), "the saved search of the conversation stays as it was");
    }

    @Test
    void theDatedAnswerSeparatesFreeBookedAndUnavailable() {
        assertEquals("Из избранного свободно на 10.05–12.05 (1):\n1. Quiet Loft · Yerevan\n   45 USD за ночь · ★ 4.3\n"
                        + "   ↓ −15 USD с момента сохранения\n   • Появился флаг: гости пишут, что шумно\n"
                        + "   [Открыть](/room-details-book/5)\nЗаняты на эти даты: Busy Flat\nСейчас недоступно: Gone House",
                responder.format(cards(true), QueryLanguage.RU).orElseThrow());
    }

    @Test
    void theWholeListAndHonestEmptyAnswers() {
        String all = responder.format(cards(false), QueryLanguage.HY).orElseThrow();
        assertTrue(all.startsWith("Ձեր նախընտրածները (3)՝") && all.contains("2. Busy Flat") && all.endsWith("Այժմ հասանելի չէ՝ Gone House"), all);
        String none = responder.format(cards(true).replace("\"freeOnDates\":true", "\"freeOnDates\":false"), QueryLanguage.EN).orElseThrow();
        assertTrue(none.startsWith("None of your favorites are free on 10.05–12.05."), none);
        assertTrue(responder.format("{\"success\":true,\"data\":{\"favorites\":[]}}", QueryLanguage.RU).orElseThrow()
                .startsWith("В избранном пока пусто."));
    }

    @Test
    void vagueDatesAreAskedAboutAndOtherResultsAreNotWorded() {
        assertTrue(responder.answer("что из избранного свободно в мае").orElseThrow().reply().startsWith("На какие даты проверить?"));
        verify(tools, never()).executeAsJson(anyString(), anyString());
        assertTrue(responder.format("{\"success\":false}", QueryLanguage.RU).isEmpty());
        assertTrue(responder.format("{\"success\":true,\"data\":{\"rooms\":[]}}", QueryLanguage.RU).isEmpty());
        assertTrue(responder.format(null, QueryLanguage.RU).isEmpty());
    }
}
