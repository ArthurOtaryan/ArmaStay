package com.armastay.events;

import com.armastay.ai.client.OpenAiCompatibleLlmClient;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.entity.Event;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;

/**
 * Live run of the whole extraction (real provider, real tkt.am page). Off unless AI_LIVE_BASE_URL is set;
 * EVENTS_LIVE_URL picks the page (default: the tkt.am concert listing's first event is not guessed, a URL is required).
 */
@Tag("eval")
@EnabledIfEnvironmentVariable(named = "AI_LIVE_BASE_URL", matches = ".+")
class EventExtractionLiveCheck {

    @Test
    void extractsEventsFromAPastedAnnouncementAndALivePage() throws Exception {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setBaseUrl(System.getenv("AI_LIVE_BASE_URL"));
        properties.getOpenai().setModel(System.getenv().getOrDefault("AI_LIVE_MODEL", "qwen2.5:3b"));
        properties.getOpenai().setApiKey(System.getenv().getOrDefault("AI_LIVE_API_KEY", "ollama"));
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(90_000);
        CityGeoCatalog cities = new CityGeoCatalog();
        EventExtractor extractor = new EventExtractor(
                new OpenAiCompatibleLlmClient(properties, new RestTemplate(factory)),
                new EventValidator(new CityAliasResolver(), cities), new VenueCatalog(cities), Clock.systemDefaultZone());

        print("pasted", extractor.extract("""
                Ереванский джазовый фестиваль пройдёт 12–14 декабря 2026 года в Концертном зале им. Арама Хачатуряна.
                Ожидаются музыканты из Франции и США. А 20 декабря в Гюмри на площади Вардананц — новогодняя ярмарка.
                """, null, "manual"));

        String url = System.getenv("EVENTS_LIVE_URL");
        if (url != null && !url.isBlank()) {
            PageFetcher fetcher = new PageFetcher("ArmaStay-EventCollector/1.0 (university thesis project)", 15_000);
            print(url, extractor.extract(PageFetcher.text(fetcher.document(url)), url, "tkt.am"));
        }
    }

    private static void print(String source, EventExtractor.Report report) {
        System.out.printf("LIVE-EVENTS %s: returned %d, dropped %s%n", source, report.extracted(), report.rejected());
        for (Event event : report.events()) {
            System.out.printf("LIVE-EVENTS   %s | %s..%s | %s | %s (approx=%s) | pop %d %s | %s | excerpt: %s%n",
                    event.getTitle(), event.getStartsOn(), event.getEndsOn(), event.getCity(), event.getVenueName(),
                    event.isVenueApproximate(), event.getPopularity(), event.getAudienceScope(), event.getPopularityReason(),
                    event.getSourceExcerpt().substring(0, Math.min(90, event.getSourceExcerpt().length())));
        }
    }
}
