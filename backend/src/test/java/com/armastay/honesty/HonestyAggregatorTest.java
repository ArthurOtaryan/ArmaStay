package com.armastay.honesty;

import com.armastay.entity.HonestyOverrideAction;
import com.armastay.entity.MentionStance;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HonestyAggregatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 24);
    private static final HonestyAggregator.Claim QUIET = new HonestyAggregator.Claim(HonestyAspect.NOISE, "тихая улица", "на тихой улице");
    private static final HonestyAggregator.Claim WIFI = new HonestyAggregator.Claim(HonestyAspect.WIFI, "быстрый Wi-Fi", "быстрый Wi-Fi");
    private static final HonestyAggregator.Claim VIEW = new HonestyAggregator.Claim(HonestyAspect.VIEW, "вид на Арарат", "вид на Арарат");

    private final HonestyAggregator aggregator = new HonestyAggregator(new HonestyProperties());
    private long nextReview = 1;

    private HonestyAggregator.Mention vote(HonestyAspect aspect, MentionStance stance, int daysAgo) {
        return new HonestyAggregator.Mention(nextReview++, aspect, stance, aspect + " " + stance + " " + daysAgo, TODAY.minusDays(daysAgo));
    }

    private List<HonestyAggregator.Mention> votes(HonestyAspect aspect, int supporting, int contradicting) {
        List<HonestyAggregator.Mention> list = new ArrayList<>();
        for (int i = 0; i < supporting; i++) {
            list.add(vote(aspect, MentionStance.SUPPORTS, 10 + i));
        }
        for (int i = 0; i < contradicting; i++) {
            list.add(vote(aspect, MentionStance.CONTRADICTS, 20 + i));
        }
        return list;
    }

    private HonestyAggregator.ClaimResult only(List<HonestyAggregator.Mention> mentions) {
        return aggregator.aggregate(List.of(QUIET), mentions, List.of(), TODAY).claims().get(0);
    }

    // ---------------------------------------------------------------- independence (TRU-3)

    private static HonestyAggregator.Mention vote(long review, MentionStance stance, double trust, long cluster) {
        return new HonestyAggregator.Mention(review, HonestyAspect.NOISE, stance, "quote " + review, LocalDate.of(2026, 11, 1),
                trust, cluster);
    }

    private static HonestyAggregator.ClaimResult quiet(List<HonestyAggregator.Mention> mentions) {
        return new HonestyAggregator(new HonestyProperties()).aggregate(
                List.of(new HonestyAggregator.Claim(HonestyAspect.NOISE, "quiet", "quiet")), mentions, List.of(),
                LocalDate.of(2026, 11, 1)).claims().get(0);
    }

    @Test
    void linkedReviewsAreOneVoteSoTwoFakeAccountsCannotFlag() {
        HonestyAggregator.ClaimResult linked = quiet(List.of(
                vote(1, MentionStance.CONTRADICTS, 0.48, 1), vote(2, MentionStance.CONTRADICTS, 0.6, 1),
                vote(3, MentionStance.CONTRADICTS, 0.3, 1)));
        assertEquals(1, linked.contradicting());
        assertEquals(0.6, linked.weightedContradiction(), 1e-9);
        assertEquals(ClaimStatus.NO_DATA, linked.status(), "one voice is never enough");
        HonestyAggregator.ClaimResult independent = quiet(List.of(
                vote(1, MentionStance.CONTRADICTS, 0.48, 1), vote(2, MentionStance.CONTRADICTS, 0.48, 2)));
        assertEquals(ClaimStatus.CONTRADICTED, independent.status(), "two new but independent guests are still heard");
    }

    @Test
    void aReviewOfWeightZeroIsNoVoteAtAll() {
        HonestyAggregator.ClaimResult result = quiet(List.of(
                vote(1, MentionStance.CONTRADICTS, 0, 1), vote(2, MentionStance.CONTRADICTS, 1, 2)));
        assertEquals(1, result.contradicting());
        assertEquals(ClaimStatus.NO_DATA, result.status());
        assertEquals(List.of("quote 2"), result.contradictingQuotes().stream().map(HonestyAggregator.Quote::text).toList());
    }

    @Test
    void trustWeightsDecideTheShareOfContradictions() {
        List<HonestyAggregator.Mention> mentions = new java.util.ArrayList<>(List.of(
                vote(1, MentionStance.SUPPORTS, 1, 1), vote(2, MentionStance.SUPPORTS, 1, 2)));
        for (long i = 3; i <= 5; i++) {
            mentions.add(vote(i, MentionStance.CONTRADICTS, 0.3, i));
        }
        assertEquals(ClaimStatus.DISPUTED, quiet(mentions).status(), "0.9 of 2.9 is below 60%");
        mentions.replaceAll(mention -> mention.stance() == MentionStance.CONTRADICTS
                ? vote(mention.reviewId(), MentionStance.CONTRADICTS, 1, mention.clusterId()) : mention);
        assertEquals(ClaimStatus.CONTRADICTED, quiet(mentions).status(), "3 of 5 is exactly 60%");
    }

    @Test
    void aClusterSpeaksWithItsHeavierStanceAndATieIsAComplaint() {
        assertEquals(1, quiet(List.of(vote(1, MentionStance.SUPPORTS, 1, 1), vote(2, MentionStance.CONTRADICTS, 0.5, 1))).supporting());
        HonestyAggregator.ClaimResult tie = quiet(List.of(vote(1, MentionStance.SUPPORTS, 1, 1), vote(2, MentionStance.CONTRADICTS, 1, 1)));
        assertEquals(1, tie.contradicting());
        assertEquals(0, tie.supporting());
        HonestyAggregator.ClaimResult neutral = quiet(List.of(vote(1, MentionStance.NEUTRAL, 1, 1), vote(2, MentionStance.SUPPORTS, 0.4, 1)));
        assertEquals(1, neutral.supporting());
    }

    @Test
    void oneReviewIsNeverEnoughToJudge() {
        assertEquals(ClaimStatus.NO_DATA, only(List.of()).status());
        assertEquals(ClaimStatus.NO_DATA, only(votes(HonestyAspect.NOISE, 0, 1)).status(), "one angry review: no flag");
        assertEquals(ClaimStatus.NO_DATA, only(votes(HonestyAspect.NOISE, 1, 0)).status());
    }

    @Test
    void neutralMentionsDoNotCount() {
        List<HonestyAggregator.Mention> mentions = new ArrayList<>(votes(HonestyAspect.NOISE, 1, 0));
        mentions.add(vote(HonestyAspect.NOISE, MentionStance.NEUTRAL, 1));
        mentions.add(vote(HonestyAspect.NOISE, MentionStance.NEUTRAL, 2));

        assertEquals(ClaimStatus.NO_DATA, only(mentions).status());
    }

    @Test
    void confirmedDisputedAndContradicted() {
        assertEquals(ClaimStatus.CONFIRMED, only(votes(HonestyAspect.NOISE, 3, 0)).status());
        assertEquals(ClaimStatus.DISPUTED, only(votes(HonestyAspect.NOISE, 3, 1)).status(), "one contradiction among many");
        assertEquals(ClaimStatus.DISPUTED, only(votes(HonestyAspect.NOISE, 2, 2)).status(), "50/50 is below the 60% share");
        HonestyAggregator.ClaimResult contradicted = only(votes(HonestyAspect.NOISE, 1, 3));
        assertEquals(ClaimStatus.CONTRADICTED, contradicted.status());
        assertEquals(1, contradicted.supporting());
        assertEquals(3, contradicted.contradicting());
        assertTrue(contradicted.visibleToGuests());
    }

    @Test
    void contradictedNeedsTwoGuestsEvenWithFullShare() {
        HonestyProperties strict = new HonestyProperties();
        strict.setMinMentions(1);
        HonestyAggregator lenientData = new HonestyAggregator(strict);

        HonestyAggregator.ClaimResult single = lenientData.aggregate(List.of(QUIET), votes(HonestyAspect.NOISE, 0, 1), List.of(), TODAY).claims().get(0);

        assertEquals(ClaimStatus.DISPUTED, single.status(), "100% of one review is still not two guests");
    }

    @Test
    void recentReviewsOutweighOldOnes() {
        assertEquals(1.0, aggregator.weight(TODAY, TODAY), 1e-9);
        assertEquals(0.5, aggregator.weight(TODAY.minusDays(365), TODAY), 1e-9);
        assertEquals(1.0, aggregator.weight(TODAY.plusDays(3), TODAY), 1e-9, "future dates count fully");
        assertEquals(1.0, aggregator.weight(null, TODAY), 1e-9);

        List<HonestyAggregator.Mention> oldPraiseNewComplaints = List.of(
                vote(HonestyAspect.NOISE, MentionStance.SUPPORTS, 900),
                vote(HonestyAspect.NOISE, MentionStance.SUPPORTS, 800),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 5),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3));
        HonestyAggregator.ClaimResult result = only(oldPraiseNewComplaints);
        assertEquals(ClaimStatus.CONTRADICTED, result.status(), "2 vs 2 by count, but the complaints are new");
        assertTrue(result.weightedContradiction() > result.weightedSupport() * 3);

        List<HonestyAggregator.Mention> oldComplaintsNewPraise = List.of(
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 900),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 800),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 700),
                vote(HonestyAspect.NOISE, MentionStance.SUPPORTS, 5),
                vote(HonestyAspect.NOISE, MentionStance.SUPPORTS, 3));
        assertEquals(ClaimStatus.DISPUTED, only(oldComplaintsNewPraise).status(), "fixed long ago: no longer contradicted");
    }

    @Test
    void indexCountsConfirmedAmongJudgedPromisesAndNeedsTwo() {
        List<HonestyAggregator.Mention> mentions = new ArrayList<>();
        mentions.addAll(votes(HonestyAspect.NOISE, 1, 3));
        mentions.addAll(votes(HonestyAspect.WIFI, 4, 0));
        HonestyAggregator.Report report = aggregator.aggregate(List.of(QUIET, WIFI, VIEW), mentions, List.of(), TODAY);

        assertEquals(50, report.honestyIndex(), "Wi-Fi confirmed, noise contradicted, view has no data");
        assertEquals(ClaimStatus.NO_DATA, report.claims().get(2).status());
        assertTrue(report.hasGuestFlag());

        HonestyAggregator.Report onlyOneJudged = aggregator.aggregate(List.of(QUIET, VIEW), votes(HonestyAspect.NOISE, 3, 0), List.of(), TODAY);
        assertNull(onlyOneJudged.honestyIndex(), "one judged promise: too little data for an index");

        HonestyAggregator.Report allGood = aggregator.aggregate(List.of(QUIET, WIFI),
                concat(votes(HonestyAspect.NOISE, 2, 0), votes(HonestyAspect.WIFI, 3, 0)), List.of(), TODAY);
        assertEquals(100, allGood.honestyIndex());
        assertFalse(allGood.hasGuestFlag());

        HonestyAggregator.Report twoThirds = aggregator.aggregate(List.of(QUIET, WIFI, VIEW),
                concat(votes(HonestyAspect.NOISE, 2, 0), votes(HonestyAspect.WIFI, 3, 0), votes(HonestyAspect.VIEW, 3, 1)), List.of(), TODAY);
        assertEquals(67, twoThirds.honestyIndex(), "2 of 3 rounded");
    }

    @Test
    void oneReviewIsOneVoteAndDuplicateClaimsCountOnce() {
        HonestyAggregator.Mention first = new HonestyAggregator.Mention(50L, HonestyAspect.NOISE, MentionStance.CONTRADICTS, "a", TODAY);
        HonestyAggregator.Mention same = new HonestyAggregator.Mention(50L, HonestyAspect.NOISE, MentionStance.CONTRADICTS, "b", TODAY);
        HonestyAggregator.Mention other = new HonestyAggregator.Mention(51L, HonestyAspect.NOISE, MentionStance.SUPPORTS, "c", TODAY);

        HonestyAggregator.Report report = aggregator.aggregate(List.of(QUIET, QUIET), List.of(first, same, other), List.of(), TODAY);

        assertEquals(1, report.claims().size());
        assertEquals(1, report.claims().get(0).contradicting());
        assertEquals(ClaimStatus.DISPUTED, report.claims().get(0).status());
    }

    @Test
    void guestsGetTheNewestContradictingQuotesAndTheHostReply() {
        List<HonestyAggregator.Mention> mentions = List.of(
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 30),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 2),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 10));
        List<HonestyAggregator.Override> overrides = List.of(
                new HonestyAggregator.Override(HonestyAspect.NOISE, HonestyOverrideAction.HOST_REPLY, "Old reply", TODAY.minusDays(9).atStartOfDay()),
                new HonestyAggregator.Override(HonestyAspect.NOISE, HonestyOverrideAction.HOST_REPLY, "New windows since May", TODAY.minusDays(1).atStartOfDay()));

        HonestyAggregator.ClaimResult result = aggregator.aggregate(List.of(QUIET), mentions, overrides, TODAY).claims().get(0);

        assertEquals(2, result.contradictingQuotes().size());
        assertEquals(TODAY.minusDays(2), result.contradictingQuotes().get(0).reviewDate());
        assertEquals("New windows since May", result.hostReply());
    }

    @Test
    void dismissedFlagStaysHiddenUntilANewContradictionArrives() {
        List<HonestyAggregator.Mention> mentions = new ArrayList<>(List.of(
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 20),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 15),
                vote(HonestyAspect.WIFI, MentionStance.SUPPORTS, 5),
                vote(HonestyAspect.WIFI, MentionStance.SUPPORTS, 4)));
        List<HonestyAggregator.Override> dismissal = List.of(new HonestyAggregator.Override(
                HonestyAspect.NOISE, HonestyOverrideAction.DISMISSED, "Bar closed in October", TODAY.minusDays(10).atStartOfDay()));

        HonestyAggregator.Report hidden = aggregator.aggregate(List.of(QUIET, WIFI), mentions, dismissal, TODAY);
        HonestyAggregator.ClaimResult noise = hidden.claims().get(0);
        assertEquals(ClaimStatus.CONTRADICTED, noise.status(), "the computed status is kept for the admin");
        assertTrue(noise.dismissed());
        assertFalse(noise.visibleToGuests());
        assertFalse(hidden.hasGuestFlag());
        assertNull(hidden.honestyIndex(), "the dismissed flag leaves the index; one judged promise remains");

        mentions.add(vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 3));
        HonestyAggregator.ClaimResult back = aggregator.aggregate(List.of(QUIET, WIFI), mentions, dismissal, TODAY).claims().get(0);
        assertFalse(back.dismissed());
        assertTrue(back.visibleToGuests(), "a contradiction after the dismissal brings the flag back");
    }

    @Test
    void incompleteInputIsSkippedNotFailed() {
        // No mention list / no overrides at all: every promise is NO_DATA, no error.
        HonestyAggregator.Report empty = aggregator.aggregate(List.of(QUIET), null, null, TODAY);
        assertEquals(ClaimStatus.NO_DATA, empty.claims().get(0).status());

        // Broken mentions are ignored; an undated contradiction counts fully but cannot lift a dismissal;
        // an override without a date is ignored.
        List<HonestyAggregator.Mention> mentions = new ArrayList<>();
        mentions.add(null);
        mentions.add(new HonestyAggregator.Mention(90L, null, MentionStance.CONTRADICTS, "q", TODAY));
        mentions.add(new HonestyAggregator.Mention(91L, HonestyAspect.NOISE, null, "q", TODAY));
        mentions.add(vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 30));
        mentions.add(new HonestyAggregator.Mention(92L, HonestyAspect.NOISE, MentionStance.CONTRADICTS, "undated", null));
        List<HonestyAggregator.Override> overrides = List.of(
                new HonestyAggregator.Override(HonestyAspect.NOISE, HonestyOverrideAction.DISMISSED, "checked", TODAY.minusDays(5).atStartOfDay()),
                new HonestyAggregator.Override(HonestyAspect.NOISE, HonestyOverrideAction.HOST_REPLY, "no date", null));

        HonestyAggregator.ClaimResult noise = aggregator.aggregate(List.of(QUIET), mentions, overrides, TODAY).claims().get(0);
        assertEquals(2, noise.contradicting(), "null mentions, a missing aspect and a missing stance are skipped");
        assertEquals(ClaimStatus.CONTRADICTED, noise.status());
        assertTrue(noise.dismissed(), "a review without a date is not newer than the dismissal");
        assertNull(noise.hostReply(), "an override without a date is ignored");

        // The newest decision wins by time; on equal times the later one in the list (they come oldest first).
        List<HonestyAggregator.Override> replies = List.of(
                new HonestyAggregator.Override(HonestyAspect.NOISE, HonestyOverrideAction.HOST_REPLY, "newest", TODAY.minusDays(1).atStartOfDay()),
                new HonestyAggregator.Override(HonestyAspect.NOISE, HonestyOverrideAction.HOST_REPLY, "older", TODAY.minusDays(3).atStartOfDay()),
                new HonestyAggregator.Override(HonestyAspect.WIFI, HonestyOverrideAction.HOST_REPLY, "first", TODAY.atStartOfDay()),
                new HonestyAggregator.Override(HonestyAspect.WIFI, HonestyOverrideAction.HOST_REPLY, null, TODAY.atStartOfDay()));
        HonestyAggregator.Report report = aggregator.aggregate(List.of(QUIET, WIFI), List.of(), replies, TODAY);
        assertEquals("newest", report.claims().get(0).hostReply());
        assertNull(report.claims().get(1).hostReply(), "removed by the admin in the same second: the later decision wins");
    }

    @Test
    void complaintsAboutUnpromisedAspectsAreNotLiesButAreListedForTheHost() {
        List<HonestyAggregator.Mention> mentions = concat(
                votes(HonestyAspect.NOISE, 3, 0),
                votes(HonestyAspect.PARKING, 0, 3),
                votes(HonestyAspect.CLEANLINESS, 2, 1),
                votes(HonestyAspect.BEDS_COMFORT, 2, 0));

        HonestyAggregator.Report report = aggregator.aggregate(List.of(QUIET), mentions, List.of(), TODAY);

        assertEquals(List.of(HonestyAspect.PARKING, HonestyAspect.CLEANLINESS),
                report.unpromised().stream().map(HonestyAggregator.Unpromised::aspect).toList(), "praise-only aspects are not listed");
        assertEquals(3, report.unpromised().get(0).contradicting());
        assertFalse(report.hasGuestFlag(), "no promise about parking, so no flag");
        assertEquals(1, report.claims().size());
    }

    @Test
    void thresholdsComeFromProperties() {
        HonestyProperties lenient = new HonestyProperties();
        lenient.setContradictionShare(0.5);
        HonestyAggregator configured = new HonestyAggregator(lenient);

        // weighted share of contradictions ≈ 0.505: DISPUTED at the default 0.6, CONTRADICTED at 0.5
        List<HonestyAggregator.Mention> nearHalf = List.of(
                vote(HonestyAspect.NOISE, MentionStance.SUPPORTS, 10),
                vote(HonestyAspect.NOISE, MentionStance.SUPPORTS, 10),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 0),
                vote(HonestyAspect.NOISE, MentionStance.CONTRADICTS, 0));
        assertEquals(ClaimStatus.DISPUTED, aggregator.aggregate(List.of(QUIET), nearHalf, List.of(), TODAY).claims().get(0).status());
        assertEquals(ClaimStatus.CONTRADICTED, configured.aggregate(List.of(QUIET), nearHalf, List.of(), TODAY).claims().get(0).status());
        assertEquals(4, HonestyAggregator.statusCounts(
                aggregator.aggregate(List.of(QUIET), votes(HonestyAspect.NOISE, 3, 0), List.of(), TODAY)).size());
    }

    @SafeVarargs
    private static <T> List<T> concat(List<T>... lists) {
        List<T> all = new ArrayList<>();
        for (List<T> list : lists) {
            all.addAll(list);
        }
        return all;
    }
}
