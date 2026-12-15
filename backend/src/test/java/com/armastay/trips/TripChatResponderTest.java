package com.armastay.trips;

import com.armastay.ai.client.LlmClient;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.tools.DirectSearchFastPath;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TripChatResponderTest {

    private static final LocalDate START = LocalDate.of(2027, 6, 5);
    private final TripRuleParser rules = TripParsingTest.rules();
    private final TripSuggestionService service = mock(TripSuggestionService.class);
    private final TripChatResponder responder = new TripChatResponder(
            new TripIntentExtractor(mock(LlmClient.class), rules, new CityAliasResolver(), new CityGeoCatalog(), TripParsingTest.CLOCK, false),
            rules, service, new CityAliasResolver(), TripParsingTest.CLOCK, true);

    @Test
    void recognisesATripThroughTheCountryButNotARouteOrARoom() {
        assertThat(responder.looksLikeTrip("Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$")).isTrue();
        assertThat(responder.looksLikeTrip("Two weeks in Armenia from July 1, wine and food")).isTrue();
        assertThat(responder.looksLikeTrip("Հունիսի 5-ից 8 օր Հայաստանում, սիրում ենք բնություն")).isTrue();
        assertThat(responder.looksLikeTrip("Ереван 2 ночи, потом Дилижан 2, с 10 мая")).as("plan_route").isFalse();
        assertThat(responder.looksLikeTrip("Квартира в Ереване на 3 ночи")).as("a room search").isFalse();
        assertThat(responder.looksLikeTrip("люблю монастыри")).as("no length").isFalse();
    }

    private static TripSuggestionService.PlaceView place(String id, String en, String ru) {
        return new TripSuggestionService.PlaceView(id, new TripText(en, ru, en), new TripText("About " + en + ".", "О месте " + ru + ".", en),
                Set.of(TripInterest.MONASTERY), 5, false);
    }

    private static TripSuggestionService.StopView stop(int seq, String town, int nights, List<TripSuggestionService.PlaceView> places,
                                                       List<TripSuggestionService.EventView> events) {
        return new TripSuggestionService.StopView(seq, town, START, START.plusDays(nights), nights, 1.5, 40, 44, places,
                BigDecimal.valueOf(100L * nights), (long) seq, "Stay", events);
    }

    private TripSuggestionService.TripAnswer answer(boolean overBudget) {
        TripRequest request = rules.parse("Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$");
        TripSuggestionService.Shorter shorter = overBudget ? new TripSuggestionService.Shorter(List.of("Jermuk"),
                List.of("Dilijan", "Yerevan"), 8, new BigDecimal("1150"), "/route?short") : null;
        TripSuggestionService.Variant best = new TripSuggestionService.Variant(TripSuggester.Profile.BALANCED, List.of(
                stop(1, "Jermuk", 2, List.of(place("noravank", "Noravank", "Нораванк")), List.of()),
                stop(2, "Dilijan", 3, List.of(place("haghartsin", "Haghartsin", "Агарцин"), place("goshavank", "Goshavank", "Гошаванк")),
                        List.of(new TripSuggestionService.EventView(7, "Dilijan Chamber Music Days", START.plusDays(3), START.plusDays(4), "Dilijan", "FESTIVAL"))),
                stop(3, "Yerevan", 5, List.of(place("garni_geghard", "Garni and Geghard", "Гарни и Гегард")), List.of())),
                30, 20, 1, 6, 2.6, 0.4, false, new BigDecimal(overBudget ? "1380" : "1000"), overBudget, List.of(), shorter, "/route?best");
        TripSuggestionService.Variant nature = new TripSuggestionService.Variant(TripSuggester.Profile.NATURE, best.stops(),
                28, 19, 1, 6, 2.6, 0.4, false, new BigDecimal("1090"), false, List.of(), null, "/route?nature");
        return new TripSuggestionService.TripAnswer(request, List.of(), List.of(best, nature), Season.SUMMER, List.of(), "Yerevan", "Yerevan");
    }

    @Test
    void answersWithNumberedStopsNightsOneSentencePriceEventsAndAMapLink() {
        when(service.suggest(any())).thenReturn(answer(false));
        DirectSearchFastPath.FastSearchAnswer reply = responder.answer(
                "Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$").orElseThrow();
        String text = reply.reply();
        assertThat(text).contains("«Сбалансированный»", "10 ноч.", "гостей: 2");
        assertThat(text).contains("① Джермук — 2 ночи: Нораванк — О месте Нораванк.");
        assertThat(text).contains("② Дилижан — 3 ночи: Агарцин — О месте Агарцин. (ещё Гошаванк)");
        assertThat(text).contains("По пути: 2027-06-08 — Dilijan Chamber Music Days");
        assertThat(text).contains("Жильё на всю поездку: 1000 USD — укладывается в 1200 USD.");
        assertThat(text).contains("[Природа — 1090 USD](/route?nature)");
        assertThat(text).endsWith("[Открыть на карте](/route?best)");
    }

    @Test
    void overBudgetIsSaidHonestlyWithTheShorterTrip() {
        when(service.suggest(any())).thenReturn(answer(true));
        String text = responder.answer("Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$").orElseThrow().reply();
        assertThat(text).contains("Честно: в 1200 USD не укладывается — самое дешёвое жильё на этот маршрут стоит 1380 USD.");
        assertThat(text).contains("Без остановки Джермук — 8 ноч. за 1150 USD: [открыть](/route?short).");
    }

    @Test
    void missingDateIsAskedNotGuessed() {
        when(service.suggest(any())).thenReturn(new TripSuggestionService.TripAnswer(null, List.of("start_date_missing"),
                List.of(), null, List.of(), "Yerevan", "Yerevan"));
        assertThat(responder.answer("Неделя по Армении, люблю вино").orElseThrow().reply())
                .isEqualTo("С какого числа начинается поездка? Например: «с 5 июня».");
    }
}
