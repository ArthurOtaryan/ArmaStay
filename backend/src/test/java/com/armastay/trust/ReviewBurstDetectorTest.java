package com.armastay.trust;

import com.armastay.trust.ReviewBurstDetector.Rated;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TRU-4: the wave rule and its boundaries. */
class ReviewBurstDetectorTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 12, 0);
    private final ReviewBurstDetector detector = new ReviewBurstDetector(new TrustProperties());

    private static List<Rated> reviews(int rating, int... daysAgo) {
        List<Rated> list = new ArrayList<>();
        for (int days : daysAgo) {
            list.add(new Rated(NOW.minusDays(days), rating));
        }
        return list;
    }

    @Test
    void threeBadReviewsInAWeekAfterAQuietPeriodAreAWave() {
        ReviewBurstDetector.Burst burst = detector.detect(reviews(1, 1, 3, 6), NOW, null).orElseThrow();
        assertEquals(3, burst.negatives());
        assertEquals(0, burst.usual());
        assertEquals(NOW.minusDays(7), burst.windowStart());
    }

    @Test
    void twoBadOrThreeAverageReviewsOrOldOnesAreNot() {
        assertTrue(detector.detect(reviews(1, 1, 3), NOW, null).isEmpty());
        assertTrue(detector.detect(reviews(3, 1, 3, 6), NOW, null).isEmpty());
        assertTrue(detector.detect(reviews(2, 1, 3, 7), NOW, null).isEmpty(), "exactly 7 days ago is outside");
        assertTrue(detector.detect(List.of(new Rated(null, 1), new Rated(NOW, null)), NOW, null).isEmpty());
    }

    @Test
    void aListingThatAlwaysGetsBadReviewsIsNotAWave() {
        // 13 bad reviews in the previous 90 days: 1.01 per week, so 3 is not more than 3 × 1.01.
        List<Rated> steady = reviews(1, 10, 16, 22, 28, 34, 40, 46, 52, 58, 64, 70, 76, 82);
        steady.addAll(reviews(1, 1, 3, 6));
        assertTrue(detector.detect(steady, NOW, null).isEmpty());
        steady.addAll(reviews(2, 2));
        assertEquals(4, detector.detect(steady, NOW, null).orElseThrow().negatives());
    }

    @Test
    void reviewsAnAdminHasCheckedDoNotStartTheSameWaveAgain() {
        List<Rated> wave = reviews(1, 3, 4, 5);
        assertTrue(detector.detect(wave, NOW, NOW.minusDays(2)).isEmpty());
        wave.addAll(reviews(1, 0, 1));
        assertTrue(detector.detect(wave, NOW, NOW.minusDays(2)).isEmpty(), "only two are new");
        wave.add(new Rated(NOW.minusHours(5), 2));
        assertEquals(NOW.minusDays(2), detector.detect(wave, NOW, NOW.minusDays(2)).orElseThrow().windowStart());
    }
}
