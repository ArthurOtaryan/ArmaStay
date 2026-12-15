package com.armastay.trips;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmMessage;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.QueryLanguage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads "Я 11 дней в Армении с 5 июня, люблю природу и монастыри, нас двое, до 1200$" into a {@link TripRequest}.
 * The model answers JSON by a schema and only fills fields; every value is checked here. A field the model leaves
 * empty is taken from {@link TripRuleParser}; when the model fails or there is no provider, the rules read it all.
 * Nothing is chosen or booked here.
 */
@Component
public class TripIntentExtractor {

    public static final String SCHEMA_NAME = "trip_request";
    private static final Logger log = LoggerFactory.getLogger(TripIntentExtractor.class);
    static final JsonNode SCHEMA = readSchema();

    /** Which reader produced the draft: the model (with rule gaps filled) or the rules alone. */
    public enum Source { LLM, RULES }

    public record TripDraft(TripRequest request, Source source) {
    }

    private final LlmClient llmClient;
    private final TripRuleParser rules;
    private final CityAliasResolver cityAliasResolver;
    private final CityGeoCatalog cityGeoCatalog;
    private final Clock clock;
    private final boolean useModel;

    public TripIntentExtractor(LlmClient llmClient, TripRuleParser rules, CityAliasResolver cityAliasResolver,
                               CityGeoCatalog cityGeoCatalog, Clock clock,
                               @Value("${trips.parse-with-llm:true}") boolean useModel) {
        this.llmClient = llmClient;
        this.rules = rules;
        this.cityAliasResolver = cityAliasResolver;
        this.cityGeoCatalog = cityGeoCatalog;
        this.clock = clock;
        this.useModel = useModel;
    }

    public TripDraft extract(String text) {
        TripRequest byRules = rules.parse(text);
        if (!useModel || text == null || text.isBlank()) {
            return new TripDraft(byRules, Source.RULES);
        }
        try {
            JsonNode json = llmClient.structuredCompletion(
                    List.of(LlmMessage.system(systemPrompt()), LlmMessage.user(text)), SCHEMA_NAME, SCHEMA);
            if (json == null) {
                return new TripDraft(byRules, Source.RULES);
            }
            return new TripDraft(merge(normalize(json, text), byRules), Source.LLM);
        } catch (LlmException exception) {
            log.info("Trip parsing by the model failed ({}), rules read the request", exception.getFailureType());
        } catch (RuntimeException exception) {
            log.warn("Trip parsing by the model failed unexpectedly, rules read the request", exception);
        }
        return new TripDraft(byRules, Source.RULES);
    }

    /** Validated model output. Package-private for tests. */
    TripRequest normalize(JsonNode json, String text) {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = date(text(json, "startDate"));
        if (start != null && start.isBefore(today)) {
            // "5 июня" said in July means next June; a model that kept this year is corrected, not trusted.
            LocalDate nextYear = start.plusYears(1);
            start = nextYear.isBefore(today) ? null : nextYear;
        }
        Integer nights = range(json, "nights", TripRequest.MIN_TRIP_NIGHTS, TripRequest.MAX_TRIP_NIGHTS);
        if (nights == null) {
            Integer days = range(json, "days", TripRequest.MIN_TRIP_NIGHTS + 1, TripRequest.MAX_TRIP_NIGHTS + 1);
            nights = days == null ? null : days - 1;
        }
        Set<TripInterest> interests = EnumSet.noneOf(TripInterest.class);
        for (JsonNode value : json.path("interests")) {
            Arrays.stream(TripInterest.values()).filter(interest -> interest.name().equalsIgnoreCase(value.asText()))
                    .forEach(interests::add);
        }
        TripRequest.Pace pace = Arrays.stream(TripRequest.Pace.values())
                .filter(value -> value.name().equalsIgnoreCase(String.valueOf(text(json, "pace"))))
                .findFirst().orElse(null);
        JsonNode hours = json.get("maxDriveHours");
        Double drive = hours != null && hours.isNumber() && hours.asDouble() >= 0.5 && hours.asDouble() <= 10
                ? hours.asDouble() : null;
        JsonNode money = json.get("budgetTotalMax");
        BigDecimal budget = money != null && money.isNumber() && money.asDouble() > 0 ? money.decimalValue() : null;
        String language = text(json, "language");
        if (language == null || !Set.of("RU", "EN", "HY").contains(language.toUpperCase(Locale.ROOT))) {
            language = QueryLanguage.detect(text).name();
        }
        return new TripRequest(start, nights, range(json, "adults", 1, 16), range(json, "children", 0, 10),
                interests, pace, drive, budget, town(text(json, "startTown")), town(text(json, "finishTown")),
                language.toUpperCase(Locale.ROOT));
    }

