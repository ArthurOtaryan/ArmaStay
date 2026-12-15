package com.armastay.trips;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Chooses the places, the nights and the order of a trip (SUG-3). Deterministic, no model, no database.
 *
 * <p>It is an orienteering problem: a set of places with a value each, a budget (the nights of the trip), and travel
 * between stops. We maximise Σ value(place) − λ·hours, value = interest × match with the guest's interests × season,
 * subject to: Σ nights = trip length; nights of every stop within the stop's min/max (the sum over its places, at least
 * 2 at a calm pace, at most 7 as any route leg); every drive (start → first stop, stop → stop, last stop → finish)
 * within the guest's limit; 2 to 6 stops; a town is a stop at most once. Guests sleep in towns; a stop is a town with
 * the places seen from it.
 *
 * <p>Two solvers. {@link #exact}: every ordered town sequence (depth-first, a drive over the limit cuts the branch),
 * and for each set of towns the best choice of places by dynamic programming over (min nights, max nights) — exact,
 * because the value of a set of places does not depend on the order. {@link #heuristic}: greedy insertion by value per
 * night (and per added hour), 2-opt on the order, then swap / remove-and-refill moves while the score improves.
 * {@link Method#AUTO} uses the exact solver for up to {@code exactMaxTowns} towns (enough for our catalog) and the
 * heuristic above that; the evaluation compares both.
 */
public final class TripSuggester {

    /** λ per hour by pace: a calm guest pays more for driving. */
    public record Settings(double offSeasonFactor, double travelPenaltyPerHour, int exactMaxTowns, int maxStops,
                           int maxNightsPerStop, double roadFactor, double averageSpeedKmh) {
        public static Settings defaults() {
            return new Settings(0.6, 0.1, 14, 6, 7, 1.35, 55);
        }
    }

    public enum Method { EXACT, HEURISTIC, AUTO }

    /** The three variants: balanced uses the guest's interests as they are; nature and culture lean one way. */
    public enum Profile { BALANCED, NATURE, CULTURE }

    public record Stop(int seq, String town, int nights, List<TripPlace> places, double hoursFromPrevious) {
    }

    /**
     * @param value         Σ value of the places (the objective without the travel term)
     * @param totalInterest Σ interest (1-5) of the places
     * @param interestMatch share of the places with at least one of the guest's interests (1 when none were given)
     * @param extraNights   true when the places could not fill the trip and stops got nights above their maximum
     */
    public record Suggestion(Profile profile, List<Stop> stops, double value, int totalInterest, double interestMatch,
                             double totalHours, double maxHopHours, double hoursToFinish, Season season,
                             List<String> closedSkipped, boolean exact, boolean extraNights, long micros) {

        public int nights() {
            return stops.stream().mapToInt(Stop::nights).sum();
        }

        public List<String> towns() {
            return stops.stream().map(Stop::town).toList();
        }
    }

    /** One place that can be chosen, with its value under the request and the profile. */
    record Candidate(int index, TripPlace place, double value, int town) {
    }

    /** The problem the solvers see. Towns are indices into {@code towns}; -1 never appears. */
    record Instance(List<String> towns, List<Candidate> candidates, int nights, String start, String finish,
                    double maxHours, TripRequest.Pace pace, double lambda, int maxStops, int maxNightsPerStop,
                    boolean relaxed, double[][] hop, double[] fromStart, double[] toFinish, double startToFinish) {

        int legMin(double sumMin) {
            int min = (int) sumMin;
            return pace == TripRequest.Pace.CALM ? Math.max(2, min) : Math.max(1, min);
        }

        /** Relaxed (the places cannot fill the trip): any stop may take up to the leg maximum. */
        int legMax(int sumMax) {
            return relaxed ? maxNightsPerStop : Math.min(maxNightsPerStop, sumMax);
        }
    }

    /** A solution: towns in order and the chosen candidates. */
    record Solution(List<Integer> order, Set<Integer> chosen, double score, boolean feasible) {
        static Solution none() {
            return new Solution(List.of(), Set.of(), Double.NEGATIVE_INFINITY, false);
        }
    }

    private final TripPlaceCatalog catalog;
    private final TravelTimes travel;
    private final Settings settings;

    public TripSuggester(TripPlaceCatalog catalog, TravelTimes travel, Settings settings) {
        this.catalog = catalog;
        this.travel = travel;
        this.settings = settings;
    }

    /** Up to three different variants (balanced, nature, culture), best first; empty when no route fits. */
    public List<Suggestion> suggest(TripRequest request, Collection<String> townsWithLodging, Method method) {
        List<Suggestion> out = new ArrayList<>();
        Set<List<String>> seen = new LinkedHashSet<>();
        for (Profile profile : Profile.values()) {
            Suggestion suggestion = suggest(request, townsWithLodging, profile, method);
            if (suggestion == null) {
                continue;
            }
            // Same towns with the same nights is the same trip for the guest, whatever the profile.
            List<String> key = suggestion.stops().stream().map(stop -> stop.town() + ":" + stop.nights()).toList();
            if (seen.add(key)) {
                out.add(suggestion);
            }
        }
        return out;
    }

    public Suggestion suggest(TripRequest request, Collection<String> townsWithLodging, Profile profile, Method method) {
        long startedAt = System.nanoTime();
        Season season = seasonOf(request);
        List<String> closed = new ArrayList<>();
        Instance instance = instance(request, townsWithLodging, profile, season, closed, false);
        if (instance == null) {
            return null;
        }
        boolean extra = false;
        Solution solution = solve(instance, method);
        if (!solution.feasible()) {
            // The places cannot fill the trip (too many nights for what is open): let stops go up to the leg maximum.
            Instance relaxed = instance(request, townsWithLodging, profile, season, new ArrayList<>(), true);
            solution = solve(relaxed, method);
            instance = relaxed;
            extra = true;
        }
        if (!solution.feasible()) {
            return null;
        }
        boolean exact = method == Method.EXACT || (method == Method.AUTO && instance.towns().size() <= settings.exactMaxTowns());
        return describe(instance, solution, request, profile, season, closed, exact, extra,
                (System.nanoTime() - startedAt) / 1000);
    }

    static Season seasonOf(TripRequest request) {
        LocalDate start = request.startDate() == null ? LocalDate.now() : request.startDate();
        int nights = request.nights() == null ? 0 : request.nights();
        return Season.of(start.plusDays(nights / 2));
    }

    /** Value of a place: interest × match × season factor; 0 when the place is closed in this season. */
    static double value(TripPlace place, Set<TripInterest> interests, Profile profile, Season season, double offSeason) {
        if (!place.openIn(season)) {
            return 0;
        }
        return place.interest() * match(place, interests, profile) * (place.bestSeasons().contains(season) ? 1.0 : offSeason);
    }

    /**
     * How well a place fits: the best of its tags (1 for a liked tag, 0.25 for another when the guest named interests,
     * times the profile's lean 1.4 / 0.7), plus 0.15 for each further liked tag.
     */
    static double match(TripPlace place, Set<TripInterest> interests, Profile profile) {
        double best = 0;
        int liked = 0;
        for (TripInterest tag : place.tags()) {
            boolean likes = interests.isEmpty() || interests.contains(tag);
            if (interests.contains(tag)) {
                liked++;
            }
            double lean = switch (profile) {
                case BALANCED -> 1.0;
                case NATURE -> TripInterest.NATURE_SIDE.contains(tag) ? 1.4 : 0.7;
                case CULTURE -> TripInterest.CULTURE_SIDE.contains(tag) ? 1.4 : 0.7;
            };
            best = Math.max(best, (likes ? 1.0 : 0.25) * lean);
        }
        return best + 0.15 * Math.max(0, liked - 1);
    }

    private Instance instance(TripRequest request, Collection<String> townsWithLodging, Profile profile, Season season,
                              List<String> closed, boolean relaxed) {
        int nights = request.nights() == null ? 0 : request.nights();
        double maxHours = request.driveHoursOrDefault();
        Set<TripInterest> interests = request.interestsOrEmpty();
        List<String> towns = new ArrayList<>();
        List<Candidate> candidates = new ArrayList<>();
        Map<String, Integer> townIndex = new HashMap<>();
        for (TripPlace place : catalog.places()) {
            if (!townsWithLodging.contains(place.stayTown())) {
                continue;
            }
            if (!place.openIn(season)) {
                closed.add(place.id());
                continue;
            }
            // A place whose day trip from its town is longer than the guest's drive limit is left out.
            if (dayTripHours(place) > maxHours) {
                continue;
            }
            double value = value(place, interests, profile, season, settings.offSeasonFactor());
            if (value <= 0) {
                continue;
            }
            int town = townIndex.computeIfAbsent(place.stayTown(), name -> {
                towns.add(name);
                return towns.size() - 1;
            });
            candidates.add(new Candidate(candidates.size(), place, value, town));
        }
        if (towns.isEmpty() || nights < 2) {
            return null;
        }
        String start = request.startOrDefault();
        String finish = request.finishOrDefault();
        int n = towns.size();
        double[][] hop = new double[n][n];
        double[] fromStart = new double[n];
        double[] toFinish = new double[n];
        for (int i = 0; i < n; i++) {
            fromStart[i] = travel.hours(start, towns.get(i));
            toFinish[i] = travel.hours(towns.get(i), finish);
            for (int j = 0; j < n; j++) {
                hop[i][j] = i == j ? 0 : travel.hours(towns.get(i), towns.get(j));
            }
        }
        double lambda = settings.travelPenaltyPerHour() * switch (request.paceOrNormal()) {
            case CALM -> 2.0;
            case NORMAL -> 1.0;
            case ACTIVE -> 0.5;
        };
        return new Instance(towns, candidates, nights, start, finish, maxHours, request.paceOrNormal(), lambda,
                settings.maxStops(), settings.maxNightsPerStop(), relaxed, hop, fromStart, toFinish, travel.hours(start, finish));
    }

    /** One way from the town guests sleep in to the place, estimated like a drive between towns. */
    double dayTripHours(TripPlace place) {
        return com.armastay.ai.support.GeoDistance.km(place.latitude(), place.longitude(),
                stayTownLatitude(place), stayTownLongitude(place)) * settings.roadFactor() / settings.averageSpeedKmh();
    }

    private static final com.armastay.ai.support.CityGeoCatalog TOWNS =
            new com.armastay.ai.support.CityGeoCatalog();

    private static double stayTownLatitude(TripPlace place) {
        return TOWNS.findProfile(place.stayTown()).orElseThrow().latitude();
    }

    private static double stayTownLongitude(TripPlace place) {
        return TOWNS.findProfile(place.stayTown()).orElseThrow().longitude();
    }

    Solution solve(Instance instance, Method method) {
        boolean exact = method == Method.EXACT
                || (method == Method.AUTO && instance.towns().size() <= settings.exactMaxTowns());
        return exact ? exact(instance) : heuristic(instance);
    }

    // ------------------------------------------------------------------------------------------------ exact

    /** Best (value, chosen candidates) for one set of towns, every town with at least one place. */
    private record Fill(double value, Set<Integer> chosen, double partial) {
        /** The towns can fill the trip exactly; {@code partial} is the best value under the nights regardless. */
        boolean feasible() {
            return value > Double.NEGATIVE_INFINITY;
        }
    }

    Solution exact(Instance in) {
        int n = in.towns().size();
        List<List<Option>> options = new ArrayList<>();
        for (int town = 0; town < n; town++) {
            options.add(options(in, town));
        }
        // Every set of 2..maxStops towns: the best places for it (DP), then the shortest order through it within the
        // drive limit (Held-Karp over at most 6 towns). The value is an upper bound of the score (hours ≥ 0), so a set
        // whose value cannot beat the best score so far is skipped before its order is searched.
        Solution best = Solution.none();
        for (int mask = 1; mask < (1 << n); mask++) {
            int size = Integer.bitCount(mask);
            if (size < 2 || size > in.maxStops()) {
                continue;
            }
            Fill fill = fill(in, options, mask);
            if (fill == null || !fill.feasible() || fill.value() <= best.score() + 1e-9) {
                continue;
            }
            Path path = shortestPath(in, mask);
            if (path == null) {
                continue;
            }
            double score = fill.value() - in.lambda() * path.hours();
            if (score > best.score() + 1e-9) {
                best = new Solution(path.order(), fill.chosen(), score, true);
            }
        }
        return best;
    }

    private record Path(List<Integer> order, double hours) {
    }

    /** Shortest start → all towns of the mask → finish with every drive within the limit, or null. */
    static Path shortestPath(Instance in, int mask) {
        List<Integer> towns = new ArrayList<>();
        for (int town = 0; town < in.towns().size(); town++) {
            if ((mask & (1 << town)) != 0) {
                towns.add(town);
            }
        }
        int k = towns.size();
        double limit = in.maxHours() + 1e-9;
        double[][] dp = new double[1 << k][k];
        int[][] parent = new int[1 << k][k];
        for (double[] row : dp) {
            java.util.Arrays.fill(row, Double.POSITIVE_INFINITY);
        }
        for (int i = 0; i < k; i++) {
            double leg = in.fromStart()[towns.get(i)];
            if (leg <= limit) {
                dp[1 << i][i] = leg;
                parent[1 << i][i] = -1;
            }
        }
        for (int sub = 1; sub < (1 << k); sub++) {
            for (int last = 0; last < k; last++) {
                if (Double.isInfinite(dp[sub][last])) {
                    continue;
                }
                for (int next = 0; next < k; next++) {
                    if ((sub & (1 << next)) != 0) {
                        continue;
                    }
                    double leg = in.hop()[towns.get(last)][towns.get(next)];
                    if (leg > limit) {
                        continue;
                    }
                    int to = sub | (1 << next);
                    double hours = dp[sub][last] + leg;
                    // Ties keep the first (lower index) predecessor: deterministic.
                    if (hours < dp[to][next] - 1e-12) {
                        dp[to][next] = hours;
                        parent[to][next] = last;
                    }
                }
            }
        }
        int full = (1 << k) - 1;
        int bestLast = -1;
        double bestHours = Double.POSITIVE_INFINITY;
        for (int last = 0; last < k; last++) {
            double finish = in.toFinish()[towns.get(last)];
            if (finish <= limit && dp[full][last] + finish < bestHours - 1e-12) {
                bestHours = dp[full][last] + finish;
                bestLast = last;
            }
        }
        if (bestLast < 0) {
            return null;
        }
        List<Integer> order = new ArrayList<>();
        int sub = full;
        int last = bestLast;
        while (last >= 0) {
            order.add(0, towns.get(last));
            int previous = parent[sub][last];
            sub &= ~(1 << last);
            last = previous;
        }
        return new Path(List.copyOf(order), bestHours);
    }

    /** One way to use a town: a non-empty subset of its places, with the leg's min and max nights. */
    private record Option(double value, int min, int max, List<Integer> chosen) {
    }

    private static List<Option> options(Instance in, int town) {
        List<Candidate> here = in.candidates().stream().filter(candidate -> candidate.town() == town).toList();
        List<Option> options = new ArrayList<>();
        for (int subset = 1; subset < (1 << here.size()); subset++) {
            double value = 0;
            int min = 0;
            int max = 0;
            List<Integer> chosen = new ArrayList<>();
            for (int i = 0; i < here.size(); i++) {
                if ((subset & (1 << i)) != 0) {
                    Candidate candidate = here.get(i);
                    value += candidate.value();
                    min += candidate.place().minNights();
                    max += candidate.place().maxNights();
                    chosen.add(candidate.index());
                }
            }
            int legMin = in.legMin(min);
            int legMax = in.legMax(max);
            if (legMin <= legMax) {
                options.add(new Option(value, legMin, legMax, chosen));
            }
        }
        return options;
    }

    /** DP over the towns of {@code mask}: state (Σ min nights, min(Σ max nights, trip)), best value. */
    private static Fill fill(Instance in, List<List<Option>> options, int mask) {
        int nights = in.nights();
        Map<Long, double[]> values = new HashMap<>();
        Map<Long, List<Integer>> chosen = new HashMap<>();
        values.put(0L, new double[]{0});
        chosen.put(0L, List.of());
        for (int town = 0; town < in.towns().size(); town++) {
            if ((mask & (1 << town)) == 0) {
                continue;
            }
            Map<Long, double[]> nextValues = new HashMap<>();
            Map<Long, List<Integer>> nextChosen = new HashMap<>();
            for (Map.Entry<Long, double[]> state : values.entrySet()) {
                int lo = (int) (state.getKey() >> 32);
                int hi = (int) (state.getKey() & 0xffffffffL);
                for (Option option : options.get(town)) {
                    int newLo = lo + option.min();
                    if (newLo > nights) {
                        continue;
                    }
                    int newHi = Math.min(nights, hi + option.max());
                    long key = ((long) newLo << 32) | newHi;
                    double value = state.getValue()[0] + option.value();
                    double[] known = nextValues.get(key);
                    if (known == null || value > known[0] + 1e-12) {
                        nextValues.put(key, new double[]{value});
                        List<Integer> list = new ArrayList<>(chosen.get(state.getKey()));
                        list.addAll(option.chosen());
                        nextChosen.put(key, list);
                    }
                }
            }
            if (nextValues.isEmpty()) {
                return null;
            }
            values = nextValues;
            chosen = nextChosen;
        }
        Fill best = null;
        double partial = Double.NEGATIVE_INFINITY;
        for (Map.Entry<Long, double[]> state : values.entrySet()) {
            int hi = (int) (state.getKey() & 0xffffffffL);
            partial = Math.max(partial, state.getValue()[0]);
            if (hi == nights && (best == null || state.getValue()[0] > best.value() + 1e-12)) {
                best = new Fill(state.getValue()[0], Set.copyOf(chosen.get(state.getKey())), 0);
            }
        }
        return best == null ? new Fill(Double.NEGATIVE_INFINITY, Set.of(), partial)
                : new Fill(best.value(), best.chosen(), partial);
    }

    // -------------------------------------------------------------------------------------------- heuristic

    /**
     * Local search over the set of towns; inside a set the places come from the same small knapsack DP as in
     * {@link #exact} (a town has at most four places). Order: cheapest insertion of each new town, then 2-opt.
     * Start: greedy (keep adding the town that raises the score most) from an empty trip and from every single
     * town (multi-start); then add / remove / swap one town while the score improves. While the trip cannot yet be
     * filled (too few places for the nights), the rank counts the best value that fits under the nights.
     */
    Solution heuristic(Instance in) {
        Search search = new Search(in);
        Tour best = null;
        List<List<Integer>> starts = new ArrayList<>();
        starts.add(List.of());
        for (int town = 0; town < in.towns().size(); town++) {
            starts.add(List.of(town));
        }
        for (List<Integer> start : starts) {
            Tour tour = search.tour(new ArrayList<>(start));
            if (tour == null) {
                continue;
            }
            tour = search.greedy(tour);
            for (int round = 0; round < 100; round++) {
                Tour next = search.improve(tour);
                if (next == null) {
                    break;
                }
                tour = next;
            }
            if (search.feasible(tour) && (best == null || search.rank(tour) > search.rank(best) + 1e-9)) {
                best = tour;
            }
        }
        if (best == null) {
            return Solution.none();
        }
        return new Solution(List.copyOf(best.order()), best.fill().chosen(),
                best.fill().value() - in.lambda() * best.hours(), true);
    }

    /** A town order with the best places for its towns. */
    private record Tour(List<Integer> order, Fill fill, double hours) {
    }

    private static final Fill EMPTY = new Fill(Double.NEGATIVE_INFINITY, Set.of(), 0);

    /** The heuristic's working set: the instance, the per-town options and the fills already computed. */
    private final class Search {
        private final Instance in;
        private final List<List<Option>> options = new ArrayList<>();
        private final Map<Integer, Fill> fills = new HashMap<>();

        Search(Instance in) {
            this.in = in;
            for (int town = 0; town < in.towns().size(); town++) {
                options.add(options(in, town));
            }
        }

        Tour tour(List<Integer> order) {
            if (!drivesWithinLimit(in, order)) {
                return null;
            }
            twoOpt(in, order);
            int mask = 0;
            for (int town : order) {
                mask |= 1 << town;
            }
            final int key = mask;
            Fill fill = order.isEmpty() ? EMPTY : fills.computeIfAbsent(key, k -> fill(in, options, k));
            return fill == null ? null : new Tour(order, fill, hours(in, order));
        }

        boolean feasible(Tour tour) {
            return tour.fill().feasible() && tour.order().size() >= 2;
        }

        /** Feasible trips rank above unfinished ones; then value − λ·hours. */
        double rank(Tour tour) {
            boolean feasible = feasible(tour);
            double value = feasible ? tour.fill().value() : tour.fill().partial();
            return (feasible ? 1_000_000 : 0) + value - in.lambda() * tour.hours();
        }

        Tour greedy(Tour tour) {
            while (true) {
                Tour best = null;
                for (int town = 0; town < in.towns().size(); town++) {
                    if (tour.order().contains(town) || tour.order().size() >= in.maxStops()) {
                        continue;
                    }
                    Tour next = insert(tour.order(), town);
                    if (next != null && rank(next) > rank(tour) + 1e-9 && (best == null || rank(next) > rank(best) + 1e-9)) {
                        best = next;
                    }
                }
                if (best == null) {
                    return tour;
                }
                tour = best;
            }
        }

        private Tour insert(List<Integer> base, int town) {
            int position = bestInsertion(in, base, town);
            if (position < 0) {
                return null;
            }
            List<Integer> order = new ArrayList<>(base);
            order.add(position, town);
            return tour(order);
        }

        /** The best improving move among: add a town, remove one, swap one for another; or null. */
        Tour improve(Tour tour) {
            List<Tour> moves = new ArrayList<>();
            for (int town = 0; town < in.towns().size(); town++) {
                if (!tour.order().contains(town) && tour.order().size() < in.maxStops()) {
                    moves.add(insert(tour.order(), town));
                }
            }
            for (int out : tour.order()) {
                List<Integer> without = new ArrayList<>(tour.order());
                without.remove(Integer.valueOf(out));
                moves.add(tour(new ArrayList<>(without)));
                for (int town = 0; town < in.towns().size(); town++) {
                    if (town != out && !tour.order().contains(town)) {
                        moves.add(insert(without, town));
                    }
                }
            }
            double current = rank(tour);
            Tour best = null;
            for (Tour move : moves) {
                if (move != null && rank(move) > current + 1e-9 && (best == null || rank(move) > rank(best) + 1e-9)) {
                    best = move;
                }
            }
            return best;
        }
    }

    /** Cheapest position for a new town with every drive within the limit, or -1. */
    private static int bestInsertion(Instance in, List<Integer> order, int town) {
        int best = -1;
        double bestHours = Double.POSITIVE_INFINITY;
        for (int position = 0; position <= order.size(); position++) {
            List<Integer> candidate = new ArrayList<>(order);
            candidate.add(position, town);
            if (!drivesWithinLimit(in, candidate)) {
                continue;
            }
            double hours = hours(in, candidate);
            if (hours < bestHours - 1e-12) {
                bestHours = hours;
                best = position;
            }
        }
        return best;
    }

    /** Reverse segments of the order while that shortens the drive and keeps every drive within the limit. */
    private static void twoOpt(Instance in, List<Integer> order) {
        boolean improved = true;
        while (improved) {
            improved = false;
            double current = hours(in, order);
            for (int i = 0; i < order.size() - 1 && !improved; i++) {
                for (int j = i + 1; j < order.size() && !improved; j++) {
                    List<Integer> candidate = new ArrayList<>(order);
                    java.util.Collections.reverse(candidate.subList(i, j + 1));
                    if (drivesWithinLimit(in, candidate) && hours(in, candidate) < current - 1e-9) {
                        order.clear();
                        order.addAll(candidate);
                        improved = true;
                    }
                }
            }
        }
    }

    // --------------------------------------------------------------------------------------------- shared

    static double hours(Instance in, List<Integer> order) {
        if (order.isEmpty()) {
            return in.startToFinish();
        }
        double hours = in.fromStart()[order.get(0)];
        for (int i = 1; i < order.size(); i++) {
            hours += in.hop()[order.get(i - 1)][order.get(i)];
        }
        return hours + in.toFinish()[order.get(order.size() - 1)];
    }

    static boolean drivesWithinLimit(Instance in, List<Integer> order) {
        if (order.isEmpty()) {
            return true;
        }
        double limit = in.maxHours() + 1e-9;
        if (in.fromStart()[order.get(0)] > limit || in.toFinish()[order.get(order.size() - 1)] > limit) {
            return false;
        }
        for (int i = 1; i < order.size(); i++) {
            if (in.hop()[order.get(i - 1)][order.get(i)] > limit) {
                return false;
            }
        }
        return true;
    }

    private static int sum(Instance in, Set<Integer> chosen, int town, Function<TripPlace, Integer> field) {
        int total = 0;
        for (int index : chosen) {
            Candidate candidate = in.candidates().get(index);
            if (candidate.town() == town) {
                total += field.apply(candidate.place());
            }
        }
        return total;
    }

    /** Nights per stop: the minimum first, then one night at a time to the stop with most value per night. */
    static int[] nights(Instance in, List<Integer> order, Set<Integer> chosen) {
        int[] nights = new int[order.size()];
        int[] max = new int[order.size()];
        double[] value = new double[order.size()];
        int used = 0;
        for (int i = 0; i < order.size(); i++) {
            int town = order.get(i);
            nights[i] = in.legMin(sum(in, chosen, town, place -> place.minNights()));
            max[i] = in.legMax(sum(in, chosen, town, TripPlace::maxNights));
            for (int index : chosen) {
                if (in.candidates().get(index).town() == town) {
                    value[i] += in.candidates().get(index).value();
                }
            }
            used += nights[i];
        }
        while (used < in.nights()) {
            int best = -1;
            for (int i = 0; i < order.size(); i++) {
                if (nights[i] < max[i] && (best < 0 || value[i] / nights[i] > value[best] / nights[best] + 1e-12)) {
                    best = i;
                }
            }
            if (best < 0) {
                break;
            }
            nights[best]++;
            used++;
        }
        return nights;
    }

    private Suggestion describe(Instance in, Solution solution, TripRequest request, Profile profile, Season season,
                                List<String> closed, boolean exact, boolean extra, long micros) {
        int[] nights = nights(in, solution.order(), solution.chosen());
        List<Stop> stops = new ArrayList<>();
        double maxHop = 0;
        int totalInterest = 0;
        int liked = 0;
        Set<TripInterest> interests = request.interestsOrEmpty();
        for (int i = 0; i < solution.order().size(); i++) {
            int town = solution.order().get(i);
            List<Candidate> here = solution.chosen().stream().map(in.candidates()::get)
                    .filter(candidate -> candidate.town() == town)
                    .sorted(Comparator.comparingDouble(Candidate::value).reversed()
                            .thenComparing(candidate -> candidate.place().id()))
                    .toList();
            for (Candidate candidate : here) {
                totalInterest += candidate.place().interest();
                if (interests.isEmpty() || candidate.place().tags().stream().anyMatch(interests::contains)) {
                    liked++;
                }
            }
            double leg = i == 0 ? in.fromStart()[town] : in.hop()[solution.order().get(i - 1)][town];
            maxHop = Math.max(maxHop, leg);
            stops.add(new Stop(i + 1, in.towns().get(town), nights[i], here.stream().map(Candidate::place).toList(), round2(leg)));
        }
        int last = solution.order().get(solution.order().size() - 1);
        maxHop = Math.max(maxHop, in.toFinish()[last]);
        double value = solution.chosen().stream().mapToDouble(index -> in.candidates().get(index).value()).sum();
        return new Suggestion(profile, List.copyOf(stops), round2(value), totalInterest,
                solution.chosen().isEmpty() ? 0 : round2((double) liked / solution.chosen().size()),
                round2(hours(in, solution.order())), round2(maxHop), round2(in.toFinish()[last]), season,
                List.copyOf(closed), exact, extra, micros);
    }

    static double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }

    /** For the evaluation and tests: the values every place gets under a request and a profile. */
    static Map<String, Double> values(TripPlaceCatalog catalog, TripRequest request, Profile profile, double offSeason) {
        Map<String, Double> values = new LinkedHashMap<>();
        Season season = seasonOf(request);
        for (TripPlace place : catalog.places()) {
            values.put(place.id(), value(place, request.interestsOrEmpty(), profile, season, offSeason));
        }
        return values;
    }
}
