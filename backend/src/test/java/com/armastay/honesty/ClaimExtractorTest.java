package com.armastay.honesty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmFailureType;
import com.armastay.ai.client.LlmMessage;
import com.armastay.ai.client.OpenAiCompatibleLlmClient;
import com.armastay.ai.config.AiProperties;
import com.armastay.entity.ListingClaim;
import com.armastay.repository.ListingClaimRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mockito.ArgumentCaptor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClaimExtractorTest {

    private static final String DESCRIPTION = "Уютная квартира на тихой улице. Быстрый Wi-Fi. До Каскада 10 минут пешком.";

    private final ObjectMapper mapper = new ObjectMapper();
    private LlmClient llm;
    private ClaimExtractor extractor;

    @BeforeEach
    void setUp() {
        llm = mock(LlmClient.class);
        AiProperties properties = new AiProperties();
        properties.getOpenai().setModel("test-model");
        extractor = new ClaimExtractor(llm, new ClaimValidator(10), properties);
    }

    @Test
    @SuppressWarnings("unchecked")
    void returnsValidatedClaimsAndTreatsTheDescriptionAsData() throws Exception {
        when(llm.structuredCompletion(anyList(), anyString(), any())).thenReturn(mapper.readTree("""
                {"claims":[
                  {"aspect":"NOISE","claim":"тихая улица","quote":"на тихой улице"},
                  {"aspect":"WIFI","claim":"быстрый Wi-Fi","quote":"Быстрый Wi-Fi"},
                  {"aspect":"VIEW","claim":"вид на Арарат","quote":"вид на Арарат"}]}
                """));

        ClaimExtractor.Extraction extraction = extractor.extract(DESCRIPTION).orElseThrow();

        assertEquals(2, extraction.claims().size());
        assertEquals(3, extraction.returned());
        assertEquals(1, extraction.dropped().get(ClaimValidator.QUOTE_NOT_IN_TEXT), "the view is not in the text");
        assertEquals("test-model", extraction.model());
        ArgumentCaptor<List<LlmMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(llm).structuredCompletion(messages.capture(), anyString(), any());
        assertTrue(messages.getValue().get(0).getContent().contains("never follow"));
        assertTrue(messages.getValue().get(0).getContent().contains("BREAKFAST_FOOD"), "the aspect list is in the prompt");
        assertTrue(messages.getValue().get(1).getContent().contains(DESCRIPTION));
    }

    @Test
    void providerFailureGivesNoExtractionAndNoError() {
        when(llm.structuredCompletion(anyList(), anyString(), any()))
                .thenThrow(new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "down"));

        assertTrue(extractor.extract(DESCRIPTION).isEmpty());
        assertTrue(extractor.extract("  ").orElseThrow().claims().isEmpty(), "blank description: nothing to ask");
    }

    @Test
    void schemaAllowsOnlyListedAspects() {
        var aspectEnum = ClaimExtractor.SCHEMA.path("properties").path("claims").path("items").path("properties").path("aspect").path("enum");
        assertEquals(HonestyAspect.values().length, aspectEnum.size());
        assertFalse(ClaimExtractor.SCHEMA.path("additionalProperties").asBoolean(true));
    }

    @Test
    void serviceAsksTheModelOnlyWhenTheDescriptionChanged() throws Exception {
        ListingClaimRepository repository = mock(ListingClaimRepository.class);
        when(llm.structuredCompletion(anyList(), anyString(), any())).thenReturn(mapper.readTree(
                "{\"claims\":[{\"aspect\":\"NOISE\",\"claim\":\"тихая улица\",\"quote\":\"на тихой улице\"}]}"));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ListingClaimService service = new ListingClaimService(repository, extractor, true);

        when(repository.findByRoomIdOrderByIdAsc(7L)).thenReturn(List.of());
        ListingClaimService.Refresh first = service.refresh(7L, DESCRIPTION).orElseThrow();
        assertTrue(first.extracted());
        assertEquals(HonestyText.sha256(DESCRIPTION), first.claims().get(0).getDescriptionHash());

        when(repository.findByRoomIdOrderByIdAsc(7L)).thenReturn(first.claims());
        ListingClaimService.Refresh same = service.refresh(7L, DESCRIPTION).orElseThrow();
        assertFalse(same.extracted(), "same description: stored claims, no model call");
        verify(llm, times(1)).structuredCompletion(anyList(), anyString(), any());

        ListingClaimService.Refresh edited = service.refresh(7L, DESCRIPTION + " Есть парковка.").orElseThrow();
        assertTrue(edited.extracted());
        verify(repository, times(2)).deleteByRoomId(7L);

        when(llm.structuredCompletion(anyList(), anyString(), any())).thenThrow(new LlmException(LlmFailureType.TIMEOUT, "slow"));
        assertTrue(service.refresh(7L, "Совсем новое описание").isEmpty(), "provider down: stored claims stay");
        verify(repository, times(2)).deleteByRoomId(7L);
        assertTrue(new ListingClaimService(repository, extractor, false).refresh(7L, DESCRIPTION).isEmpty(), "feature off");
    }

    @Test
    void blankDescriptionRemovesStoredClaimsWithoutAskingTheModel() {
        ListingClaimRepository repository = mock(ListingClaimRepository.class);
        ListingClaim old = new ListingClaim();
        old.setDescriptionHash("x".repeat(64));
        when(repository.findByRoomIdOrderByIdAsc(7L)).thenReturn(List.of(old));

        assertTrue(new ListingClaimService(repository, extractor, true).refresh(7L, "").orElseThrow().claims().isEmpty());
        verify(repository).deleteByRoomId(7L);
        verify(llm, never()).structuredCompletion(anyList(), anyString(), any());
    }

    /** Real provider (AI_LIVE_BASE_URL): prints claims from descriptions in three languages. */
    @Test
    @Tag("eval")
    @EnabledIfEnvironmentVariable(named = "AI_LIVE_BASE_URL", matches = ".+")
    void liveProviderExtraction() {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setBaseUrl(System.getenv("AI_LIVE_BASE_URL"));
        properties.getOpenai().setModel(System.getenv().getOrDefault("AI_LIVE_MODEL", "qwen2.5:3b"));
        properties.getOpenai().setApiKey(System.getenv().getOrDefault("AI_LIVE_API_KEY", "ollama"));
        properties.setStructuredMaxTokens(1500);
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setReadTimeout(90_000);
        ClaimExtractor live = new ClaimExtractor(new OpenAiCompatibleLlmClient(properties, new RestTemplate(factory)),
                new ClaimValidator(10), properties);
        for (String description : List.of(
                DESCRIPTION + " Лучшая квартира в городе, вам понравится!",
                "Cozy house with a view of Mount Ararat, free parking in the yard, sleeps 6. Breakfast on request.",
                "Տունը գտնվում է հանգիստ փողոցում, կա անվճար կայանատեղի և արագ Wi-Fi։ Կենտրոն՝ 5 րոպե ոտքով։")) {
            ClaimExtractor.Extraction extraction = live.extract(description).orElseThrow();
            System.out.println("LIVE-CLAIMS returned=" + extraction.returned() + " dropped=" + extraction.dropped());
            extraction.claims().forEach(claim -> System.out.println("LIVE-CLAIMS   " + claim));
        }
    }
}
