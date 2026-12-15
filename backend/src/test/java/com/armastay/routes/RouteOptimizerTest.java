package com.armastay.routes;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteOptimizerTest {

    private static final RouteOptimizer.Weights WEIGHTS = new RouteOptimizer.Weights(20, 0.5);
    private static final List<RouteOptimizer.Point> TOWNS = List.of(
            new RouteOptimizer.Point(40.1792, 44.4991), new RouteOptimizer.Point(40.7408, 44.8631),
            new RouteOptimizer.Point(40.5550, 44.9531), new RouteOptimizer.Point(40.7942, 43.8453));

    private static RouteOptimizer.Candidate candidate(long id, RouteOptimizer.Point town, double dLat, double dLon,
                                                      String price, Double rating) {
        return new RouteOptimizer.Candidate(id, town.latitude() + dLat, town.longitude() + dLon, new BigDecimal(price), rating);
    }

    /** Every chain, cheapest cost first (same tie order as the optimizer: cost, price, picks). */
    private static List<RouteOptimizer.Chain> bruteForce(List<List<RouteOptimizer.Candidate>> legs,
                                                         List<RouteOptimizer.Point> centres, BigDecimal budget) {
        List<RouteOptimizer.Chain> all = new ArrayList<>();
        enumerate(legs, centres, new ArrayList<>(), all);
        return all.stream()
                .filter(chain -> budget == null || chain.totalPrice().compareTo(budget) <= 0)
                .sorted(Comparator.comparingDouble(RouteOptimizer.Chain::cost)
                        .thenComparing(RouteOptimizer.Chain::totalPrice))
                .toList();
    }

    private static void enumerate(List<List<RouteOptimizer.Candidate>> legs, List<RouteOptimizer.Point> centres,
                                  List<Integer> picks, List<RouteOptimizer.Chain> out) {
        if (picks.size() == legs.size()) {
            out.add(RouteOptimizer.evaluate(legs, centres, picks, WEIGHTS));
            return;
        }
        for (int c = 0; c < legs.get(picks.size()).size(); c++) {
            picks.add(c);
            enumerate(legs, centres, picks, out);
            picks.remove(picks.size() - 1);
        }
    }

    @Test
    void topThreeMatchesBruteForceOnTwoHundredRandomCases() {
        Random random = new Random(20261127);
        for (int round = 0; round < 200; round++) {
            int legCount = 2 + random.nextInt(3);
            List<RouteOptimizer.Point> centres = new ArrayList<>();
            List<List<RouteOptimizer.Candidate>> legs = new ArrayList<>();
            long id = 1;
            for (int leg = 0; leg < legCount; leg++) {
                RouteOptimizer.Point town = TOWNS.get(random.nextInt(TOWNS.size()));
                centres.add(town);
                List<RouteOptimizer.Candidate> options = new ArrayList<>();
                int count = 1 + random.nextInt(5);
                for (int c = 0; c < count; c++) {
                    Double rating = random.nextInt(5) == 0 ? null : 2 + random.nextInt(31) / 10.0;
                    String price = (40 + random.nextInt(260)) + ".00";
                    options.add(candidate(id++, town, (random.nextDouble() - 0.5) * 0.3, (random.nextDouble() - 0.5) * 0.3,
                            price, rating));
                }
                legs.add(options);
            }
            BigDecimal budget = random.nextBoolean() ? null : new BigDecimal(150 * legCount + random.nextInt(200));
            List<RouteOptimizer.Chain> expected = bruteForce(legs, centres, budget);
            List<RouteOptimizer.Chain> actual = RouteOptimizer.best(legs, centres, WEIGHTS, budget, 3);

            assertEquals(Math.min(3, expected.size()), actual.size(), "round " + round);
            for (int i = 0; i < actual.size(); i++) {
                assertEquals(expected.get(i).cost(), actual.get(i).cost(), 1e-6, "round " + round + " rank " + (i + 1));
                assertTrue(budget == null || actual.get(i).totalPrice().compareTo(budget) <= 0, "within budget");
            }
        }
    }

    @Test
    void budgetCanMakeTheBestChainDifferentFromTheUnboundedOne() {
        RouteOptimizer.Point a = TOWNS.get(0);
        RouteOptimizer.Point b = TOWNS.get(1);
        List<List<RouteOptimizer.Candidate>> legs = List.of(
                List.of(candidate(1, a, 0, 0, "200.00", 5.0), candidate(2, a, 0, 0, "120.00", 3.0)),
                List.of(candidate(3, b, 0, 0, "150.00", 5.0), candidate(4, b, 0, 0, "100.00", 3.0)));
        List<RouteOptimizer.Point> centres = List.of(a, b);

        RouteOptimizer.Chain free = RouteOptimizer.best(legs, centres, WEIGHTS, null, 1).get(0);
        RouteOptimizer.Chain tight = RouteOptimizer.best(legs, centres, WEIGHTS, new BigDecimal("260"), 1).get(0);
        assertEquals(List.of(1, 1), free.picks(), "two cheaper 3.0 stays: 220 + 2·2·20 = 300 < 350");
        assertEquals(0, new BigDecimal("220.00").compareTo(tight.totalPrice()));
        assertTrue(RouteOptimizer.best(legs, centres, WEIGHTS, new BigDecimal("200"), 3).isEmpty(), "nothing fits 200");
    }

    @Test
    void aLegWithoutCandidatesGivesNoChain() {
        List<List<RouteOptimizer.Candidate>> legs = List.of(List.of(candidate(1, TOWNS.get(0), 0, 0, "50.00", 4.0)), List.of());
        assertTrue(RouteOptimizer.best(legs, TOWNS.subList(0, 2), WEIGHTS, null, 3).isEmpty());
    }

    @Test
    void equalPricesAreBrokenByRatingThenDetourThenListingOrder() {
        RouteOptimizer.Point a = TOWNS.get(0);
        RouteOptimizer.Point b = TOWNS.get(1);
        List<List<RouteOptimizer.Candidate>> legs = List.of(
                List.of(candidate(1, a, 0, 0, "100.00", 4.0), candidate(2, a, 0, 0, "100.00", 4.0)),
                List.of(candidate(3, b, 0.2, 0.2, "100.00", 4.5), candidate(4, b, 0, 0, "100.00", 4.5),
                        candidate(5, b, 0, 0, "100.00", 3.0)));
        List<RouteOptimizer.Chain> chains = RouteOptimizer.best(legs, List.of(a, b), WEIGHTS, null, 3);
        assertEquals(List.of(0, 1), chains.get(0).picks(), "same price and rating: the stay without a detour wins");
        assertEquals(List.of(1, 1), chains.get(1).picks(), "then the same chain with the other equal first stay");
        assertTrue(chains.stream().noneMatch(chain -> chain.picks().get(1) == 2), "the 3.0 stay is never in the top 3");
    }

    @Test
    void onlyTheDetourBeyondTheTownToTownDistanceIsPenalised() {
        RouteOptimizer.Point yerevan = TOWNS.get(0);
        RouteOptimizer.Point dilijan = TOWNS.get(1);
        RouteOptimizer.Candidate centreYerevan = candidate(1, yerevan, 0, 0, "10.00", 5.0);
        RouteOptimizer.Candidate centreDilijan = candidate(2, dilijan, 0, 0, "10.00", 5.0);
        assertEquals(0, RouteOptimizer.extraKm(centreYerevan, centreDilijan, yerevan, dilijan), 1e-9);
        RouteOptimizer.Candidate farFromDilijan = candidate(3, dilijan, 0.3, 0.3, "10.00", 5.0);
        assertTrue(RouteOptimizer.extraKm(centreYerevan, farFromDilijan, yerevan, dilijan) > 10);
    }
}
