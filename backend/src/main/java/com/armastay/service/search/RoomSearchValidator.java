package com.armastay.service.search;

import com.armastay.ai.support.CityAliasResolver;
import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RoomSearchSortBy;
import com.armastay.entity.Event;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.StayTag;
import com.armastay.events.EventFinder;
import com.armastay.exception.OurException;
import com.armastay.repository.RoomRepository;
import com.armastay.utils.ApartmentRooms;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Component
public class RoomSearchValidator {

    public static final int DEFAULT_LIMIT = 10;
    /** Map and catalog ask for the whole demo set. AI still asks for a small page. */
    public static final int MAX_LIMIT = 200;
    public static final double MIN_RATING = 1.0;
    public static final double MAX_RATING = 5.0;
    public static final double DEFAULT_RADIUS_KM = 50.0;
    public static final double DEFAULT_EVENT_RADIUS_KM = 15.0;
    public static final double MIN_RADIUS_KM = 1.0;
    public static final double MAX_RADIUS_KM = 200.0;
    /** More amenities than this in one search is not a real request (and keeps the HAVING small). */
    public static final int MAX_AMENITY_FILTERS = 10;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private CityAliasResolver cityAliasResolver;

    @Autowired
    private CityGeoCatalog cityGeoCatalog;

    @Autowired(required = false)
    private EventFinder eventFinder;

    /** Optional so hand-built tests work without the traffic light. */
    @Autowired(required = false)
    private com.armastay.pricing.PriceFairnessProperties priceFairnessProperties;

    @Value("${events.near-radius-km:15}")
    private double eventRadiusKm;

    public RoomSearchCriteria validateAndNormalize(RoomSearchCriteria criteria) {
        if (criteria == null) {
            criteria = new RoomSearchCriteria();
        }

        normalizeOptionalStrings(criteria);
        if (criteria.getCity() != null) {
            criteria.setCity(resolveCanonicalCity(criteria.getCity()));
        }
        searchAroundPlaceWithoutListings(criteria);
        resolveStayGeo(criteria);
        resolveNearEvent(criteria);
        resolveNearCity(criteria);
        validateRoomType(criteria);
        validatePropertyKind(criteria.getPropertyKind());
        validateApartmentRooms(criteria.getApartmentRooms());
        validateMaxRoomPrice(criteria.getMaxRoomPrice());
        validateMinRoomPrice(criteria.getMinRoomPrice());
        validateMinAvgRating(criteria.getMinAvgRating());
        validateMinMaxAdults(criteria.getMinMaxAdults());
        validateAmenities(criteria);
        validateTrustFilters(criteria);
        validateDates(criteria.getCheckInDate(), criteria.getCheckOutDate());
        validateSort(criteria);
        criteria.setLimit(normalizeLimit(criteria.getLimit()));

        return criteria;
    }

    /** Known codes only (AMN-4), upper case, no repeats, at most MAX_AMENITY_FILTERS. */
    private void validateAmenities(RoomSearchCriteria criteria) {
        if (criteria.getAmenities() == null || criteria.getAmenities().isEmpty()) {
            criteria.setAmenities(null);
            return;
        }
        try {
            List<String> codes = com.armastay.amenities.AmenityCatalog.shared()
                    .parseCodes(String.join(",", criteria.getAmenities()));
            if (codes.size() > MAX_AMENITY_FILTERS) {
                throw new OurException("At most " + MAX_AMENITY_FILTERS + " amenities can be combined");
            }
            criteria.setAmenities(codes.isEmpty() ? null : codes);
        } catch (IllegalArgumentException exception) {
            throw new OurException(exception.getMessage());
        }
    }

    /** No repeats, and a price condition is never silently ignored when the traffic light is switched off. */
    private void validateTrustFilters(RoomSearchCriteria criteria) {
        List<com.armastay.honesty.HonestyAspect> aspects = criteria.getConfirmedAspects();
        criteria.setConfirmedAspects(aspects == null || aspects.isEmpty() ? null
                : aspects.stream().filter(java.util.Objects::nonNull).distinct().toList());
        if (criteria.isFairPriceOnly() && priceFairnessProperties != null && !priceFairnessProperties.isEnabled()) {
            throw new OurException("The fair price filter is turned off");
        }
    }

    private void normalizeOptionalStrings(RoomSearchCriteria criteria) {
        if (criteria.getCity() != null && criteria.getCity().isBlank()) {
            criteria.setCity(null);
        }
        if (criteria.getRoomType() != null && criteria.getRoomType().isBlank()) {
            criteria.setRoomType(null);
        }
        if (criteria.getNearCity() != null && criteria.getNearCity().isBlank()) {
            criteria.setNearCity(null);
        }
        if (criteria.getMarz() != null && criteria.getMarz().isBlank()) {
            criteria.setMarz(null);
        }
    }