    /** Model values first; a field it left empty comes from the rules. */
    static TripRequest merge(TripRequest model, TripRequest rules) {
        return new TripRequest(
                model.startDate() != null ? model.startDate() : rules.startDate(),
                model.nights() != null ? model.nights() : rules.nights(),
                model.adults() != null ? model.adults() : rules.adults(),
                model.children() != null ? model.children() : rules.children(),
                model.interestsOrEmpty().isEmpty() ? rules.interests() : model.interests(),
                model.pace() != null ? model.pace() : rules.pace(),
                model.maxDriveHours() != null ? model.maxDriveHours() : rules.maxDriveHours(),
                model.budgetTotalMax() != null ? model.budgetTotalMax() : rules.budgetTotalMax(),
                model.startTown() != null ? model.startTown() : rules.startTown(),
                model.finishTown() != null ? model.finishTown() : rules.finishTown(),
                model.language() != null ? model.language() : rules.language());
    }

    String systemPrompt() {
        LocalDate today = LocalDate.now(clock);
        String interests = Arrays.stream(TripInterest.values()).map(Enum::name).collect(Collectors.joining(", "));
        return """
                You read one message from a guest of ArmaStay (stays in Armenia) who wants a trip through Armenia and
                fill the fields. You do not choose places: the system does. Today is %s (%s). Answer with JSON only.
                Rules:
                - Fill only what the guest said. Unknown → null. Never invent a date, a number or a budget.
                - language: RU, EN or HY.
                - startDate: the first day, ISO yyyy-MM-dd. A month without a year means the next such date from today.
                - days: when the guest counts days ("11 дней", "11 օր", "11 days"); nights: when they count nights.
                - interests: any of %s ("природа" → NATURE, "монастыри"/"վանքեր" → MONASTERY, "вино" → WINE).
                - pace: CALM ("спокойно", "relaxed", "հանգիստ"), ACTIVE ("активно", "packed", "ակտիվ") or null.
                - maxDriveHours: the longest drive per day the guest accepts, hours, else null.
                - adults, children: "нас двое" / "2 հոգի" / "two of us" = 2 adults.
                - budgetTotalMax: the budget for the whole trip in USD, else null.
                - startTown, finishTown: English town names when the guest says where they arrive or leave, else null.
                """.formatted(today, today.getDayOfWeek(), interests);
    }

    private String town(String raw) {
        if (raw == null) {
            return null;
        }
        String canonical = cityAliasResolver.resolve(raw);
        return cityGeoCatalog.findProfile(canonical).map(CityGeoCatalog.CityProfile::name).orElse(null);
    }

    private static String text(JsonNode json, String field) {
        JsonNode value = json.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asText().trim();
        return text.isEmpty() || "null".equalsIgnoreCase(text) ? null : text;
    }

    private static LocalDate date(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (RuntimeException exception) {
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

    private static JsonNode readSchema() {
        String interests = Arrays.stream(TripInterest.values()).map(value -> "\"" + value.name() + "\"")
                .collect(Collectors.joining(","));
        String schema = """
                {"type":"object","additionalProperties":false,
                 "required":["language","startDate","days","nights","interests","pace","maxDriveHours","adults","children","budgetTotalMax","startTown","finishTown"],
                 "properties":{
                  "language":{"type":["string","null"],"enum":["RU","EN","HY",null]},
                  "startDate":{"type":["string","null"]},
                  "days":{"type":["integer","null"]},
                  "nights":{"type":["integer","null"]},
                  "interests":{"type":"array","items":{"type":"string","enum":[%s]}},
                  "pace":{"type":["string","null"],"enum":["CALM","ACTIVE",null]},
                  "maxDriveHours":{"type":["number","null"]},
                  "adults":{"type":["integer","null"]},"children":{"type":["integer","null"]},
                  "budgetTotalMax":{"type":["number","null"]},
                  "startTown":{"type":["string","null"]},"finishTown":{"type":["string","null"]}
                 }}
                """.formatted(interests);
        try {
            return new ObjectMapper().readTree(schema);
        } catch (Exception exception) {
            throw new IllegalStateException("Bad trip schema", exception);
        }
    }
}
