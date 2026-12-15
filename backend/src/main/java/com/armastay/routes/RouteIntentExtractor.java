package com.armastay.routes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmMessage;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.QueryLanguage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Reads a route from one message with the LLM (JSON schema output): "5 дней с 10 мая: Ереван 2 ночи, потом Дилижан 2,
 * потом Севан, нас трое, до 500$". The model only fills fields; places go through the same town resolvers as search,
 * dates and numbers are checked here. Nothing is planned or booked: the guest checks the draft in the form first.
 * A provider failure gives Optional.empty() — the caller asks the guest to fill the form.
 */
@Component
public class RouteIntentExtractor {

    public static final String SCHEMA_NAME = "route_request";
    private static final Logger log = LoggerFactory.getLogger(RouteIntentExtractor.class);
    static final JsonNode SCHEMA = readSchema();

    private final LlmClient llmClient;
    private final CityAliasResolver cityAliasResolver;
    private final CityGeoCatalog cityGeoCatalog;
    private final LocationResolver locationResolver;
    private final Clock clock;

    public RouteIntentExtractor(LlmClient llmClient, CityAliasResolver cityAliasResolver, CityGeoCatalog cityGeoCatalog,
                                LocationResolver locationResolver, Clock clock) {
        this.llmClient = llmClient;
        this.cityAliasResolver = cityAliasResolver;
        this.cityGeoCatalog = cityGeoCatalog;
        this.locationResolver = locationResolver;
        this.clock = clock;
    }

    /** The parsed draft and the questions to ask (codes; "unknown_place:Xyz" carries the text the guest wrote). */
    public record RouteDraft(RouteRequest request, List<String> questions, String language) {
    }

