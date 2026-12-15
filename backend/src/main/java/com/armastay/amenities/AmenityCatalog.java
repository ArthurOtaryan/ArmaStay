package com.armastay.amenities;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.armastay.honesty.HonestyAspect;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The amenity catalog (resources/amenities/catalog.json), checked at start-up. One dictionary for everything:
 * the host form, the room page, search filters, the chat (aliases for DirectSearchFastPath, the code list for the
 * JSON schemas) and listing honesty (aspect). The database keeps only codes, so a new amenity needs no migration;
 * a code that left the catalog is skipped when read.
 */
@Component
public class AmenityCatalog {

    public static final String RESOURCE = "amenities/catalog.json";
    /** Longest detail stored (room_amenities.detail is VARCHAR(40)). */
    static final int MAX_DETAIL = 40;

    private static final AmenityCatalog SHARED = new AmenityCatalog();

    /** "без парковки", "no parking", "non-smoking", "առանց կայանատեղի" right before an amenity word. */
    private static final Pattern NEGATION_BEFORE = Pattern.compile(
            "(?:^|[^\\p{L}])(?:без|нет|not|no|without|non|առանց|не\\s+нужн\\p{L}*|не\\s+надо|нельзя|не\\s+обязательн\\p{L}*)[\\s-]+(?:\\p{L}+\\s+)?$",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    public record Labels(String en, String ru, String hy) {
        /** The label in the interface language: ru, hy, anything else English. */
        public String get(String lang) {
            String key = lang == null ? "en" : lang.trim().toLowerCase(Locale.ROOT);
            return switch (key) {
                case "ru" -> ru;
                case "hy" -> hy;
                default -> en;
            };
        }

        Map<String, String> asMap() {
            Map<String, String> map = new LinkedHashMap<>();
            map.put("en", en);
            map.put("ru", ru);
            map.put("hy", hy);
            return map;
        }
    }

    public record Option(String code, Labels labels) {
    }

    /** A short note next to the tick: a number (Wi-Fi Mbit/s) or one of a few options (FREE / PAID). */
    public record Detail(String type, Integer min, Integer max, Labels label, Labels unit, List<Option> options) {
        public boolean isNumber() {
            return "number".equals(type);
        }
    }

    public record Category(String code, String icon, Labels labels) {
    }

    /**
     * @param aspect  the honesty aspect a ticked amenity promises; null = not checked against reviews
     * @param popular 1 = most popular (top of the filters and of the room page)
     * @param key     guests care about its absence: the room page says "No air conditioning"
     */
    public record Amenity(String code, String category, String icon, HonestyAspect aspect, int popular, boolean key,
                          Labels labels, Labels absent, Pattern aliases, Detail detail) {

        public String label(String lang) {
            return labels.get(lang);
        }

        /** "100 Mbit/s", "free", "in every room"; null when there is no detail. */
        public String detailText(String value, String lang) {
            if (value == null || value.isBlank() || detail == null) {
                return null;
            }
            if (detail.isNumber()) {
                return value + " " + detail.unit().get(lang);
            }
            return detail.options().stream().filter(option -> option.code().equals(value))
                    .map(option -> option.labels().get(lang)).findFirst().orElse(null);
        }
    }

    /** Amenities named in a chat message: wanted ("с парковкой") and negated ("без парковки"), in catalog order. */
    public record TextMatch(Set<String> wanted, Set<String> negated) {
        public boolean isEmpty() {
            return wanted.isEmpty() && negated.isEmpty();
        }
    }

    /** "парковка не нужна", "wifi not needed", "կայանատեղի պետք չէ" right after an amenity word. */
    private static final Pattern NEGATION_AFTER = Pattern.compile(
            "^\\p{L}*[\\s,]+(?:мне\\s+|нам\\s+)?(?:не\\s+нужн|не\\s+надо|не\\s+обязательн|не\\s+важн|not\\s+needed|is\\s+not\\s+needed|isn't\\s+needed|պետք\\s+չէ|պետք\\s+չի)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private final List<Category> categories;
    private final List<Amenity> amenities;
    private final Map<String, Amenity> byCode;

    public AmenityCatalog() {
        this(RESOURCE);
    }

    AmenityCatalog(String resource) {
        JsonNode root = read(resource);
        List<Category> loadedCategories = new ArrayList<>();
        Set<String> categoryCodes = new HashSet<>();
        for (JsonNode node : root.path("categories")) {
            Category category = new Category(required(node, "code"), required(node, "icon"), labels(node.path("labels"), "category"));
            if (!categoryCodes.add(category.code())) {
                throw new IllegalStateException("Duplicate amenity category " + category.code());
            }
            loadedCategories.add(category);
        }
        List<Amenity> loaded = new ArrayList<>();
        Map<String, Amenity> codes = new LinkedHashMap<>();
        for (JsonNode node : root.path("amenities")) {
            Amenity amenity = amenity(node, categoryCodes);
            if (codes.put(amenity.code(), amenity) != null) {
                throw new IllegalStateException("Duplicate amenity code " + amenity.code());
            }
            loaded.add(amenity);
        }
        if (loaded.isEmpty()) {
            throw new IllegalStateException("The amenity catalog is empty");
        }
        this.categories = List.copyOf(loadedCategories);
        this.amenities = List.copyOf(loaded);
        this.byCode = Map.copyOf(codes);
    }

    /** The same catalog for code built by hand (tests, DirectSearchFastPath without Spring). */
    public static AmenityCatalog shared() {
        return SHARED;
    }

    public List<Category> categories() {
        return categories;
    }

    /** Catalog order (by category, as in the JSON). */
    public List<Amenity> all() {
        return amenities;
    }

    public List<Amenity> byPopularity() {
        return amenities.stream().sorted(Comparator.comparingInt(Amenity::popular).thenComparing(Amenity::code)).toList();
    }

    public List<String> codes() {
        return amenities.stream().map(Amenity::code).toList();
    }

    public Optional<Amenity> find(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(byCode.get(code.trim().toUpperCase(Locale.ROOT).replace('-', '_')));
    }

    /**
     * The stored form of a detail: digits for a number in range, an option code, or null for none.
     * @throws IllegalArgumentException for a detail the amenity does not take or a value out of range
     */
    public String normalizeDetail(Amenity amenity, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        Detail detail = amenity.detail();
        if (detail == null) {
            throw new IllegalArgumentException(amenity.code() + " takes no detail");
        }
        if (detail.isNumber()) {
            int number;
            try {
                number = Integer.parseInt(value);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(amenity.code() + " detail must be a number");
            }
            if (number < detail.min() || number > detail.max()) {
                throw new IllegalArgumentException(amenity.code() + " detail must be " + detail.min() + "-" + detail.max());
            }
            return Integer.toString(number);
        }
        String code = value.toUpperCase(Locale.ROOT).replace('-', '_');
        return detail.options().stream().map(Option::code).filter(code::equals).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(amenity.code() + " detail must be one of "
                        + detail.options().stream().map(Option::code).toList()));
    }

    /**
     * The host's ticks from a request: "WIFI:100,PARKING:FREE,KITCHEN" (blank = none) → code → detail (null = none),
     * in catalog order. A code may appear once.
     * @throws IllegalArgumentException for an unknown code, a repeated code or a bad detail
     */
    public Map<String, String> parseSelection(String raw) {
        Map<String, String> parsed = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return parsed;
        }
        for (String item : raw.split(",")) {
            if (item.isBlank()) {
                continue;
            }
            String[] parts = item.trim().split(":", 2);
            Amenity amenity = find(parts[0])
                    .orElseThrow(() -> new IllegalArgumentException("Unknown amenity: " + parts[0].trim()));
            if (parsed.containsKey(amenity.code())) {
                throw new IllegalArgumentException("Amenity listed twice: " + amenity.code());
            }
            parsed.put(amenity.code(), normalizeDetail(amenity, parts.length > 1 ? parts[1] : null));
        }
        Map<String, String> ordered = new LinkedHashMap<>();
        amenities.stream().map(Amenity::code).filter(parsed::containsKey).forEach(code -> ordered.put(code, parsed.get(code)));
        return ordered;
    }

