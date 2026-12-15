package com.armastay.ai.intent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmFailureType;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SearchIntentExtractorTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);

    private final ObjectMapper mapper = new ObjectMapper();
    private LlmClient llmClient;
    private SearchIntentExtractor extractor;

    @BeforeEach
    void setUp() {
        llmClient = mock(LlmClient.class);
        Clock clock = Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE);
        CityAliasResolver aliases = new CityAliasResolver();
        CityGeoCatalog catalog = new CityGeoCatalog();
        extractor = new SearchIntentExtractor(llmClient, aliases, catalog,
                new LocationResolver(aliases, catalog), new StayDateRangeResolver(clock), clock);
    }

    private void modelAnswers(String json) throws Exception {
        when(llmClient.structuredCompletion(anyList(), anyString(), any())).thenReturn(mapper.readTree(json));
    }

    @Test
    void mapsModelJsonToCanonicalIntent() throws Exception {
        modelAnswers("""
                {"language":"RU","city":"Ереван","nearPlace":null,"eventQuery":null,"checkIn":"2026-12-10","checkOut":"2026-12-13",
                 "adults":2,"children":null,"apartmentRooms":null,"propertyKind":"hotel","roomType":"deluxe","maxPrice":200,
                 "minRating":4,"sortBy":null,"moreResults":false,"countQuestion":false}
                """);

        SearchIntent intent = extractor.extract("Делюкс в Ереване до 200 на двоих с 10 по 13 декабря").orElseThrow();

        assertEquals("Yerevan", intent.city());
        assertEquals("HOTEL", intent.propertyKind());
        assertEquals("Deluxe", intent.roomType());
        assertEquals(LocalDate.of(2026, 12, 10), intent.checkIn());
        assertEquals(LocalDate.of(2026, 12, 13), intent.checkOut());
        assertEquals(2, intent.adults());
        assertEquals(200.0, intent.maxPrice());
        assertTrue(intent.hasSearchFilters());
        assertTrue(intent.corrections().isEmpty());
    }

    @Test
    void villagesRegionsAndArmenianNamesGoThroughTheProjectResolvers() throws Exception {
        modelAnswers("{\"language\":\"HY\",\"city\":\"Սյունիք\",\"nearPlace\":\"Мармашен\",\"moreResults\":false,\"countQuestion\":false}");

        SearchIntent intent = extractor.extract("Սյունիքում, Մարմաշենի մոտ").orElseThrow();

        assertNull(intent.city());
        assertEquals("Syunik", intent.marz());
        assertEquals("Marmashen", intent.nearPlace());
        assertEquals("HY", intent.language());
    }

    @Test
    void pastOrBackwardsDatesAreDroppedAndMarked() throws Exception {
        modelAnswers("{\"city\":\"Gyumri\",\"checkIn\":\"2026-10-01\",\"checkOut\":\"2026-10-03\",\"moreResults\":false,\"countQuestion\":false}");
        SearchIntent past = extractor.extract("Gyumri 1-3 October").orElseThrow();
        assertNull(past.checkIn());
        assertNull(past.checkOut());
        assertTrue(past.corrections().contains("invalid_dates"));

        modelAnswers("{\"city\":\"Gyumri\",\"checkIn\":\"2026-12-05\",\"checkOut\":\"2026-12-05\",\"moreResults\":false,\"countQuestion\":false}");
        assertNull(extractor.extract("Gyumri").orElseThrow().checkIn());
    }

    @Test
    void relativeDatesTheModelMissedComeFromTheRuleResolver() throws Exception {
        modelAnswers("{\"city\":\"Dilijan\",\"checkIn\":null,\"checkOut\":null,\"moreResults\":false,\"countQuestion\":false}");

        SearchIntent intent = extractor.extract("дом в Дилижане с 20 по 22 декабря").orElseThrow();

        assertEquals(LocalDate.of(2026, 12, 20), intent.checkIn());
        assertTrue(intent.corrections().contains("dates_from_rules"));
    }

    @Test
    void invalidOutputOrUnavailableProviderGivesEmptySoTheRegexPathRuns() {
        when(llmClient.structuredCompletion(anyList(), anyString(), any()))
                .thenThrow(new LlmException(LlmFailureType.INVALID_STRUCTURED_OUTPUT, "bad json"))
                .thenThrow(new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "down"));

        assertTrue(extractor.extract("Найди отель в Ереване").isEmpty());
        assertTrue(extractor.extract("Найди отель в Ереване").isEmpty());
    }

    @Test
    void greetingHasNoSearchFilters() throws Exception {
        modelAnswers("{\"language\":\"EN\",\"moreResults\":false,\"countQuestion\":false}");

        SearchIntent intent = extractor.extract("hello!").orElseThrow();

        assertFalse(intent.hasSearchFilters());
    }

    @Test
    void promptCarriesTodayAndTheSchemaIsStrict() {
        assertTrue(extractor.systemPrompt().contains("2026-11-11"));
        assertFalse(SearchIntentExtractor.SCHEMA.path("additionalProperties").asBoolean(true));
        assertEquals(20, SearchIntentExtractor.SCHEMA.path("required").size());
    }
}
