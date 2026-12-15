package com.armastay.routes;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.pricing.NightlyPriceResolver;
import com.armastay.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RoutePlannerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);
    private static final LocalDate START = LocalDate.of(2027, 5, 10);

    private final RoomRepository rooms = mock(RoomRepository.class);
    private final NightlyPriceResolver prices = mock(NightlyPriceResolver.class);
    private final CityGeoCatalog catalog = new CityGeoCatalog();
    private final List<Room> catalogRooms = new ArrayList<>();
    /** Which rooms are free for (room, check-in): everything unless a test says otherwise. */
    private BiPredicate<Room, LocalDate> free = (room, day) -> true;
    private RoutePlanner planner;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay().toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        planner = new RoutePlanner(rooms, prices, catalog, clock, 20, 0.5, 10);
        when(prices.nightlyPrices(any(Room.class), any(), any())).thenAnswer(call -> {
            Room room = call.getArgument(0);
            long nights = ChronoUnit.DAYS.between((LocalDate) call.getArgument(1), (LocalDate) call.getArgument(2));
            return Collections.nCopies((int) nights, room.getRoomPrice());
        });
        when(rooms.searchRooms(any(RoomSearchCriteria.class))).thenAnswer(call -> {
            RoomSearchCriteria criteria = call.getArgument(0);
            return catalogRooms.stream()
                    .filter(room -> room.getCity().equals(criteria.getCity()))
                    .filter(room -> criteria.getMinMaxAdults() == null || room.getMaxAdults() >= criteria.getMinMaxAdults())
                    .filter(room -> free.test(room, criteria.getCheckInDate()))
                    .toList();
        });
    }

    private Room room(long id, String city, String price, Double rating, PropertyKind kind, int adults, Integer minNights) {
        CityGeoCatalog.CityProfile town = catalog.findProfile(city).orElseThrow();
        Room room = new Room();
        room.setId(id);
        room.setCity(city);
        room.setHotelName(city + " stay " + id);
        room.setRoomPrice(new BigDecimal(price));
        room.setAvgRating(rating);
        room.setPropertyKind(kind);
        room.setRoomType(kind == PropertyKind.HOTEL ? "Deluxe" : "House");
        room.setMaxAdults(adults);
        room.setMaxChildren(2);
        room.setMaxCapacity(adults + 2);
        room.setMinNights(minNights);
        room.setLatitude(town.latitude() + id * 0.001);
        room.setLongitude(town.longitude());
        catalogRooms.add(room);
        return room;
    }

    private static RouteRequest request(BigDecimal budget, RouteRequest.Leg... legs) {
        return new RouteRequest(START, 3, 0, List.of(legs), budget, null);
    }

    @Test
    void plansThreeVariantsWithDatesPricesAndReasons() {
        room(1, "Yerevan", "60.00", 4.5, PropertyKind.HOUSE, 4, 1);
        room(2, "Yerevan", "48.00", 3.0, PropertyKind.HOUSE, 4, 1);
        room(3, "Dilijan", "50.00", 4.8, PropertyKind.HOUSE, 4, 1);
        room(4, "Dilijan", "40.00", 4.0, PropertyKind.HOUSE, 4, 1);
        room(5, "Sevan", "55.00", 4.2, PropertyKind.HOUSE, 4, 1);

        RoutePlan plan = planner.plan(request(null, new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 2),
                new RouteRequest.Leg("Sevan", 1)));

        assertTrue(plan.problems().isEmpty() && plan.missing().isEmpty());
        assertEquals(3, plan.variants().size());
        RoutePlan.Variant best = plan.variants().get(0);
        assertEquals(List.of(START, START.plusDays(2), START.plusDays(4)),
                best.legs().stream().map(RoutePlan.LegChoice::checkIn).toList());
        assertEquals(START.plusDays(5), best.legs().get(2).checkOut());
        assertEquals(best.legs().stream().map(RoutePlan.LegChoice::price).reduce(BigDecimal.ZERO, BigDecimal::add)
                .compareTo(best.totalPrice()), 0);
        assertTrue(best.reasons().contains("best_balance"));
        assertTrue(plan.variants().get(0).cost() <= plan.variants().get(1).cost());
        assertEquals(1L, best.legs().get(0).roomId(), "4.5 for 120 (cost 130) beats 3.0 for 96 (cost 136) with 20 USD per rating point");
    }

    @Test
    void housesWithALongerMinimumStayAndRoomsTooSmallAreLeftOut() {
        room(1, "Yerevan", "30.00", 5.0, PropertyKind.HOUSE, 4, 3);
        room(2, "Yerevan", "90.00", 4.0, PropertyKind.HOUSE, 4, 2);
        room(3, "Yerevan", "20.00", 5.0, PropertyKind.HOTEL, 2, null);
        room(4, "Dilijan", "50.00", 4.0, PropertyKind.HOUSE, 4, 1);

        RoutePlan plan = planner.plan(request(null, new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 1)));
        assertTrue(plan.variants().stream().allMatch(variant -> variant.legs().get(0).roomId() == 2L),
                "the 3-night minimum house and the 2-adult hotel room cannot take this leg");
    }

    @Test
    void aLegWithNoFreeListingNamesNearbyTownsAndWorkingShifts() {
        room(1, "Yerevan", "60.00", 4.5, PropertyKind.HOUSE, 4, 1);
        Room dilijan = room(2, "Dilijan", "50.00", 4.5, PropertyKind.HOUSE, 4, 1);
        room(3, "Ijevan", "40.00", 4.0, PropertyKind.HOUSE, 4, 1);
        LocalDate dilijanCheckIn = START.plusDays(2);
        free = (room, day) -> room != dilijan || !day.equals(dilijanCheckIn);

        RoutePlan plan = planner.plan(request(null, new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 2)));

        assertTrue(plan.variants().isEmpty());
        assertEquals(1, plan.missing().size());
        RoutePlan.MissingLeg missing = plan.missing().get(0);
        assertEquals(2, missing.seq());
        assertEquals("Dilijan", missing.place());
        assertTrue(missing.nearbyTowns().contains("Ijevan"), missing.nearbyTowns().toString());
        assertEquals(List.of(-1, 1), missing.shiftDays(), "a day earlier or later Dilijan is free");
    }

    @Test
    void overBudgetShowsTheBestChainsMarkedAsOverBudget() {
        room(1, "Yerevan", "100.00", 4.5, PropertyKind.HOUSE, 4, 1);
        room(2, "Dilijan", "100.00", 4.5, PropertyKind.HOUSE, 4, 1);

        RoutePlan plan = planner.plan(request(new BigDecimal("150"), new RouteRequest.Leg("Yerevan", 1),
                new RouteRequest.Leg("Dilijan", 1)));
        assertTrue(plan.overBudget());
        assertEquals(1, plan.variants().size());
        assertFalse(plan.variants().get(0).reasons().contains("within_budget"));

        RoutePlan fits = planner.plan(request(new BigDecimal("250"), new RouteRequest.Leg("Yerevan", 1),
                new RouteRequest.Leg("Dilijan", 1)));
        assertFalse(fits.overBudget());
        assertTrue(fits.variants().get(0).reasons().contains("within_budget"));
    }

    @Test
    void unknownTownsAndBadShapesComeBackAsProblems() {
        RoutePlan plan = planner.plan(request(null, new RouteRequest.Leg("Atlantis", 2), new RouteRequest.Leg("Dilijan", 9)));
        assertTrue(plan.problems().contains("leg_1_place_unknown"), plan.problems().toString());
        assertTrue(plan.problems().contains("leg_2_nights_invalid"), plan.problems().toString());
        assertTrue(plan.variants().isEmpty());
    }
}
