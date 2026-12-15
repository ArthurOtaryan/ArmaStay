package com.armastay.config.seed;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.ai.support.GeoDistance;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.trips.TripPlaceCatalog;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class DemoTripSeederTest {

    @Test
    void everyTownOfTheTripSuggestionsGetsAOneNightStayForTwo() {
        Set<String> covered = new HashSet<>();
        Stream.concat(DemoRouteSeeder.HOUSES.stream(), DemoTripSeeder.HOUSES.stream()).forEach(house -> covered.add(house.city()));
        assertThat(covered).containsAll(TripPlaceCatalog.shared().stayTowns());
        assertThat(DemoTripSeeder.NAMES).hasSize(DemoTripSeeder.HOUSES.size()).doesNotContainAnyElementsOf(DemoRouteSeeder.NAMES);
        CityGeoCatalog towns = new CityGeoCatalog();
        for (DemoRouteSeeder.DemoHouse house : DemoTripSeeder.HOUSES) {
            CityGeoCatalog.CityProfile town = towns.findProfile(house.city()).orElseThrow();
            assertThat(GeoDistance.km(house.latitude(), house.longitude(), town.latitude(), town.longitude()))
                    .as(house.name()).isLessThan(5);
            Room room = DemoRouteSeeder.toRoom(house, new User(), null);
            assertThat(room.getMinNights()).isEqualTo(Integer.valueOf(1));
            assertThat(room.getMaxAdults()).isGreaterThanOrEqualTo(2);
            assertThat(room.isDemo()).isTrue();
        }
    }
}