    /**
     * "В Шенгавите" or "в Веди": no listing is stored under that name (Shengavit's are under Yerevan),
     * so an exact city filter would always be empty. Search around the place instead.
     */
    private void searchAroundPlaceWithoutListings(RoomSearchCriteria criteria) {
        String city = criteria.getCity();
        if (city == null || criteria.getNearCity() != null || criteria.getMarz() != null || criteria.getStayTag() != null) {
            return;
        }
        boolean hasListings = roomRepository.findDistinctCities().stream().anyMatch(city::equalsIgnoreCase);
        if (!hasListings) {
            criteria.setNearCity(city);
            criteria.setCity(null);
        }
    }

    private void resolveStayGeo(RoomSearchCriteria criteria) {
        if (criteria.getMarz() != null) {
            String marz = cityGeoCatalog.resolveMarz(criteria.getMarz())
                    .orElseThrow(() -> new OurException(
                            "Invalid marz. Allowed values: " + String.join(", ", cityGeoCatalog.marzes())));
            criteria.setMarz(marz);
        }
        StayTag stayTag = criteria.getStayTag();
        boolean geoFilter = criteria.getMarz() != null || stayTag != null;
        if (!geoFilter) {
            criteria.setCityIn(normalizeExplicitCities(criteria.getCityIn()));
            return;
        }
        List<String> geoCities = cityGeoCatalog.cityNamesFor(criteria.getMarz(), stayTag);
        List<String> cityIn = cityGeoCatalog.intersectWithKnownCities(geoCities, roomRepository.findDistinctCities());
        if (criteria.getCity() != null) {
            boolean allowed = cityIn.stream().anyMatch(city -> city.equalsIgnoreCase(criteria.getCity()));
            if (!allowed) {
                criteria.setCity(null);
                criteria.setCityIn(List.of());
            } else {
                criteria.setCityIn(null);
            }
            return;
        }
        criteria.setCityIn(cityIn);
    }

    /**
     * nearEventId → the venue's coordinates, the event's days when no dates were given, nearest first.
     * Only approved events that are not over; anything else is an error, never a silent wider search.
     */
    private void resolveNearEvent(RoomSearchCriteria criteria) {
        if (criteria.getNearEventId() == null) {
            return;
        }
        Event event = (eventFinder == null ? Optional.<Event>empty() : eventFinder.approvedUpcoming(criteria.getNearEventId()))
                .orElseThrow(() -> new OurException("Unknown or past event: " + criteria.getNearEventId()));
        if (event.getLatitude() == null || event.getLongitude() == null) {
            throw new OurException("No coordinates available for event: " + event.getTitle());
        }
        criteria.setNearCity(null);
        criteria.setCity(null);
        criteria.setCityIn(null);
        criteria.setNearLatitude(event.getLatitude());
        criteria.setNearLongitude(event.getLongitude());
        if (criteria.getRadiusKm() == null) {
            criteria.setRadiusKm(eventRadiusKm > 0 ? eventRadiusKm : DEFAULT_EVENT_RADIUS_KM);
        }
        if (criteria.getCheckInDate() == null && criteria.getCheckOutDate() == null) {
            criteria.setCheckInDate(event.getStartsOn());
            criteria.setCheckOutDate(event.getEndsOn().plusDays(1));
        }
        criteria.setSortBy(RoomSearchSortBy.DISTANCE);
        criteria.setSortDirection(Sort.Direction.ASC);
    }

    private void resolveNearCity(RoomSearchCriteria criteria) {
        if (criteria.getNearCity() == null) {
            if (criteria.getNearLatitude() == null || criteria.getNearLongitude() == null) {
                criteria.setNearLatitude(null);
                criteria.setNearLongitude(null);
            } else if (criteria.getRadiusKm() == null) {
                criteria.setRadiusKm(DEFAULT_RADIUS_KM);
            }
            return;
        }

        String canonical = resolveCanonicalCity(criteria.getNearCity());
        criteria.setNearCity(canonical);

        CityGeoCatalog.CityCenter center = cityGeoCatalog.findCenter(canonical)
                .orElseThrow(() -> new OurException("No coordinates available for city: " + canonical));

        criteria.setNearLatitude(center.latitude());
        criteria.setNearLongitude(center.longitude());

        // Proximity search looks across cities; exact city filter would defeat "near X".
        criteria.setCity(null);

        if (criteria.getRadiusKm() == null) {
            criteria.setRadiusKm(DEFAULT_RADIUS_KM);
        }
        if (criteria.getRadiusKm() < MIN_RADIUS_KM || criteria.getRadiusKm() > MAX_RADIUS_KM) {
            throw new OurException("radiusKm must be between " + MIN_RADIUS_KM + " and " + MAX_RADIUS_KM);
        }

        if (criteria.getSortBy() == null || criteria.getSortBy() == RoomSearchSortBy.ID) {
            criteria.setSortBy(RoomSearchSortBy.DISTANCE);
            criteria.setSortDirection(Sort.Direction.ASC);
        }
    }

