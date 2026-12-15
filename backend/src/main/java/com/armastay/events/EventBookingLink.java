package com.armastay.events;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;
import com.armastay.entity.Booking;
import com.armastay.entity.Event;
import com.armastay.entity.Room;
import com.armastay.exception.OurException;
import com.armastay.repository.EventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Links a booking to the event the guest travels for (EVP-2). The link is accepted only when it makes sense: the event
 * is approved (or rescheduled) and not over, its venue is within events.protection.radius-km of the listing, and the
 * stay touches the event days (one day before or after counts: guests arrive the evening before or leave the next day).
 * The booking also gets a snapshot of the listing's event protection flag at this moment.
 */
@Component
public class EventBookingLink {

    private final EventRepository eventRepository;
    private final CityGeoCatalog cityGeoCatalog;
    private final Clock clock;
    private final double radiusKm;

    public EventBookingLink(EventRepository eventRepository, CityGeoCatalog cityGeoCatalog, Clock clock,
                            @Value("${events.protection.radius-km:30}") double radiusKm) {
        this.eventRepository = eventRepository;
        this.cityGeoCatalog = cityGeoCatalog;
        this.clock = clock;
        this.radiusKm = radiusKm;
    }

    /**
     * Sets linkedEventId and eventProtected on the booking. No event id: no link, no protection.
     *
     * @throws OurException 404 for an unknown event, 400 when it cannot be linked to this stay
     */
    public void apply(Booking booking, Room room, Long eventId) {
        if (eventId == null) {
            booking.setLinkedEventId(null);
            booking.setEventProtected(false);
            return;
        }
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new OurException("The event for this booking was not found"));
        if (event.getStatus() == null || !event.getStatus().isActive()) {
            throw new OurException("Only an approved upcoming event can be linked to a booking", 400);
        }
        if (event.getEndsOn().isBefore(LocalDate.now(clock))) {
            throw new OurException("This event is already over", 400);
        }
        Optional<double[]> venue = venue(event);
        Optional<double[]> place = place(room);
        if (venue.isEmpty() || place.isEmpty()
                || GeoDistance.km(venue.get()[0], venue.get()[1], place.get()[0], place.get()[1]) > radiusKm) {
            throw new OurException("This stay is more than " + Math.round(radiusKm) + " km from the event venue", 400);
        }
        if (!touchesEventDays(booking.getCheckInDate(), booking.getCheckOutDate(), event)) {
            throw new OurException("The stay dates do not match the event dates (one day before or after is fine)", 400);
        }
        booking.setLinkedEventId(event.getId());
        booking.setEventProtected(room.isEventProtection());
    }

    /** Events that could be linked to this stay (for the booking form: pick one, prefilled from the search or chat). */
    public java.util.List<Event> candidates(Room room, LocalDate checkIn, LocalDate checkOut) {
        Optional<double[]> place = place(room);
        if (place.isEmpty() || checkIn == null || checkOut == null || !checkOut.isAfter(checkIn)) {
            return java.util.List.of();
        }
        return eventRepository.findActiveFrom(LocalDate.now(clock)).stream()
                .filter(event -> touchesEventDays(checkIn, checkOut, event))
                .filter(event -> venue(event)
                        .map(v -> GeoDistance.km(v[0], v[1], place.get()[0], place.get()[1]) <= radiusKm).orElse(false))
                .toList();
    }

    /** Nights [checkIn, checkOut) meet the event days widened by one day on each side. */
    static boolean touchesEventDays(LocalDate checkIn, LocalDate checkOut, Event event) {
        if (checkIn == null || checkOut == null) {
            return false;
        }
        LocalDate firstNight = checkIn;
        LocalDate lastNight = checkOut.minusDays(1);
        return !firstNight.isAfter(event.getEndsOn().plusDays(1)) && !lastNight.isBefore(event.getStartsOn().minusDays(1));
    }

    private Optional<double[]> venue(Event event) {
        if (event.getLatitude() != null && event.getLongitude() != null) {
            return Optional.of(new double[]{event.getLatitude(), event.getLongitude()});
        }
        return cityGeoCatalog.findCenter(event.getCity()).map(center -> new double[]{center.latitude(), center.longitude()});
    }

    private Optional<double[]> place(Room room) {
        if (room.getLatitude() != null && room.getLongitude() != null) {
            return Optional.of(new double[]{room.getLatitude(), room.getLongitude()});
        }
        return room.getCity() == null ? Optional.empty()
                : cityGeoCatalog.findCenter(room.getCity()).map(center -> new double[]{center.latitude(), center.longitude()});
    }
}
