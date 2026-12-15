package com.armastay.service.search;

import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomPriceOperator;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.dto.RatingOperator;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class RoomSearchResultValidator {
    public List<RoomDTO> validate(List<RoomDTO> rooms, RoomSearchCriteria criteria) {
        if (rooms == null) return List.of();
        return rooms.stream().filter(room -> matches(room, criteria)).toList();
    }

    /**
     * Second check after SQL: a card that breaks any requested filter is never shown to the user,
     * even if the query or a fallback was wrong.
     */
    private boolean matches(RoomDTO room, RoomSearchCriteria criteria) {
        if (criteria.getCity() != null && !criteria.getCity().equalsIgnoreCase(room.getCity())) {
            return false;
        }
        if (criteria.getCity() == null && criteria.getCityIn() != null && !criteria.getCityIn().isEmpty()
                && criteria.getCityIn().stream().noneMatch(city -> city.equalsIgnoreCase(room.getCity()))) {
            return false;
        }
        if (criteria.getPropertyKind() != null && criteria.getPropertyKind() != room.getPropertyKind()) {
            return false;
        }
        if (criteria.getRoomType() != null && (room.getRoomType() == null
                || !room.getRoomType().toLowerCase().contains(criteria.getRoomType().toLowerCase()))) {
            return false;
        }
        if (criteria.getApartmentRooms() != null && criteria.getApartmentRooms() != room.getApartmentRooms()) {
            return false;
        }
        if (criteria.getMinMaxAdults() != null && room.getMaxAdults() < criteria.getMinMaxAdults()) {
            return false;
        }
        if (Boolean.TRUE.equals(criteria.getEventProtection()) && !room.isEventProtection()) {
            return false;
        }
        BigDecimal price = room.getRoomPrice();
        if ((criteria.getMinRoomPrice() != null || criteria.getMaxRoomPrice() != null) && price == null) {
            return false;
        }
        if (criteria.getMinRoomPrice() != null
                && !compare(price, criteria.getMinRoomPrice(), criteria.getMinRoomPriceOperator(), true)) return false;
        if (criteria.getMaxRoomPrice() != null
                && !compare(price, criteria.getMaxRoomPrice(), criteria.getMaxRoomPriceOperator(), false)) return false;
        if (criteria.getMinAvgRating() == null) {
            return true;
        }
        if (room.getAvgRating() == null) {
            return false;
        }
        int comparison = Double.compare(room.getAvgRating(), criteria.getMinAvgRating());
        RatingOperator operator = criteria.getRatingOperator() == null
                ? RatingOperator.GTE : criteria.getRatingOperator();
        return switch (operator) {
            case GT -> comparison > 0;
            case GTE -> comparison >= 0;
            case LT -> comparison < 0;
            case LTE -> comparison <= 0;
            case EQ -> comparison == 0;
        };
    }

    private boolean compare(BigDecimal actual, BigDecimal expected, RoomPriceOperator operator, boolean minimum) {
        int comparison = actual.compareTo(expected);
        RoomPriceOperator effective = operator == null ? (minimum ? RoomPriceOperator.GTE : RoomPriceOperator.LTE) : operator;
        return switch (effective) {
            case GT -> comparison > 0;
            case GTE -> comparison >= 0;
            case LT -> comparison < 0;
            case LTE -> comparison <= 0;
        };
    }
}
