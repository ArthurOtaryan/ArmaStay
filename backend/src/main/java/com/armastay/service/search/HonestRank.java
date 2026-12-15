package com.armastay.service.search;

/**
 * "Checked by guests" order (PRD-1): a rating that few reviews cannot push up or down, plus a bonus for promises that
 * guests confirmed. No price, discount or payment takes part. RoomRepositoryImpl builds the same formula in SQL.
 */
public final class HonestRank {

    /** Weight of the town's average, in reviews: a listing with 5 reviews counts half by its own rating. */
    public static final int PRIOR_REVIEWS = 5;

    /** The badge "Checked by guests". */
    public static final int BADGE_MIN_INDEX = 80;
    public static final int BADGE_MIN_CONFIRMED = 2;

    private HonestRank() {
    }

    /** @param honestyIndex 0..100 from a published report; null = no bonus and no penalty */
    public static double score(Double avgRating, int reviewCount, double townAverage, Integer honestyIndex, double weight) {
        return rating(avgRating, reviewCount, townAverage) + weight * (honestyIndex == null ? 0 : honestyIndex / 100.0);
    }

    /** Bayesian average: also the order "by rating". A listing without reviews gets its town's average. */
    public static double rating(Double avgRating, int reviewCount, double townAverage) {
        double own = avgRating == null ? 0 : avgRating * reviewCount;
        return (own + PRIOR_REVIEWS * townAverage) / (reviewCount + PRIOR_REVIEWS);
    }

    public static boolean badge(Integer honestyIndex, long confirmedPromises) {
        return honestyIndex != null && honestyIndex >= BADGE_MIN_INDEX && confirmedPromises >= BADGE_MIN_CONFIRMED;
    }
}
