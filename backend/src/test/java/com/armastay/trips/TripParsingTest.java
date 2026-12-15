package com.armastay.trips;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmFailureType;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TripParsingTest {

    static final LocalDate TODAY = LocalDate.of(2026, 11, 28);
    static final Clock CLOCK = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    static TripRuleParser rules() {
        return new TripRuleParser(new CityAliasResolver(), new CityGeoCatalog(), CLOCK);
    }

    private final TripRuleParser rules = rules();
    private final LlmClient llm = mock(LlmClient.class);
    private final TripIntentExtractor extractor = new TripIntentExtractor(llm, rules, new CityAliasResolver(),
            new CityGeoCatalog(), CLOCK, true);

    @Test
    void russianRequestFromTheTask() {
        TripRequest request = rules.parse("Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$");
        assertThat(request.startDate()).isEqualTo(LocalDate.of(2027, 6, 5));
        assertThat(request.nights()).isEqualTo(10);
        assertThat(request.adults()).isEqualTo(2);
        assertThat(request.interests()).containsExactlyInAnyOrder(TripInterest.NATURE, TripInterest.MONASTERY);
        assertThat(request.budgetTotalMax()).isEqualByComparingTo("1200");
        assertThat(request.pace()).isNull();
        assertThat(request.startOrDefault()).isEqualTo("Yerevan");
        assertThat(request.finishOrDefault()).isEqualTo("Yerevan");
        assertThat(request.driveHoursOrDefault()).isEqualTo(3.0);
        assertThat(request.language()).isEqualTo("RU");
        assertThat(request.problems(TODAY)).isEmpty();
    }

    @Test
    void englishWeeksPaceHoursAndThousandsSeparator() {
        TripRequest request = rules.parse(
                "Two weeks in Armenia from June 5, we love wine and food, 3 adults, budget $2,500, relaxed pace, max 2 hours driving a day");
        assertThat(request.nights()).isEqualTo(13);
        assertThat(request.startDate()).isEqualTo(LocalDate.of(2027, 6, 5));
        assertThat(request.adults()).isEqualTo(3);
        assertThat(request.interests()).containsExactlyInAnyOrder(TripInterest.WINE, TripInterest.FOOD);
        assertThat(request.budgetTotalMax()).isEqualByComparingTo("2500");
        assertThat(request.pace()).isEqualTo(TripRequest.Pace.CALM);
        assertThat(request.maxDriveHours()).isEqualTo(2.0);
        assertThat(request.language()).isEqualTo("EN");
    }

    @Test
    void armenianRequest() {
        TripRequest request = rules.parse("Հունիսի 5-ից 8 օր Հայաստանում, սիրում ենք բնություն և վանքեր, երկուսով ենք, մինչև 900$");
        assertThat(request.startDate()).isEqualTo(LocalDate.of(2027, 6, 5));
        assertThat(request.nights()).isEqualTo(7);
        assertThat(request.adults()).isEqualTo(2);
        assertThat(request.interests()).containsExactlyInAnyOrder(TripInterest.NATURE, TripInterest.MONASTERY);
        assertThat(request.budgetTotalMax()).isEqualByComparingTo("900");
        assertThat(request.language()).isEqualTo("HY");
    }

    @Test
    void monthWithoutDayAsksForTheDate() {
        TripRequest request = rules.parse("Неделя в Армении в январе, горы и лыжи, спокойно");
        assertThat(request.nights()).isEqualTo(6);
        assertThat(request.startDate()).isNull();
        assertThat(request.problems(TODAY)).contains("start_date_missing");
        assertThat(request.interests()).containsExactlyInAnyOrder(TripInterest.MOUNTAINS, TripInterest.SKI);
        assertThat(request.pace()).isEqualTo(TripRequest.Pace.CALM);
        assertThat(rules.parse("я еду смотреть город Гюмри").interests()).containsExactly(TripInterest.CITY);
    }

    @Test
    void startFinishGuestsChildrenAndHours() {
        TripRequest request = rules.parse(
                "Прилетаю в Гюмри, улетаю из Еревана, 6 ночей с 2027-07-01, 4 человека и 2 детей, не больше 2,5 часов в дороге, активно");
        assertThat(request.startTown()).isEqualTo("Gyumri");
        assertThat(request.finishTown()).isEqualTo("Yerevan");
        assertThat(request.nights()).isEqualTo(6);
        assertThat(request.startDate()).isEqualTo(LocalDate.of(2027, 7, 1));
        assertThat(request.adults()).isEqualTo(4);
        assertThat(request.children()).isEqualTo(2);
        assertThat(request.maxDriveHours()).isEqualTo(2.5);
        assertThat(request.pace()).isEqualTo(TripRequest.Pace.ACTIVE);
        assertThat(rules.parse("5 days for two, from 10.06").adults()).isEqualTo(2);
        assertThat(rules.parse("for 5 days").adults()).isNull();
    }

    @Test
    void modelAnswerIsCheckedAndGapsComeFromTheRules() throws Exception {
        when(llm.structuredCompletion(anyList(), eq(TripIntentExtractor.SCHEMA_NAME), any())).thenReturn(new ObjectMapper().readTree("""
                {"language":"RU","startDate":"2026-06-05","days":11,"nights":null,"interests":["NATURE","MONASTERY","CASINO"],
                 "pace":null,"maxDriveHours":40,"adults":2,"children":null,"budgetTotalMax":null,
                 "startTown":"Ереван","finishTown":"Atlantis"}
                """));
        TripIntentExtractor.TripDraft draft = extractor.extract("Я 11 дней в Армении с 5 июня, природа и монастыри, нас двое, до 1200$");
        assertThat(draft.source()).isEqualTo(TripIntentExtractor.Source.LLM);
        TripRequest request = draft.request();
        assertThat(request.startDate()).as("a past date means next year").isEqualTo(LocalDate.of(2027, 6, 5));
        assertThat(request.nights()).isEqualTo(10);
        assertThat(request.interests()).isEqualTo(Set.of(TripInterest.NATURE, TripInterest.MONASTERY));
        assertThat(request.maxDriveHours()).as("40 hours is rejected").isNull();
        assertThat(request.budgetTotalMax()).as("the model missed it, the rules did not").isEqualByComparingTo(new BigDecimal("1200"));
        assertThat(request.startTown()).isEqualTo("Yerevan");
        assertThat(request.finishTown()).isNull();
    }

    @Test
    void modelFailureFallsBackToRules() {
        when(llm.structuredCompletion(anyList(), eq(TripIntentExtractor.SCHEMA_NAME), any()))
                .thenThrow(new LlmException(LlmFailureType.CONFIGURATION_ERROR, "no provider"));
        TripIntentExtractor.TripDraft draft = extractor.extract("10 days in Armenia from July 1, monasteries and lakes, two of us");
        assertThat(draft.source()).isEqualTo(TripIntentExtractor.Source.RULES);
        assertThat(draft.request().nights()).isEqualTo(9);
        assertThat(draft.request().adults()).isEqualTo(2);
        assertThat(draft.request().interests()).containsExactlyInAnyOrder(TripInterest.MONASTERY, TripInterest.LAKE);
    }
}
