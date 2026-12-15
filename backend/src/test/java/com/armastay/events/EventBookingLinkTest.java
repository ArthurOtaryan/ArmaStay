package com.armastay.events;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.entity.Booking;
import com.armastay.entity.Event;
import com.armastay.entity.EventStatus;
import com.armastay.entity.Room;
import com.armastay.exception.OurException;
import com.armastay.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** EVP-2: when a booking may be linked to an event, and the protection snapshot. */
class EventBookingLinkTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);
    private static final ZoneId ZONE = ZoneId.of("Asia/Yerevan");
    // Event on 10-11 Dec at the Yerevan Opera; listings in Yerevan centre (~1 km) and in Gyumri (~90 km).
    private static final LocalDate START = LocalDate.of(2026, 12, 10);
    private static final LocalDate END = LocalDate.of(2026, 12, 11);

    private EventRepository repository;
    private EventBookingLink link;
    private Event event;
    private Room near;
    private Room far;

    @BeforeEach
    void setUp() {
        repository = mock(EventRepository.class);
        link = new EventBookingLink(repository, new CityGeoCatalog(), Clock.fixed(TODAY.atStartOfDay(ZONE).toInstant(), ZONE), 30);
        event = new Event();
        event.setId(7L);
        event.setTitle("Opera Gala");
        event.setStartsOn(START);
        event.setEndsOn(END);
        event.setCity("Yerevan");
        event.setLatitude(40.1860);
        event.setLongitude(44.5160);
        event.setStatus(EventStatus.APPROVED);
        when(repository.findById(7L)).thenReturn(Optional.of(event));
        near = room(40.1811, 44.5136, true);
        far = room(40.7894, 43.8475, true);
    }

    private static Room room(double lat, double lon, boolean protection) {
        Room room = new Room();
        room.setId(1L);
        room.setLatitude(lat);
        room.setLongitude(lon);
        room.setEventProtection(protection);
        return room;
    }

    private static Booking stay(LocalDate in, LocalDate out) {
        Booking booking = new Booking();
        booking.setCheckInDate(in);
        booking.setCheckOutDate(out);
        return booking;
    }

    @Test
    void aMatchingStayIsLinkedWithTheListingsProtectionFlagAtThatMoment() {
        Booking booking = stay(START, END.plusDays(1));
        link.apply(booking, near, 7L);
        assertEquals(7L, booking.getLinkedEventId());
        assertTrue(booking.isEventProtected());

        Booking unprotected = stay(START, END.plusDays(1));
        link.apply(unprotected, room(40.1811, 44.5136, false), 7L);
        assertEquals(7L, unprotected.getLinkedEventId());
        assertFalse(unprotected.isEventProtected(), "snapshot of a listing without protection");

        Booking none = stay(START, END);
        none.setLinkedEventId(99L);
        none.setEventProtected(true);
        link.apply(none, near, null);
        assertNull(none.getLinkedEventId());
        assertFalse(none.isEventProtected(), "no event: no protection");
    }

    @Test
    void oneDayBeforeOrAfterTheEventCountsTwoDaysDoNot() {
        assertTrue(EventBookingLink.touchesEventDays(START.minusDays(1), START, event), "arrive the evening before, leave on the day");
        assertTrue(EventBookingLink.touchesEventDays(END.plusDays(1), END.plusDays(3), event), "arrive the day after");
        assertFalse(EventBookingLink.touchesEventDays(START.minusDays(5), START.minusDays(1), event), "last night two days before");
        assertFalse(EventBookingLink.touchesEventDays(END.plusDays(2), END.plusDays(4), event), "first night two days after");
    }

    @Test
    void refusedWhenTheEventDoesNotFitTheStay() {
        assertThrows(OurException.class, () -> link.apply(stay(START, END), near, 99L), "unknown event");
        assertThrows(OurException.class, () -> link.apply(stay(START, END), far, 7L), "venue 90 km away");
        assertThrows(OurException.class, () -> link.apply(stay(START.plusDays(10), START.plusDays(12)), near, 7L), "other dates");

        event.setStatus(EventStatus.CANCELLED);
        assertThrows(OurException.class, () -> link.apply(stay(START, END), near, 7L), "cancelled");
        event.setStatus(EventStatus.PENDING_REVIEW);
        assertThrows(OurException.class, () -> link.apply(stay(START, END), near, 7L), "not approved yet");

        event.setStatus(EventStatus.RESCHEDULED);
        Booking moved = stay(START, END);
        link.apply(moved, near, 7L);
        assertEquals(7L, moved.getLinkedEventId(), "a rescheduled event is still active");

        event.setStatus(EventStatus.APPROVED);
        event.setStartsOn(TODAY.minusDays(3));
        event.setEndsOn(TODAY.minusDays(2));
        assertThrows(OurException.class, () -> link.apply(stay(TODAY.minusDays(3), TODAY.minusDays(2)), near, 7L), "over");
    }

    @Test
    void anEventWithoutVenueCoordinatesUsesItsCityCentre() {
        event.setLatitude(null);
        event.setLongitude(null);
        Booking booking = stay(START, END);
        link.apply(booking, near, 7L);
        assertEquals(7L, booking.getLinkedEventId());
    }

    @Test
    void candidatesAreTheEventsNearbyOnThoseDates() {
        Event elsewhere = new Event();
        elsewhere.setId(8L);
        elsewhere.setStartsOn(START);
        elsewhere.setEndsOn(END);
        elsewhere.setCity("Gyumri");
        elsewhere.setLatitude(40.7894);
        elsewhere.setLongitude(43.8475);
        elsewhere.setStatus(EventStatus.APPROVED);
        when(repository.findActiveFrom(any())).thenReturn(List.of(event, elsewhere));

        assertEquals(List.of(7L), link.candidates(near, START, END).stream().map(Event::getId).toList());
        assertTrue(link.candidates(near, START.plusDays(20), START.plusDays(22)).isEmpty());
        assertTrue(link.candidates(near, START, START).isEmpty(), "no nights");
    }
}