    /** Codes for a search filter ("WIFI,parking"); unknown codes are an error, repeats are merged. */
    public List<String> parseCodes(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        Set<String> codes = new LinkedHashSet<>();
        for (String item : raw.split(",")) {
            if (!item.isBlank()) {
                codes.add(find(item).orElseThrow(() -> new IllegalArgumentException("Unknown amenity: " + item.trim())).code());
            }
        }
        return List.copyOf(codes);
    }

    /** Amenities named in free text, by the aliases of the catalog. "без парковки" counts as negated, not wanted. */
    public TextMatch match(String text) {
        Set<String> wanted = new LinkedHashSet<>();
        Set<String> negated = new LinkedHashSet<>();
        if (text == null || text.isBlank()) {
            return new TextMatch(wanted, negated);
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (Amenity amenity : amenities) {
            Matcher matcher = amenity.aliases().matcher(lower);
            while (matcher.find()) {
                if (negatedAt(lower, matcher.start(), matcher.end())) {
                    negated.add(amenity.code());
                } else {
                    wanted.add(amenity.code());
                }
            }
        }
        negated.removeAll(wanted);
        return new TextMatch(wanted, negated);
    }

    /** "без X", "X не важна", "no X", "առանց X": the words around a match say it is not wanted (lower-case text). */
    public static boolean negatedAt(String lower, int start, int end) {
        String before = lower.substring(Math.max(0, start - 30), start);
        String after = lower.substring(end, Math.min(lower.length(), end + 40));
        return NEGATION_BEFORE.matcher(before).find() || NEGATION_AFTER.matcher(after).find();
    }

    /** The whole catalog for the frontend (all three languages; the page picks one). */
    public Map<String, Object> view() {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("categories", categories.stream().map(category -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", category.code());
            row.put("icon", category.icon());
            row.put("labels", category.labels().asMap());
            return row;
        }).toList());
        view.put("amenities", amenities.stream().map(this::row).toList());
        return view;
    }

