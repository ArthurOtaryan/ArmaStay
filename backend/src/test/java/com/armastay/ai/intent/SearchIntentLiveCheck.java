package com.armastay.ai.intent;

import com.armastay.ai.client.OpenAiCompatibleLlmClient;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.StayDateRangeResolver;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Talks to a real provider, so it runs only when asked:
 * AI_LIVE_BASE_URL, AI_LIVE_MODEL and AI_LIVE_API_KEY set (e.g. Groq or local Ollama).
 * Prints each extracted intent and its latency; fails if fewer than half of the messages give an intent.
 */
@Tag("eval")
@EnabledIfEnvironmentVariable(named = "AI_LIVE_BASE_URL", matches = ".+")
class SearchIntentLiveCheck {

    private static final List<String> MESSAGES = List.of(
            "Найди Deluxe в Ереване до 200 с хорошим рейтингом",
            "Найди дом рядом с Севаном на двоих",
            "Find a house in Dilijan from 20 to 23 December",
            "Գյումրիում հյուրանոց 2 հոգու համար",
            "хочу домик в гюмриии до 80 баксов",
            "еду на концерт Меладзе, найди отель рядом",
            "привет, как дела?"
    );

    @Test
    void extractsIntentsFromTheLiveProvider() {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setBaseUrl(System.getenv("AI_LIVE_BASE_URL"));
        properties.getOpenai().setModel(System.getenv().getOrDefault("AI_LIVE_MODEL", "qwen2.5:3b"));
        properties.getOpenai().setApiKey(System.getenv().getOrDefault("AI_LIVE_API_KEY", "ollama"));
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(60_000);
        Clock clock = Clock.systemDefaultZone();
        CityAliasResolver aliases = new CityAliasResolver();
        CityGeoCatalog catalog = new CityGeoCatalog();
        SearchIntentExtractor extractor = new SearchIntentExtractor(
                new OpenAiCompatibleLlmClient(properties, new RestTemplate(factory)),
                aliases, catalog, new LocationResolver(aliases, catalog), new StayDateRangeResolver(clock), clock);

        int extracted = 0;
        for (String message : MESSAGES) {
            long startedAt = System.currentTimeMillis();
            Optional<SearchIntent> intent = extractor.extract(message);
            long ms = System.currentTimeMillis() - startedAt;
            extracted += intent.isPresent() ? 1 : 0;
            System.out.printf("LIVE %s | %d ms | %s | %s%n", properties.getOpenai().getModel(), ms, message,
                    intent.map(Object::toString).orElse("<no intent: fallback>"));
        }
        assertTrue(extracted >= MESSAGES.size() / 2, "too few intents from the live provider");
    }
}
