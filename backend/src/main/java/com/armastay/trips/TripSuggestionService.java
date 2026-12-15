package com.armastay.trips;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;
import com.armastay.entity.Event;
import com.armastay.repository.EventRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.routes.RouteChatResponder;
import com.armastay.routes.RoutePlan;
import com.armastay.routes.RoutePlanner;
import com.armastay.routes.RouteRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A trip request → up to three suggested trips with real lodging prices (SUG-4, SUG-5). {@link TripSuggester} chooses
 * the places, nights and order; every variant becomes a {@link RouteRequest} for the route planner of task 06, which
 * finds the stays and prices them as a booking would; the route page then books it all or nothing. Over budget: said
 * plainly, with the same trip minus one or two stops if that fits. Approved events in the stop towns on the stop dates
 * are attached. Read-only: nothing is held or booked here.
 */
@Service
public class TripSuggestionService {

    /** An event this close to a place of a stop belongs to that stop ("Garni" events for the Yerevan stop). */
    static final double EVENT_NEAR_KM = 15;

    public record PlaceView(String id, TripText name, TripText description, Set<TripInterest> tags, int interest,
                            boolean reviewed) {
        static PlaceView of(TripPlace place) {
            return new PlaceView(place.id(), place.name(), place.description(), place.tags(), place.interest(), place.reviewed());
        }
    }

    public record EventView(long id, String title, LocalDate startsOn, LocalDate endsOn, String city, String category) {
    }

    public record StopView(int seq, String town, LocalDate checkIn, LocalDate checkOut, int nights,
                           double hoursFromPrevious, double latitude, double longitude, List<PlaceView> places,
                           BigDecimal price, Long roomId, String roomTitle, List<EventView> events) {
    }

    /** The same trip without one or two stops (fewer nights), when the full one is over budget and this one is not. */
    public record Shorter(List<String> droppedTowns, List<String> towns, int nights, BigDecimal price, String routeLink) {
    }

    /**
     * @param price       lodging for the whole trip by the planner's best chain (null when a stop has no free stay)
     * @param noLodging   towns where nothing is free on the stop's dates
     * @param overBudget  the cheapest chain costs more than the budget
     */
    public record Variant(TripSuggester.Profile profile, List<StopView> stops, double value, int totalInterest,
                          double interestMatch, double totalHours, double maxHopHours, double hoursToFinish,
                          boolean extraNights, BigDecimal price, boolean overBudget, List<String> noLodging,
                          Shorter shorter, String routeLink) {
    }

    public record TripAnswer(TripRequest request, List<String> problems, List<Variant> variants, Season season,
                             List<String> closedSkipped, String start, String finish) {
    }

    private final TripPlaceCatalog catalog;
    private final TripSuggester suggester;
    private final TravelTimes travel;
    private final RoutePlanner planner;
    private final RoomRepository rooms;
    private final EventRepository events;
    private final CityGeoCatalog towns;
    private final Clock clock;

    public TripSuggestionService(TripPlaceCatalog catalog, RoutePlanner planner, RoomRepository rooms,
                                 EventRepository events, CityGeoCatalog towns, Clock clock,
                                 @Value("${trips.road-factor:1.35}") double roadFactor,
                                 @Value("${trips.avg-speed-kmh:55}") double averageSpeed,
                                 @Value("${trips.off-season-factor:0.6}") double offSeason,
                                 @Value("${trips.travel-penalty-per-hour:0.1}") double travelPenalty,
                                 @Value("${trips.exact-max-towns:14}") int exactMaxTowns,
                                 @Value("${trips.osrm-url:}") String osrmUrl) {
        this.catalog = catalog;
        this.planner = planner;
        this.rooms = rooms;
        this.events = events;
        this.towns = towns;
        this.clock = clock;
        TravelTimes estimate = TravelTimes.estimate(towns, roadFactor, averageSpeed);
        if (osrmUrl != null && !osrmUrl.isBlank()) {
            List<String> table = new ArrayList<>(catalog.stayTowns());
            if (!table.contains(TripRequest.DEFAULT_TOWN)) {
                table.add(TripRequest.DEFAULT_TOWN);
            }
            this.travel = new OsrmTravelTimes(osrmUrl, towns, table, estimate);
        } else {
            this.travel = estimate;
        }
        this.suggester = new TripSuggester(catalog, travel, new TripSuggester.Settings(offSeason, travelPenalty,
                exactMaxTowns, 6, 7, roadFactor, averageSpeed));
    }

    public TravelTimes travel() {
        return travel;
    }

