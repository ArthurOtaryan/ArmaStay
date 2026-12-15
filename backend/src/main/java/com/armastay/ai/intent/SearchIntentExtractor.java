package com.armastay.ai.intent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.ai.client.LlmClient;
import com.armastay.ai.client.LlmException;
import com.armastay.ai.client.LlmMessage;
import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.LocationResolver;
import com.armastay.ai.support.QueryLanguage;
import com.armastay.ai.support.StayDateRangeResolver;
import com.armastay.ai.support.TrustWishLexicon;
import com.armastay.honesty.HonestyAspect;
import com.armastay.dto.RoomSearchSortBy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Reads a {@link SearchIntent} from one guest message with the LLM (JSON schema output).
 * The model only fills fields; every value then goes through the same resolvers the regex
 * fast path uses, so a city, a marz or a date means the same thing on both paths.
 * Any provider failure gives Optional.empty() and the caller falls back to the regex path.
 */
@Component
public class SearchIntentExtractor {

    public static final String SCHEMA_NAME = "search_intent";
    private static final Logger log = LoggerFactory.getLogger(SearchIntentExtractor.class);
    private static final List<String> ROOM_TYPES = List.of("Standard", "Deluxe", "Suite", "House");

    static final JsonNode SCHEMA = readSchema();

    private final LlmClient llmClient;
    private final CityAliasResolver cityAliasResolver;
    private final CityGeoCatalog cityGeoCatalog;
    private final LocationResolver locationResolver;
    private final StayDateRangeResolver stayDateRangeResolver;
    private final Clock clock;

    /** Off = the chat as it was before task 07 (also the baseline of the CON-6 experiment). */
    @org.springframework.beans.factory.annotation.Value("${concierge.enabled:true}")
    private boolean conciergeEnabled = true;
    /** Optional: a fair price wish is dropped when the traffic light is off, instead of failing the search. */
    @org.springframework.beans.factory.annotation.Value("${pricing.fairness.enabled:true}")
    private boolean fairPriceEnabled = true;

    public SearchIntentExtractor(
            LlmClient llmClient,
            CityAliasResolver cityAliasResolver,
            CityGeoCatalog cityGeoCatalog,
            LocationResolver locationResolver,
            StayDateRangeResolver stayDateRangeResolver,
            Clock clock
    ) {
        this.llmClient = llmClient;
        this.cityAliasResolver = cityAliasResolver;
        this.cityGeoCatalog = cityGeoCatalog;
        this.locationResolver = locationResolver;
        this.stayDateRangeResolver = stayDateRangeResolver;
        this.clock = clock;
    }

    public Optional<SearchIntent> extract(String userText) {
        if (userText == null || userText.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode json = llmClient.structuredCompletion(
                    List.of(LlmMessage.system(systemPrompt()), LlmMessage.user(userText)), SCHEMA_NAME, SCHEMA);
            return json == null ? Optional.empty() : Optional.of(normalize(json, userText));
        } catch (LlmException exception) {
            log.info("Intent extraction failed ({}), regex path takes over", exception.getFailureType());
            return Optional.empty();
        } catch (RuntimeException exception) {
            log.warn("Intent extraction failed unexpectedly, regex path takes over", exception);
            return Optional.empty();
        }
    }

