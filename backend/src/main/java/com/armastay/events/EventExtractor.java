package com.armastay.events;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmMessage;
import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventCategory;
import com.armastay.entity.EventStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Page text → events. The LLM reads the facts and judges popularity (with a reason);
 * {@link EventValidator} drops anything whose date is not in the text, whose city is unknown
 * or which is over. Results are unsaved PENDING_REVIEW entities: an admin decides.
 */
@Component
public class EventExtractor {

    public static final String SCHEMA_NAME = "events";
    private static final Logger log = LoggerFactory.getLogger(EventExtractor.class);
    private static final int MAX_TEXT_CHARS = 8000;

    static final JsonNode SCHEMA = readSchema();

    /** What one page gave: accepted events, how many the model returned, drop counts by reason, and the raw model output. */
    public record Report(List<Event> events, int extracted, Map<String, Integer> rejected, List<ExtractedEvent> candidates) {
    }

    private final LlmClient llmClient;
    private final EventValidator validator;
    private final VenueCatalog venueCatalog;
    private final Clock clock;

    public EventExtractor(LlmClient llmClient, EventValidator validator, VenueCatalog venueCatalog, Clock clock) {
        this.llmClient = llmClient;
        this.validator = validator;
        this.venueCatalog = venueCatalog;
        this.clock = clock;
    }

    /** Throws LlmException when the provider fails; callers decide whether that is an error or a skip. */
    public Report extract(String text, String sourceUrl, String sourceName) {
        if (text == null || text.isBlank()) {
            return new Report(List.of(), 0, Map.of(), List.of());
        }
        String pageText = text.length() > MAX_TEXT_CHARS ? text.substring(0, MAX_TEXT_CHARS) : text;
        JsonNode json = llmClient.structuredCompletion(
                List.of(LlmMessage.system(systemPrompt()), LlmMessage.user(pageText)), SCHEMA_NAME, SCHEMA);
        List<ExtractedEvent> candidates = read(json);
        return validate(candidates, pageText, sourceUrl, sourceName);
    }

    Report validate(List<ExtractedEvent> candidates, String pageText, String sourceUrl, String sourceName) {
        LocalDate today = LocalDate.now(clock);
        List<Event> events = new ArrayList<>();
        Map<String, Integer> rejected = new LinkedHashMap<>();
        for (ExtractedEvent candidate : candidates) {
            EventValidator.Result result = validator.validate(candidate, pageText, today);
            if (!result.accepted()) {
                rejected.merge(result.rejectReason(), 1, Integer::sum);
                continue;
            }
            events.add(toEntity(result, sourceUrl, sourceName));
        }
        log.info("Event extraction from {}: {} returned, {} accepted, dropped {}", sourceName, candidates.size(), events.size(), rejected);
        return new Report(events, candidates.size(), rejected, List.copyOf(candidates));
    }

