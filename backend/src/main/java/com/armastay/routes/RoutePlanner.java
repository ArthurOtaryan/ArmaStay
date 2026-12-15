package com.armastay.routes;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.pricing.HouseStayRules;
import com.armastay.pricing.NightlyPriceResolver;
import com.armastay.pricing.StayPricePolicy;
import com.armastay.repository.RoomRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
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
import java.util.Locale;
import java.util.Set;

/**
 * Plans a route (RTE-3): for every leg up to K free listings that fit the guests, the preferences and the house rules,
 * priced night by night exactly as a booking would be; then {@link RouteOptimizer} picks the best three chains.
 * Read-only: nothing is held or booked here.
 */
@Service
public class RoutePlanner {

    static final int TOP_VARIANTS = 3;
    private static final int FETCH_PER_LEG = 40;
    private static final double NEARBY_TOWN_KM = 40;

    private final RoomRepository roomRepository;
    private final NightlyPriceResolver nightlyPriceResolver;
    private final CityGeoCatalog cityGeoCatalog;
    private final Clock clock;
    private final double lambdaRating;
    private final double lambdaMove;
    private final int candidatesPerLeg;

    public RoutePlanner(RoomRepository roomRepository, NightlyPriceResolver nightlyPriceResolver,
                        CityGeoCatalog cityGeoCatalog, Clock clock,
                        @Value("${routes.lambda-rating:20}") double lambdaRating,
                        @Value("${routes.lambda-move:0.5}") double lambdaMove,
                        @Value("${routes.candidates-per-leg:10}") int candidatesPerLeg) {
        this.roomRepository = roomRepository;
        this.nightlyPriceResolver = nightlyPriceResolver;
        this.cityGeoCatalog = cityGeoCatalog;
        this.clock = clock;
        this.lambdaRating = lambdaRating;
        this.lambdaMove = lambdaMove;
        this.candidatesPerLeg = candidatesPerLeg;
    }

    /** A leg with its dates, derived from the start date and the nights before it. */
    public record DatedLeg(int seq, String place, LocalDate checkIn, LocalDate checkOut) {
    }

    /** A priced listing for one leg. */
    public record Option(Room room, BigDecimal price, RouteOptimizer.Candidate candidate) {
    }

    public static List<DatedLeg> dated(RouteRequest request, int shiftDays) {
        List<DatedLeg> legs = new ArrayList<>();
        LocalDate day = request.startDate().plusDays(shiftDays);
        for (int i = 0; i < request.legs().size(); i++) {
            RouteRequest.Leg leg = request.legs().get(i);
            legs.add(new DatedLeg(i + 1, leg.place(), day, day.plusDays(leg.nights())));
            day = day.plusDays(leg.nights());
        }
        return legs;
    }

    @Transactional(readOnly = true)
    public RoutePlan plan(RouteRequest request) {
        RoutePlan.Weights weights = new RoutePlan.Weights(lambdaRating, lambdaMove, candidatesPerLeg);
        List<String> problems = new ArrayList<>(request.problems(LocalDate.now(clock)));
        for (int i = 0; request.legs() != null && i < request.legs().size(); i++) {
            String place = request.legs().get(i).place();
            if (place != null && !place.isBlank() && cityGeoCatalog.findArmenianProfile(place).isEmpty()) {
                problems.add("leg_" + (i + 1) + "_place_unknown");
            }
        }
        if (!problems.isEmpty()) {
            return new RoutePlan(List.of(), problems, List.of(), false, weights);
        }

        List<DatedLeg> legs = dated(request, 0);
        List<List<Option>> options = new ArrayList<>();
        List<RoutePlan.MissingLeg> missing = new ArrayList<>();
        for (DatedLeg leg : legs) {
            List<Option> found = options(leg, request);
            options.add(found);
            if (found.isEmpty()) {
                missing.add(new RoutePlan.MissingLeg(leg.seq(), leg.place(), leg.checkIn(), leg.checkOut(),
                        nearbyTownsWithRoom(leg, request), workingShifts(request)));
            }
        }
        if (!missing.isEmpty()) {
            return new RoutePlan(List.of(), List.of(), missing, false, weights);
        }

        List<List<RouteOptimizer.Candidate>> candidates = options.stream()
                .map(list -> list.stream().map(Option::candidate).toList()).toList();
        List<RouteOptimizer.Point> centres = legs.stream().map(this::centre).toList();
        RouteOptimizer.Weights optimizerWeights = new RouteOptimizer.Weights(lambdaRating, lambdaMove);
        List<RouteOptimizer.Chain> chains = RouteOptimizer.best(candidates, centres, optimizerWeights,
                request.budgetTotalMax(), TOP_VARIANTS);
        if (chains.isEmpty()) {
            // Every leg has rooms, but no chain fits the budget: show the best chains without it, marked over budget.
            List<RouteOptimizer.Chain> unbounded = RouteOptimizer.best(candidates, centres, optimizerWeights, null, TOP_VARIANTS);
            return new RoutePlan(variants(unbounded, legs, options, null), List.of(), List.of(), true, weights);
        }
        return new RoutePlan(variants(chains, legs, options, request.budgetTotalMax()), List.of(), List.of(), false, weights);
    }

