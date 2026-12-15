package com.armastay.trust;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * An unusual wave of bad reviews (TRU-4), pure code: at least {@code burst-min-negatives} reviews with 1-2 stars in the
 * last {@code burst-window-days}, and more than {@code burst-factor} times what the listing usually gets in such a
 * window (its previous {@code burst-baseline-days}). A wave is a reason to look, not a verdict.
 */
@Component
public class ReviewBurstDetector {

    static final int NEGATIVE = 2;

    public record Rated(LocalDateTime writtenAt, Integer rating) {
    }

    public record Burst(LocalDateTime windowStart, int negatives, double usual) {
    }

    private final TrustProperties properties;

    public ReviewBurstDetector(TrustProperties properties) {
        this.properties = properties;
    }

    /** @param checkedUntil reviews up to this moment were already checked by an admin; null = none */
    public Optional<Burst> detect(List<Rated> reviews, LocalDateTime now, LocalDateTime checkedUntil) {
        int window = Math.max(1, properties.getBurstWindowDays());
        int baseline = Math.max(1, properties.getBurstBaselineDays());
        LocalDateTime windowStart = now.minusDays(window);
        LocalDateTime from = checkedUntil != null && checkedUntil.isAfter(windowStart) ? checkedUntil : windowStart;
        int recent = (int) reviews.stream().filter(ReviewBurstDetector::negative)
                .filter(review -> review.writtenAt().isAfter(from) && !review.writtenAt().isAfter(now)).count();
        long before = reviews.stream().filter(ReviewBurstDetector::negative)
                .filter(review -> !review.writtenAt().isAfter(windowStart) && review.writtenAt().isAfter(windowStart.minusDays(baseline)))
                .count();
        double usual = (double) before / baseline * window;
        return recent >= properties.getBurstMinNegatives() && recent > properties.getBurstFactor() * usual + 1e-9
                ? Optional.of(new Burst(from, recent, usual)) : Optional.empty();
    }

    static boolean negative(Rated review) {
        return review.writtenAt() != null && review.rating() != null && review.rating() <= NEGATIVE;
    }
}