    @Transactional(readOnly = true)
    public TripAnswer suggest(TripRequest raw) {
        TripRequest request = raw == null ? new TripRequest(null, null, null, null, null, null, null, null, null, null, null) : raw;
        List<String> problems = new ArrayList<>(request.problems(LocalDate.now(clock)));
        for (String town : new String[]{request.startTown(), request.finishTown()}) {
            if (town != null && towns.findProfile(town).isEmpty()) {
                problems.add("town_unknown");
            }
        }
        if (!problems.isEmpty()) {
            return new TripAnswer(request, problems, List.of(), null, List.of(), request.startOrDefault(), request.finishOrDefault());
        }
        Set<String> withLodging = new LinkedHashSet<>(rooms.findDistinctCities());
        List<TripSuggester.Suggestion> suggestions = suggester.suggest(request, withLodging, TripSuggester.Method.AUTO);
        if (suggestions.isEmpty()) {
            return new TripAnswer(request, List.of("no_trip"), List.of(), TripSuggester.seasonOf(request), List.of(),
                    request.startOrDefault(), request.finishOrDefault());
        }
        List<Event> upcoming = events.findActiveFrom(request.startDate());
        List<Variant> variants = new ArrayList<>();
        for (TripSuggester.Suggestion suggestion : suggestions) {
            variants.add(variant(request, suggestion, upcoming));
        }
        // Variants that are fully bookable within the budget first; the solver's order otherwise.
        List<Variant> ordered = new ArrayList<>(variants);
        ordered.sort(Comparator.comparingInt((Variant variant) -> variant.price() == null ? 2 : variant.overBudget() ? 1 : 0));
        return new TripAnswer(request, List.of(), ordered, suggestions.get(0).season(), suggestions.get(0).closedSkipped(),
                request.startOrDefault(), request.finishOrDefault());
    }

    /** The route request of task 06 for a suggestion: one leg per stop, in order. */
    public static RouteRequest routeRequest(TripRequest request, List<TripSuggester.Stop> stops) {
        List<RouteRequest.Leg> legs = stops.stream().map(stop -> new RouteRequest.Leg(stop.town(), stop.nights())).toList();
        return new RouteRequest(request.startDate(), request.adultsOrOne(), request.childrenOrZero(), legs,
                request.budgetTotalMax(), null);
    }

    /** Planner link plus where the trip starts and ends, so the map closes the loop. */
    public static String link(TripRequest request, RouteRequest route) {
        return RouteChatResponder.link(route) + "&from=" + request.startOrDefault().replace(' ', '_')
                + "&to=" + request.finishOrDefault().replace(' ', '_');
    }

    private Variant variant(TripRequest request, TripSuggester.Suggestion suggestion, List<Event> upcoming) {
        RouteRequest route = routeRequest(request, suggestion.stops());
        RoutePlan plan = planner.plan(route);
        RoutePlan.Variant best = plan.variants().isEmpty() ? null : plan.variants().get(0);
        List<String> noLodging = plan.missing().stream().map(RoutePlan.MissingLeg::place).toList();
        List<StopView> stops = new ArrayList<>();
        LocalDate day = request.startDate();
        for (TripSuggester.Stop stop : suggestion.stops()) {
            LocalDate checkOut = day.plusDays(stop.nights());
            RoutePlan.LegChoice leg = best == null ? null : best.legs().get(stop.seq() - 1);
            CityGeoCatalog.CityProfile town = towns.findProfile(stop.town()).orElseThrow();
            stops.add(new StopView(stop.seq(), stop.town(), day, checkOut, stop.nights(), stop.hoursFromPrevious(),
                    town.latitude(), town.longitude(), stop.places().stream().map(PlaceView::of).toList(),
                    leg == null ? null : leg.price(), leg == null ? null : leg.roomId(), leg == null ? null : leg.title(),
                    eventsFor(stop, day, checkOut, upcoming)));
            day = checkOut;
        }
        BigDecimal price = best == null ? null : best.totalPrice();
        boolean overBudget = best != null && plan.overBudget();
        Shorter shorter = overBudget ? shorter(request, suggestion, best) : null;
        return new Variant(suggestion.profile(), List.copyOf(stops), suggestion.value(), suggestion.totalInterest(),
                suggestion.interestMatch(), suggestion.totalHours(), suggestion.maxHopHours(), suggestion.hoursToFinish(),
                suggestion.extraNights(), price, overBudget, noLodging, shorter, link(request, route));
    }

