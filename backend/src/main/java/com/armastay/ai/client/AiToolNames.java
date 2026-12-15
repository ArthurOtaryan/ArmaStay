package com.armastay.ai.client;

public final class AiToolNames {

    public static final String SEARCH_ROOMS = "search_rooms";
    public static final String GET_ROOM_BY_ID = "get_room_by_id";
    public static final String LIST_ROOM_TYPES = "list_room_types";
    public static final String LIST_CITIES = "list_cities";
    public static final String SEARCH_AVAILABLE_ROOMS = "search_available_rooms";
    public static final String SEARCH_EVENTS = "search_events";
    public static final String GET_ROOM_REVIEWS = "get_room_reviews";
    /** SUG-6: "11 days in Armenia, nature and monasteries" -> places, nights and order (deterministic, see trips/). */
    public static final String SUGGEST_TRIP = "suggest_trip";

    /** CON-3: the published honesty report of one listing (read-only). */
    public static final String GET_LISTING_HONESTY = "get_listing_honesty";

    /** FAV-6: the favorites of the person whose chat this is (read-only). */
    public static final String LIST_MY_FAVORITES = "list_my_favorites";

    private AiToolNames() {
    }
}
