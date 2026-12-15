package com.armastay.db;

import com.armastay.dto.Response;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.Itinerary;
import com.armastay.entity.ItineraryLeg;
import com.armastay.entity.ItineraryLegStatus;
import com.armastay.entity.ItineraryStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.BookingRepository;
import com.armastay.repository.ItineraryLegRepository;
import com.armastay.repository.ItineraryRepository;
import com.armastay.routes.RouteBookingSaga;
import com.armastay.routes.RouteRequest;
import com.armastay.service.interfaces.IBookingService;
import com.armastay.service.interfaces.IRouteBookingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.reset;

/** RTE-4 on MySQL with the real BookingService: every leg held or none, compensation, recovery, expiry, races. */
// JUnit does not inherit this condition from MySqlDbTestBase, so each class repeats it.
@EnabledIfEnvironmentVariable(named = "IT_DB_URL", matches = ".+")
class RouteSagaDbTest extends MySqlDbTestBase {

    @SpyBean
    private IBookingService bookingService;

    @Autowired
    private IRouteBookingService routes;

    @Autowired
    private RouteBookingSaga saga;

    @Autowired
    private ItineraryRepository itineraries;

    @Autowired
    private ItineraryLegRepository legs;

    @Autowired
    private BookingRepository bookings;

    @Autowired
    private JdbcTemplate jdbc;

    private static final AtomicInteger DAY = new AtomicInteger();

    @AfterEach
    void resetSpy() {
        reset(bookingService);
    }

    private Room house(String city, double lat, double lon) {
        Room room = listing(city, PropertyKind.HOUSE, "Apartment", "50", lat, lon);
        room.setMinNights(1);
        room.setMaxAdults(4);
        room.setMaxCapacity(6);
        return roomRepository.save(room);
    }

    /** Fresh dates for every route, so tests never meet each other's bookings. */
    private static LocalDate freshStart() {
        return LocalDate.now().plusDays(40 + DAY.getAndAdd(12));
    }

    private static IRouteBookingService.BookRequest route(LocalDate start, Room... stays) {
        List<RouteRequest.Leg> stops = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        for (Room stay : stays) {
            stops.add(new RouteRequest.Leg(stay.getCity(), 2));
            ids.add(stay.getId());
        }
        return new IRouteBookingService.BookRequest(new RouteRequest(start, 2, 0, stops, null, null), ids);
    }

    private List<Booking> routeBookings(Long itineraryId) {
        return bookings.findAll().stream().filter(booking -> itineraryId.equals(booking.getItineraryId())).toList();
    }

    private Long id(Response response) {
        return ((com.armastay.routes.ItineraryView) response.getData()).id();
    }

    @Test
    void allLegsFreeGivesAHoldingRouteWithOneUnpaidBookingPerLeg() {
        User guest = guest("route-ok");
        Room yerevan = house("Yerevan", 40.18, 44.51);
        Room dilijan = house("Dilijan", 40.74, 44.86);
        Room sevan = house("Sevan", 40.55, 44.95);

        Response response = routes.book(guest, route(freshStart(), yerevan, dilijan, sevan));
        assertEquals(200, response.getStatusCode(), response.getMessage());
        Itinerary route = itineraries.findById(id(response)).orElseThrow();
        assertEquals(ItineraryStatus.HOLDING, route.getStatus());
        assertNotNull(route.getHoldExpiresAt());
        assertTrue(route.getHoldExpiresAt().isAfter(LocalDateTime.now().plusMinutes(12)));

        List<Booking> held = routeBookings(route.getId());
        assertEquals(3, held.size());
        assertTrue(held.stream().allMatch(booking -> booking.getStatus() == BookingStatus.PENDING_PAYMENT));
        BigDecimal sum = held.stream().map(Booking::getTotalPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, sum.compareTo(route.getTotalPrice()), "route total = Σ booking totals computed by the server");
        assertTrue(legs.findByItineraryIdOrderBySeqAsc(route.getId()).stream()
                .allMatch(leg -> leg.getStatus() == ItineraryLegStatus.HELD && leg.getBookingId() != null));
    }

