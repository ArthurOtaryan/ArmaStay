package com.armastay.trust;

import com.armastay.trust.ReviewTrustScorer.Author;
import com.armastay.trust.ReviewTrustScorer.Score;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** TRU-2: every rule of the weight, its boundaries, and that unknown facts never lower it. */
class ReviewTrustScorerTest {

    private static final LocalDateTime BOOKED = LocalDateTime.of(2026, 10, 1, 12, 0);
    private final TrustProperties properties = new TrustProperties();
    private final ReviewTrustScorer scorer = new ReviewTrustScorer(properties);

    private static Author author(boolean competitor, Integer accountDays, Boolean firstStay, Integer... ratings) {
        return new Author(competitor, accountDays == null ? null : BOOKED.minusDays(accountDays), BOOKED, firstStay, Arrays.asList(ratings));
    }

    private void expect(double weight, Set<TrustFlag> flags, Author author) {
        Score score = scorer.score(author);
        assertEquals(weight, score.weight(), 1e-9);
        assertEquals(flags, score.flags());
    }

    @Test
    void anEstablishedGuestCountsFully() {
        expect(1.0, Set.of(), author(false, 400, false, 5, 2, 4));
    }

    @Test
    void aCompetitorNeverCountsWhateverElseIsTrue() {
        expect(0.0, Set.of(TrustFlag.COMPETITOR), author(true, 400, false, 5));
        expect(0.0, EnumSet.of(TrustFlag.COMPETITOR, TrustFlag.NEW_ACCOUNT, TrustFlag.FIRST_STAY, TrustFlag.SERIAL_NEGATIVE),
                author(true, 1, true, 1, 1, 1));
    }

    @ParameterizedTest
    @CsvSource({"0,true", "29,true", "30,false", "31,false", "-5,true"})
    void theNewAccountBoundaryIsThirtyDays(int days, boolean isNew) {
        expect(isNew ? 0.6 : 1.0, isNew ? Set.of(TrustFlag.NEW_ACCOUNT) : Set.of(), author(false, days, false, 4));
    }

    @Test
    void theWeightIfNotNewLeavesOutOnlyTheNewcomerFactors() {
        assertEquals(1.0, scorer.score(author(false, 1, true, 1)).weightIfNotNew(), 1e-9);
        assertEquals(0.5, scorer.score(author(false, 1, true, 1, 1, 1)).weightIfNotNew(), 1e-9, "a serial critic stays one");
        assertEquals(0.0, scorer.score(author(true, 1, true, 1)).weightIfNotNew(), 1e-9, "so does a competitor");
    }

    @Test
    void theFirstStayIsAMildFactor() {
        expect(0.8, Set.of(TrustFlag.FIRST_STAY), author(false, 400, true, 1));
    }

    @ParameterizedTest
    @CsvSource({
            "1;1,false", "1;1;1,true", "2;2;2,true", "1;1;3,false", "1;1;1;1;5,true", "1;1;1;5;5,false", "3;3;3,false"
    })
    void serialNegativeNeedsThreeReviewsAndEightyPercent(String ratings, boolean serial) {
        Integer[] given = Arrays.stream(ratings.split(";")).map(Integer::valueOf).toArray(Integer[]::new);
        expect(serial ? 0.5 : 1.0, serial ? Set.of(TrustFlag.SERIAL_NEGATIVE) : Set.of(), author(false, 400, false, given));
    }

    @Test
    void factorsMultiplyDownToTheFloor() {
        expect(0.48, EnumSet.of(TrustFlag.NEW_ACCOUNT, TrustFlag.FIRST_STAY), author(false, 3, true, 1));
        expect(0.4, EnumSet.of(TrustFlag.FIRST_STAY, TrustFlag.SERIAL_NEGATIVE), author(false, 400, true, 1, 1, 1));
        expect(0.3, EnumSet.of(TrustFlag.NEW_ACCOUNT, TrustFlag.SERIAL_NEGATIVE), author(false, 3, false, 1, 1, 1));
        expect(0.3, EnumSet.of(TrustFlag.NEW_ACCOUNT, TrustFlag.FIRST_STAY, TrustFlag.SERIAL_NEGATIVE),
                author(false, 3, true, 1, 1, 1));
    }

    @Test
    void unknownFactsNeverLowerTheWeight() {
        expect(1.0, Set.of(), author(false, null, null, 1));
        expect(1.0, Set.of(), new Author(false, BOOKED, null, null, null));
        expect(1.0, Set.of(), new Author(false, null, null, null, List.of()));
    }

    @Test
    void theWeightAlwaysStaysInRange() {
        properties.setNewAccountFactor(3);
        assertTrue(scorer.score(author(false, 1, false, 5)).weight() <= 1);
        properties.setFirstStayFactor(0);
        assertEquals(0.3, scorer.score(author(false, 400, true, 5)).weight(), 1e-9);
    }
}
