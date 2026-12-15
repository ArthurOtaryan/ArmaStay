package com.armastay.ai.intent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmToolDefinition;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.tools.AiToolExecutor;
import com.armastay.ai.tools.AiToolSchemaProvider;
import com.armastay.ai.tools.AiToolValidationException;
import com.armastay.ai.tools.DirectSearchFastPath;
import com.armastay.ai.tools.RoomSearchCriteriaMapper;
import com.armastay.amenities.AmenityCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** AMN-5: one amenity dictionary for the fast path, the intent JSON schema, the tool schemas and the tool mapper. */
class AmenityChatTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    private final ObjectMapper mapper = new ObjectMapper();
    private LlmClient llmClient;
    private SearchIntentExtractor extractor;

    @BeforeEach
    void setUp() {
        llmClient = mock(LlmClient.class);
        Clock clock = Clock.fixed(LocalDate.of(2026, 11, 11).atStartOfDay(ZONE).toInstant(), ZONE);
        CityAliasResolver aliases = new CityAliasResolver();
        CityGeoCatalog places = new CityGeoCatalog();
        extractor = new SearchIntentExtractor(llmClient, aliases, places,
                new LocationResolver(aliases, places), new StayDateRangeResolver(clock), clock);
    }

    @Test
    void theIntentSchemaListsExactlyTheCatalogCodes() {
        JsonNode amenities = SearchIntentExtractor.SCHEMA.path("properties").path("amenities");
        List<String> codes = new ArrayList<>();
        amenities.path("items").path("enum").forEach(code -> codes.add(code.asText()));
        assertEquals(AmenityCatalog.shared().codes(), codes);
        assertTrue(extractor.systemPrompt().contains("AIR_CONDITIONING = Air conditioning"));
    }

    @Test
    void bothSearchToolsCarryTheSameAmenityEnum() {
        List<LlmToolDefinition> tools = new AiToolSchemaProvider().getCompactToolDefinitions();
        for (String name : List.of(AiToolNames.SEARCH_ROOMS, AiToolNames.SEARCH_AVAILABLE_ROOMS)) {
            JsonNode parameters = mapper.valueToTree(tools.stream()
                    .filter(tool -> name.equals(tool.getFunction().getName())).findFirst().orElseThrow()
                    .getFunction().getParameters());
            List<String> codes = new ArrayList<>();
            parameters.path("properties").path("amenities").path("items").path("enum").forEach(code -> codes.add(code.asText()));
            assertEquals(AmenityCatalog.shared().codes(), codes, name);
        }
    }

    @Test
    void modelCodesAreCheckedAndTheDictionaryFillsWhatTheModelMissed() throws Exception {
        when(llmClient.structuredCompletion(anyList(), anyString(), any())).thenReturn(mapper.readTree("""
                {"language":"RU","city":"Ереван","amenities":["AIR_CONDITIONING","JACUZZI_ON_THE_ROOF"]}
                """));

        SearchIntent intent = extractor.extract("квартира в Ереване с кондиционером и парковкой").orElseThrow();

        assertEquals(List.of("AIR_CONDITIONING", "PARKING"), intent.amenities());
        assertTrue(intent.corrections().contains("unknown_amenity"));
        assertTrue(intent.corrections().contains("amenities_from_rules"));
    }

    @Test
    void amenitiesAloneAreASearchAndNegationRemovesAModelGuess() throws Exception {
        when(llmClient.structuredCompletion(anyList(), anyString(), any())).thenReturn(mapper.readTree("""
                {"language":"RU","amenities":["PARKING","WIFI"]}
                """));

        SearchIntent intent = extractor.extract("с Wi-Fi, парковка не нужна").orElseThrow();

        assertEquals(List.of("WIFI"), intent.amenities());
        assertTrue(intent.hasSearchFilters());
    }

    @Test
    void mapperTakesListsOrCommaTextAndRejectsUnknownCodes() {
        RoomSearchCriteriaMapper criteriaMapper = new RoomSearchCriteriaMapper();
        ReflectionTestUtils.setField(criteriaMapper, "aiProperties", new AiProperties());
        assertEquals(List.of("WIFI", "PARKING"),
                criteriaMapper.fromArguments(Map.of("city", "Yerevan", "amenities", List.of("wifi", "PARKING"))).getAmenities());
        assertEquals(List.of("KITCHEN"), criteriaMapper.fromArguments(Map.of("amenities", "KITCHEN")).getAmenities());
        assertNull(criteriaMapper.fromArguments(Map.of("city", "Yerevan")).getAmenities());
        assertThrows(AiToolValidationException.class, () -> criteriaMapper.fromArguments(Map.of("amenities", List.of("POOL_ON_MARS"))));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "квартира в Ереване с кондиционером и парковкой | AIR_CONDITIONING | PARKING | С удобствами: Кондиционер, Парковка.",
            "Երևանում բնակարան կայանատեղիով | PARKING | | Հարմարություններով՝ Կայանատեղի։",
            "house in Dilijan with wifi | WIFI | | With amenities: Wi-Fi."
    })
    void theFastPathSendsAmenitiesAndSaysThem(String text, String first, String second, String line) {
        AiToolExecutor executor = mock(AiToolExecutor.class);
        when(executor.executeAsJson(eq(AiToolNames.SEARCH_ROOMS), anyString())).thenReturn("""
                {"success":true,"data":{"rooms":[{"id":7,"hotelName":"Cool House","roomPrice":80,"pagePath":"/room-details-book/7"}]}}
                """);
        Clock clock = Clock.fixed(LocalDate.of(2026, 11, 11).atStartOfDay(ZONE).toInstant(), ZONE);
        DirectSearchFastPath fastPath = new DirectSearchFastPath(new CityAliasResolver(), new StayDateRangeResolver(clock), executor, mapper);

        Optional<DirectSearchFastPath.FastSearchAnswer> answer = fastPath.trySearch(text);

        assertTrue(answer.isPresent());
        String expected = second == null ? "\"amenities\":[\"" + first + "\"]" : "\"amenities\":[\"" + first + "\",\"" + second + "\"]";
        verify(executor).executeAsJson(eq(AiToolNames.SEARCH_ROOMS), contains(expected));
        assertTrue(answer.get().reply().startsWith(line), answer.get().reply());
    }
}
