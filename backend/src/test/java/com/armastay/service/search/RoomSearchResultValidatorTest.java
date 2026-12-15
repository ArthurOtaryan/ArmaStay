package com.armastay.service.search;

import com.armastay.dto.RoomDTO;
import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.PropertyKind;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoomSearchResultValidatorTest {

    private final RoomSearchResultValidator validator = new RoomSearchResultValidator();

    @Test
    void dropsCardsThatBreakAnyRequestedFilter() {
        RoomDTO match = room(1L, "Yerevan", PropertyKind.HOTEL, "Deluxe", 2, 3, "150");
        RoomDTO wrongCity = room(2L, "Gyumri", PropertyKind.HOTEL, "Deluxe", 2, 3, "150");
        RoomDTO wrongKind = room(3L, "Yerevan", PropertyKind.HOUSE, "Deluxe", 2, 3, "150");
        RoomDTO wrongType = room(4L, "Yerevan", PropertyKind.HOTEL, "Standard", 2, 3, "150");
        RoomDTO tooSmall = room(5L, "Yerevan", PropertyKind.HOTEL, "Deluxe", 2, 1, "150");
        RoomDTO tooExpensive = room(6L, "Yerevan", PropertyKind.HOTEL, "Deluxe", 2, 3, "250");

        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCity("Yerevan");
        criteria.setPropertyKind(PropertyKind.HOTEL);
        criteria.setRoomType("deluxe");
        criteria.setApartmentRooms(2);
        criteria.setMinMaxAdults(2);
        criteria.setMaxRoomPrice(new BigDecimal("200"));

        List<RoomDTO> kept = validator.validate(
                List.of(match, wrongCity, wrongKind, wrongType, tooSmall, tooExpensive), criteria);

        assertEquals(List.of(match), kept);
    }

    @Test
    void cityInAcceptsAnyListedCity() {
        RoomSearchCriteria criteria = new RoomSearchCriteria();
        criteria.setCityIn(List.of("Sevan", "Gavar"));

        List<RoomDTO> kept = validator.validate(List.of(
                room(1L, "Gavar", PropertyKind.HOUSE, null, 1, 2, "60"),
                room(2L, "Yerevan", PropertyKind.HOUSE, null, 1, 2, "60")), criteria);

        assertEquals(1, kept.size());
        assertEquals(1L, kept.get(0).getId());
    }

    private static RoomDTO room(Long id, String city, PropertyKind kind, String type, int rooms, int adults, String price) {
        RoomDTO room = new RoomDTO();
        room.setId(id);
        room.setCity(city);
        room.setPropertyKind(kind);
        room.setRoomType(type);
        room.setApartmentRooms(rooms);
        room.setMaxAdults(adults);
        room.setRoomPrice(new BigDecimal(price));
        return room;
    }
}
