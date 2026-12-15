package com.armastay.ai.intent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.tools.AiToolSchemaProvider;
import com.armastay.ai.tools.AiToolValidationException;
import com.armastay.ai.tools.RoomSearchCriteriaMapper;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.honesty.HonestyAspect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** CON-2: the model fills the new fields, the code checks them; off switch; tool schemas and mapper. */
class ConciergeIntentTest {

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

    private SearchIntent read(String text, String json) throws Exception {
        when(llmClient.structuredCompletion(anyList(), anyString(), any())).thenReturn(mapper.readTree(json));
        return extractor.extract(text).orElseThrow();
    }

    @Test
    void theWholeArmenianRequest() throws Exception {
        SearchIntent intent = read(
                "Նոյեմբերի 28-ին Երևանում համերգի եմ գնում։ Գտիր հանգիստ բնակարան մոտակայքում, որ չգերավճարեմ, և պաշտպանությամբ, եթե համերգը չեղարկվի։",
                "{\"language\":\"HY\",\"city\":\"Yerevan\",\"eventQuery\":\"համերգ\",\"checkIn\":\"2026-11-28\"}");

        assertEquals(List.of(HonestyAspect.NOISE), intent.confirmedAspects(), "the dictionary fills what the model missed");
        assertTrue(intent.fairPriceOnly());
        assertTrue(intent.eventProtection());
        assertEquals(LocalDate.of(2026, 11, 29), intent.checkOut(), "the day of the event is one night");
        assertTrue(intent.corrections().containsAll(List.of("aspects_from_rules", "event_day")));
    }

    @Test
    void modelValuesAreChecked() throws Exception {
        SearchIntent intent = read("квартира в Ереване с парковкой, тишина не важна",
                "{\"language\":\"RU\",\"city\":\"Yerevan\",\"amenities\":[\"PARKING\"],"
                        + "\"confirmedAspects\":[\"PARKING\",\"NOISE\",\"JACUZZI\"]}");

        assertEquals(List.of("PARKING"), intent.amenities(), "a plain amenity stays a tick filter");
        assertTrue(intent.confirmedAspects().isEmpty());
        assertTrue(intent.corrections().containsAll(List.of("aspect_is_amenity", "unknown_aspect", "negated_aspect")));
        assertFalse(intent.fairPriceOnly());
    }

    @Test
    void theWordsDecideBetweenATownAndItsSurroundings() throws Exception {
        String near = "{\"language\":\"RU\",\"nearPlace\":\"Sevan\",\"propertyKind\":\"HOUSE\"}";
        for (String text : List.of("Дом в Севане до 60 долларов", "Find a house in Sevan", "Տուն Սևանում")) {
            SearchIntent intent = read(text, near);
            assertEquals("Sevan", intent.city(), text);
            assertNull(intent.nearPlace(), text);
            assertTrue(intent.corrections().contains("near_to_city"), text);
        }
        for (String text : List.of("Дом рядом с Севаном", "домик у Севана", "дом недалеко от Севана", "a house near Sevan",
                "a house by Sevan", "Սևանի մոտ տուն")) {
            SearchIntent intent = read(text, near);
            assertEquals("Sevan", intent.nearPlace(), text);
            assertNull(intent.city(), text);
        }
    }

    @Test
    void nearbyInRussianIsNotAHouse() {
        com.armastay.ai.tools.DirectSearchFastPath rules = new com.armastay.ai.tools.DirectSearchFastPath(
                new CityAliasResolver(), new StayDateRangeResolver(Clock.systemUTC()),
                mock(com.armastay.ai.tools.AiToolExecutor.class), mapper);
        assertNull(rules.filterArguments("найди тихое жильё рядом").get("propertyKind"), "ря-дом is not дом");
        assertEquals("HOUSE", rules.filterArguments("найди дом рядом").get("propertyKind"));
        assertEquals("HOUSE", rules.filterArguments("нужен домик").get("propertyKind"));
    }

    @Test
    void aWishAloneIsASearchFilter() throws Exception {
        assertTrue(read("хочу тихое жильё", "{\"language\":\"RU\"}").hasSearchFilters());
    }

    @Test
    void switchedOffNothingNewIsRead() throws Exception {
        ReflectionTestUtils.setField(extractor, "conciergeEnabled", false);
        SearchIntent intent = read("тихая квартира в Ереване, не переплатить, с защитой",
                "{\"language\":\"RU\",\"city\":\"Yerevan\",\"confirmedAspects\":[\"NOISE\"],\"fairPriceOnly\":true}");
        assertTrue(intent.confirmedAspects().isEmpty());
        assertFalse(intent.fairPriceOnly());
        assertFalse(intent.eventProtection());
    }

    @Test
    void theFairPriceWishIsDroppedWhenTheTrafficLightIsOff() throws Exception {
        ReflectionTestUtils.setField(extractor, "fairPriceEnabled", false);
        assertFalse(read("в Ереване, не переплатить", "{\"language\":\"RU\",\"city\":\"Yerevan\"}").fairPriceOnly());
    }

    @Test
    void bothSearchToolsCarryTheAspectListAndTheSwitches() {
        List<String> expected = Arrays.stream(HonestyAspect.values()).map(Enum::name).toList();
        AiToolSchemaProvider provider = new AiToolSchemaProvider();
        for (String name : List.of(AiToolNames.SEARCH_ROOMS, AiToolNames.SEARCH_AVAILABLE_ROOMS)) {
            JsonNode properties = mapper.valueToTree(provider.getCompactToolDefinitions().stream()
                    .filter(tool -> name.equals(tool.getFunction().getName())).findFirst().orElseThrow()
                    .getFunction().getParameters()).path("properties");
            List<String> codes = new ArrayList<>();
            properties.path("confirmedAspects").path("items").path("enum").forEach(code -> codes.add(code.asText()));
            assertEquals(expected, codes, name);
            assertTrue(properties.has("fairPriceOnly") && properties.has("eventProtection"), name);
        }
    }

    @Test
    void mapperReadsTheNewArgumentsAndRefusesUnknownAspects() {
        RoomSearchCriteriaMapper criteriaMapper = new RoomSearchCriteriaMapper();
        ReflectionTestUtils.setField(criteriaMapper, "aiProperties", new AiProperties());
        RoomSearchCriteria criteria = criteriaMapper.fromArguments(Map.of(
                "confirmedAspects", List.of("noise"), "fairPriceOnly", true, "eventProtection", true));
        assertEquals(List.of(HonestyAspect.NOISE), criteria.getConfirmedAspects());
        assertTrue(criteria.isFairPriceOnly());
        assertEquals(Boolean.TRUE, criteria.getEventProtection());
        assertTrue(criteria.isExcludeContradicted(), "on by default in the chat");
        assertNull(criteriaMapper.fromArguments(Map.of()).getEventProtection(), "no filter, not \"without protection\"");
        assertThrows(AiToolValidationException.class, () -> criteriaMapper.fromArguments(Map.of("confirmedAspects", "POOL")));
    }
}
