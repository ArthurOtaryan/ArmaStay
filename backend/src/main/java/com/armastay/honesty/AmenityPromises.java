package com.armastay.honesty;

import com.armastay.amenities.AmenityCatalog;
import com.armastay.entity.RoomAmenity;
import com.armastay.repository.RoomAmenityRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ticked amenities as promises of the host (AMN-6). A tick is a promise by itself: no model reads it out of the
 * text. One promise per honesty aspect, in catalog order ("Air conditioning, heating" → HEATING_COOLING); amenities
 * without an aspect (tonir, fire extinguisher) are not checked. Off with honesty.amenity-promises=false.
 */
@Component
public class AmenityPromises {

    public static final String SOURCE = "AMENITY";

    private final RoomAmenityRepository amenityRepository;
    private final AmenityCatalog catalog;
    private final boolean enabled;

    public AmenityPromises(RoomAmenityRepository amenityRepository, AmenityCatalog catalog,
                           @Value("${honesty.amenity-promises:true}") boolean enabled) {
        this.amenityRepository = amenityRepository;
        this.catalog = catalog;
        this.enabled = enabled;
    }

    /** The promises of one listing, read from its ticks; empty when the feature is off. */
    public List<HonestyAggregator.Claim> claims(Long roomId) {
        if (!enabled || roomId == null) {
            return List.of();
        }
        Set<String> ticked = amenityRepository.findByRoomId(roomId).stream().map(RoomAmenity::getCode).collect(Collectors.toSet());
        return claims(catalog, ticked);
    }

    /** Pure mapping, for tests: ticked codes → one claim per aspect, amenities of that aspect in catalog order. */
    static List<HonestyAggregator.Claim> claims(AmenityCatalog catalog, Set<String> ticked) {
        Map<HonestyAspect, List<AmenityCatalog.Amenity>> byAspect = new EnumMap<>(HonestyAspect.class);
        for (AmenityCatalog.Amenity amenity : catalog.all()) {
            if (amenity.aspect() != null && ticked.contains(amenity.code())) {
                byAspect.computeIfAbsent(amenity.aspect(), key -> new ArrayList<>()).add(amenity);
            }
        }
        List<HonestyAggregator.Claim> claims = new ArrayList<>();
        byAspect.forEach((aspect, amenities) -> {
            String names = amenities.stream().map(amenity -> amenity.label("en")).collect(Collectors.joining(", "));
            claims.add(new HonestyAggregator.Claim(aspect, "Ticked amenity: " + names, names, SOURCE,
                    amenities.stream().map(AmenityCatalog.Amenity::code).toList()));
        });
        return claims;
    }

    /** "Кондиционер, Отопление" for the views; falls back to the stored English text. */
    public static String labels(AmenityCatalog catalog, List<String> codes, String fallback, String lang) {
        if (codes == null || codes.isEmpty()) {
            return fallback;
        }
        return codes.stream()
                .map(code -> catalog.find(code).map(amenity -> amenity.label(lang)).orElse(code))
                .collect(Collectors.joining(", "));
    }
}
