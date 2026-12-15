package com.armastay.service.search;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConversationSearchStateTest {
    @Test
    void addPreservesFiltersAndMoreResultsKeepsThem() {
        Map<String, Object> initial = ConversationSearchState.merge(
                Map.of(), Map.of("city", "Yerevan", "maxRoomPrice", 100, "page", 0));
        Map<String, Object> next = ConversationSearchState.merge(
                initial, Map.of("minAvgRating", 4, "searchMode", "add"));
        assertEquals("Yerevan", next.get("city"));
        assertEquals(4, next.get("minAvgRating"));
        assertEquals(100, next.get("maxRoomPrice"));
        // Paging walks the saved results; the database query itself stays on page 0.
        Map<String, Object> more = ConversationSearchState.merge(next, Map.of("searchMode", "more-results"));
        assertEquals(0, more.get("page"));
        assertEquals(100, more.get("maxRoomPrice"));
    }

    @Test
    void newSearchAndRemoveClearStaleFilters() {
        Map<String, Object> state = ConversationSearchState.merge(
                Map.of("city", "Yerevan", "maxRoomPrice", 100),
                Map.of("searchMode", "new-search", "city", "Sevan"));
        assertEquals("Sevan", state.get("city"));
        assertFalse(state.containsKey("maxRoomPrice"));
        state = ConversationSearchState.merge(state, Map.of("remove", "city"));
        assertFalse(state.containsKey("city"));
    }

    @Test
    void removeWinsWhenIncomingDeltaAlsoContainsStaleFilterValue() {
        Map<String, Object> state = ConversationSearchState.merge(
                Map.of("city", "Yerevan", "maxRoomPrice", 100, "minAvgRating", 3),
                Map.of(
                        "searchMode", "remove",
                        "remove", "maxRoomPrice",
                        "maxRoomPrice", 100,
                        "minAvgRating", 4
                ));

        assertFalse(state.containsKey("maxRoomPrice"));
        assertEquals(4, state.get("minAvgRating"));
        assertEquals("Yerevan", state.get("city"));
    }

    @Test
    void storesFullResultsAndReturnsTheNextPage() {
        Map<String, Object> state = ConversationSearchState.merge(
                Map.of("city", "Yerevan", "maxRoomPrice", 100),
                Map.of());
        state = ConversationSearchState.recordResults(
                state,
                List.of(Map.of("id", 1), Map.of("id", 2), Map.of("id", 3),
                        Map.of("id", 4), Map.of("id", 5), Map.of("id", 6)),
                6,
                3);

        assertEquals(6L, state.get("totalCount"));
        assertEquals(3, state.get("offset"));
        assertEquals(List.of(Map.of("id", 4), Map.of("id", 5), Map.of("id", 6)),
                ConversationSearchState.nextPage(state));

        Map<String, Object> advanced = ConversationSearchState.advance(state);
        assertEquals(6, advanced.get("offset"));
        assertTrue(ConversationSearchState.nextPage(advanced).isEmpty());
    }

    @Test
    void emptyNextPageMeansAllStoredResultsWereShown() {
        Map<String, Object> state = ConversationSearchState.recordResults(
                Map.of(), List.of(Map.of("id", 1), Map.of("id", 2)), 2, 3);

        assertTrue(ConversationSearchState.nextPage(state).isEmpty());
        assertEquals(2, state.get("shownCount"));
    }

    @Test
    void removingRatingFilterClearsAllRatingState() {
        Map<String, Object> state = ConversationSearchState.merge(
                Map.of("city", "Sevan", "minAvgRating", 4.0,
                        "ratingOperator", "GTE", "goodRating", true),
                Map.of("searchMode", "remove", "remove", "rating"));

        assertFalse(state.containsKey("minAvgRating"));
        assertFalse(state.containsKey("ratingOperator"));
        assertFalse(state.containsKey("goodRating"));
        assertEquals("Sevan", state.get("city"));
    }

    @Test
    void storesStructuredLocationAndClearsSnapshotWhenLocationChanges() {
        Map<String, Object> state = ConversationSearchState.merge(
                Map.of(), Map.of(
                        "nearCity", "Yerevan",
                        "radiusKm", 30,
                        "results", List.of(Map.of("id", 1)),
                        "offset", 1));

        assertEquals("NEAR_CITY", ((Map<?, ?>) state.get("location")).get("type"));
        assertEquals("Yerevan", ((Map<?, ?>) state.get("location")).get("name"));

        Map<String, Object> changed = ConversationSearchState.merge(
                state, Map.of("searchMode", "new-search", "marz", "Shirak"));
        assertFalse(changed.containsKey("results"));
        assertEquals("MARZ", ((Map<?, ?>) changed.get("location")).get("type"));
    }

    @Test
    void locationChangeClearsFallbackMetadata() {
        Map<String, Object> state = ConversationSearchState.merge(
                Map.of("city", "Abovyan", "fallbackSearch", true,
                        "fallbackOrigin", "Abovyan", "fallbackRadiusKm", 100),
                Map.of("city", "Yerevan", "searchMode", "new-search"));

        assertFalse(state.containsKey("fallbackSearch"));
        assertFalse(state.containsKey("fallbackOrigin"));
        assertFalse(state.containsKey("fallbackRadiusKm"));
    }
}