    private Map<String, Object> row(Amenity amenity) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("code", amenity.code());
        row.put("category", amenity.category());
        row.put("icon", amenity.icon());
        row.put("popular", amenity.popular());
        row.put("key", amenity.key());
        row.put("aspect", amenity.aspect() == null ? null : amenity.aspect().name());
        row.put("labels", amenity.labels().asMap());
        if (amenity.absent() != null) {
            row.put("absent", amenity.absent().asMap());
        }
        if (amenity.detail() != null) {
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("type", amenity.detail().type());
            detail.put("label", amenity.detail().label().asMap());
            if (amenity.detail().isNumber()) {
                detail.put("min", amenity.detail().min());
                detail.put("max", amenity.detail().max());
                detail.put("unit", amenity.detail().unit().asMap());
            } else {
                detail.put("options", amenity.detail().options().stream().map(option -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("code", option.code());
                    item.put("labels", option.labels().asMap());
                    return item;
                }).toList());
            }
            row.put("detail", detail);
        }
        return row;
    }

    // ---------------------------------------------------------------- loading

    private static JsonNode read(String resource) {
        try (InputStream in = AmenityCatalog.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Amenity catalog not found: " + resource);
            }
            return new ObjectMapper().readTree(in);
        } catch (IOException exception) {
            throw new IllegalStateException("Unreadable amenity catalog " + resource, exception);
        }
    }

    private static Amenity amenity(JsonNode node, Set<String> categoryCodes) {
        String code = required(node, "code");
        if (!code.matches("[A-Z][A-Z0-9_]{1,39}")) {
            throw new IllegalStateException("Bad amenity code " + code);
        }
        String category = required(node, "category");
        if (!categoryCodes.contains(category)) {
            throw new IllegalStateException(code + ": unknown category " + category);
        }
        HonestyAspect aspect = null;
        if (node.hasNonNull("aspect")) {
            aspect = HonestyAspect.parse(node.get("aspect").asText())
                    .orElseThrow(() -> new IllegalStateException(code + ": unknown honesty aspect " + node.get("aspect").asText()));
        }
        boolean key = node.path("key").asBoolean(false);
        Labels absent = node.has("absent") ? labels(node.get("absent"), code + ".absent") : null;
        if (key && absent == null) {
            throw new IllegalStateException(code + ": a key amenity needs 'absent' labels");
        }
        List<String> aliases = new ArrayList<>();
        node.path("aliases").forEach(alias -> aliases.add(alias.asText()));
        if (aliases.isEmpty()) {
            throw new IllegalStateException(code + ": no aliases for the chat");
        }
        Pattern pattern = Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + String.join("|", aliases) + ")",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return new Amenity(code, category, required(node, "icon"), aspect, node.path("popular").asInt(999), key,
                labels(node.path("labels"), code), absent, pattern, detail(node.path("detail"), code));
    }

    private static Detail detail(JsonNode node, String code) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String type = required(node, "type");
        Labels label = labels(node.path("label"), code + ".detail");
        if ("number".equals(type)) {
            int min = node.path("min").asInt(1);
            int max = node.path("max").asInt(1000);
            if (min > max || Integer.toString(max).length() > MAX_DETAIL) {
                throw new IllegalStateException(code + ": bad detail range");
            }
            return new Detail(type, min, max, label, labels(node.path("unit"), code + ".unit"), List.of());
        }
        if ("choice".equals(type)) {
            List<Option> options = new ArrayList<>();
            node.path("options").forEach(option -> options.add(
                    new Option(required(option, "code"), labels(option.path("labels"), code + ".option"))));
            if (options.size() < 2 || options.stream().anyMatch(option -> option.code().length() > MAX_DETAIL)) {
                throw new IllegalStateException(code + ": a choice needs at least two short options");
            }
            return new Detail(type, null, null, label, null, List.copyOf(options));
        }
        throw new IllegalStateException(code + ": unknown detail type " + type);
    }

    private static Labels labels(JsonNode node, String owner) {
        String en = node.path("en").asText("");
        String ru = node.path("ru").asText("");
        String hy = node.path("hy").asText("");
        if (en.isBlank() || ru.isBlank() || hy.isBlank()) {
            throw new IllegalStateException(owner + ": labels must be given in en, ru and hy");
        }
        return new Labels(en, ru, hy);
    }

    private static String required(JsonNode node, String field) {
        String value = node.path(field).asText("");
        if (value.isBlank()) {
            throw new IllegalStateException("Amenity catalog: missing '" + field + "'");
        }
        return value;
    }
}