    /**
     * Drop one, then two stops (never below two): among the remaining trips whose drives stay within the limit,
     * the one with the most value whose lodging — the planner's leg prices minus the dropped legs — fits the
     * budget; then planned again to confirm the price.
     */
    Shorter shorter(TripRequest request, TripSuggester.Suggestion suggestion, RoutePlan.Variant best) {
        BigDecimal budget = request.budgetTotalMax();
        List<TripSuggester.Stop> stops = suggestion.stops();
        for (int drop = 1; drop <= 2 && stops.size() - drop >= 2; drop++) {
            List<int[]> combos = combinations(stops.size(), drop);
            List<int[]> fitting = new ArrayList<>();
            for (int[] combo : combos) {
                List<TripSuggester.Stop> kept = without(stops, combo);
                if (!drivesWithin(request, kept)) {
                    continue;
                }
                BigDecimal price = best.totalPrice();
                for (int index : combo) {
                    price = price.subtract(best.legs().get(index).price());
                }
                if (price.compareTo(budget) <= 0) {
                    fitting.add(combo);
                }
            }
            fitting.sort(Comparator.comparingDouble((int[] combo) -> -keptValue(stops, combo)));
            for (int[] combo : fitting) {
                List<TripSuggester.Stop> kept = without(stops, combo);
                RouteRequest route = routeRequest(request, kept);
                RoutePlan plan = planner.plan(route);
                if (!plan.variants().isEmpty() && !plan.overBudget()) {
                    List<String> dropped = new ArrayList<>();
                    for (int index : combo) {
                        dropped.add(stops.get(index).town());
                    }
                    int nights = kept.stream().mapToInt(TripSuggester.Stop::nights).sum();
                    TripRequest shorterRequest = request.withNights(nights);
                    return new Shorter(dropped, kept.stream().map(TripSuggester.Stop::town).toList(), nights,
                            plan.variants().get(0).totalPrice().setScale(2, RoundingMode.HALF_UP), link(shorterRequest, route));
                }
            }
        }
        return null;
    }

    private boolean drivesWithin(TripRequest request, List<TripSuggester.Stop> stops) {
        double limit = request.driveHoursOrDefault() + 1e-9;
        String previous = request.startOrDefault();
        for (TripSuggester.Stop stop : stops) {
            if (travel.hours(previous, stop.town()) > limit) {
                return false;
            }
            previous = stop.town();
        }
        return travel.hours(previous, request.finishOrDefault()) <= limit;
    }

    private static double keptValue(List<TripSuggester.Stop> stops, int[] dropped) {
        double value = 0;
        for (TripSuggester.Stop stop : without(stops, dropped)) {
            value += stop.places().stream().mapToInt(TripPlace::interest).sum();
        }
        return value;
    }

    private static List<TripSuggester.Stop> without(List<TripSuggester.Stop> stops, int[] dropped) {
        List<TripSuggester.Stop> kept = new ArrayList<>();
        for (int i = 0; i < stops.size(); i++) {
            boolean drop = false;
            for (int index : dropped) {
                drop |= index == i;
            }
            if (!drop) {
                TripSuggester.Stop stop = stops.get(i);
                kept.add(new TripSuggester.Stop(kept.size() + 1, stop.town(), stop.nights(), stop.places(), stop.hoursFromPrevious()));
            }
        }
        return kept;
    }

    private static List<int[]> combinations(int n, int k) {
        List<int[]> out = new ArrayList<>();
        if (k == 1) {
            for (int i = 0; i < n; i++) {
                out.add(new int[]{i});
            }
        } else {
            for (int i = 0; i < n; i++) {
                for (int j = i + 1; j < n; j++) {
                    out.add(new int[]{i, j});
                }
            }
        }
        return out;
    }

    /** Approved events that overlap the stop's nights in its town or next to one of its places. */
    List<EventView> eventsFor(TripSuggester.Stop stop, LocalDate checkIn, LocalDate checkOut, List<Event> upcoming) {
        List<EventView> found = new ArrayList<>();
        for (Event event : upcoming) {
            if (event.getStatus() == null || !event.getStatus().isActive() || event.getStartsOn() == null) {
                continue;
            }
            LocalDate ends = event.getEndsOn() == null ? event.getStartsOn() : event.getEndsOn();
            // The guest is there from the check-in day to the check-out morning.
            if (event.getStartsOn().isAfter(checkOut.minusDays(1)) || ends.isBefore(checkIn)) {
                continue;
            }
            if (near(event, stop)) {
                found.add(new EventView(event.getId(), event.getTitle(), event.getStartsOn(), ends, event.getCity(),
                        event.getCategory() == null ? null : event.getCategory().name()));
            }
        }
        return found;
    }

    private boolean near(Event event, TripSuggester.Stop stop) {
        if (stop.town().equalsIgnoreCase(event.getCity())) {
            return true;
        }
        Optional<double[]> at = event.getLatitude() != null && event.getLongitude() != null
                ? Optional.of(new double[]{event.getLatitude(), event.getLongitude()})
                : towns.findProfile(event.getCity()).map(town -> new double[]{town.latitude(), town.longitude()});
        return at.isPresent() && stop.places().stream().anyMatch(place ->
                GeoDistance.km(place.latitude(), place.longitude(), at.get()[0], at.get()[1]) <= EVENT_NEAR_KM);
    }

    public TripPlaceCatalog catalog() {
        return catalog;
    }
}
