package com.armastay.trips;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TripPlaceCatalogTest {

    private final TripPlaceCatalog catalog = TripPlaceCatalog.shared();

    @Test
    void hasTwentyFiveToThirtyCheckedPlaces() {
        assertThat(catalog.places()).hasSizeBetween(25, 30);
        assertThat(catalog.places()).allSatisfy(place -> {
            assertThat(place.name().hy()).isNotBlank();
            assertThat(place.description().ru()).isNotBlank();
            assertThat(place.minNights()).isBetween(1, place.maxNights());
            assertThat(place.interest()).isBetween(1, 5);
            assertThat(place.reviewed()).as("descriptions wait for a person").isFalse();
        });
        assertThat(catalog.find("tatev")).get().extracting(TripPlace::stayTown).isEqualTo("Goris");
        assertThat(catalog.find("TATEV")).isPresent();
    }

    @Test
    void everyStayTownHasListingsInTheSeedCatalog() throws Exception {
        Set<String> withListings = new HashSet<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("seed/catalog.json")) {
            JsonNode root = new ObjectMapper().readTree(in);
            for (JsonNode listing : root.path("listings")) {
                withListings.add(listing.path("city").asText());
            }
        }
        assertThat(withListings).containsAll(catalog.stayTowns());
    }

    @Test
    void everyInterestIsCoveredAndWinterClosesTheHighMountains() {
        Set<TripInterest> covered = new HashSet<>();
        catalog.places().forEach(place -> covered.addAll(place.tags()));
        assertThat(covered).containsExactlyInAnyOrder(TripInterest.values());
        assertThat(catalog.find("amberd_aragats").orElseThrow().openIn(Season.WINTER)).isFalse();
        assertThat(catalog.find("amberd_aragats").orElseThrow().openIn(Season.SUMMER)).isTrue();
        assertThat(catalog.placesIn("Dilijan")).extracting(TripPlace::id).contains("haghartsin", "goshavank");
    }

    @Test
    void seasonsFollowTheCalendar() {
        assertThat(Season.of(java.time.LocalDate.of(2027, 1, 10))).isEqualTo(Season.WINTER);
        assertThat(Season.of(java.time.LocalDate.of(2027, 6, 5))).isEqualTo(Season.SUMMER);
        assertThat(Season.of(java.time.LocalDate.of(2027, 12, 1))).isEqualTo(Season.WINTER);
        assertThat(Season.of(java.time.LocalDate.of(2027, 10, 1))).isEqualTo(Season.AUTUMN);
    }
}