    /** Free listings for one leg, cheapest-with-good-rating first, at most K. */
    List<Option> options(DatedLeg leg, RouteRequest request) {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity(leg.place());
        criteria.setCheckInDate(leg.checkIn());
        criteria.setCheckOutDate(leg.checkOut());
        criteria.setMinMaxAdults(request.adultsOrOne());
        if (request.childrenOrZero() > 0) {
            criteria.setMinMaxChildren(request.childrenOrZero());
        }
        if (request.preferences() != null) {
            if (request.preferences().propertyKind() != null) {
                criteria.setPropertyKind(PropertyKind.valueOf(request.preferences().propertyKind().toUpperCase(Locale.ROOT)));
            }
            criteria.setMinAvgRating(request.preferences().minRating());
        }
        criteria.setSortBy(RoomSearchSortBy.ROOM_PRICE);
        criteria.setSortDirection(Sort.Direction.ASC);
        criteria.setLimit(FETCH_PER_LEG);
        int guests = request.adultsOrOne() + request.childrenOrZero();

        List<Option> found = new ArrayList<>();
        for (Room room : roomRepository.searchRooms(criteria)) {
            if (room.getLatitude() == null || room.getLongitude() == null) {
                continue;
            }
            if (HouseStayRules.violationMessage(room, leg.checkIn(), leg.checkOut()) != null) {
                continue; // a house whose minimum stay is longer than this leg
            }
            if (room.getMaxCapacity() > 0 && room.getMaxCapacity() < guests) {
                continue;
            }
            StayPricePolicy.StayQuote quote = StayPricePolicy.quote(
                    nightlyPriceResolver.nightlyPrices(room, leg.checkIn(), leg.checkOut()), guests);
            if (quote == null || quote.total() == null || quote.total().signum() <= 0) {
                continue;
            }
            found.add(new Option(room, quote.total(), new RouteOptimizer.Candidate(room.getId(), room.getLatitude(),
                    room.getLongitude(), quote.total(), rating(room))));
        }
        found.sort(Comparator.comparingDouble((Option option) -> option.price().doubleValue()
                        + lambdaRating * (5 - option.candidate().ratingOrNeutral()))
                .thenComparing(option -> option.room().getId()));
        return found.size() > candidatesPerLeg ? List.copyOf(found.subList(0, candidatesPerLeg)) : found;
    }

    private static Double rating(Room room) {
        return room.getAvgRating() != null && room.getAvgRating() > 0 ? room.getAvgRating() : null;
    }

    private RouteOptimizer.Point centre(DatedLeg leg) {
        return cityGeoCatalog.findProfile(leg.place())
                .map(profile -> new RouteOptimizer.Point(profile.latitude(), profile.longitude()))
                .orElseThrow(() -> new IllegalStateException("unknown town " + leg.place()));
    }

    private record Town(String name, double km) {
    }

