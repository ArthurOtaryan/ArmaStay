package com.armastay.trips;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.repository.EventRepository;
import com.armastay.repository.RoomRepository;
import com.armastay.routes.RoutePlan;
import com.armastay.routes.RoutePlanner;
import com.armastay.routes.RouteRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TripSuggestionServiceTest {

    private static final LocalDate START = LocalDate.of(2027, 6, 5);
    private final RoutePlanner planner = mock(RoutePlanner.class);
    private final RoomRepository rooms = mock(RoomRepository.class);
    private final EventRepository events = mock(EventRepository.class);
    private final TripSuggestionService service = new TripSuggestionService(TripPlaceCatalog.shared(), planner, rooms,
            events, new CityGeoCatalog(), TripParsingTest.CLOCK, 1.35, 55, 0.6, 0.1, 14, "");
    private Set<String> fullTowns = Set.of();

    private TripRequest request(BigDecimal budget) {
        return new TripRequest(START, 10, 2, 0, EnumSet.of(TripInterest.NATURE, TripInterest.MONASTERY), null, null,
                budget, null, null, "RU");
    }

    /** The planner of task 06, faked: 100 USD a night everywhere, nothing free in {@link #fullTowns}. */
    private void plannerAt100PerNight() {
        when(rooms.findDistinctCities()).thenReturn(TripPlaceCatalog.shared().stayTowns());
        when(planner.plan(any())).thenAnswer(call -> {
            RouteRequest route = call.getArgument(0);
            List<RoutePlan.LegChoice> legs = new ArrayList<>();
            List<RoutePlan.MissingLeg> missing = new ArrayList<>();
            LocalDate day = route.startDate();
            BigDecimal total = BigDecimal.ZERO;
            for (int i = 0; i < route.legs().size(); i++) {
                RouteRequest.Leg leg = route.legs().get(i);
                BigDecimal price = BigDecimal.valueOf(100L * leg.nights());
                if (fullTowns.contains(leg.place())) {
                    missing.add(new RoutePlan.MissingLeg(i + 1, leg.place(), day, day.plusDays(leg.nights()), List.of(), List.of()));
                }
                legs.add(new RoutePlan.LegChoice(i + 1, leg.place(), day, day.plusDays(leg.nights()), leg.nights(), 10L + i,
                        "Stay " + leg.place(), "HOTEL", "Double", null, 40, 44, price, 4.5, 3L, null));
                total = total.add(price);
                day = day.plusDays(leg.nights());
            }
            if (!missing.isEmpty()) {
                return new RoutePlan(List.of(), List.of(), missing, false, null);
            }
            boolean over = route.budgetTotalMax() != null && total.compareTo(route.budgetTotalMax()) > 0;
            return new RoutePlan(List.of(new RoutePlan.Variant(1, legs, total, 4.5, 0, 0, List.of())), List.of(), List.of(), over, null);
        });
    }

    @Test
    void variantsBecomeRoutesOfTaskSixWithThePriceAndAMapLinkThatClosesTheLoop() {
        plannerAt100PerNight();
        when(events.findActiveFrom(any())).thenReturn(List.of());
        TripSuggestionService.TripAnswer answer = service.suggest(request(new BigDecimal("1200")));
        assertThat(answer.problems()).isEmpty();
        assertThat(answer.variants()).hasSizeBetween(2, 3);
        TripSuggestionService.Variant best = answer.variants().get(0);
        assertThat(best.price()).isEqualByComparingTo("1000");
        assertThat(best.overBudget()).isFalse();
        assertThat(best.shorter()).isNull();
        assertThat(best.stops()).allSatisfy(stop -> {
            assertThat(stop.roomId()).isNotNull();
            assertThat(stop.places()).isNotEmpty();
        });
        assertThat(best.stops().get(0).checkIn()).isEqualTo(START);
        assertThat(best.stops().get(best.stops().size() - 1).checkOut()).isEqualTo(START.plusDays(10));
        assertThat(best.routeLink()).startsWith("/route?start=2027-06-05&adults=2&legs=").contains("&budget=1200")
                .endsWith("&from=Yerevan&to=Yerevan");
    }

    @Test
    void overBudgetIsSaidPlainlyWithTheSameTripMinusOneOrTwoStops() {
        plannerAt100PerNight();
        when(events.findActiveFrom(any())).thenReturn(List.of());
        TripSuggestionService.TripAnswer answer = service.suggest(request(new BigDecimal("850")));
        TripSuggestionService.Variant first = answer.variants().get(0);
        assertThat(first.overBudget()).isTrue();
        assertThat(first.price()).isEqualByComparingTo("1000");
        TripSuggestionService.Shorter shorter = first.shorter();
        assertThat(shorter).isNotNull();
        assertThat(shorter.droppedTowns()).hasSizeBetween(1, 2);
        assertThat(shorter.price()).isLessThanOrEqualTo(new BigDecimal("850"));
        assertThat(shorter.nights()).isLessThan(10);
        assertThat(shorter.towns()).hasSize(first.stops().size() - shorter.droppedTowns().size());
        assertThat(shorter.routeLink()).contains("&budget=850");
    }

    @Test
    void aStopWithNothingFreeIsNamedAndHasNoPrice() {
        fullTowns = Set.of("Dilijan");
        plannerAt100PerNight();
        when(events.findActiveFrom(any())).thenReturn(List.of());
        TripSuggestionService.TripAnswer answer = service.suggest(request(null));
        TripSuggestionService.Variant withDilijan = answer.variants().stream()
                .filter(variant -> variant.stops().stream().anyMatch(stop -> stop.town().equals("Dilijan")))
                .findFirst().orElseThrow();
        assertThat(withDilijan.price()).isNull();
        assertThat(withDilijan.noLodging()).containsExactly("Dilijan");
        assertThat(answer.variants().get(answer.variants().size() - 1).price()).as("unbookable ones go last").isNull();
    }

    @Test
    void approvedEventsOnTheWayAndOnTheDatesAreAttached() {
        plannerAt100PerNight();
        TripSuggestionService.TripAnswer probe;
        when(events.findActiveFrom(any())).thenReturn(List.of());
        probe = service.suggest(request(null));
        TripSuggestionService.StopView yerevan = probe.variants().get(0).stops().stream()
                .filter(stop -> stop.town().equals("Yerevan")).findFirst().orElseThrow();
        // At Garni, 30 km from Yerevan, during the Yerevan nights; one in Gyumri (not on the trip); one after the trip.
        Event garni = event(1, "Garni Midsummer Music Evening", "Garni", yerevan.checkIn(), EventStatus.APPROVED);
        Event gyumri = event(2, "Gyumri Craft Festival", "Gyumri", START.plusDays(3), EventStatus.APPROVED);
        Event later = event(3, "Yerevan Jazz", "Yerevan", START.plusDays(30), EventStatus.APPROVED);
        Event pending = event(4, "Pending one", "Yerevan", yerevan.checkIn(), EventStatus.PENDING_REVIEW);
        when(events.findActiveFrom(any())).thenReturn(List.of(garni, gyumri, later, pending));
        TripSuggestionService.TripAnswer answer = service.suggest(request(null));
        List<TripSuggestionService.EventView> found = answer.variants().get(0).stops().stream()
                .flatMap(stop -> stop.events().stream()).toList();
        assertThat(found).extracting(TripSuggestionService.EventView::id).containsExactly(1L);
    }

    @Test
    void problemsComeBackAsCodes() {
        TripSuggestionService.TripAnswer answer = service.suggest(new TripRequest(null, 10, 2, 0, Set.of(), null, null,
                null, "Atlantis", null, "EN"));
        assertThat(answer.problems()).contains("start_date_missing", "town_unknown");
        assertThat(answer.variants()).isEmpty();
    }

    private static Event event(long id, String title, String city, LocalDate day, EventStatus status) {
        Event event = new Event();
        event.setId(id);
        event.setTitle(title);
        event.setCity(city);
        event.setStartsOn(day);
        event.setEndsOn(day);
        event.setStatus(status);
        return event;
    }
}