    @Test
    void aTakenMiddleLegReleasesTheLegsAlreadyHeld() {
        User guest = guest("route-taken");
        Room yerevan = house("Yerevan", 40.18, 44.51);
        Room dilijan = house("Dilijan", 40.74, 44.86);
        Room sevan = house("Sevan", 40.55, 44.95);
        LocalDate start = freshStart();
        Booking other = new Booking();
        other.setCheckInDate(start.plusDays(2));
        other.setCheckOutDate(start.plusDays(4));
        other.setNumOfAdults(1);
        assertEquals(200, bookingService.saveBooking(dilijan.getId(), guest("someone-else").getId(), other).getStatusCode());

        Response response = routes.book(guest, route(start, yerevan, dilijan, sevan));
        assertEquals(409, response.getStatusCode());
        com.armastay.routes.ItineraryView view = (com.armastay.routes.ItineraryView) response.getData();
        assertEquals("FAILED", view.status());
        assertEquals(2, view.failedLegSeq(), view.failureReason());
        assertTrue(routeBookings(view.id()).stream().noneMatch(booking -> booking.getStatus() != BookingStatus.CANCELLED),
                "no leg of a failed route keeps its dates");
        assertTrue(legs.findByItineraryIdOrderBySeqAsc(view.id()).stream()
                .noneMatch(leg -> leg.getStatus() == ItineraryLegStatus.HELD));
    }

