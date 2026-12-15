package com.armastay.honesty;

import com.armastay.entity.HonestyOverrideAction;
import com.armastay.entity.MentionStance;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Turns promises and tagged reviews into statuses and an honesty index. Plain arithmetic, no model, so every
 * flag can be explained and tested. Per promised aspect:
 * <pre>
 * one vote = one independent author: linked reviews (a trust cluster) are one vote together, reviews of weight 0 are none
 * s, c = supporting / contradicting votes
 * S, C = the same weighted by t × 0.5^(age_days / H), t = the highest trust weight in the cluster (TRU-3)
 * NO_DATA      if s + c &lt; min-mentions
 * CONTRADICTED if c ≥ min-contradictions and C / (S + C) ≥ contradiction-share
 * DISPUTED     if c ≥ 1
 * CONFIRMED    otherwise
 * index = round(100 × confirmed / judged), null when fewer than 2 promises are judged
 * </pre>
 * A flag an admin dismissed stays hidden from guests (and out of the index) until a contradicting review arrives
 * after the dismissal. Complaints about aspects the host never promised are not lies: host-only list.
 * Promises come from the description (model) and from ticked amenities (AMN-6); the first promise of an aspect wins,
 * and the caller passes description promises first, so the exact quote is kept when both exist.
 */
@Component
public class HonestyAggregator {

    /**
     * @param source    DESCRIPTION (read from the text by the model) or AMENITY (a ticked amenity, AMN-6)
     * @param amenities the ticked amenity codes behind an AMENITY promise; empty for a description promise
     */
    public record Claim(HonestyAspect aspect, String claimText, String sourceQuote, String source, List<String> amenities) {

        public Claim {
            source = source == null ? DESCRIPTION : source;
            amenities = amenities == null ? List.of() : List.copyOf(amenities);
        }

        /** A promise from the description. */
        public Claim(HonestyAspect aspect, String claimText, String sourceQuote) {
            this(aspect, claimText, sourceQuote, DESCRIPTION, List.of());
        }
    }

    public static final String DESCRIPTION = "DESCRIPTION";

    /**
     * @param trustWeight 0..1 from the review trust layer; 1 without it
     * @param clusterId   reviews with the same cluster id are one vote; the review's own id when independent
     */
    public record Mention(Long reviewId, HonestyAspect aspect, MentionStance stance, String quote, LocalDate reviewDate,
                          double trustWeight, Long clusterId) {

        public Mention {
            clusterId = clusterId == null ? reviewId : clusterId;
        }

        /** An independent review that counts fully. */
        public Mention(Long reviewId, HonestyAspect aspect, MentionStance stance, String quote, LocalDate reviewDate) {
            this(reviewId, aspect, stance, quote, reviewDate, 1.0, reviewId);
        }
    }

    public record Override(HonestyAspect aspect, HonestyOverrideAction action, String text, LocalDateTime at) {
    }

    public record Quote(String text, LocalDate reviewDate) {
    }

    /**
     * @param visibleToGuests CONTRADICTED and not hidden by a dismissal
     * @param dismissed       an admin dismissed this flag and no newer contradicting review came since
     */
    public record ClaimResult(HonestyAspect aspect, String claimText, String sourceQuote, ClaimStatus status,
                              int supporting, int contradicting, double weightedSupport, double weightedContradiction,
                              List<Quote> contradictingQuotes, boolean dismissed, boolean visibleToGuests, String hostReply,
                              String source, List<String> amenities) {

        @com.fasterxml.jackson.annotation.JsonCreator
        public ClaimResult {
            // Reports stored before AMN-6 have neither field.
            source = source == null ? DESCRIPTION : source;
            amenities = amenities == null ? List.of() : List.copyOf(amenities);
        }

        public ClaimResult(HonestyAspect aspect, String claimText, String sourceQuote, ClaimStatus status,
                           int supporting, int contradicting, double weightedSupport, double weightedContradiction,
                           List<Quote> contradictingQuotes, boolean dismissed, boolean visibleToGuests, String hostReply) {
            this(aspect, claimText, sourceQuote, status, supporting, contradicting, weightedSupport, weightedContradiction,
                    contradictingQuotes, dismissed, visibleToGuests, hostReply, DESCRIPTION, List.of());
        }

        public boolean fromAmenity() {
            return "AMENITY".equals(source);
        }
    }

    /** An aspect guests complain about that the description does not promise (shown to the host only). */
    public record Unpromised(HonestyAspect aspect, int contradicting, int supporting, Quote example) {
    }

    public record Report(Integer honestyIndex, List<ClaimResult> claims, List<Unpromised> unpromised) {
        public boolean hasGuestFlag() {
            return claims.stream().anyMatch(ClaimResult::visibleToGuests);
        }
    }

