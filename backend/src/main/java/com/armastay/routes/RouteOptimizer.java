package com.armastay.routes;

import com.armastay.ai.support.GeoDistance;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Chooses one listing per leg (pure code, no I/O). Cost of a chain:
 * <pre>  total price + λ_rating · Σ (5 − rating_i) + λ_move · Σ extra_km(i, i+1),   total price ≤ budget</pre>
 * where extra_km is the distance between neighbouring listings minus the unavoidable distance between the centres of
 * their towns (only detours are penalised). The penalty of leg i+1 depends on leg i only, so a Viterbi-style dynamic
 * programme over legs works. To stay exact with a budget and for the top 3, each state (leg, listing) keeps every
 * partial chain that fewer than three other partial chains dominate on both cost and price: a dropped chain has three
 * at-least-as-good alternatives with the same future, so the global top 3 within budget are never lost.
 */
public final class RouteOptimizer {

    /** Rating assumed for an unreviewed listing: neutral, neither rewarded nor punished hard. */
    public static final double UNRATED = 3.5;
    private static final int KEEP_UNDOMINATED = 3;
    private static final int SAFETY_CAP_PER_STATE = 400;

    private RouteOptimizer() {
    }

    /** A listing that fits one leg: price is the total for that leg's nights. */
    public record Candidate(long roomId, double latitude, double longitude, BigDecimal price, Double rating) {
        double ratingOrNeutral() {
            return rating == null ? UNRATED : rating;
        }
    }

    /** The centre of a leg's town (for the unavoidable part of a move). */
    public record Point(double latitude, double longitude) {
    }

    public record Weights(double lambdaRating, double lambdaMove) {
    }

    /** A chosen chain: candidate index per leg, and its parts. */
    public record Chain(List<Integer> picks, double cost, BigDecimal totalPrice, double ratingPenalty, double extraKm) {
    }

    public static double extraKm(Candidate from, Candidate to, Point fromCentre, Point toCentre) {
        double actual = GeoDistance.km(from.latitude(), from.longitude(), to.latitude(), to.longitude());
        double unavoidable = GeoDistance.km(fromCentre.latitude(), fromCentre.longitude(), toCentre.latitude(), toCentre.longitude());
        return Math.max(0, actual - unavoidable);
    }

    /** The cost of a given chain (used by tests and the comparison baselines). */
    public static Chain evaluate(List<List<Candidate>> legs, List<Point> centres, List<Integer> picks, Weights weights) {
        BigDecimal price = BigDecimal.ZERO;
        double ratingPenalty = 0;
        double extra = 0;
        for (int leg = 0; leg < picks.size(); leg++) {
            Candidate candidate = legs.get(leg).get(picks.get(leg));
            price = price.add(candidate.price());
            ratingPenalty += 5 - candidate.ratingOrNeutral();
            if (leg > 0) {
                extra += extraKm(legs.get(leg - 1).get(picks.get(leg - 1)), candidate, centres.get(leg - 1), centres.get(leg));
            }
        }
        double cost = price.doubleValue() + weights.lambdaRating() * ratingPenalty + weights.lambdaMove() * extra;
        return new Chain(List.copyOf(picks), cost, price, ratingPenalty, extra);
    }

    private record Partial(int[] picks, double cost, BigDecimal price, double ratingPenalty, double extraKm) {
    }

    private static final Comparator<Partial> ORDER = Comparator.comparingDouble(Partial::cost)
            .thenComparing(Partial::price)
            .thenComparing(partial -> key(partial.picks()));

    private static String key(int[] picks) {
        StringBuilder out = new StringBuilder();
        for (int pick : picks) {
            out.append(String.format("%04d", pick));
        }
        return out.toString();
    }

    /**
     * Up to {@code limit} best chains within the budget (null = no budget), cheapest cost first.
     * Empty when some leg has no candidate or nothing fits the budget.
     */
    public static List<Chain> best(List<List<Candidate>> legs, List<Point> centres, Weights weights, BigDecimal budget,
                                   int limit) {
        if (legs.isEmpty() || legs.stream().anyMatch(List::isEmpty)) {
            return List.of();
        }
        List<List<Partial>> states = new ArrayList<>();
        for (int c = 0; c < legs.get(0).size(); c++) {
            Candidate candidate = legs.get(0).get(c);
            if (budget != null && candidate.price().compareTo(budget) > 0) {
                states.add(List.of());
                continue;
            }
            double penalty = 5 - candidate.ratingOrNeutral();
            states.add(List.of(new Partial(new int[]{c}, candidate.price().doubleValue() + weights.lambdaRating() * penalty,
                    candidate.price(), penalty, 0)));
        }
        for (int leg = 1; leg < legs.size(); leg++) {
            List<List<Partial>> next = new ArrayList<>();
            for (int c = 0; c < legs.get(leg).size(); c++) {
                Candidate candidate = legs.get(leg).get(c);
                List<Partial> extended = new ArrayList<>();
                for (int previous = 0; previous < legs.get(leg - 1).size(); previous++) {
                    double move = extraKm(legs.get(leg - 1).get(previous), candidate, centres.get(leg - 1), centres.get(leg));
                    for (Partial partial : states.get(previous)) {
                        BigDecimal price = partial.price().add(candidate.price());
                        if (budget != null && price.compareTo(budget) > 0) {
                            continue; // prices are positive: a chain over budget never comes back under it
                        }
                        double penalty = 5 - candidate.ratingOrNeutral();
                        int[] picks = java.util.Arrays.copyOf(partial.picks(), leg + 1);
                        picks[leg] = c;
                        extended.add(new Partial(picks,
                                partial.cost() + candidate.price().doubleValue() + weights.lambdaRating() * penalty
                                        + weights.lambdaMove() * move,
                                price, partial.ratingPenalty() + penalty, partial.extraKm() + move));
                    }
                }
                next.add(undominated(extended));
            }
            states = next;
        }
        List<Partial> finals = new ArrayList<>();
        states.forEach(finals::addAll);
        finals.sort(ORDER);
        List<Chain> out = new ArrayList<>();
        for (Partial partial : finals) {
            if (out.size() >= limit) {
                break;
            }
            List<Integer> picks = new ArrayList<>();
            for (int pick : partial.picks()) {
                picks.add(pick);
            }
            out.add(new Chain(picks, partial.cost(), partial.price(), partial.ratingPenalty(), partial.extraKm()));
        }
        return out;
    }

    /** Keeps each chain that fewer than three kept chains dominate (cost ≤ and price ≤). */
    private static List<Partial> undominated(List<Partial> chains) {
        chains.sort(ORDER);
        List<Partial> kept = new ArrayList<>();
        for (Partial chain : chains) {
            int dominating = 0;
            for (Partial other : kept) {
                if (other.price().compareTo(chain.price()) <= 0) { // cost is already ≤ by the sort order
                    dominating++;
                    if (dominating >= KEEP_UNDOMINATED) {
                        break;
                    }
                }
            }
            if (dominating < KEEP_UNDOMINATED) {
                kept.add(chain);
                if (kept.size() >= SAFETY_CAP_PER_STATE) {
                    break;
                }
            }
        }
        return kept;
    }
}
