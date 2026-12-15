package com.armastay.ai.intent;

import java.time.LocalDate;
import java.util.Set;

/**
 * What the guest asked for, read from one chat message. Every value is optional.
 * Places are canonical English names, dates are already checked against today.
 *
 * @param marz        a region ("в Сюнике") when the place is a marz rather than a town
 * @param corrections what the extractor changed or dropped, e.g. "past_dates", for the experiment trace
 * @param amenities   amenity codes the guest wants (AMN-5), from the shared AmenityCatalog; never null
 * @param confirmedAspects aspects guests must have confirmed (CON-2); never null
 * @param fairPriceOnly    "не переплатить": GREEN listings only
 * @param eventProtection  "с защитой": listings with event protection only
 */
public record SearchIntent(
        String language,
        String city,
        String nearPlace,
        String marz,
        String eventQuery,
        LocalDate checkIn,
        LocalDate checkOut,
        Integer adults,
        Integer children,
        Integer apartmentRooms,
        String propertyKind,
        String roomType,
        Double maxPrice,
        Double minRating,
        String sortBy,
        boolean moreResults,
        boolean countQuestion,
        Set<String> corrections,
        java.util.List<String> amenities,
        java.util.List<com.armastay.honesty.HonestyAspect> confirmedAspects,
        boolean fairPriceOnly,
        boolean eventProtection
) {

    public SearchIntent {
        amenities = amenities == null ? java.util.List.of() : java.util.List.copyOf(amenities);
        confirmedAspects = confirmedAspects == null ? java.util.List.of() : java.util.List.copyOf(confirmedAspects);
    }

    /** Without the checks of CON-2. */
    public SearchIntent(String language, String city, String nearPlace, String marz, String eventQuery,
                        LocalDate checkIn, LocalDate checkOut, Integer adults, Integer children, Integer apartmentRooms,
                        String propertyKind, String roomType, Double maxPrice, Double minRating, String sortBy,
                        boolean moreResults, boolean countQuestion, Set<String> corrections, java.util.List<String> amenities) {
        this(language, city, nearPlace, marz, eventQuery, checkIn, checkOut, adults, children, apartmentRooms,
                propertyKind, roomType, maxPrice, minRating, sortBy, moreResults, countQuestion, corrections, amenities,
                java.util.List.of(), false, false);
    }

    /** Without amenities (callers written before AMN-5). */
    public SearchIntent(String language, String city, String nearPlace, String marz, String eventQuery,
                        LocalDate checkIn, LocalDate checkOut, Integer adults, Integer children, Integer apartmentRooms,
                        String propertyKind, String roomType, Double maxPrice, Double minRating, String sortBy,
                        boolean moreResults, boolean countQuestion, Set<String> corrections) {
        this(language, city, nearPlace, marz, eventQuery, checkIn, checkOut, adults, children, apartmentRooms,
                propertyKind, roomType, maxPrice, minRating, sortBy, moreResults, countQuestion, corrections, java.util.List.of());
    }

    /** True when the message holds at least one search filter, i.e. it is worth running a search. */
    public boolean hasSearchFilters() {
        return city != null || nearPlace != null || marz != null || eventQuery != null
                || checkIn != null || apartmentRooms != null || propertyKind != null
                || roomType != null || maxPrice != null || minRating != null || !amenities.isEmpty()
                || !confirmedAspects.isEmpty() || fairPriceOnly || eventProtection;
    }
}
