package com.armastay.trust;

import com.armastay.trust.ReviewClusterer.Stay;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** TRU-3: what links two reviews, and what must not. */
class ReviewClustererTest {

    private static final LocalDate DAY = LocalDate.of(2026, 5, 10);
    private final ReviewClusterer clusterer = new ReviewClusterer();

    private static Stay stay(long id, String card, String device, String ip, int from, int nights) {
        return new Stay(id, card, device, ip, DAY.plusDays(from), DAY.plusDays(from + nights));
    }

    private Map<Long, Long> clusters(Stay... stays) {
        return clusterer.clusters(List.of(stays), Set.of());
    }

    @Test
    void theSameCardLinksWhateverTheDates() {
        assertEquals(Map.of(5L, 3L, 3L, 3L), clusters(stay(5, "c", "d1", "i1", 0, 2), stay(3, "c", "d2", "i2", 90, 2)));
    }

    @Test
    void aRareDeviceLinksAndAPopularOneDoesNot() {
        Stay a = stay(1, "c1", "d", "i1", 0, 2);
        Stay b = stay(2, "c2", "d", "i2", 90, 2);
        assertEquals(Map.of(1L, 1L, 2L, 1L), clusterer.clusters(List.of(a, b), Set.of()));
        assertEquals(Map.of(1L, 1L, 2L, 2L), clusterer.clusters(List.of(a, b), Set.of("d")));
    }

    @Test
    void anIpAddressNeedsOverlappingDates() {
        assertEquals(Map.of(1L, 1L, 2L, 1L), clusters(stay(1, null, null, "i", 0, 3), stay(2, null, null, "i", 2, 3)));
        assertEquals(Map.of(1L, 1L, 2L, 2L), clusters(stay(1, null, null, "i", 0, 3), stay(2, null, null, "i", 3, 3)),
                "one leaves on the day the other arrives: the same hotel Wi-Fi, not one company");
    }

    @Test
    void linksAreTransitive() {
        assertEquals(Map.of(1L, 1L, 2L, 1L, 3L, 1L, 4L, 4L), clusters(
                stay(3, "x", "d3", null, 0, 1), stay(1, "x", "d1", null, 10, 1), stay(2, "y", "d1", null, 20, 1), stay(4, "z", "d4", null, 30, 1)));
    }

    @Test
    void missingSignalsNeverLink() {
        assertEquals(Map.of(1L, 1L, 2L, 2L, 3L, 3L), clusters(
                new Stay(1L, null, null, null, null, null), new Stay(2L, null, null, null, null, null),
                new Stay(3L, " ", " ", "i", null, null)));
    }
}
