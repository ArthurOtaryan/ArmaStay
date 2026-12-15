package com.armastay.trips;

import java.util.Set;

/**
 * A place worth a day of a trip (resources/trips/places.json). Guests sleep in {@code stayTown} — the place itself
 * when it has listings, otherwise the nearest town that has them. {@code reviewed} is false until a person has
 * checked the hand-written description.
 */
public record TripPlace(
        String id,
        TripText name,
        double latitude,
        double longitude,
        String stayTown,
        Set<TripInterest> tags,
        int minNights,
        int maxNights,
        Set<Season> bestSeasons,
        Set<Season> closedSeasons,
        int interest,
        TripText description,
        boolean reviewed
) {

    public boolean openIn(Season season) {
        return !closedSeasons.contains(season);
    }
}
