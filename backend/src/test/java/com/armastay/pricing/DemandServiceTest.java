package com.armastay.pricing;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.Response;
import com.armastay.entity.AudienceScope;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.entity.Room;
import com.armastay.repository.EventRepository;
import com.armastay.repository.RoomRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DemandServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    // Demirchyan complex and a point about 1 km away
    private static final double VENUE_LAT = 40.1881503;
    private static final double VENUE_LON = 44.4833297;
    private static final double ROOM_LAT = 40.1792;
    private static final double ROOM_LON = 44.4991;

    private final List<Event> approved = new ArrayList<>();
    private RoomRepository rooms;
    private DemandService service;
    private final EventImpact impact = new EventImpact(new EventImpactProperties());

    static Event event(String title, LocalDate day, int popularity, AudienceScope scope, Integer attendance, double lat, double lon) {
        Event event = new Event();
        event.setId((long) title.hashCode());
        event.setTitle(title);
        event.setStartsOn(day);
        event.setEndsOn(day);
        event.setCity("Yerevan");
        event.setPopularity(popularity);
        event.setAudienceScope(scope);
        event.setExpectedAttendance(attendance);
        event.setLatitude(lat);
        event.setLongitude(lon);
        event.setStatus(EventStatus.APPROVED);
        return event;
    }

    @BeforeEach
    void setUp() {
        EventRepository events = mock(EventRepository.class);
        when(events.findActiveFrom(any()))
                .thenAnswer(invocation -> approved);
        rooms = mock(RoomRepository.class);
        service = new DemandService(events, rooms, new CityGeoCatalog(), impact,
                Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE));
    }

    @Test
    void impactFollowsTheFormula() {
        Event arena = event("Arena", TODAY.plusDays(10), 4, AudienceScope.NATIONAL, 8008, VENUE_LAT, VENUE_LON);

        // 0.8 (popularity 4) × 0.8 (national) × 1.0 (2000–10000 people) × (1 − 15/30)
        assertEquals(0.32, impact.impact(arena, 15), 1e-9);
        assertEquals(0.64, impact.impact(arena, 0), 1e-9);
        assertEquals(0.0, impact.impact(arena, 30), 1e-9, "at the radius the effect is gone");
        assertEquals(0.0, impact.impact(arena, 80), 1e-9);
        assertEquals(0.0, impact.impact(arena, Double.NaN), 1e-9, "no coordinates, no effect");
        assertEquals(1.2, impact.sizeWeight(54208));
        assertEquals(1.0, impact.sizeWeight(null));
    }

    @Test
    void noEventsOrAFarEventMeansNoSignal() {
        assertEquals(DemandService.Level.NONE, service.demandFor(ROOM_LAT, ROOM_LON, TODAY.plusDays(10)).level());

        approved.add(event("Gyumri fest", TODAY.plusDays(10), 5, AudienceScope.INTERNATIONAL, null, 40.79, 43.85));
        DemandService.DemandSignal far = service.demandFor(ROOM_LAT, ROOM_LON, TODAY.plusDays(10));

        assertEquals(DemandService.Level.NONE, far.level());
        assertTrue(far.events().isEmpty());
    }

    @Test
    void nearbyBigEventRaisesDemandFromTheEveningBeforeAndOffersCalmerDates() {
        LocalDate show = TODAY.plusDays(10);
        approved.add(event("Arena", show, 5, AudienceScope.INTERNATIONAL, 8008, VENUE_LAT, VENUE_LON));

        assertEquals(DemandService.Level.HIGH, service.demandFor(ROOM_LAT, ROOM_LON, show).level());
        assertEquals(DemandService.Level.HIGH, service.demandFor(ROOM_LAT, ROOM_LON, show.minusDays(1)).level(), "arrivals the day before");
        assertEquals(DemandService.Level.NONE, service.demandFor(ROOM_LAT, ROOM_LON, show.plusDays(1)).level());

        DemandService.StayDemand stay = service.stayDemand(ROOM_LAT, ROOM_LON, show.minusDays(1), show.plusDays(1));

        assertEquals(DemandService.Level.HIGH, stay.level());
        assertEquals(2, stay.nights().size());
        assertEquals("Arena", stay.nights().get(0).events().get(0).title());
        assertTrue(stay.nights().get(0).events().get(0).distanceKm() < 3);
        assertEquals(3, stay.calmerDates().size());
        assertTrue(stay.calmerDates().get(0).score() == 0.0);
        assertTrue(stay.calmerDates().stream().allMatch(c -> c.checkOut().equals(c.checkIn().plusDays(2))), "same length of stay");
    }

    @Test
    void severalSmallEventsAddUpButOneClubNightStaysQuiet() {
        LocalDate day = TODAY.plusDays(5);
        approved.add(event("Club", day, 1, AudienceScope.LOCAL, 200, VENUE_LAT, VENUE_LON));
        assertEquals(DemandService.Level.NONE, service.demandFor(VENUE_LAT, VENUE_LON, day).level());

        approved.add(event("Fest A", day, 3, AudienceScope.NATIONAL, null, VENUE_LAT, VENUE_LON));
        approved.add(event("Fest B", day, 3, AudienceScope.NATIONAL, null, VENUE_LAT, VENUE_LON));
        DemandService.DemandSignal signal = service.demandFor(VENUE_LAT, VENUE_LON, day);

        assertEquals(DemandService.Level.HIGH, signal.level(), "0.4 + 0.4 + a little");
        assertEquals(3, signal.events().size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void endpointChecksDatesAndUsesTheCityCentreWhenTheRoomHasNoCoordinates() {
        Room room = new Room();
        room.setCity("Yerevan");
        when(rooms.findById(5L)).thenReturn(Optional.of(room));
        approved.add(event("Arena", TODAY.plusDays(10), 5, AudienceScope.INTERNATIONAL, 8008, VENUE_LAT, VENUE_LON));

        Response ok = service.roomDemand(5L, TODAY.plusDays(9), TODAY.plusDays(12));
        assertEquals(200, ok.getStatusCode());
        assertEquals("HIGH", ((Map<String, Object>) ok.getData()).get("level"));

        assertEquals(400, service.roomDemand(5L, TODAY.minusDays(1), TODAY.plusDays(1)).getStatusCode());
        assertEquals(400, service.roomDemand(5L, TODAY.plusDays(3), TODAY.plusDays(3)).getStatusCode());
        assertEquals(404, service.roomDemand(6L, TODAY.plusDays(3), TODAY.plusDays(4)).getStatusCode());
    }
}