    private List<String> normalizeExplicitCities(List<String> cityIn) {
        if (cityIn == null || cityIn.isEmpty()) {
            return null;
        }
        List<String> resolved = new ArrayList<>();
        for (String city : cityIn) {
            if (city == null || city.isBlank()) {
                continue;
            }
            String canonical = resolveCanonicalCity(city);
            if (!resolved.contains(canonical)) {
                resolved.add(canonical);
            }
        }
        return resolved.isEmpty() ? null : resolved;
    }

    public String resolveCanonicalCity(String city) {
        if (city == null) {
            return null;
        }

        String resolved = cityAliasResolver.resolve(city);
        List<String> allowedCities = roomRepository.findDistinctCities();
        Optional<String> databaseCity = allowedCities.stream()
                .filter(allowed -> allowed.equalsIgnoreCase(resolved))
                .findFirst();
        if (databaseCity.isPresent()) {
            return databaseCity.get();
        }
        return cityGeoCatalog.findProfile(resolved)
                .map(CityGeoCatalog.CityProfile::name)
                .orElseThrow(() -> new OurException(
                        "Invalid city. Allowed values: " + String.join(", ", allowedCities)));
    }

    private void validateRoomType(RoomSearchCriteria criteria) {
        String roomType = criteria.getRoomType();
        if (roomType == null) {
            return;
        }

        List<String> allowedTypes = roomRepository.findDistinctRoomTypes();
        Optional<String> exact = allowedTypes.stream()
                .filter(allowed -> allowed.equalsIgnoreCase(roomType))
                .findFirst();
        if (exact.isPresent()) {
            criteria.setRoomType(exact.get());
            criteria.setRoomTypeExact(true);
            return;
        }
        boolean partial = allowedTypes.stream()
                .anyMatch(allowed -> allowed.toLowerCase().contains(roomType.toLowerCase()));
        if (!partial) {
            throw new OurException("Invalid roomType. Allowed values: " + String.join(", ", allowedTypes));
        }
    }

    private void validatePropertyKind(PropertyKind propertyKind) {
        if (propertyKind == null) {
            return;
        }
        if (propertyKind != PropertyKind.HOTEL && propertyKind != PropertyKind.HOUSE) {
            throw new OurException("Property kind must be HOTEL or HOUSE");
        }
    }

    private void validateApartmentRooms(Integer apartmentRooms) {
        ApartmentRooms.optionalValid(apartmentRooms);
    }

    private void validateMaxRoomPrice(BigDecimal maxRoomPrice) {
        if (maxRoomPrice == null) {
            return;
        }

        if (maxRoomPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new OurException("maxRoomPrice must be greater than or equal to 0");
        }
    }

    private void validateMinRoomPrice(BigDecimal minRoomPrice) {
        if (minRoomPrice != null && minRoomPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new OurException("minRoomPrice must be greater than or equal to 0");
        }
    }

    private void validateMinAvgRating(Double minAvgRating) {
        if (minAvgRating == null) {
            return;
        }
        if (minAvgRating < MIN_RATING || minAvgRating > MAX_RATING) {
            throw new OurException("minAvgRating must be between 1 and 5");
        }
    }

    private void validateMinMaxAdults(Integer minMaxAdults) {
        if (minMaxAdults == null) {
            return;
        }
        if (minMaxAdults < 1) {
            throw new OurException("minMaxAdults must be greater than or equal to 1");
        }
    }

    private void validateDates(LocalDate checkInDate, LocalDate checkOutDate) {
        if (checkInDate == null && checkOutDate == null) {
            return;
        }
        if (checkInDate == null || checkOutDate == null) {
            throw new OurException("Both checkInDate and checkOutDate are required for availability search");
        }
        if (checkOutDate.isBefore(checkInDate)) {
            throw new OurException("checkOutDate must be on or after checkInDate");
        }
    }

    private void validateSort(RoomSearchCriteria criteria) {
        if (criteria.getSortBy() == null) {
            criteria.setSortBy(RoomSearchSortBy.ID);
        }
        if (criteria.getSortDirection() == null) {
            criteria.setSortDirection(Sort.Direction.DESC);
        }
        if (criteria.getSortBy() == RoomSearchSortBy.DISTANCE
                && (criteria.getNearLatitude() == null || criteria.getNearLongitude() == null)) {
            throw new OurException("DISTANCE sort requires nearCity");
        }
    }

    private int normalizeLimit(Integer limit) {
        if (limit == null || limit < 1) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }
}