    /** Up to three catalog towns within 40 km, nearest first, that have a free listing on the leg's dates. */
    private List<String> nearbyTownsWithRoom(DatedLeg leg, RouteRequest request) {
        RouteOptimizer.Point here = centre(leg);
        List<Town> near = cityGeoCatalog.profiles().stream()
                .filter(profile -> !profile.name().equalsIgnoreCase(leg.place()))
                .map(profile -> new Town(profile.name(),
                        GeoDistance.km(here.latitude(), here.longitude(), profile.latitude(), profile.longitude())))
                .filter(town -> town.km() <= NEARBY_TOWN_KM)
                .sorted(Comparator.comparingDouble(Town::km).thenComparing(Town::name))
                .toList();
        List<String> towns = new ArrayList<>();
        for (Town town : near) {
            if (towns.size() >= 3) {
                break;
            }
            if (!options(new DatedLeg(leg.seq(), town.name(), leg.checkIn(), leg.checkOut()), request).isEmpty()) {
                towns.add(town.name());
            }
        }
        return towns;
    }

    /** Whole-route shifts of −1 and +1 day after which every leg has a free listing. */
    private List<Integer> workingShifts(RouteRequest request) {
        List<Integer> shifts = new ArrayList<>();
        for (int shift : new int[]{-1, 1}) {
            if (request.startDate().plusDays(shift).isBefore(LocalDate.now(clock))) {
                continue;
            }
            boolean all = dated(request, shift).stream().noneMatch(leg -> options(leg, request).isEmpty());
            if (all) {
                shifts.add(shift);
            }
        }
        return shifts;
    }

    private List<RoutePlan.Variant> variants(List<RouteOptimizer.Chain> chains, List<DatedLeg> legs,
                                             List<List<Option>> options, BigDecimal budget) {
        List<RoutePlan.Variant> variants = new ArrayList<>();
        BigDecimal cheapest = chains.stream().map(RouteOptimizer.Chain::totalPrice).min(BigDecimal::compareTo).orElse(null);
        double bestRating = chains.stream().mapToDouble(chain -> -chain.ratingPenalty()).max().orElse(0);
        for (int rank = 0; rank < chains.size(); rank++) {
            RouteOptimizer.Chain chain = chains.get(rank);
            List<RoutePlan.LegChoice> choices = new ArrayList<>();
            List<Double> ratings = new ArrayList<>();
            for (int i = 0; i < legs.size(); i++) {
                DatedLeg leg = legs.get(i);
                Option option = options.get(i).get(chain.picks().get(i));
                Room room = option.room();
                Double km = null;
                if (i > 0) {
                    Room previous = options.get(i - 1).get(chain.picks().get(i - 1)).room();
                    km = round1(GeoDistance.km(previous.getLatitude(), previous.getLongitude(), room.getLatitude(), room.getLongitude()));
                }
                if (rating(room) != null) {
                    ratings.add(rating(room));
                }
                choices.add(new RoutePlan.LegChoice(leg.seq(), leg.place(), leg.checkIn(), leg.checkOut(),
                        (int) java.time.temporal.ChronoUnit.DAYS.between(leg.checkIn(), leg.checkOut()),
                        room.getId(), title(room), room.getPropertyKind() == null ? null : room.getPropertyKind().name(),
                        room.getRoomType(), room.getRoomPhotoUrl(), room.getLatitude(), room.getLongitude(),
                        option.price(), rating(room), (long) room.getReviewCount(), km));
            }
            Set<String> reasons = new LinkedHashSet<>();
            if (rank == 0) {
                reasons.add("best_balance");
            }
            if (cheapest != null && chain.totalPrice().compareTo(cheapest) == 0) {
                reasons.add("cheapest");
            }
            if (-chain.ratingPenalty() == bestRating && chains.size() > 1) {
                reasons.add("top_rated");
            }
            reasons.add(chain.extraKm() < 1 ? "no_detours" : "short_detours");
            if (budget != null) {
                reasons.add("within_budget");
            }
            Double average = ratings.isEmpty() ? null
                    : Math.round(ratings.stream().mapToDouble(Double::doubleValue).average().orElse(0) * 10) / 10.0;
            variants.add(new RoutePlan.Variant(rank + 1, choices, chain.totalPrice().setScale(2, RoundingMode.HALF_UP),
                    average, round1(chain.extraKm()), Math.round(chain.cost() * 100) / 100.0, List.copyOf(reasons)));
        }
        return variants;
    }

    private static String title(Room room) {
        String name = room.getHotelName() == null ? "" : room.getHotelName();
        if (room.getPropertyKind() == PropertyKind.HOTEL && room.getRoomType() != null) {
            return name + " · " + room.getRoomType();
        }
        return name;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
