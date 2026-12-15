package com.armastay.honesty;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmFailureType;
import com.armastay.ai.config.AiProperties;
import com.armastay.dto.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HonestyPreviewServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 24);
    private final ObjectMapper mapper = new ObjectMapper();
    private LlmClient llm;
    private HonestyPreviewService service;

    @BeforeEach
    void setUp() {
        llm = mock(LlmClient.class);
        AiProperties properties = new AiProperties();
        properties.getOpenai().setModel("test-model");
        ZoneId zone = ZoneId.of("Asia/Yerevan");
        service = new HonestyPreviewService(new ClaimExtractor(llm, new ClaimValidator(10), properties),
                new ReviewAspectTagger(llm, new MentionValidator(), properties),
                new HonestyAggregator(new HonestyProperties()), Clock.fixed(TODAY.atStartOfDay(zone).toInstant(), zone));
    }

    @Test
    @SuppressWarnings("unchecked")
    void runsThePipelineOnPastedTextAndReportsCallsAndDrops() throws Exception {
        when(llm.structuredCompletion(anyList(), eq(ClaimExtractor.SCHEMA_NAME), any())).thenReturn(mapper.readTree(
                "{\"claims\":[{\"aspect\":\"NOISE\",\"claim\":\"тихая улица\",\"quote\":\"на тихой улице\"}]}"));
        when(llm.structuredCompletion(anyList(), eq(ReviewAspectTagger.SCHEMA_NAME), any())).thenReturn(
                mapper.readTree("{\"mentions\":[{\"aspect\":\"NOISE\",\"stance\":\"CONTRADICTS\",\"quote\":\"шумно ночью\"}]}"),
                mapper.readTree("{\"mentions\":[{\"aspect\":\"NOISE\",\"stance\":\"CONTRADICTS\",\"quote\":\"бар под окнами\"}]}"),
                mapper.readTree("{\"mentions\":[{\"aspect\":\"NOISE\",\"stance\":\"SUPPORTS\",\"quote\":\"придумано\"}]}"));

        Response response = service.preview("Квартира на тихой улице.", List.of(
                new HonestyPreviewService.PreviewReview(2, "Было шумно ночью.", TODAY.minusDays(3)),
                new HonestyPreviewService.PreviewReview(1, "Бар под окнами до утра.", null),
                new HonestyPreviewService.PreviewReview(5, "Всё хорошо.", null),
                new HonestyPreviewService.PreviewReview(4, "  ", null)), "ru");

        assertEquals(200, response.getStatusCode());
        Map<String, Object> data = (Map<String, Object>) response.getData();
        Map<String, Object> claim = ((List<Map<String, Object>>) data.get("claims")).get(0);
        assertEquals("CONTRADICTED", claim.get("status"));
        assertEquals("В описании: «на тихой улице». 2 из 2 гостей пишут иначе.", claim.get("guestText"));
        Map<String, Object> stats = (Map<String, Object>) data.get("stats");
        assertEquals(4, stats.get("llmCalls"), "1 description + 3 non-empty reviews");
        assertEquals(Map.of(MentionValidator.QUOTE_NOT_IN_TEXT, 1), stats.get("mentionsDropped"));
    }

    @Test
    void withoutAProviderTheAnswerIs503NotAnError() {
        when(llm.structuredCompletion(anyList(), any(), any())).thenThrow(new LlmException(LlmFailureType.SERVICE_UNAVAILABLE, "down"));

        assertEquals(503, service.preview("Тихая улица", List.of(), "ru").getStatusCode());
    }

    @Test
    void inputLimits() {
        assertEquals(400, service.preview(" ", List.of(), "en").getStatusCode());
        assertEquals(400, service.preview("x".repeat(6001), List.of(), "en").getStatusCode());
        assertEquals(400, service.preview("ok", Collections.nCopies(31, new HonestyPreviewService.PreviewReview(3, "t", null)), "en").getStatusCode());
        verify(llm, never()).structuredCompletion(anyList(), any(), any());
    }
}
