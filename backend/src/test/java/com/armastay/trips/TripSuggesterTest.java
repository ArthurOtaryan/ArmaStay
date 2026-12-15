package com.armastay.trips;

import com.armastay.ai.support.CityGeoCatalog;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TripSuggesterTest {

    static final TripSuggester.Settings SETTINGS = TripSuggester.Settings.defaults();
    static final TravelTimes TRAVEL = TravelTimes.estimate(new CityGeoCatalog(), SETTINGS.roadFactor(), SETTINGS.averageSpeedKmh());
    private final TripPlaceCatalog catalog = TripPlaceCatalog.shared();
    private final TripSuggester suggester = new TripSuggester(catalog, TRAVEL, SETTINGS);
    private final List<String> allTowns = catalog.stayTowns();

    static TripRequest request(LocalDate start, int nights, Set<TripInterest> interests, TripRequest.Pace pace, Double hours) {
        return new TripRequest(start, nights, 2, 0, interests, pace, hours, null, null, null, "RU");
    }

    @Test
    void elevenDaysOfNatureAndMonasteriesKeepsEveryRule() {
        TripRequest request = request(LocalDate.of(2027, 6, 5), 10, EnumSet.of(TripInterest.NATURE, TripInterest.MONASTERY), null, null);
        List<TripSuggester.Suggestion> variants = suggester.suggest(request, allTowns, TripSuggester.Method.AUTO);
        assertThat(variants).hasSizeBetween(1, 3);
        assertThat(variants.get(0).profile()).isEqualTo(TripSuggester.Profile.BALANCED);
        variants.forEach(variant -> System.out.println(variant.profile() + ": " + variant.stops().stream()
                .map(stop -> stop.town() + " " + stop.nights() + " " + stop.places().stream().map(TripPlace::id).toList()
                        + " (" + stop.hoursFromPrevious() + " h)").toList() + " back " + variant.hoursToFinish() + " h"));
        for (TripSuggester.Suggestion suggestion : variants) {
            assertValid(suggestion, request);
            assertThat(suggestion.interestMatch()).isGreaterThanOrEqualTo(0.8);
            assertThat(suggestion.exact()).isTrue();
        }
        // Deterministic: the same request gives the same trip.
        assertThat(suggester.suggest(request, allTowns, TripSuggester.Method.AUTO).get(0).stops())
                .isEqualTo(variants.get(0).stops());
    }

    @Test
    void manyShapesOfRequestsAlwaysGiveValidTripsAndTheHeuristicNeverBeatsExact() {
        Random random = new Random(7);
        TripInterest[] all = TripInterest.values();
        int equal = 0;
        int cases = 0;
        for (int i = 0; i < 40; i++) {
            Set<TripInterest> interests = EnumSet.noneOf(TripInterest.class);
            for (int k = 0; k < 1 + random.nextInt(3); k++) {
                interests.add(all[random.nextInt(all.length)]);
            }
            TripRequest.Pace pace = TripRequest.Pace.values()[random.nextInt(3)];
            TripRequest request = request(LocalDate.of(2027, 1 + random.nextInt(12), 1 + random.nextInt(28)),
                    3 + random.nextInt(12), interests, pace, 2.0 + random.nextInt(3));
            for (TripSuggester.Profile profile : TripSuggester.Profile.values()) {
                TripSuggester.Suggestion exact = suggester.suggest(request, allTowns, profile, TripSuggester.Method.EXACT);
                TripSuggester.Suggestion heuristic = suggester.suggest(request, allTowns, profile, TripSuggester.Method.HEURISTIC);
                if (exact == null) {
                    assertThat(heuristic).isNull();
                    continue;
                }
                assertValid(exact, request);
                cases++;
                if (heuristic != null) {
                    assertValid(heuristic, request);
                    double exactScore = exact.value() - lambda(pace) * exact.totalHours();
                    double heuristicScore = heuristic.value() - lambda(pace) * heuristic.totalHours();
                    assertThat(heuristicScore).isLessThanOrEqualTo(exactScore + 0.02);
                    if (heuristicScore >= exactScore - 0.02) {
                        equal++;
                    }
                }
            }
        }
        System.out.printf("real catalog: heuristic = exact in %d of %d cases%n", equal, cases);
        assertThat(cases).isGreaterThan(60);
        assertThat((double) equal / cases).as("heuristic finds the optimum").isGreaterThanOrEqualTo(0.95);
    }

    private static double lambda(TripRequest.Pace pace) {
        return SETTINGS.travelPenaltyPerHour() * switch (pace) {
            case CALM -> 2.0;
            case NORMAL -> 1.0;
            case ACTIVE -> 0.5;
        };
    }

    @Test
    void winterLeavesOutClosedPlacesAndSkiGetsTheSeason() {
        TripRequest request = request(LocalDate.of(2027, 1, 10), 6, EnumSet.of(TripInterest.SKI, TripInterest.MOUNTAINS), null, null);
        List<TripSuggester.Suggestion> variants = suggester.suggest(request, allTowns, TripSuggester.Method.AUTO);
        assertThat(variants).isNotEmpty();
        for (TripSuggester.Suggestion suggestion : variants) {
            assertThat(suggestion.season()).isEqualTo(Season.WINTER);
            assertThat(suggestion.closedSkipped()).contains("amberd_aragats", "kapan_khustup");
            assertThat(suggestion.stops()).flatExtracting(TripSuggester.Stop::places).extracting(TripPlace::id)
                    .doesNotContain("amberd_aragats", "kapan_khustup");
        }
        assertThat(variants.get(0).towns()).contains("Tsaghkadzor");
    }

    @Test
    void calmPaceMeansTwoNightsOrMoreEverywhere() {
        TripRequest request = request(LocalDate.of(2027, 6, 5), 10, EnumSet.of(TripInterest.NATURE), TripRequest.Pace.CALM, null);
        TripSuggester.Suggestion calm = suggester.suggest(request, allTowns, TripSuggester.Profile.BALANCED, TripSuggester.Method.AUTO);
        assertThat(calm.stops()).allSatisfy(stop -> assertThat(stop.nights()).isGreaterThanOrEqualTo(2));
        TripSuggester.Suggestion active = suggester.suggest(request(LocalDate.of(2027, 6, 5), 10,
                EnumSet.of(TripInterest.NATURE), TripRequest.Pace.ACTIVE, null), allTowns, TripSuggester.Profile.BALANCED, TripSuggester.Method.AUTO);
        assertThat(active.stops().size()).isGreaterThanOrEqualTo(calm.stops().size());
    }

    @Test
    void onlyTownsWithLodgingAndTheDriveLimitAreRespected() {
        TripRequest request = request(LocalDate.of(2027, 6, 5), 8, EnumSet.of(TripInterest.MONASTERY), null, 2.0);
        List<String> towns = List.of("Yerevan", "Dilijan", "Sevan", "Gyumri");
        TripSuggester.Suggestion suggestion = suggester.suggest(request, towns, TripSuggester.Profile.BALANCED, TripSuggester.Method.AUTO);
        assertThat(towns).containsAll(suggestion.towns());
        assertThat(suggestion.maxHopHours()).isLessThanOrEqualTo(2.0);
        // Goris is 4+ hours from Yerevan by the estimate: with a 3-hour limit a loop from Yerevan never ends there.
        TripSuggester.Suggestion south = suggester.suggest(request(LocalDate.of(2027, 6, 5), 4,
                EnumSet.of(TripInterest.MONASTERY), null, 3.0), List.of("Yerevan", "Goris"), TripSuggester.Profile.BALANCED, TripSuggester.Method.AUTO);
        assertThat(south).isNull();
    }

    @Test
    void tooManyNightsForTheOpenPlacesStretchesStopsAndSaysSo() {
        TripRequest request = request(LocalDate.of(2027, 6, 5), 12, EnumSet.of(TripInterest.LAKE), null, null);
        TripSuggester.Suggestion suggestion = suggester.suggest(request, List.of("Yerevan", "Sevan"),
                TripSuggester.Profile.BALANCED, TripSuggester.Method.AUTO);
        assertThat(suggestion).isNotNull();
        assertThat(suggestion.extraNights()).isTrue();
        assertThat(suggestion.nights()).isEqualTo(12);
        assertThat(suggestion.stops()).allSatisfy(stop -> assertThat(stop.nights()).isLessThanOrEqualTo(7));
    }

    private void assertValid(TripSuggester.Suggestion suggestion, TripRequest request) {
        assertThat(suggestion.nights()).isEqualTo(request.nights());
        assertThat(suggestion.stops()).hasSizeBetween(2, 6);
        assertThat(new HashSet<>(suggestion.towns())).hasSameSizeAs(suggestion.towns());
        assertThat(suggestion.maxHopHours()).isLessThanOrEqualTo(request.driveHoursOrDefault() + 1e-9);
        Season season = TripSuggester.seasonOf(request);
        for (TripSuggester.Stop stop : suggestion.stops()) {
            assertThat(stop.places()).isNotEmpty();
            assertThat(stop.places()).allSatisfy(place -> {
                assertThat(place.stayTown()).isEqualTo(stop.town());
                assertThat(place.openIn(season)).isTrue();
            });
            int min = stop.places().stream().mapToInt(TripPlace::minNights).sum();
            int max = stop.places().stream().mapToInt(TripPlace::maxNights).sum();
            if (request.paceOrNormal() == TripRequest.Pace.CALM) {
                min = Math.max(2, min);
            }
            assertThat(stop.nights()).isBetween(min, suggestion.extraNights() ? 7 : Math.min(7, max));
        }
    }

    // ------------------------------------------------------------- the exact solver against brute force

    @Test
    void exactSolverMatchesBruteForceAndHeuristicIsCloseOnRandomSmallCases() {
        Random random = new Random(42);
        int optimal = 0;
        int feasible = 0;
        for (int trial = 0; trial < 200; trial++) {
            TripSuggester.Instance instance = randomInstance(random);
            TripSuggester.Solution exact = suggester.exact(instance);
            double brute = bruteForce(instance);
            if (Double.isInfinite(brute)) {
                assertThat(exact.feasible()).isFalse();
                continue;
            }
            feasible++;
            assertThat(exact.score()).isCloseTo(brute, org.assertj.core.data.Offset.offset(1e-6));
            TripSuggester.Solution heuristic = suggester.heuristic(instance);
            if (heuristic.feasible()) {
                assertThat(heuristic.score()).isLessThanOrEqualTo(exact.score() + 1e-6);
                if (heuristic.score() >= exact.score() - 1e-6) {
                    optimal++;
                }
            }
        }
        assertThat(feasible).isGreaterThan(100);
        assertThat((double) optimal / feasible).isGreaterThanOrEqualTo(0.9);
    }

    private static TripSuggester.Instance randomInstance(Random random) {
        int towns = 3 + random.nextInt(3);
        List<String> names = new ArrayList<>();
        double[][] xy = new double[towns + 1][2];
        for (int i = 0; i <= towns; i++) {
            xy[i][0] = random.nextDouble() * 4;
            xy[i][1] = random.nextDouble() * 4;
            if (i < towns) {
                names.add("T" + i);
            }
        }
        List<TripSuggester.Candidate> candidates = new ArrayList<>();
        for (int town = 0; town < towns; town++) {
            int count = 1 + random.nextInt(2);
            for (int k = 0; k < count; k++) {
                int min = 1 + random.nextInt(2);
                int max = min + random.nextInt(2);
                TripPlace place = new TripPlace("p" + candidates.size(), new TripText("p", "p", "p"), 40, 44, "T" + town,
                        EnumSet.of(TripInterest.NATURE), min, max, EnumSet.allOf(Season.class), EnumSet.noneOf(Season.class),
                        1 + random.nextInt(5), new TripText("d", "d", "d"), false);
                candidates.add(new TripSuggester.Candidate(candidates.size(), place, 1 + random.nextInt(50) / 10.0, town));
            }
        }
        double[][] hop = new double[towns][towns];
        double[] fromStart = new double[towns];
        double[] toFinish = new double[towns];
        for (int i = 0; i < towns; i++) {
            fromStart[i] = dist(xy[towns], xy[i]);
            toFinish[i] = fromStart[i];
            for (int j = 0; j < towns; j++) {
                hop[i][j] = dist(xy[i], xy[j]);
            }
        }
        TripRequest.Pace pace = random.nextInt(4) == 0 ? TripRequest.Pace.CALM : TripRequest.Pace.NORMAL;
        return new TripSuggester.Instance(names, candidates, 3 + random.nextInt(8), "S", "S", 2 + random.nextDouble() * 2,
                pace, 0.1 + random.nextDouble() * 0.5, 4, 7, false, hop, fromStart, toFinish, 0);
    }

    private static double dist(double[] a, double[] b) {
        return Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    /** Every subset of places, every order of their towns: the true optimum of small cases. */
    private static double bruteForce(TripSuggester.Instance in) {
        int n = in.candidates().size();
        double best = Double.NEGATIVE_INFINITY;
        for (int subset = 1; subset < (1 << n); subset++) {
            Set<Integer> chosen = new HashSet<>();
            List<Integer> towns = new ArrayList<>();
            double value = 0;
            for (int i = 0; i < n; i++) {
                if ((subset & (1 << i)) != 0) {
                    chosen.add(i);
                    value += in.candidates().get(i).value();
                    int town = in.candidates().get(i).town();
                    if (!towns.contains(town)) {
                        towns.add(town);
                    }
                }
            }
            if (towns.size() < 2 || towns.size() > in.maxStops()) {
                continue;
            }
            int lo = 0;
            int hi = 0;
            boolean ok = true;
            for (int town : towns) {
                int min = 0;
                int max = 0;
                for (int i : chosen) {
                    if (in.candidates().get(i).town() == town) {
                        min += in.candidates().get(i).place().minNights();
                        max += in.candidates().get(i).place().maxNights();
                    }
                }
                int legMin = in.legMin(min);
                int legMax = in.legMax(max);
                ok &= legMin <= legMax;
                lo += legMin;
                hi += legMax;
            }
            if (!ok || lo > in.nights() || hi < in.nights()) {
                continue;
            }
            for (List<Integer> order : permutations(towns)) {
                if (TripSuggester.drivesWithinLimit(in, order)) {
                    best = Math.max(best, value - in.lambda() * TripSuggester.hours(in, order));
                }
            }
        }
        return best;
    }

    private static List<List<Integer>> permutations(List<Integer> items) {
        if (items.size() <= 1) {
            return List.of(new ArrayList<>(items));
        }
        List<List<Integer>> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            List<Integer> rest = new ArrayList<>(items);
            Integer head = rest.remove(i);
            for (List<Integer> tail : permutations(rest)) {
                tail.add(0, head);
                out.add(tail);
            }
        }
        return out;
    }

}