    /** Validated model output → intent. Package-private for tests. */
    SearchIntent normalize(JsonNode json, String userText) {
        Set<String> corrections = new LinkedHashSet<>();
        LocalDate today = LocalDate.now(clock);

        String language = upperOrNull(text(json, "language"), "RU", "EN", "HY");
        if (language == null) {
            language = QueryLanguage.detect(userText).name();
        }

        String rawCity = text(json, "city");
        String marz = null;
        String city = null;
        if (rawCity != null) {
            if (isCuratedTown(rawCity)) {
                city = place(rawCity);
            } else {
                // "Сюник" is a region, not a village of that name; the regex path reads it the same way.
                marz = cityGeoCatalog.resolveMarz(rawCity)
                        .or(() -> locationResolver.resolve(rawCity)
                                .filter(location -> "MARZ".equals(location.type()))
                                .map(LocationResolver.Location::marz))
                        .orElse(null);
                if (marz == null) {
                    city = place(rawCity);
                }
            }
            if (city == null && marz == null) {
                city = rawCity;
                corrections.add("unknown_city");
            }
        }
        String nearPlace = place(text(json, "nearPlace"));
        if (nearPlace == null && text(json, "nearPlace") != null) {
            nearPlace = text(json, "nearPlace");
            corrections.add("unknown_near_place");
        }

        if (nearPlace != null && city == null && marz == null && namesTownItself(userText, nearPlace)) {
            // "Дом в Севане" is not "рядом с Севаном": the model mixes them up (CON-6, 29 of 126 turns), the words decide.
            city = nearPlace;
            nearPlace = null;
            corrections.add("near_to_city");
        }

        LocalDate checkIn = date(text(json, "checkIn"));
        LocalDate checkOut = date(text(json, "checkOut"));
        if (text(json, "eventQuery") != null) {
            // "на концерт 28 ноября" names the event's day, not a stay: look for the event on that day.
            if (checkIn == null && checkOut == null) {
                checkIn = stayDateRangeResolver.singleDate(userText).orElse(null);
            }
            if (checkIn != null && checkOut == null) {
                checkOut = checkIn.plusDays(1);
                corrections.add("event_day");
            }
        }
        if ((checkIn != null || checkOut != null)
                && (checkIn == null || checkOut == null || checkIn.isBefore(today) || !checkOut.isAfter(checkIn))) {
            checkIn = null;
            checkOut = null;
            corrections.add("invalid_dates");
        }
        if (checkIn == null && !corrections.contains("invalid_dates")) {
            Optional<StayDateRangeResolver.ResolvedStay> stay = stayDateRangeResolver.resolve(userText);
            if (stay.isPresent()) {
                checkIn = stay.get().checkIn();
                checkOut = stay.get().checkOut();
                corrections.add("dates_from_rules");
            }
        }

        // Before the record: amenities() adds its own corrections ("unknown_amenity", "amenities_from_rules").
        java.util.List<String> amenities = amenities(json, userText, corrections);
        Trust trust = trust(json, userText, corrections);
        return new SearchIntent(
                language,
                city,
                nearPlace,
                marz,
                text(json, "eventQuery"),
                checkIn,
                checkOut,
                range(json, "adults", 1, 30),
                range(json, "children", 0, 30),
                range(json, "apartmentRooms", 1, 10),
                upperOrNull(text(json, "propertyKind"), "HOTEL", "HOUSE"),
                roomType(text(json, "roomType")),
                positive(json, "maxPrice"),
                rating(json),
                upperOrNull(text(json, "sortBy"), Arrays.stream(RoomSearchSortBy.values()).map(Enum::name).toArray(String[]::new)),
                json.path("moreResults").asBoolean(false),
                json.path("countQuestion").asBoolean(false),
                Set.copyOf(corrections),
                TrustWishLexicon.withoutCovered(amenities, trust.aspects()),
                java.util.List.copyOf(trust.aspects()),
                trust.fairPrice(),
                trust.protection()
        );
    }

    private record Trust(Set<HonestyAspect> aspects, boolean fairPrice, boolean protection) {
    }

    /**
     * What the guest wants checked (CON-2): the model's answer, kept only when it is on the list, plus the shared
     * dictionary; "тишина не важна" wins over the model. A plain amenity ("с парковкой") never becomes "confirmed"
     * on the model's word alone (see TrustWishLexicon).
     */
    private Trust trust(JsonNode json, String userText, Set<String> corrections) {
        if (!conciergeEnabled) {
            return new Trust(Set.of(), false, false);
        }
        TrustWishLexicon.Wishes wishes = TrustWishLexicon.match(userText);
        Set<HonestyAspect> aspects = new LinkedHashSet<>();
        JsonNode list = json.get("confirmedAspects");
        if (list != null && list.isArray()) {
            for (JsonNode item : list) {
                Optional<HonestyAspect> aspect = HonestyAspect.parse(item.asText());
                if (aspect.isEmpty()) {
                    corrections.add("unknown_aspect");
                } else if (TrustWishLexicon.hasAmenity(aspect.get()) && !wishes.aspects().contains(aspect.get())) {
                    corrections.add("aspect_is_amenity");
                } else {
                    aspects.add(aspect.get());
                }
            }
        }
        if (!aspects.containsAll(wishes.aspects())) {
            corrections.add("aspects_from_rules");
        }
        aspects.addAll(wishes.aspects());
        if (aspects.removeAll(wishes.negated())) {
            corrections.add("negated_aspect");
        }
        boolean fair = wishes.fairPrice() != null ? wishes.fairPrice() : json.path("fairPriceOnly").asBoolean(false);
        boolean protection = wishes.protection() != null ? wishes.protection() : json.path("eventProtection").asBoolean(false);
        return new Trust(aspects, fair && fairPriceEnabled, protection);
    }