    private final HonestyProperties properties;

    public HonestyAggregator(HonestyProperties properties) {
        this.properties = properties;
    }

    public Report aggregate(List<Claim> claims, List<Mention> mentions, List<Override> overrides, LocalDate today) {
        Map<HonestyAspect, List<Mention>> byAspect = votes(mentions);
        Set<HonestyAspect> promised = EnumSet.noneOf(HonestyAspect.class);
        List<ClaimResult> results = new ArrayList<>();
        for (Claim claim : claims) {
            if (!promised.add(claim.aspect())) {
                continue;
            }
            results.add(judge(claim, byAspect.getOrDefault(claim.aspect(), List.of()), overrides, today));
        }
        return new Report(index(results), List.copyOf(results), unpromised(byAspect, promised));
    }

    private ClaimResult judge(Claim claim, List<Mention> votes, List<Override> overrides, LocalDate today) {
        int s = 0;
        int c = 0;
        double weightedS = 0;
        double weightedC = 0;
        for (Mention vote : votes) {
            double weight = vote.trustWeight() * weight(vote.reviewDate(), today);
            if (vote.stance() == MentionStance.SUPPORTS) {
                s++;
                weightedS += weight;
            } else if (vote.stance() == MentionStance.CONTRADICTS) {
                c++;
                weightedC += weight;
            }
        }
        ClaimStatus status;
        if (s + c < properties.getMinMentions()) {
            status = ClaimStatus.NO_DATA;
        } else if (c >= properties.getMinContradictions() && weightedC / (weightedS + weightedC) >= properties.getContradictionShare()) {
            status = ClaimStatus.CONTRADICTED;
        } else if (c >= 1) {
            status = ClaimStatus.DISPUTED;
        } else {
            status = ClaimStatus.CONFIRMED;
        }
        List<Mention> contradicting = votes.stream()
                .filter(vote -> vote.stance() == MentionStance.CONTRADICTS)
                .sorted(Comparator.comparing(Mention::reviewDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        boolean dismissed = status == ClaimStatus.CONTRADICTED && stillDismissed(claim.aspect(), contradicting, overrides);
        List<Quote> quotes = contradicting.stream()
                .limit(Math.max(0, properties.getGuestQuotes()))
                .map(vote -> new Quote(vote.quote(), vote.reviewDate()))
                .toList();
        String reply = latest(overrides, claim.aspect(), HonestyOverrideAction.HOST_REPLY).map(Override::text).orElse(null);
        return new ClaimResult(claim.aspect(), claim.claimText(), claim.sourceQuote(), status, s, c,
                round(weightedS), round(weightedC), quotes, dismissed, status == ClaimStatus.CONTRADICTED && !dismissed, reply,
                claim.source(), claim.amenities());
    }

    /** The dismissal holds while no contradicting review is newer than it. */
    private static boolean stillDismissed(HonestyAspect aspect, List<Mention> contradicting, List<Override> overrides) {
        Optional<Override> dismissal = latest(overrides, aspect, HonestyOverrideAction.DISMISSED);
        if (dismissal.isEmpty()) {
            return false;
        }
        LocalDate dismissedOn = dismissal.get().at().toLocalDate();
        return contradicting.stream().noneMatch(vote -> vote.reviewDate() != null && vote.reviewDate().isAfter(dismissedOn));
    }

    /** CONFIRMED share of judged promises; dismissed flags are left out, NO_DATA never counts. */
    private static Integer index(List<ClaimResult> results) {
        List<ClaimResult> judged = results.stream()
                .filter(result -> result.status() != ClaimStatus.NO_DATA && !result.dismissed())
                .toList();
        if (judged.size() < 2) {
            return null;
        }
        long confirmed = judged.stream().filter(result -> result.status() == ClaimStatus.CONFIRMED).count();
        return (int) Math.round(100.0 * confirmed / judged.size());
    }

    private List<Unpromised> unpromised(Map<HonestyAspect, List<Mention>> byAspect, Set<HonestyAspect> promised) {
        List<Unpromised> list = new ArrayList<>();
        byAspect.forEach((aspect, votes) -> {
            if (promised.contains(aspect)) {
                return;
            }
            int c = (int) votes.stream().filter(vote -> vote.stance() == MentionStance.CONTRADICTS).count();
            int s = (int) votes.stream().filter(vote -> vote.stance() == MentionStance.SUPPORTS).count();
            if (c > 0) {
                Mention example = votes.stream().filter(vote -> vote.stance() == MentionStance.CONTRADICTS)
                        .max(Comparator.comparing(Mention::reviewDate, Comparator.nullsFirst(Comparator.naturalOrder())))
                        .orElseThrow();
                list.add(new Unpromised(aspect, c, s, new Quote(example.quote(), example.reviewDate())));
            }
        });
        list.sort(Comparator.comparingInt(Unpromised::contradicting).reversed().thenComparing(Unpromised::aspect));
        return List.copyOf(list);
    }

    /**
     * One vote per cluster and aspect. Within a review the first mention wins; within a cluster the stance with more
     * trust, a tie counts as a contradiction (a complaint is never silenced by its own group). The vote keeps the
     * newest mention of that stance (its quote and date) with the highest trust weight of the cluster.
     */
    private static Map<HonestyAspect, List<Mention>> votes(List<Mention> mentions) {
        Map<HonestyAspect, List<Mention>> votes = new EnumMap<>(HonestyAspect.class);
        reviewMentions(mentions).forEach((aspect, list) -> {
            Map<Long, List<Mention>> clusters = new LinkedHashMap<>();
            list.stream().filter(mention -> mention.trustWeight() > 0)
                    .forEach(mention -> clusters.computeIfAbsent(mention.clusterId(), key -> new ArrayList<>()).add(mention));
            List<Mention> aspectVotes = new ArrayList<>();
            clusters.values().forEach(cluster -> aspectVotes.add(vote(cluster)));
            if (!aspectVotes.isEmpty()) {
                votes.put(aspect, aspectVotes);
            }
        });
        return votes;
    }

    private static Mention vote(List<Mention> cluster) {
        if (cluster.size() == 1) {
            return cluster.get(0);
        }
        double supports = trust(cluster, MentionStance.SUPPORTS);
        double contradicts = trust(cluster, MentionStance.CONTRADICTS);
        MentionStance stance = supports == 0 && contradicts == 0 ? MentionStance.NEUTRAL
                : contradicts >= supports - 1e-9 ? MentionStance.CONTRADICTS : MentionStance.SUPPORTS;
        double weight = cluster.stream().mapToDouble(Mention::trustWeight).max().orElse(0);
        Mention newest = cluster.stream().filter(mention -> mention.stance() == stance)
                .max(Comparator.comparing(Mention::reviewDate, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(cluster.get(0));
        return new Mention(newest.reviewId(), newest.aspect(), stance, newest.quote(), newest.reviewDate(), weight, newest.clusterId());
    }

    private static double trust(List<Mention> cluster, MentionStance stance) {
        return cluster.stream().filter(mention -> mention.stance() == stance).mapToDouble(Mention::trustWeight).sum();
    }

    /** One mention per review per aspect (the first mention of a review wins). */
    private static Map<HonestyAspect, List<Mention>> reviewMentions(List<Mention> mentions) {
        Map<HonestyAspect, List<Mention>> byAspect = new EnumMap<>(HonestyAspect.class);
        Set<String> seen = new HashSet<>();
        for (Mention mention : mentions == null ? List.<Mention>of() : mentions) {
            if (mention == null || mention.aspect() == null || mention.stance() == null) {
                continue;
            }
            if (seen.add(mention.reviewId() + "|" + mention.aspect())) {
                byAspect.computeIfAbsent(mention.aspect(), key -> new ArrayList<>()).add(mention);
            }
        }
        return byAspect;
    }

    /** w = 0.5^(age / H); a review dated in the future or without a date counts fully. */
    double weight(LocalDate reviewDate, LocalDate today) {
        if (reviewDate == null) {
            return 1;
        }
        long age = Math.max(0, ChronoUnit.DAYS.between(reviewDate, today));
        return Math.pow(0.5, age / Math.max(1e-9, properties.getHalfLifeDays()));
    }

    /** The newest decision; on equal times the one later in the list (overrides come oldest first). */
    private static Optional<Override> latest(List<Override> overrides, HonestyAspect aspect, HonestyOverrideAction action) {
        return (overrides == null ? List.<Override>of() : overrides).stream()
                .filter(item -> item.aspect() == aspect && item.action() == action && item.at() != null)
                .reduce((older, newer) -> newer.at().isBefore(older.at()) ? older : newer);
    }

    private static double round(double value) {
        return Math.round(value * 1000.0) / 1000.0;
    }

    /** Counts per status, for the admin list and logs. */
    public static Map<ClaimStatus, Long> statusCounts(Report report) {
        Map<ClaimStatus, Long> counts = new LinkedHashMap<>();
        for (ClaimStatus status : ClaimStatus.values()) {
            counts.put(status, report.claims().stream().filter(claim -> claim.status() == status).count());
        }
        return counts;
    }
}
