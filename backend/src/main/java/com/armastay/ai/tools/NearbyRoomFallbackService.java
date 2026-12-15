package com.armastay.ai.tools;

import com.armastay.ai.support.CityGeoCatalog;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.StayTag;
import com.armastay.repository.RoomRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class NearbyRoomFallbackService {
    public static final double DEFAULT_RADIUS_KM = 100.0;

    private final RoomRepository roomRepository;
    private final CityGeoCatalog cityGeoCatalog;

    public NearbyRoomFallbackService(RoomRepository roomRepository, CityGeoCatalog cityGeoCatalog) {
        this.roomRepository = roomRepository;
        this.cityGeoCatalog = cityGeoCatalog;
    }

    public boolean hasObjectsInRequestedLocation(RoomSearchCriteria criteria) {
        List<String> requested = criteria.getCity() != null
                ? List.of(criteria.getCity())
                : criteria.getCityIn();
        if (requested == null || requested.isEmpty()) {
            requested = cityGeoCatalog.cityNamesFor(criteria.getMarz(), criteria.getStayTag());
        }
        List<String> known = roomRepository.findDistinctCities();
        return requested.stream().anyMatch(city ->
                known.stream().anyMatch(existing -> existing.equalsIgnoreCase(city)));
    }

    public Optional<Origin> origin(RoomSearchCriteria criteria) {
        if (criteria.getCity() != null) {
            return cityGeoCatalog.findCenter(criteria.getCity())
                    .map(center -> new Origin(criteria.getCity(), center.latitude(), center.longitude()));
        }
        if (criteria.getMarz() != null || criteria.getStayTag() != null) {
            return cityGeoCatalog.findCenterForMarz(criteria.getMarz(), criteria.getStayTag())
                    .map(center -> new Origin(
                            criteria.getStayTag() == StayTag.LAKE ? "Lake Sevan" : criteria.getMarz(),
                            center.latitude(), center.longitude()));
        }
        return Optional.empty();
    }

    public RoomSearchCriteria forOrigin(RoomSearchCriteria source, Origin origin) {
        RoomSearchCriteria copy = new RoomSearchCriteria();
        copy.setRoomType(source.getRoomType());
        copy.setPropertyKind(source.getPropertyKind());
        copy.setApartmentRooms(source.getApartmentRooms());
        copy.setMinRoomPrice(source.getMinRoomPrice());
        copy.setMaxRoomPrice(source.getMaxRoomPrice());
        copy.setMinRoomPriceOperator(source.getMinRoomPriceOperator());
        copy.setMaxRoomPriceOperator(source.getMaxRoomPriceOperator());
        copy.setTotalBudget(source.getTotalBudget());
        copy.setMinAvgRating(source.getMinAvgRating());
        copy.setRatingOperator(source.getRatingOperator());
        copy.setMinMaxAdults(source.getMinMaxAdults());
        copy.setMinMaxChildren(source.getMinMaxChildren());
        copy.setEventProtection(source.getEventProtection());
        copy.setAmenities(source.getAmenities());
        copy.setConfirmedAspects(source.getConfirmedAspects());
        copy.setExcludeContradicted(source.isExcludeContradicted());
        copy.setFairPriceOnly(source.isFairPriceOnly());
        copy.setCheckInDate(source.getCheckInDate());
        copy.setCheckOutDate(source.getCheckOutDate());
        copy.setSortBy(com.armastay.dto.RoomSearchSortBy.DISTANCE);
        copy.setSortDirection(org.springframework.data.domain.Sort.Direction.ASC);
        copy.setLimit(source.getLimit());
        copy.setPage(source.getPage());
        copy.setNearLatitude(origin.latitude());
        copy.setNearLongitude(origin.longitude());
        copy.setRadiusKm(DEFAULT_RADIUS_KM);
        copy.setStrictLocation(true);
        return copy;
    }

    public record Origin(String name, double latitude, double longitude) {
    }
}
