package com.armastay.service.search;

import java.util.Map;

/** Average review rating per town and for the whole catalog (0 when nobody has written a review). */
public record TownRatings(Map<String, Double> byTown, double country) {

    public double of(String town) {
        return town == null ? country : byTown.getOrDefault(town, country);
    }
}
