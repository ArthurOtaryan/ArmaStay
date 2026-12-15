package com.armastay.ai.tools;

import com.armastay.ai.client.AiToolNames;
import com.armastay.ai.client.LlmToolDefinition;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AiToolSchemaProvider {

    public List<LlmToolDefinition> getCompactToolDefinitions() {
        return List.of(compactSearchRooms(), compactSearchAvailableRooms(), searchEvents(), getRoomReviews(),
                getListingHonesty(), listMyFavorites());
    }

    public List<LlmToolDefinition> getToolDefinitions() {
        return List.of(
                searchRooms(),
                getRoomById(),
                listRoomTypes(),
                listCities(),
                searchAvailableRooms(),
                searchEvents(),
                getRoomReviews(),
                getListingHonesty(),
                listMyFavorites()
        );
    }

    /** No user argument on purpose: the server knows whose chat it is (FAV-6). */
    private LlmToolDefinition listMyFavorites() {
        return LlmToolDefinition.function(
                AiToolNames.LIST_MY_FAVORITES,
                "The listings this user has saved (\"моё избранное\", \"my favorites\", \"իմ նախընտրածները\"); "
                        + "with both dates also which of them are free. Read-only.",
                objectSchema(properties(
                        "checkInDate", stringProperty("Optional YYYY-MM-DD."),
                        "checkOutDate", stringProperty("Optional YYYY-MM-DD."),
                        "lang", enumProperty(List.of("en", "ru", "hy"), "Language of the user.")
                ))
        );
    }

    private LlmToolDefinition searchRooms() {
        return LlmToolDefinition.function(
                AiToolNames.SEARCH_ROOMS,
                "Search hotel rooms and private houses by city, marz, stayTag, propertyKind, apartmentRooms, roomType, nightly price, total stay budget, rating, and capacity. "
                        + "Use when stay dates are unknown. Filtering is in the database.",
                objectSchema(properties(
                        "city", stringProperty("Exact city filter from list_cities (English or Russian). Do not use with nearCity."),
                        "nearCity", stringProperty("Find listings near this city center (e.g. Sevan / Севан). Use for 'около', 'рядом с', 'недалеко от', 'near', 'around', 'close to', 'մոտ'."),
                        "radiusKm", numberProperty("Optional radius in km for nearCity (default 30, max 200)"),
                        "propertyKind", enumProperty(List.of("HOTEL", "HOUSE"), "HOTEL = hotel room, HOUSE = entire private house/дом/cottage. NOT roomType. Use HOUSE for дом/house. Omit for both."),
                        "marz", stringProperty("Armenia province. Use for 'область/марз Gegharkunik' and aliases in Russian, English, Armenian."),
                        "stayTag", enumProperty(List.of("LAKE", "SKI", "SPA", "WINE", "MONASTERY", "CITY"), "LAKE=озеро Севан / у озера Севан; use catalogued lakeside cities."),
                        "amenities", amenitiesProperty(),
                        "confirmedAspects", aspectsProperty(),
                        "fairPriceOnly", booleanProperty("Only listings with a usual (GREEN) price: 'не переплатить', 'fair price', 'չգերավճարել'. Not a price limit."),
                        "eventProtection", booleanProperty("Only listings with event protection: 'с защитой, если концерт отменят'."),
                        "apartmentRooms", integerProperty("Apartment size 1-4. однокомнатная/1-room=1, двухкомнатная=2, трёхкомнатная=3, четырёхкомнатная=4. NOT roomType."),
                        "roomType", stringProperty("Hotel room class from list_room_types (Standard, Deluxe, Suite). Never set roomType=House or roomType=дом — use propertyKind=HOUSE."),
                        "maxRoomPrice", numberProperty("Maximum roomPrice PER NIGHT"),
                        "minRoomPrice", numberProperty("Minimum roomPrice PER NIGHT"),
                        "minPriceOperator", enumProperty(List.of("GT", "GTE"), "Comparison for minRoomPrice; default GTE"),
                        "maxPriceOperator", enumProperty(List.of("LT", "LTE"), "Comparison for maxRoomPrice; default LTE"),
                        "searchMode", enumProperty(List.of("add", "replace", "remove", "new-search", "more-results"), "How this request changes the conversation search state"),
                        "remove", stringProperty("Comma-separated filter names to remove from the saved search state"),
                        "totalBudget", numberProperty("Total budget for the whole stay; requires dates to convert to nightly cap"),
                        "minAvgRating", numberProperty("Minimum average review rating between 1 and 5. Use for 'рейтинг от X', 'не ниже X', 'не хуже X', '3+', 'at least X stars', 'X և բարձր'."),
                        "ratingOperator", enumProperty(List.of("GT", "GTE", "LT", "LTE", "EQ"), "Rating comparison; default GTE. Use GTE for minimum/floor wording."),
                        "goodRating", booleanProperty("If true and minAvgRating is omitted, apply configured default good rating"),
                        "minMaxAdults", integerProperty("Minimum maxAdults capacity (e.g. 2 for couple)"),
                        "checkInDate", stringProperty("Optional ISO YYYY-MM-DD — needed if using totalBudget"),
                        "checkOutDate", stringProperty("Optional ISO YYYY-MM-DD — needed if using totalBudget"),
                        "sortBy", enumProperty(List.of("ROOM_PRICE", "AVG_RATING", "ID", "DISTANCE"), "Sort field; DISTANCE only with nearCity"),
                        "sortDirection", enumProperty(List.of("ASC", "DESC"), "Sort direction"),
                        "strictLocation", booleanProperty("Do not search nearby cities for 'only/strictly in this city'."),
                        "limit", integerProperty("Maximum number of rooms to return (max 50)")
                ))
        );
    }

    private LlmToolDefinition getRoomById() {
        return LlmToolDefinition.function(
                AiToolNames.GET_ROOM_BY_ID,
                "Get detailed information for a single room by its id. With checkInDate and checkOutDate it also gives "
                        + "the price traffic light (priceFairness) for those dates.",
                objectSchema(Map.of(
                        "roomId", integerProperty("Room id from search results"),
                        "checkInDate", stringProperty("Optional stay start, yyyy-MM-dd"),
                        "checkOutDate", stringProperty("Optional stay end, yyyy-MM-dd"),
                        "adults", integerProperty("Optional number of adults")
                ), List.of("roomId"))
        );
    }

    private LlmToolDefinition listRoomTypes() {
        return LlmToolDefinition.function(
                AiToolNames.LIST_ROOM_TYPES,
                "List all distinct roomType values available in the database.",
                objectSchema(Map.of())
        );
    }

    private LlmToolDefinition listCities() {
        return LlmToolDefinition.function(
                AiToolNames.LIST_CITIES,
                "List catalog cities plus Armenia marz and stay tags (LAKE, SKI, SPA, WINE, MONASTERY, CITY).",
                objectSchema(Map.of())
        );
    }

    private LlmToolDefinition searchAvailableRooms() {
        return LlmToolDefinition.function(
                AiToolNames.SEARCH_AVAILABLE_ROOMS,
                "Search hotel rooms and private houses available for specific check-in and check-out dates with optional filters. "
                        + "Required when the user has stay dates. Pass totalBudget for whole-trip budget.",
                objectSchema(properties(
                        "checkInDate", stringProperty("Check-in date in ISO format YYYY-MM-DD"),
                        "checkOutDate", stringProperty("Check-out date in ISO format YYYY-MM-DD"),
                        "city", stringProperty("Optional exact city filter. Do not use with nearCity."),
                        "nearCity", stringProperty("Optional: listings near this city (e.g. Sevan). For 'closer to / рядом с'."),
                        "radiusKm", numberProperty("Optional radius in km for nearCity (default 50)"),
                        "propertyKind", enumProperty(List.of("HOTEL", "HOUSE"), "HOTEL = hotel room, HOUSE = entire house/дом. NOT roomType. Omit for both."),
                        "marz", stringProperty("Optional Armenia province (Kotayk, Gegharkunik, Syunik, ...)."),
                        "stayTag", enumProperty(List.of("LAKE", "SKI", "SPA", "WINE", "MONASTERY", "CITY"), "Optional stay intent: LAKE/SKI/SPA/WINE/MONASTERY/CITY."),
                        "amenities", amenitiesProperty(),
                        "confirmedAspects", aspectsProperty(),
                        "fairPriceOnly", booleanProperty("Only listings with a usual (GREEN) price: 'не переплатить', 'fair price', 'չգերավճարել'. Not a price limit."),
                        "eventProtection", booleanProperty("Only listings with event protection: 'с защитой, если концерт отменят'."),
                        "apartmentRooms", integerProperty("Optional apartment size 1-4 (однокомнатная=1 … четырёхкомнатная=4). NOT roomType."),
                        "roomType", stringProperty("Optional hotel room class (Standard/Deluxe/Suite). Do NOT use roomType=House for дом."),
                        "maxRoomPrice", numberProperty("Optional maximum roomPrice PER NIGHT"),
                        "minRoomPrice", numberProperty("Optional minimum roomPrice PER NIGHT"),
                        "minPriceOperator", enumProperty(List.of("GT", "GTE"), "Comparison for minRoomPrice"),
                        "maxPriceOperator", enumProperty(List.of("LT", "LTE"), "Comparison for maxRoomPrice"),
                        "searchMode", enumProperty(List.of("add", "replace", "remove", "new-search", "more-results"), "How this request changes saved filters"),
                        "remove", stringProperty("Comma-separated filter names to remove"),
                        "totalBudget", numberProperty("Optional total budget for the whole stay; converted to nightly max"),
                        "minAvgRating", numberProperty("Optional minimum average rating between 1 and 5. Minimum/floor wording means GTE."),
                        "ratingOperator", enumProperty(List.of("GT", "GTE", "LT", "LTE", "EQ"), "Rating comparison; default GTE"),
                        "goodRating", booleanProperty("If true and minAvgRating is omitted, apply configured default good rating"),
                        "minMaxAdults", integerProperty("Optional minimum maxAdults capacity (e.g. 2 for couple)"),
                        "sortBy", enumProperty(List.of("ROOM_PRICE", "AVG_RATING", "ID", "DISTANCE"), "Sort field"),
                        "sortDirection", enumProperty(List.of("ASC", "DESC"), "Sort direction"),
                        "strictLocation", booleanProperty("Do not search nearby cities for 'only/strictly in this city'."),
                        "limit", integerProperty("Maximum number of rooms to return (max 50)")
                ), List.of("checkInDate", "checkOutDate"))
        );
    }

    private LlmToolDefinition getRoomReviews() {
        return LlmToolDefinition.function(
                AiToolNames.GET_ROOM_REVIEWS,
                "Score, what guests praise and complain about, and the latest reviews of one listing.",
                objectSchema(properties(
                        "roomId", integerProperty("Room id from search results."),
                        "lang", enumProperty(List.of("en", "ru", "hy"), "Language of the user.")
                ), List.of("roomId"))
        );
    }

    private LlmToolDefinition getListingHonesty() {
        return LlmToolDefinition.function(
                AiToolNames.GET_LISTING_HONESTY,
                "What guests confirm or disprove about the host's promises for one listing (\"can I trust it\", "
                        + "\"правда ли там тихо\", \"արդյոք իսկապես հանգիստ է\").",
                objectSchema(properties(
                        "roomId", integerProperty("Room id from search results."),
                        "lang", enumProperty(List.of("en", "ru", "hy"), "Language of the user.")
                ), List.of("roomId"))
        );
    }

    private LlmToolDefinition searchEvents() {
        return LlmToolDefinition.function(
                AiToolNames.SEARCH_EVENTS,
                "Find approved upcoming events in Armenia (concerts, festivals, matches) by name, city or dates.",
                objectSchema(properties(
                        "query", stringProperty("Event or artist name as the user wrote it."),
                        "city", stringProperty("City, English."),
                        "dateFrom", stringProperty("YYYY-MM-DD"),
                        "dateTo", stringProperty("YYYY-MM-DD")
                ))
        );
    }

    private LlmToolDefinition compactSearchRooms() {
        return LlmToolDefinition.function(
                AiToolNames.SEARCH_ROOMS,
                "Search rooms when stay dates are unknown.",
                objectSchema(properties(
                        "city", stringProperty("Exact city, English. Do not combine with nearCity."),
                        "nearCity", stringProperty("City to search around. Use for near/рядом/մոտ."),
                        "propertyKind", enumProperty(List.of("HOTEL", "HOUSE"), "HOUSE = whole house. HOTEL = hotel room."),
                        "amenities", amenitiesProperty(),
                        "confirmedAspects", aspectsProperty(),
                        "fairPriceOnly", booleanProperty("Only listings with a usual (GREEN) price: 'не переплатить', 'fair price', 'չգերավճարել'. Not a price limit."),
                        "eventProtection", booleanProperty("Only listings with event protection: 'с защитой, если концерт отменят'."),
                        "apartmentRooms", integerProperty("1-4. однокомнатная=1, двухкомнатная=2."),
                        "minMaxAdults", integerProperty("Guest count."),
                        "minRoomPrice", numberProperty("Minimum price per night."),
                        "maxRoomPrice", numberProperty("Max price per night."),
                        "minPriceOperator", enumProperty(List.of("GT", "GTE"), "Comparison for minRoomPrice."),
                        "maxPriceOperator", enumProperty(List.of("LT", "LTE"), "Comparison for maxRoomPrice."),
                        "minAvgRating", numberProperty(
                                "Minimum average guest-review score, 1 to 5. "
                                        + "3+, три плюс звёзд, от трёх звёзд, 3+ stars → 3. "
                                        + "Rooms with no reviews are excluded. Omit unless the user asked for a score."
                        ),
                        "goodRating", booleanProperty(
                                "True only for хороший/good rating with no number. Do not use this for an explicit 3+."
                        ),
                        "ratingOperator", enumProperty(List.of("GT", "GTE", "LT", "LTE", "EQ"), "Rating comparison; default GTE."),
                        "searchMode", enumProperty(List.of("add", "replace", "remove", "new-search", "more-results"), "How this request changes saved filters."),
                        "remove", stringProperty("Comma-separated filter names to remove."),
                        "nearEventId", integerProperty("Event id from search_events: search around its venue; dates default to the event."),
                        "limit", integerProperty("Max rooms, up to 8.")
                ))
        );
    }

    private LlmToolDefinition compactSearchAvailableRooms() {
        return LlmToolDefinition.function(
                AiToolNames.SEARCH_AVAILABLE_ROOMS,
                "Search rooms available between two dates.",
                objectSchema(properties(
                        "checkInDate", stringProperty("YYYY-MM-DD"),
                        "checkOutDate", stringProperty("YYYY-MM-DD"),
                        "city", stringProperty("Exact city. Do not combine with nearCity."),
                        "nearCity", stringProperty("City to search around."),
                        "propertyKind", enumProperty(List.of("HOTEL", "HOUSE"), "HOUSE or HOTEL."),
                        "amenities", amenitiesProperty(),
                        "confirmedAspects", aspectsProperty(),
                        "fairPriceOnly", booleanProperty("Only listings with a usual (GREEN) price: 'не переплатить', 'fair price', 'չգերավճարել'. Not a price limit."),
                        "eventProtection", booleanProperty("Only listings with event protection: 'с защитой, если концерт отменят'."),
                        "apartmentRooms", integerProperty("1-4."),
                        "minMaxAdults", integerProperty("Guest count."),
                        "minRoomPrice", numberProperty("Minimum price per night."),
                        "maxRoomPrice", numberProperty("Max price per night."),
                        "minPriceOperator", enumProperty(List.of("GT", "GTE"), "Comparison for minRoomPrice."),
                        "maxPriceOperator", enumProperty(List.of("LT", "LTE"), "Comparison for maxRoomPrice."),
                        "minAvgRating", numberProperty(
                                "Minimum average guest-review score, 1 to 5. "
                                        + "3+, от трёх звёзд → 3. Rooms with no reviews are excluded. "
                                        + "Omit unless the user asked for a score."
                        ),
                        "goodRating", booleanProperty(
                                "True only for хороший/good rating with no number. Do not use this for an explicit 3+."
                        ),
                        "ratingOperator", enumProperty(List.of("GT", "GTE", "LT", "LTE", "EQ"), "Rating comparison; default GTE."),
                        "searchMode", enumProperty(List.of("add", "replace", "remove", "new-search", "more-results"), "How this request changes saved filters."),
                        "remove", stringProperty("Comma-separated filter names to remove."),
                        "nearEventId", integerProperty("Event id from search_events: search around its venue; dates default to the event."),
                        "limit", integerProperty("Max rooms, up to 8.")
                ), List.of("checkInDate", "checkOutDate"))
        );
    }

    private Map<String, Object> properties(Object... keysAndValues) {
        if (keysAndValues.length % 2 != 0) {
            throw new IllegalArgumentException("Property entries must be key/value pairs");
        }
        Map<String, Object> result = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            result.put(String.valueOf(keysAndValues[i]), keysAndValues[i + 1]);
        }
        return result;
    }

    private Map<String, Object> objectSchema(Map<String, Object> properties) {
        return objectSchema(properties, List.of());
    }

    private Map<String, Object> objectSchema(Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = new HashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (!required.isEmpty()) {
            schema.put("required", required);
        }
        return schema;
    }

    private Map<String, Object> stringProperty(String description) {
        Map<String, Object> property = new HashMap<>();
        property.put("type", "string");
        property.put("description", description);
        return property;
    }

    private Map<String, Object> numberProperty(String description) {
        Map<String, Object> property = new HashMap<>();
        property.put("type", "number");
        property.put("description", description);
        return property;
    }

    private Map<String, Object> integerProperty(String description) {
        Map<String, Object> property = new HashMap<>();
        property.put("type", "integer");
        property.put("description", description);
        return property;
    }

    private Map<String, Object> booleanProperty(String description) {
        Map<String, Object> property = new HashMap<>();
        property.put("type", "boolean");
        property.put("description", description);
        return property;
    }

    /** Amenity codes from the shared AmenityCatalog (AMN-5): the same dictionary as the fast path and the intent schema. */
    private Map<String, Object> amenitiesProperty() {
        Map<String, Object> items = new HashMap<>();
        items.put("type", "string");
        items.put("enum", com.armastay.amenities.AmenityCatalog.shared().codes());
        Map<String, Object> property = new HashMap<>();
        property.put("type", "array");
        property.put("items", items);
        property.put("description", "Amenities the listing must have, all of them (AND): 'с кондиционером' = AIR_CONDITIONING, "
                + "'с парковкой'/'կայանատեղիով' = PARKING, 'с Wi-Fi' = WIFI. To drop one, send the remaining list; to drop all, remove=amenities.");
        return property;
    }

    /** Aspects other guests must have confirmed (CON-2); the fixed list of listing honesty. */
    private Map<String, Object> aspectsProperty() {
        Map<String, Object> items = new HashMap<>();
        items.put("type", "string");
        items.put("enum", java.util.Arrays.stream(com.armastay.honesty.HonestyAspect.values()).map(Enum::name).toList());
        Map<String, Object> property = new HashMap<>();
        property.put("type", "array");
        property.put("items", items);
        property.put("description", "Qualities guests must have confirmed in reviews (AND): quiet/тихое/հանգիստ = NOISE, "
                + "clean/чистое/մաքուր = CLEANLINESS. A plain amenity goes to amenities. To drop one, send the rest; to drop all, remove=confirmedAspects.");
        return property;
    }

    private Map<String, Object> enumProperty(List<String> values, String description) {
        Map<String, Object> property = new HashMap<>();
        property.put("type", "string");
        property.put("enum", values);
        property.put("description", description);
        return property;
    }
}
