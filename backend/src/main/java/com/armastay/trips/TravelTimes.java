package com.armastay.trips;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;

/**
 * Driving time between two towns, hours. The default is an estimate: straight-line km × a winding factor ÷ an average
 * speed on Armenian roads (trips.road-factor, trips.avg-speed-kmh). {@link OsrmTravelTimes} replaces it with real
 * road times when an OSRM server is configured.
 */
public interface TravelTimes {

    double hours(String fromTown, String toTown);

    /** Straight-line distance between two catalog towns, km (0 for the same town). */
    static double km(CityGeoCatalog towns, String from, String to) {
        if (from.equals(to)) {
            return 0;
        }
        CityGeoCatalog.CityProfile a = towns.findProfile(from).orElseThrow(() -> new IllegalArgumentException(from));
        CityGeoCatalog.CityProfile b = towns.findProfile(to).orElseThrow(() -> new IllegalArgumentException(to));
        return GeoDistance.km(a.latitude(), a.longitude(), b.latitude(), b.longitude());
    }

    /**
     * Yerevan → Dilijan: 69 km straight, × 1.35 = 93 km (the road is about 100 km), ÷ 55 km/h = 1.7 h (about 1 h 45 min
     * in practice). Yerevan → Goris: 173 km straight, 234 km, 4.3 h (the road is about 240 km, 4 h).
     */
    static TravelTimes estimate(CityGeoCatalog towns, double roadFactor, double averageSpeedKmh) {
        return (from, to) -> km(towns, from, to) * roadFactor / averageSpeedKmh;
    }
}