    /** "NOISE = Quiet / noise, …" for the prompt, from the fixed aspect list. */
    static String aspectGlossary() {
        return Arrays.stream(HonestyAspect.values()).map(aspect -> aspect.name() + " = " + aspect.label("en"))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    private static String aspectEnum() {
        return Arrays.stream(HonestyAspect.values()).map(aspect -> "\"" + aspect.name() + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    /**
     * Amenity codes: the model's list, kept only when the code is in the catalog, plus what the shared dictionary
     * (the same one DirectSearchFastPath uses) finds in the text; "без парковки" removes PARKING.
     */
    static java.util.List<String> amenities(JsonNode json, String userText, Set<String> corrections) {
        com.armastay.amenities.AmenityCatalog catalog = com.armastay.amenities.AmenityCatalog.shared();
        java.util.Set<String> codes = new java.util.LinkedHashSet<>();
        JsonNode list = json.get("amenities");
        if (list != null && list.isArray()) {
            for (JsonNode item : list) {
                java.util.Optional<com.armastay.amenities.AmenityCatalog.Amenity> amenity = catalog.find(item.asText());
                if (amenity.isPresent()) {
                    codes.add(amenity.get().code());
                } else {
                    corrections.add("unknown_amenity");
                }
            }
        }
        com.armastay.amenities.AmenityCatalog.TextMatch match = catalog.match(userText);
        if (!codes.containsAll(match.wanted())) {
            corrections.add("amenities_from_rules");
        }
        codes.addAll(match.wanted());
        if (codes.removeAll(match.negated())) {
            corrections.add("negated_amenity");
        }
        return java.util.List.copyOf(codes);
    }

    /** "WIFI = Wi-Fi, AIR_CONDITIONING = Air conditioning, …" for the prompt, from the same catalog. */
    static String amenityGlossary() {
        return com.armastay.amenities.AmenityCatalog.shared().all().stream()
                .map(amenity -> amenity.code() + " = " + amenity.label("en"))
                .collect(java.util.stream.Collectors.joining(", "));
    }

    String systemPrompt() {
        LocalDate today = LocalDate.now(clock);
        return """
                You read one message from a guest of ArmaStay, a site for hotel rooms and houses in Armenia,
                and fill the search fields. Today is %s (%s). Answer with JSON only.
                Rules:
                - Fill only what the guest said. Unknown or not mentioned → null. Never guess a city or a price.
                - language: RU, EN or HY (the language the guest wrote in).
                - city: the town to stay IN, English name (Ереван → Yerevan, Գյումրի → Gyumri). Also a region (Syunik) or a district (Shengavit).
                - nearPlace: the place to stay NEAR ("рядом с Севаном", "near Garni"), English name. Then city is null.
                - eventQuery: a concert, festival or match the guest travels for, as written ("концерт Меладзе"); else null.
                - checkIn / checkOut: ISO dates yyyy-MM-dd. "на выходные" = the next Saturday to Monday; "3 ночи с 10 октября" = 10 to 13 October.
                  A month without a year means the next such date from today. checkOut is the departure day.
                - adults, children: number of guests. "на двоих" = 2 adults.
                - apartmentRooms: rooms in a house or apartment ("двушка" = 2, "3-room" = 3).
                - propertyKind: HOTEL for a hotel room, HOUSE for a house/apartment/home, else null.
                - roomType: one of %s when named ("люкс" = Suite, "делюкс" = Deluxe), else null.
                - maxPrice: highest price per night in USD ("до 100", "under $80"). Not a total budget.
                - minRating: lowest guest score 1–5 ("с хорошим рейтингом" = 4, "от 4.5" = 4.5).
                - sortBy: ROOM_PRICE ("подешевле", "cheapest"), AVG_RATING ("лучшие"), DISTANCE, else null.
                - moreResults: true only for "ещё", "more", "էլի", "покажи остальные".
                - countQuestion: true for "сколько вариантов?", "how many?".
                - amenities: codes of amenities the guest requires ("с кондиционером" = AIR_CONDITIONING,
                  "с парковкой" / "կայանատեղիով" = PARKING, "с Wi-Fi" = WIFI), else []. "без парковки" is not a wish.
                  Codes: %s.
                - confirmedAspects: qualities other guests must confirm: "тихое" / "quiet" / "հանգիստ" = NOISE,
                  "чистое" / "clean" / "մաքուր" = CLEANLINESS, "близко к центру" = LOCATION; a plain amenity
                  ("с парковкой") is NOT one, "проверенный Wi-Fi" is. Else []. Values: %s.
                - fairPriceOnly: true for "не переплатить", "по честной цене", "don't overpay", "չգերավճարել"; a price limit alone is not.
                - eventProtection: true for "с защитой", "если концерт отменят", "if the concert is cancelled", "պաշտպանությամբ".
                  "free cancellation if I change my mind" is not.
                Examples:
                "Еду на концерт в Ереване 28 ноября, найди тихое жильё рядом, чтобы не переплатить и с защитой, если концерт отменят"
                  → city "Yerevan", eventQuery "концерт", checkIn 28 November, checkOut 29 November, nearPlace null,
                    confirmedAspects ["NOISE"], fairPriceOnly true, eventProtection true.
                "Найди дом рядом с Севаном на двоих" → nearPlace "Sevan", propertyKind "HOUSE", adults 2.
                "Deluxe in Yerevan under 200 with good rating" → city "Yerevan", roomType "Deluxe", maxPrice 200, minRating 4.
                "Գյումրիում հյուրանոց 15-ից 17 դեկտեմբեր" → city "Gyumri", propertyKind "HOTEL", checkIn/checkOut 15 and 17 December.
                "еду на Yerevan Music Week, найди жильё" → eventQuery "Yerevan Music Week".
                "квартира в Ереване с кондиционером и парковкой" → city "Yerevan", amenities ["AIR_CONDITIONING","PARKING"].
                """.formatted(today, today.getDayOfWeek(), ROOM_TYPES, amenityGlossary(), aspectGlossary());
    }

    private static final java.util.regex.Pattern PROXIMITY = java.util.regex.Pattern.compile(
            "около|рядом|возле|вблизи|близ|недалеко|неподал[её]ку|окрестност|район|(?<!\\p{L})у\\s"
                    + "|near|around|close\\s+to|next\\s+to|vicinity|(?<!\\p{L})(?:by|outside)\\s|մոտ|շրջակա|հարևան",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);

    /** The text names this town and has no word of proximity. */
    private boolean namesTownItself(String userText, String town) {
        return !PROXIMITY.matcher(userText).find() && locationResolver.resolve(userText)
                .filter(location -> "CITY".equals(location.type()))
                .filter(location -> location.cities().stream().anyMatch(town::equalsIgnoreCase))
                .isPresent();
    }

    private boolean isCuratedTown(String raw) {
        String canonical = cityAliasResolver.resolve(raw);
        return cityGeoCatalog.profiles().stream().anyMatch(profile -> profile.name().equalsIgnoreCase(canonical));
    }

    private String place(String raw) {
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

    private static String upperOrNull(String value, String... allowed) {
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        return Arrays.asList(allowed).contains(upper) ? upper : null;
    }

    private static String roomType(String value) {
        if (value == null) {
            return null;
        }
        return ROOM_TYPES.stream().filter(type -> type.equalsIgnoreCase(value)).findFirst().orElse(null);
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

    private static Double positive(JsonNode json, String field) {
        JsonNode value = json.get(field);
        return value != null && value.isNumber() && value.asDouble() > 0 ? value.asDouble() : null;
    }

    private static Double rating(JsonNode json) {
        JsonNode value = json.get("minRating");
        return value != null && value.isNumber() && value.asDouble() >= 1 && value.asDouble() <= 5 ? value.asDouble() : null;
    }

    /** The code list of the shared catalog as a JSON array (one dictionary for the schema and the fast path). */
    static String amenityEnum() {
        return com.armastay.amenities.AmenityCatalog.shared().codes().stream()
                .map(code -> "\"" + code + "\"")
                .collect(java.util.stream.Collectors.joining(",", "[", "]"));
    }

    private static JsonNode readSchema() {
        String nullableString = "{\"type\":[\"string\",\"null\"]}";
        String nullableInteger = "{\"type\":[\"integer\",\"null\"]}";
        String nullableNumber = "{\"type\":[\"number\",\"null\"]}";
        String schema = """
                {"type":"object","additionalProperties":false,
                 "required":["language","city","nearPlace","eventQuery","checkIn","checkOut","adults","children",
                   "apartmentRooms","propertyKind","roomType","maxPrice","minRating","sortBy","moreResults","countQuestion",
                   "amenities","confirmedAspects","fairPriceOnly","eventProtection"],
                 "properties":{
                  "language":{"type":["string","null"],"enum":["RU","EN","HY",null]},
                  "city":%1$s,"nearPlace":%1$s,"eventQuery":%1$s,"checkIn":%1$s,"checkOut":%1$s,
                  "adults":%2$s,"children":%2$s,"apartmentRooms":%2$s,
                  "propertyKind":{"type":["string","null"],"enum":["HOTEL","HOUSE",null]},
                  "roomType":%1$s,"maxPrice":%3$s,"minRating":%3$s,
                  "sortBy":{"type":["string","null"],"enum":["ROOM_PRICE","AVG_RATING","DISTANCE",null]},
                  "moreResults":{"type":["boolean","null"]},"countQuestion":{"type":["boolean","null"]},
                  "amenities":{"type":["array","null"],"items":{"type":"string","enum":%4$s}},
                  "confirmedAspects":{"type":["array","null"],"items":{"type":"string","enum":%5$s}},
                  "fairPriceOnly":{"type":["boolean","null"]},"eventProtection":{"type":["boolean","null"]}
                 }}
                """.formatted(nullableString, nullableInteger, nullableNumber, amenityEnum(), aspectEnum());
        try {
            return new ObjectMapper().readTree(schema);
        } catch (Exception exception) {
            throw new IllegalStateException("Bad search intent schema", exception);
        }
    }
}
