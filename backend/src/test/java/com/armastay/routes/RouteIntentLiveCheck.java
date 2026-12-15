package com.armastay.routes;

import com.armastay.ai.client.OpenAiCompatibleLlmClient;
import com.armastay.ai.config.AiProperties;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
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
 * Talks to a real provider, so it runs only when asked: AI_LIVE_BASE_URL, AI_LIVE_MODEL and AI_LIVE_API_KEY set
 * (e.g. Groq or local Ollama). Prints each parsed route, its questions and the latency; fails if fewer than half of
 * the trip descriptions give a route with at least two known towns.
 */
@Tag("eval")
@EnabledIfEnvironmentVariable(named = "AI_LIVE_BASE_URL", matches = ".+")
class RouteIntentLiveCheck {

    private static final List<String> MESSAGES = List.of(
            "5 дней с 10 мая: Ереван 2 ночи, потом Дилижан 2, потом Севан, нас трое, до 500$",
            "5 օր մայիսի 10-ից՝ Երևան 2 գիշեր, Դիլիջան 2, Սևան 1, 3 հոգի, մինչև 500$",
            "From June 3: Gyumri 2 nights, then Dilijan 3 nights, two adults, under $600",
            "неделя по Армении с 1 июля: Горис 2, Джермук 2, Ереван 3, вдвоём",
            "Երևան 3 գիշեր, հետո Գյումրի 2, հուլիսի 5-ից, 2 հոգի",
            "Tsaghkadzor then Sevan, 4 nights in total, family of four"
    );

    @Test
    void parsesRoutesFromTheLiveProvider() {
        AiProperties properties = new AiProperties();
        properties.getOpenai().setBaseUrl(System.getenv("AI_LIVE_BASE_URL"));
        properties.getOpenai().setModel(System.getenv().getOrDefault("AI_LIVE_MODEL", "qwen2.5:3b"));
        properties.getOpenai().setApiKey(System.getenv().getOrDefault("AI_LIVE_API_KEY", "ollama"));
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(60_000);
        CityAliasResolver aliases = new CityAliasResolver();
        CityGeoCatalog catalog = new CityGeoCatalog();
        RouteIntentExtractor extractor = new RouteIntentExtractor(
                new OpenAiCompatibleLlmClient(properties, new RestTemplate(factory)),
                aliases, catalog, new LocationResolver(aliases, catalog), Clock.systemDefaultZone());

        int routes = 0;
        for (String message : MESSAGES) {
            long startedAt = System.currentTimeMillis();
            Optional<RouteIntentExtractor.RouteDraft> draft = extractor.extract(message);
            long ms = System.currentTimeMillis() - startedAt;
            boolean usable = draft.isPresent()
                    && draft.get().request().legs().stream().filter(leg -> leg.place() != null).count() >= 2;
            routes += usable ? 1 : 0;
            System.out.printf("LIVE %s | %d ms | %s | %s%n", properties.getOpenai().getModel(), ms, message,
                    draft.map(d -> d.request() + " questions=" + d.questions()).orElse("<no route: fill the form>"));
        }
        assertTrue(routes >= MESSAGES.size() / 2, "too few routes from the live provider");
    }
}
