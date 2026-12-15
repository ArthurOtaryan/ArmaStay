package com.armastay.trust;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The weight of one review in the honesty check (TRU-2): plain arithmetic, no model and no database.
 * <pre>
 * weight = 1
 * competitor                                → 0 (final)
 * account younger than N days when booking  → × new-account-factor
 * first stay on the platform                → × first-stay-factor
 * ≥ k reviews, ≥ share of them with 1-2 stars → × serial-factor
 * not a competitor                          → at least min-weight
 * </pre>
 * Being new is no proof of a lie, and fresh fake accounts look the same as honest first-time guests. So the two newcomer
 * factors may not decide about a flag alone: {@link Score#weightIfNotNew()} shows what they changed, and such a flag
 * waits for an admin (TRU-6).
 * Unknown facts (old accounts without a date, a review without a known booking) never lower the weight.
 */
@Component
public class ReviewTrustScorer {

    /**
     * @param competitor       owned an approved listing of the same kind nearby when the review was written
     * @param accountCreatedAt null = unknown
     * @param bookedAt         when the reviewed stay was booked; null = unknown
     * @param firstStay        TRUE: no earlier completed stay; null = unknown
     * @param ratings          every rating the author has given, this review included
     */
    public record Author(boolean competitor, LocalDateTime accountCreatedAt, LocalDateTime bookedAt, Boolean firstStay,
                         List<Integer> ratings) {
        public Author {
            ratings = ratings == null ? List.of() : List.copyOf(ratings);
        }
    }

    /** @param weightIfNotNew the same weight without the new-account and first-stay factors */
    public record Score(double weight, double weightIfNotNew, Set<TrustFlag> flags) {
    }

    private static final int NEGATIVE = 2;

    private final TrustProperties properties;

    public ReviewTrustScorer(TrustProperties properties) {
        this.properties = properties;
    }

    public Score score(Author author) {
        Set<TrustFlag> flags = EnumSet.noneOf(TrustFlag.class);
        double weight = 1.0;
        double weightIfNotNew = 1.0;
        if (author.accountCreatedAt() != null && author.bookedAt() != null
                && ChronoUnit.DAYS.between(author.accountCreatedAt(), author.bookedAt()) < properties.getNewAccountDays()) {
            flags.add(TrustFlag.NEW_ACCOUNT);
            weight *= properties.getNewAccountFactor();
        }
        if (Boolean.TRUE.equals(author.firstStay())) {
            flags.add(TrustFlag.FIRST_STAY);
            weight *= properties.getFirstStayFactor();
        }
        long negative = author.ratings().stream().filter(rating -> rating != null && rating <= NEGATIVE).count();
        if (author.ratings().size() >= properties.getSerialMinReviews()
                && negative >= properties.getSerialNegativeShare() * author.ratings().size() - 1e-9) {
            flags.add(TrustFlag.SERIAL_NEGATIVE);
            weight *= properties.getSerialFactor();
            weightIfNotNew *= properties.getSerialFactor();
        }
        if (author.competitor()) {
            flags.add(TrustFlag.COMPETITOR);
            return new Score(0, 0, flags);
        }
        return new Score(bounded(weight), bounded(weightIfNotNew), flags);
    }

    private double bounded(double weight) {
        return Math.min(1, Math.max(properties.getMinWeight(), weight));
    }
}
