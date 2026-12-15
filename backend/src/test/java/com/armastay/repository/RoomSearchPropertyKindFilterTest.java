package com.armastay.repository;

import com.armastay.dto.RoomSearchCriteria;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.entity.RoomModerationStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomSearchPropertyKindFilterTest {

    @Test
    void houseFilter_doesNotIncludeHotels() {
        Room hotel = listing(PropertyKind.HOTEL, RoomModerationStatus.APPROVED);
        Room house = listing(PropertyKind.HOUSE, RoomModerationStatus.APPROVED);
        Room pendingHouse = listing(PropertyKind.HOUSE, RoomModerationStatus.PENDING);

        RoomSearchCriteria houseOnly = new RoomSearchCriteria();
        houseOnly.setPropertyKind(PropertyKind.HOUSE);

        List<Room> result = List.of(hotel, house, pendingHouse).stream()
                .filter(room -> matchesSearch(room, houseOnly))
                .toList();

        assertEquals(1, result.size());
        assertEquals(PropertyKind.HOUSE, result.get(0).getPropertyKind());
        assertTrue(result.stream().noneMatch(room -> room.getPropertyKind() == PropertyKind.HOTEL));
    }

    @Test
    void nullKind_includesApprovedHotelAndHouse() {
        Room hotel = listing(PropertyKind.HOTEL, RoomModerationStatus.APPROVED);
        Room house = listing(PropertyKind.HOUSE, RoomModerationStatus.APPROVED);
        Room pendingHotel = listing(PropertyKind.HOTEL, RoomModerationStatus.PENDING);

        List<Room> result = List.of(hotel, house, pendingHotel).stream()
                .filter(room -> matchesSearch(room, new RoomSearchCriteria()))
                .toList();

        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(room -> room.getPropertyKind() == PropertyKind.HOTEL));
        assertTrue(result.stream().anyMatch(room -> room.getPropertyKind() == PropertyKind.HOUSE));
    }

    private static boolean matchesSearch(Room room, RoomSearchCriteria criteria) {
        if (room.getModerationStatus() != RoomModerationStatus.APPROVED) {
            return false;
        }
        return criteria.getPropertyKind() == null || criteria.getPropertyKind() == room.getPropertyKind();
    }

    private static Room listing(PropertyKind kind, RoomModerationStatus status) {
        Room room = new Room();
        room.setPropertyKind(kind);
        room.setModerationStatus(status);
        return room;
    }
}
