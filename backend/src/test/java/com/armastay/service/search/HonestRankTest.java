package com.armastay.service.search;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HonestRankTest {

    @Test
    void aFewReviewsStayCloseToTheTownAverage() {
        assertEquals(4.0, HonestRank.score(null, 0, 4.0, null, 1.0), 1e-9);
        assertEquals((5.0 + 5 * 4.0) / 6, HonestRank.score(5.0, 1, 4.0, null, 1.0), 1e-9);
        assertEquals(4.5, HonestRank.score(5.0, 5, 4.0, null, 1.0), 1e-9, "5 reviews: half own, half town");
        assertTrue(HonestRank.score(4.8, 40, 4.0, null, 1.0) > HonestRank.score(5.0, 1, 4.0, null, 1.0));
    }

    @Test
    void theIndexOnlyAddsABonusTimesTheWeight() {
        double plain = HonestRank.score(4.0, 10, 4.0, null, 1.0);
        assertEquals(plain, HonestRank.score(4.0, 10, 4.0, 0, 1.0), 1e-9);
        assertEquals(plain + 0.9, HonestRank.score(4.0, 10, 4.0, 90, 1.0), 1e-9);
        assertEquals(plain + 0.45, HonestRank.score(4.0, 10, 4.0, 90, 0.5), 1e-9);
        assertEquals(plain, HonestRank.score(4.0, 10, 4.0, 90, 0), 1e-9);
    }

    @Test
    void theBadgeNeedsAHighIndexAndTwoConfirmedPromises() {
        assertTrue(HonestRank.badge(80, 2));
        assertFalse(HonestRank.badge(79, 5));
        assertFalse(HonestRank.badge(100, 1));
        assertFalse(HonestRank.badge(null, 5));
    }
}