    private Event toEntity(EventValidator.Result result, String sourceUrl, String sourceName) {
        ExtractedEvent candidate = result.event();
        Event event = new Event();
        event.setTitle(candidate.title().trim());
        event.setTitleNormalized(normalizeTitle(candidate.title()));
        event.setCategory(enumOr(EventCategory.class, candidate.category(), EventCategory.OTHER));
        event.setStartsOn(candidate.startsOn());
        event.setEndsOn(result.endsOn());
        event.setCity(result.city());
        venueCatalog.locate(candidate.venueName(), result.city()).ifPresent(location -> {
            event.setVenueName(location.venueName());
            event.setLatitude(location.latitude());
            event.setLongitude(location.longitude());
            event.setVenueApproximate(location.approximate());
        });
        if (event.getVenueName() == null) {
            event.setVenueName(candidate.venueName());
        }
        event.setExpectedAttendance(candidate.expectedAttendance() != null && candidate.expectedAttendance() > 0
                ? candidate.expectedAttendance() : null);
        event.setAudienceScope(enumOr(AudienceScope.class, candidate.audienceScope(), AudienceScope.LOCAL));
        event.setPopularity(candidate.popularity() == null ? 1 : Math.max(1, Math.min(5, candidate.popularity())));
        event.setPopularityReason(truncate(candidate.popularityReason(), 500));
        if (candidate.confidence() != null) {
            double clamped = Math.max(0, Math.min(1, candidate.confidence()));
            event.setExtractionConfidence(BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_UP));
        }
        event.setSourceName(truncate(sourceName, 100));
        event.setSourceUrl(truncate(sourceUrl, 1000));
        event.setSourceExcerpt(result.excerpt());
        event.setStatus(EventStatus.PENDING_REVIEW);
        return event;
    }

    List<ExtractedEvent> read(JsonNode json) {
        List<ExtractedEvent> events = new ArrayList<>();
        if (json == null) {
            return events;
        }
        for (JsonNode node : json.path("events")) {
            events.add(new ExtractedEvent(
                    text(node, "title"), text(node, "category"), date(node, "startsOn"), date(node, "endsOn"),
                    text(node, "city"), text(node, "venueName"),
                    node.path("expectedAttendance").isNumber() ? node.path("expectedAttendance").asInt() : null,
                    text(node, "audienceScope"),
                    node.path("popularity").isNumber() ? node.path("popularity").asInt() : null,
                    text(node, "popularityReason"),
                    node.path("confidence").isNumber() ? node.path("confidence").asDouble() : null));
        }
        return events;
    }

    String systemPrompt() {
        return """
                You read an event listing or news text and list the public events in Armenia it announces
                (concerts, festivals, sport matches, conferences, public holidays). Today is %s. Answer with JSON only.
                For each event:
                - title: the event name as written (artist or festival name).
                - category: CONCERT, FESTIVAL, SPORT, CONFERENCE, HOLIDAY or OTHER.
                - startsOn / endsOn: ISO dates yyyy-MM-dd exactly as the text states them; endsOn = startsOn for one day.
                  A date without a year is the next such date from today. If the text gives no date, leave the event out.
                - city: the Armenian town, English name (Yerevan, Gyumri...). venueName: the hall, stadium or square as written, else null.
                - expectedAttendance: only if the text gives a number of visitors or seats, else null. Never estimate it.
                - popularity 1–5 for how many people travel for it: 1 small local show, 2 regular concert,
                  3 well-known artist or big local festival, 4 national-scale event or famous foreign artist,
                  5 major international event (large stadium show, international tournament).
                - audienceScope: LOCAL, NATIONAL, INTERNATIONAL or DIASPORA (aimed at the Armenian diaspora).
                - popularityReason: one short sentence that explains popularity and audienceScope from the text.
                - confidence 0–1: how sure you are that the facts are right.
                Do not invent events, dates, venues or numbers. No events → {"events": []}.
                """.formatted(LocalDate.now(clock));
    }

    public static String normalizeTitle(String title) {
        return title == null ? "" : title.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    private static <E extends Enum<E>> E enumOr(Class<E> type, String value, E fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText().trim();
    }

    private static LocalDate date(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (Exception exception) {
            return null;
        }
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    private static JsonNode readSchema() {
        String event = """
                {"type":"object","additionalProperties":false,
                 "required":["title","category","startsOn","endsOn","city","venueName","expectedAttendance",
                   "audienceScope","popularity","popularityReason","confidence"],
                 "properties":{
                  "title":{"type":"string"},
                  "category":{"type":"string","enum":["CONCERT","FESTIVAL","SPORT","CONFERENCE","HOLIDAY","OTHER"]},
                  "startsOn":{"type":["string","null"]},"endsOn":{"type":["string","null"]},
                  "city":{"type":["string","null"]},"venueName":{"type":["string","null"]},
                  "expectedAttendance":{"type":["integer","null"]},
                  "audienceScope":{"type":"string","enum":["LOCAL","NATIONAL","INTERNATIONAL","DIASPORA"]},
                  "popularity":{"type":"integer"},
                  "popularityReason":{"type":["string","null"]},
                  "confidence":{"type":["number","null"]}
                 }}
                """;
        String schema = "{\"type\":\"object\",\"additionalProperties\":false,\"required\":[\"events\"],"
                + "\"properties\":{\"events\":{\"type\":\"array\",\"items\":" + event + "}}}";
        try {
            return new ObjectMapper().readTree(schema);
        } catch (Exception exception) {
            throw new IllegalStateException("Bad events schema", exception);
        }
    }
}
