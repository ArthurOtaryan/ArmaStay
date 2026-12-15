package com.armastay.routes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmFailureType;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RouteIntentExtractorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);
    private final Clock clock = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    private final LlmClient llm = mock(LlmClient.class);
    private final CityAliasResolver aliases = new CityAliasResolver();
    private final CityGeoCatalog catalog = new CityGeoCatalog();
    private final RouteIntentExtractor extractor =
            new RouteIntentExtractor(llm, aliases, catalog, new LocationResolver(aliases, catalog), clock);
    private final ObjectMapper mapper = new ObjectMapper();

    private RouteIntentExtractor.RouteDraft parse(String text, String modelJson) throws Exception {
        JsonNode json = mapper.readTree(modelJson);
        when(llm.structuredCompletion(anyList(), eq(RouteIntentExtractor.SCHEMA_NAME), any())).thenReturn(json);
        return extractor.extract(text).orElseThrow();
    }

    private static List<String> places(RouteRequest request) {
        return request.legs().stream().map(RouteRequest.Leg::place).toList();
    }

    private static List<Integer> nights(RouteRequest request) {
        return request.legs().stream().map(RouteRequest.Leg::nights).toList();
    }

    @Test
    void russianTripWithTheLastLegLeftOpenGetsTheRestOfTheNights() throws Exception {
        RouteIntentExtractor.RouteDraft draft = parse(
                "5 дней с 10 мая: Ереван 2 ночи, потом Дилижан 2, потом Севан, нас трое, до 500$",
                """
                {"language":"RU","startDate":"2027-05-10","legs":[{"place":"Yerevan","nights":2},
                 {"place":"Dilijan","nights":2},{"place":"Sevan","nights":null}],"totalNights":5,
                 "adults":3,"children":null,"budgetTotalMax":500,"propertyKind":null,"minRating":null}
                """);
        RouteRequest request = draft.request();
        assertEquals(LocalDate.of(2027, 5, 10), request.startDate());
        assertEquals(List.of("Yerevan", "Dilijan", "Sevan"), places(request));
        assertEquals(List.of(2, 2, 1), nights(request));
        assertEquals(3, request.adults());
        assertEquals(0, new BigDecimal("500").compareTo(request.budgetTotalMax()));
        assertTrue(draft.questions().isEmpty(), draft.questions().toString());
        assertTrue(request.problems(TODAY).isEmpty(), request.problems(TODAY).toString());
    }

    @Test
    void armenianTownNamesAreResolvedToCatalogTowns() throws Exception {
        RouteIntentExtractor.RouteDraft draft = parse(
                "5 օր մայիսի 10-ից՝ Երևան 2 գիշեր, Դիլիջան 2, Սևան 1, 3 հոգի, մինչև 500$",
                """
                {"language":"HY","startDate":"2027-05-10","legs":[{"place":"Երևան","nights":2},
                 {"place":"Դիլիջան","nights":2},{"place":"Սևան","nights":1}],"totalNights":5,
                 "adults":3,"children":0,"budgetTotalMax":500,"propertyKind":null,"minRating":null}
                """);
        assertEquals(List.of("Yerevan", "Dilijan", "Sevan"), places(draft.request()));
        assertEquals("HY", draft.language());
        assertTrue(draft.questions().isEmpty(), draft.questions().toString());
    }

    @Test
    void englishLandmarkAndPreferencesAreKept() throws Exception {
        RouteIntentExtractor.RouteDraft draft = parse(
                "From 3 June: Gyumri 2 nights, then Lake Sevan 2 nights, two adults and a child, houses rated 4+",
                """
                {"language":"EN","startDate":"2027-06-03","legs":[{"place":"Gyumri","nights":2},
                 {"place":"Lake Sevan","nights":2}],"totalNights":null,
                 "adults":2,"children":1,"budgetTotalMax":null,"propertyKind":"HOUSE","minRating":4}
                """);
        RouteRequest request = draft.request();
        assertEquals("Gyumri", request.legs().get(0).place());
        assertEquals("Sevan", catalog.findProfile(request.legs().get(1).place()).map(CityGeoCatalog.CityProfile::name)
                .orElse(request.legs().get(1).place()), "Lake Sevan → a town on the lake");
        assertEquals(1, request.children());
        assertEquals("HOUSE", request.preferences().propertyKind());
        assertEquals(4.0, request.preferences().minRating());
    }

    @Test
    void unknownPlaceMissingNightsAndGuestsBecomeQuestions() throws Exception {
        RouteIntentExtractor.RouteDraft draft = parse("Atlantis then Dilijan",
                """
                {"language":"EN","startDate":null,"legs":[{"place":"Atlantis","nights":2},
                 {"place":"Dilijan","nights":null}],"totalNights":null,
                 "adults":null,"children":null,"budgetTotalMax":null,"propertyKind":null,"minRating":null}
                """);
        assertNull(draft.request().legs().get(0).place());
        assertTrue(draft.questions().contains("unknown_place:Atlantis"));
        assertTrue(draft.questions().contains("leg_2_nights_missing"));
        assertTrue(draft.questions().contains("adults_missing"));
        assertTrue(draft.questions().contains("start_date_missing"));
        assertTrue(draft.request().problems(TODAY).contains("leg_1_place_missing"));
    }

    @Test
    void aDateTheModelLeftInThePastMovesToNextYear() throws Exception {
        RouteIntentExtractor.RouteDraft draft = parse("с 10 мая Ереван 2, Дилижан 2, вдвоём",
                """
                {"language":"RU","startDate":"2026-05-10","legs":[{"place":"Yerevan","nights":2},
                 {"place":"Dilijan","nights":2}],"totalNights":null,
                 "adults":2,"children":null,"budgetTotalMax":null,"propertyKind":null,"minRating":null}
                """);
        assertEquals(LocalDate.of(2027, 5, 10), draft.request().startDate());
    }

    @Test
    void noProviderGivesEmptyInsteadOfAnError() {
        when(llm.structuredCompletion(anyList(), eq(RouteIntentExtractor.SCHEMA_NAME), any()))
                .thenThrow(new LlmException(LlmFailureType.CONFIGURATION_ERROR, "no provider"));
        assertEquals(Optional.empty(), extractor.extract("Ереван 2, Дилижан 2"));
        assertEquals(Optional.empty(), extractor.extract("  "));
    }

    @Test
    void requestProblemsCatchBadShapes() {
        RouteRequest oneLeg = new RouteRequest(TODAY.plusDays(5), 2, 0,
                List.of(new RouteRequest.Leg("Yerevan", 2)), null, null);
        assertTrue(oneLeg.problems(TODAY).contains("legs_count"));
        RouteRequest bad = new RouteRequest(TODAY.minusDays(1), 0, -1,
                List.of(new RouteRequest.Leg("Yerevan", 9), new RouteRequest.Leg(" ", 1)), BigDecimal.ZERO,
                new RouteRequest.Preferences(null, 7.0));
        List<String> problems = bad.problems(TODAY);
        assertTrue(problems.containsAll(List.of("start_date_past", "adults_invalid", "children_invalid",
                "leg_1_nights_invalid", "leg_2_place_missing", "budget_invalid", "min_rating_invalid")), problems.toString());
    }
}
