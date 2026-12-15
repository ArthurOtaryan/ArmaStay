package com.armastay.service.search;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure merge rules for the conversation-scoped search state. */
public final class ConversationSearchState {
    private ConversationSearchState() {}

    public static Map<String, Object> read(ObjectMapper mapper, String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return new LinkedHashMap<>(mapper.readValue(json, new TypeReference<Map<String, Object>>() {}));
        } catch (Exception ignored) {
            return new LinkedHashMap<>();
        }
    }

    public static Map<String, Object> merge(Map<String, Object> current, Map<String, Object> incoming) {
        Map<String, Object> result = new LinkedHashMap<>(current == null ? Map.of() : current);
        String mode = string(incoming, "searchMode");
        if ("new-search".equals(mode)) result.clear();
        Object remove = incoming == null ? null : incoming.get("remove");
        if (remove instanceof String text) {
            remove = List.of(text.split("\\s*,\\s*"));
        }
        if (remove instanceof List<?> fields) {
            fields.forEach(field -> removeField(result, String.valueOf(field)));
        }
        List<String> removedFields = remove instanceof List<?> fields
                ? fields.stream().map(String::valueOf).flatMap(field -> {
                    if ("rating".equalsIgnoreCase(field)
                            || "minAvgRating".equalsIgnoreCase(field)
                            || "ratingOperator".equalsIgnoreCase(field)
                            || "goodRating".equalsIgnoreCase(field)) {
                        return java.util.stream.Stream.of("rating", "minAvgRating", "ratingOperator", "goodRating");
                    }
                    return java.util.stream.Stream.of(field);
                }).toList()
                : List.of();
        boolean advancing = "more-results".equals(mode);
        boolean locationChanged = incoming != null && !advancing
                && incoming.keySet().stream().anyMatch(ConversationSearchState::isLocationField);
        if (locationChanged) {
            result.remove("results");
            result.remove("totalCount");
            result.remove("shownCount");
            result.remove("offset");
            result.remove("pageSize");
            result.remove("fallbackSearch");
            result.remove("fallbackOrigin");
            result.remove("fallbackRadiusKm");
            result.remove("requestedLocation");
            result.remove("locationHasObjects");
            result.remove("offer");
        }
        if (incoming != null) {
            incoming.forEach((key, value) -> {
                if (!"searchMode".equals(key) && !"remove".equals(key)
                        && !(advancing && "page".equals(key))
                        && !removedFields.contains(key) && value != null) result.put(key, value);
            });
        }
        result.remove("searchMode");
        result.remove("remove");
        syncLocation(result);
        if (!result.containsKey("page")) result.put("page", 0);
        return result;
    }

    private static boolean isLocationField(String key) {
        return "city".equals(key) || "cityIn".equals(key) || "nearCity".equals(key) || "nearEventId".equals(key)
                || "marz".equals(key) || "stayTag".equals(key) || "location".equals(key);
    }

    private static void syncLocation(Map<String, Object> state) {
        if (state.containsKey("nearEventId")) {
            state.put("location", Map.of("type", "EVENT", "eventId", state.get("nearEventId")));
        } else if (state.containsKey("nearCity")) {
            state.put("location", Map.of(
                    "type", "NEAR_CITY",
                    "name", state.get("nearCity"),
                    "radiusKm", state.getOrDefault("radiusKm", 30)));
        } else if (state.containsKey("marz")) {
            state.put("location", Map.of(
                    "type", "MARZ",
                    "name", state.get("marz")));
        } else if (state.containsKey("stayTag")
                && "LAKE".equalsIgnoreCase(String.valueOf(state.get("stayTag")))) {
            state.put("location", Map.of("type", "LANDMARK", "name", "Lake Sevan"));
        } else if (state.containsKey("city")) {
            state.put("location", Map.of("type", "CITY", "name", state.get("city")));
        } else if (state.containsKey("cityIn")) {
            state.put("location", Map.of("type", "CITY_SET", "cities", state.get("cityIn")));
        } else {
            state.remove("location");
        }
    }

    private static void removeField(Map<String, Object> state, String field) {
        state.remove(field);
        if ("rating".equalsIgnoreCase(field)
                || "minAvgRating".equalsIgnoreCase(field)
                || "ratingOperator".equalsIgnoreCase(field)
                || "goodRating".equalsIgnoreCase(field)) {
            state.remove("minAvgRating");
            state.remove("ratingOperator");
            state.remove("goodRating");
        }
    }

    /** Bookkeeping kept next to the filters; never sent to a search tool. */
    private static final List<String> NON_FILTER_KEYS = List.of(
            "results", "totalCount", "shownCount", "offset", "pageSize", "page", "location",
            "fallbackSearch", "fallbackOrigin", "fallbackRadiusKm", "requestedLocation", "locationHasObjects",
            "searchMode", "remove", "offer",
            "pendingQuestion", "pendingDates");

    /**
     * Filters only, ready to pass to search_rooms / search_available_rooms. Paging is done over the
     * saved results, so the tool always fetches the first page.
     */
    public static Map<String, Object> toolArguments(Map<String, Object> state) {
        Map<String, Object> arguments = new LinkedHashMap<>(state == null ? Map.of() : state);
        NON_FILTER_KEYS.forEach(arguments::remove);
        return arguments;
    }

    /** True when the state holds at least one search filter (not just bookkeeping). */
    public static boolean hasFilters(Map<String, Object> state) {
        Map<String, Object> filters = toolArguments(state);
        filters.remove("language");
        filters.remove("limit");
        return !filters.isEmpty();
    }

    public static String write(ObjectMapper mapper, Map<String, Object> state) {
        try { return mapper.writeValueAsString(state); }
        catch (Exception exception) { throw new IllegalStateException("Unable to persist search state", exception); }
    }

    public static Map<String, Object> recordResults(
            Map<String, Object> state,
            List<?> results,
            long totalCount,
            int pageSize
    ) {
        Map<String, Object> result = new LinkedHashMap<>(state == null ? Map.of() : state);
        List<?> safeResults = results == null ? List.of() : results;
        int safePageSize = Math.max(1, pageSize);
        result.put("results", new ArrayList<>(safeResults));
        result.put("totalCount", Math.max(totalCount, safeResults.size()));
        result.put("shownCount", Math.min(safePageSize, safeResults.size()));
        result.put("offset", Math.min(safePageSize, safeResults.size()));
        result.put("pageSize", safePageSize);
        return result;
    }

    public static List<?> nextPage(Map<String, Object> state) {
        if (state == null || !(state.get("results") instanceof List<?> results)) {
            return List.of();
        }
        int offset = number(state.get("offset"));
        int pageSize = Math.max(1, number(state.get("pageSize")));
        int end = Math.min(offset + pageSize, results.size());
        return offset >= end ? List.of() : new ArrayList<>(results.subList(offset, end));
    }

    public static Map<String, Object> advance(Map<String, Object> state) {
        Map<String, Object> result = new LinkedHashMap<>(state == null ? Map.of() : state);
        int offset = number(result.get("offset"));
        int pageSize = Math.max(1, number(result.get("pageSize")));
        int total = result.get("results") instanceof List<?> values ? values.size() : offset;
        int nextOffset = Math.min(offset + pageSize, total);
        result.put("offset", nextOffset);
        result.put("shownCount", nextOffset);
        return result;
    }

    private static String string(Map<String, Object> values, String key) {
        Object value = values == null ? null : values.get(key);
        return value == null ? null : value.toString().trim().toLowerCase();
    }

    private static int number(Object value) {
        return value instanceof Number n ? n.intValue() : value == null ? 0 : Integer.parseInt(value.toString());
    }
}