    @Test
    void aSagaThatDiedHalfWayIsCompensatedByRecovery() {
        User guest = guest("route-crash");
        Room first = house("Yerevan", 40.18, 44.51);
        Room second = house("Dilijan", 40.74, 44.86);
        AtomicInteger calls = new AtomicInteger();
        doAnswer(call -> {
            if (calls.incrementAndGet() == 2) {
                throw new Error("process killed between two legs (simulated)");
            }
            return call.callRealMethod();
        }).when(bookingService).saveBooking(anyLong(), anyLong(), any(Booking.class));

        assertThrows(Error.class, () -> routes.book(guest, route(freshStart(), first, second)));
        Itinerary stuck = itineraries.findByGuestIdOrderByCreatedAtDesc(guest.getId()).get(0);
        assertEquals(ItineraryStatus.DRAFT, stuck.getStatus());
        assertEquals(1, routeBookings(stuck.getId()).stream()
                .filter(booking -> booking.getStatus() == BookingStatus.PENDING_PAYMENT).count(), "one leg held before the crash");

        reset(bookingService);
        assertTrue(saga.recover(LocalDateTime.now().plusSeconds(1)) >= 1);
        assertEquals(ItineraryStatus.FAILED, itineraries.findById(stuck.getId()).orElseThrow().getStatus());
        assertTrue(routeBookings(stuck.getId()).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED));
    }

    @Test
    void aHoldThatRunsOutReleasesEveryLeg() {
        User guest = guest("route-expire");
        Response response = routes.book(guest, route(freshStart(), house("Yerevan", 40.18, 44.51), house("Gyumri", 40.79, 43.84)));
        Long routeId = id(response);
        jdbc.update("UPDATE itineraries SET hold_expires_at = ? WHERE id = ?", LocalDateTime.now().minusMinutes(1), routeId);

        assertTrue(routes.expireHolds() >= 1);
        Itinerary route = itineraries.findById(routeId).orElseThrow();
        assertEquals(ItineraryStatus.CANCELLED, route.getStatus());
        assertTrue(routeBookings(routeId).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED));
    }

    @Test
    void twoGuestsRacingForOverlappingRoutesGetAllOrNothing() throws Exception {
        for (int round = 0; round < 10; round++) {
            Room yerevanA = house("Yerevan", 40.18, 44.51);
            Room yerevanB = house("Yerevan", 40.19, 44.52);
            Room sharedDilijan = house("Dilijan", 40.74, 44.86);
            Room sevan = house("Sevan", 40.55, 44.95);
            LocalDate start = freshStart();
            List<IRouteBookingService.BookRequest> requests = List.of(
                    route(start, yerevanA, sharedDilijan, sevan),
                    route(start, yerevanB, sharedDilijan));
            List<User> racers = List.of(guest("racer-a-" + round), guest("racer-b-" + round));

            CountDownLatch go = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            List<Future<Response>> results = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                int who = i;
                results.add(pool.submit(() -> {
                    go.await();
                    return routes.book(racers.get(who), requests.get(who));
                }));
            }
            go.countDown();
            int holding = 0;
            for (Future<Response> result : results) {
                Response response = result.get(60, TimeUnit.SECONDS);
                Long routeId = id(response);
                Itinerary route = itineraries.findById(routeId).orElseThrow();
                List<Booking> held = routeBookings(routeId).stream()
                        .filter(booking -> booking.getStatus() == BookingStatus.PENDING_PAYMENT).toList();
                if (route.getStatus() == ItineraryStatus.HOLDING) {
                    holding++;
                    assertEquals(legs.findByItineraryIdOrderBySeqAsc(routeId).size(), held.size(), "all legs held");
                } else {
                    assertEquals(ItineraryStatus.FAILED, route.getStatus());
                    assertEquals(0, held.size(), "round " + round + ": a failed route holds nothing");
                }
            }
            pool.shutdown();
            assertEquals(1, holding, "round " + round + ": exactly one guest gets the shared Dilijan nights");
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE room_id = ? AND status <> 'CANCELLED'",
                    Integer.class, sharedDilijan.getId()), "no double booking of the shared stay");
        }
    }

    @Test
    void routeLegsMustBeInTheirTownAndOtherGuestsCannotSeeTheRoute() {
        User guest = guest("route-owner");
        Room yerevan = house("Yerevan", 40.18, 44.51);
        Room alsoYerevan = house("Yerevan", 40.18, 44.51);
        Response wrongTown = routes.book(guest, new IRouteBookingService.BookRequest(
                new RouteRequest(freshStart(), 2, 0,
                        List.of(new RouteRequest.Leg("Yerevan", 2), new RouteRequest.Leg("Dilijan", 2)), null, null),
                List.of(yerevan.getId(), alsoYerevan.getId())));
        assertEquals(400, wrongTown.getStatusCode());

        Response ok = routes.book(guest, route(freshStart(), yerevan, house("Dilijan", 40.74, 44.86)));
        assertEquals(404, routes.route(guest("intruder"), id(ok)).getStatusCode());
        assertEquals(200, routes.route(guest, id(ok)).getStatusCode());
    }
    @Test
    void rollbackScene_anotherDemoGuestTakesTheMiddleStopWhileTheRouteIsHeld() {
        com.armastay.routes.RouteDemoTrap trap =
                new com.armastay.routes.RouteDemoTrap(userRepository, bookingService, true);
        Object routeService = org.springframework.test.util.AopTestUtils.getTargetObject(routes);
        saga.setDemoTrap(trap);
        org.springframework.test.util.ReflectionTestUtils.setField(routeService, "demoTrap", trap);
        try {
            User other = userRepository.findByEmail("seed.user02@armastay.local").orElseGet(() -> {
                User demo = guest("seed-user02");
                demo.setEmail("seed.user02@armastay.local");
                return userRepository.save(demo);
            });
            User guest = guest("route-demo");
            // Like DemoRouteSeeder: Dilijan created last, so the middle leg is held last (room_id order).
            Room yerevan = house("Yerevan", 40.18, 44.51);
            Room sevan = house("Sevan", 40.55, 44.95);
            Room dilijan = house("Dilijan", 40.74, 44.86);
            IRouteBookingService.BookRequest plain = route(freshStart(), yerevan, dilijan, sevan);

            Response response = routes.book(guest, new IRouteBookingService.BookRequest(plain.request(), plain.roomIds(), true));

            assertEquals(409, response.getStatusCode());
            com.armastay.routes.ItineraryView view = (com.armastay.routes.ItineraryView) response.getData();
            assertEquals("FAILED", view.status());
            assertEquals(2, view.failedLegSeq(), view.failureReason());
            assertTrue(view.legs().stream().allMatch(leg -> "RELEASED".equals(leg.status())), "the whole route is released");
            assertEquals(java.util.Set.of(yerevan.getId(), sevan.getId()), routeBookings(view.id()).stream()
                    .map(booking -> booking.getRoom().getId()).collect(java.util.stream.Collectors.toSet()),
                    "Yerevan and Sevan were really held before the middle stop was taken");
            assertTrue(routeBookings(view.id()).stream().allMatch(booking -> booking.getStatus() == BookingStatus.CANCELLED),
                    "nothing of the route keeps its dates, nothing to pay");
            assertEquals(2, routeBookings(view.id()).size());
            assertTrue(bookings.findAll().stream().anyMatch(booking -> dilijan.getId().equals(booking.getRoom().getId())
                            && other.getId().equals(booking.getUser().getId()) && booking.getStatus() != BookingStatus.CANCELLED),
                    "the other demo guest really holds the Dilijan house");

            Response again = routes.book(guest, plain);
            assertEquals(409, again.getStatusCode(), "an unarmed booking meets the other guest's real hold");
        } finally {
            saga.setDemoTrap(null);
            org.springframework.test.util.ReflectionTestUtils.setField(routeService, "demoTrap", null);
        }
    }

    @Test
    void theTrapIsOffUnlessTheDemoIsEnabled() {
        com.armastay.routes.RouteDemoTrap off =
                new com.armastay.routes.RouteDemoTrap(userRepository, bookingService, false);
        saga.setDemoTrap(off);
        try {
            off.arm(1L);
            User guest = guest("route-demo-off");
            Room yerevan = house("Yerevan", 40.18, 44.51);
            Room dilijan = house("Dilijan", 40.74, 44.86);
            IRouteBookingService.BookRequest plain = route(freshStart(), yerevan, dilijan);
            Response response = routes.book(guest, new IRouteBookingService.BookRequest(plain.request(), plain.roomIds(), true));
            assertEquals(200, response.getStatusCode(), "switched off, the flag is ignored");
        } finally {
            saga.setDemoTrap(null);
        }
    }
}