    public Optional<RouteDraft> extract(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode json = llmClient.structuredCompletion(
                    List.of(LlmMessage.system(systemPrompt()), LlmMessage.user(text)), SCHEMA_NAME, SCHEMA);
            return json == null ? Optional.empty() : Optional.of(normalize(json, text));
        } catch (LlmException exception) {
            log.info("Route parsing failed ({}), the guest fills the form", exception.getFailureType());
            return Optional.empty();
        } catch (RuntimeException exception) {
            log.warn("Route parsing failed unexpectedly, the guest fills the form", exception);
            return Optional.empty();
        }
    }

    /** Validated model output → draft. Package-private for tests. */
    RouteDraft normalize(JsonNode json, String text) {
        List<String> questions = new ArrayList<>();
        LocalDate today = LocalDate.now(clock);
        String language = upperOrNull(text(json, "language"), "RU", "EN", "HY");
        if (language == null) {
            language = QueryLanguage.detect(text).name();
        }

        LocalDate start = date(text(json, "startDate"));
        if (text(json, "startDate") != null && start == null) {
            questions.add("start_date_unreadable");
        } else if (start != null && start.isBefore(today)) {
            // "10 мая" said in June means next May; a model that kept this year is corrected, not trusted.
            LocalDate nextYear = start.plusYears(1);
            start = nextYear.isBefore(today) ? null : nextYear;
        }
        if (start == null) {
            questions.add("start_date_missing");
        }

        List<RouteRequest.Leg> legs = new ArrayList<>();
        Integer knownNights = 0;
        int missing = 0;
        JsonNode rawLegs = json.path("legs");
        if (rawLegs.isArray()) {
            for (JsonNode rawLeg : rawLegs) {
                if (legs.size() >= ItineraryRules.MAX_LEGS) {
                    questions.add("too_many_legs");
                    break;
                }
                String raw = text(rawLeg, "place");
                String place = place(raw);
                if (place == null && raw != null) {
                    questions.add("unknown_place:" + raw);
                }
                Integer nights = range(rawLeg, "nights", ItineraryRules.MIN_NIGHTS, ItineraryRules.MAX_NIGHTS);
                if (nights == null) {
                    missing++;
                } else {
                    knownNights += nights;
                }
                legs.add(new RouteRequest.Leg(place, nights));
            }
        }
        // "5 дней ... потом Севан": a single leg without nights gets what is left of the total.
        Integer total = range(json, "totalNights", 2, ItineraryRules.MAX_LEGS * ItineraryRules.MAX_NIGHTS);
        if (missing == 1 && total != null && total - knownNights >= ItineraryRules.MIN_NIGHTS
                && total - knownNights <= ItineraryRules.MAX_NIGHTS) {
            int rest = total - knownNights;
            for (int i = 0; i < legs.size(); i++) {
                if (legs.get(i).nights() == null) {
                    legs.set(i, new RouteRequest.Leg(legs.get(i).place(), rest));
                    missing = 0;
                }
            }
        }
        for (int i = 0; i < legs.size(); i++) {
            if (legs.get(i).nights() == null) {
                questions.add("leg_" + (i + 1) + "_nights_missing");
            }
        }
        if (legs.size() < ItineraryRules.MIN_LEGS) {
            questions.add("legs_count");
        }

        Integer adults = range(json, "adults", 1, 16);
        if (adults == null) {
            questions.add("adults_missing");
        }
        Integer children = range(json, "children", 0, 10);
        BigDecimal budget = positive(json, "budgetTotalMax");
        String kind = upperOrNull(text(json, "propertyKind"), "HOTEL", "HOUSE");
        Double minRating = rating(json);

        RouteRequest request = new RouteRequest(start, adults, children == null ? 0 : children, legs, budget,
                kind == null && minRating == null ? null : new RouteRequest.Preferences(kind, minRating));
        return new RouteDraft(request, List.copyOf(questions), language);
    }

    String systemPrompt() {
        LocalDate today = LocalDate.now(clock);
        return """
                You read one message from a guest of ArmaStay (hotel rooms and houses in Armenia) who describes a trip
                through several towns, and fill the route fields. Today is %s (%s). Answer with JSON only.
                Rules:
                - Fill only what the guest said. Unknown → null. Never invent a town, a date or a budget.
                - language: RU, EN or HY.
                - startDate: the first night, ISO yyyy-MM-dd. A month without a year means the next such date from today.
                - legs: the towns in travel order, English names (Ереван → Yerevan, Դիլիջան → Dilijan, Севан → Sevan),
                  each with nights (the number of nights there) or null when not said.
                - totalNights: the length of the whole trip when said ("5 дней", "5 օր", "5 nights" → 5), else null.
                - adults, children: "нас трое" / "3 հոգի" / "three of us" = 3 adults.
                - budgetTotalMax: the budget for the whole trip in USD ("до 500$", "մինչև 500$", "under $500"), else null.
                - propertyKind: HOTEL or HOUSE when the guest asks for one, else null. minRating 1-5 when asked, else null.
                Example: "5 дней с 10 мая: Ереван 2 ночи, потом Дилижан 2, потом Севан, нас трое, до 500$" →
                startDate the next 10 May, legs [Yerevan 2, Dilijan 2, Sevan null], totalNights 5, adults 3, budgetTotalMax 500.
                """.formatted(today, today.getDayOfWeek());
    }

    /** A canonical town of the catalog, or null when the text is not a known town. */
    private String place(String raw) {
        if (raw == null) {
            return null;
        }
        String canonical = cityAliasResolver.resolve(raw);
        Optional<String> town = cityGeoCatalog.findArmenianProfile(canonical).map(CityGeoCatalog.CityProfile::name);
        if (town.isPresent()) {
            return town.get();
        }
        // "Lake Sevan", "near Garni": the resolver knows landmarks and towns inside a phrase.
        return locationResolver.resolve(raw)
                .filter(location -> location.cities() != null && !location.cities().isEmpty())
                .map(location -> location.cities().get(0))
                .flatMap(city -> cityGeoCatalog.findArmenianProfile(city).map(CityGeoCatalog.CityProfile::name))
                .orElse(null);
    }

    private static String text(JsonNode json, String field) {
        JsonNode value = json.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText().trim();
        return text.isEmpty() || "null".equalsIgnoreCase(text) ? null : text;
    }

    private static String upperOrNull(String value, String... allowed) {
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        for (String option : allowed) {
            if (option.equals(upper)) {
                return upper;
            }
        }
        return null;
    }

    private static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (Exception exception) {
            return null;
        }
    }

    private static Integer range(JsonNode json, String field, int min, int max) {
        JsonNode value = json.get(field);
        if (value == null || !value.isNumber()) {
            return null;
        }
        int number = value.asInt();
        return number >= min && number <= max ? number : null;
    }

    private static BigDecimal positive(JsonNode json, String field) {
        JsonNode value = json.get(field);
        return value != null && value.isNumber() && value.asDouble() > 0 ? value.decimalValue() : null;
    }

    private static Double rating(JsonNode json) {
        JsonNode value = json.get("minRating");
        return value != null && value.isNumber() && value.asDouble() >= 1 && value.asDouble() <= 5 ? value.asDouble() : null;
    }

    private static JsonNode readSchema() {
        String schema = """
                {"type":"object","additionalProperties":false,
                 "required":["language","startDate","legs","totalNights","adults","children","budgetTotalMax","propertyKind","minRating"],
                 "properties":{
                  "language":{"type":["string","null"],"enum":["RU","EN","HY",null]},
                  "startDate":{"type":["string","null"]},
                  "legs":{"type":"array","items":{"type":"object","additionalProperties":false,"required":["place","nights"],
                     "properties":{"place":{"type":["string","null"]},"nights":{"type":["integer","null"]}}}},
                  "totalNights":{"type":["integer","null"]},
                  "adults":{"type":["integer","null"]},"children":{"type":["integer","null"]},
                  "budgetTotalMax":{"type":["number","null"]},
                  "propertyKind":{"type":["string","null"],"enum":["HOTEL","HOUSE",null]},
                  "minRating":{"type":["number","null"]}
                 }}
                """;
        try {
            return new ObjectMapper().readTree(schema);
        } catch (Exception exception) {
            throw new IllegalStateException("Bad route schema", exception);
        }
    }
}
