package com.armastay.pricing;

import com.armastay.dto.StayRuleFields;
import com.armastay.entity.CancellationPolicy;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ListingKindSupportTest {

    @Test
    void houseIgnoresDeluxeAndStoresStayRules() {
        Room room = new Room();
        ListingKindSupport.applyOnCreate(
                room,
                PropertyKind.HOUSE,
                "Deluxe",
                new StayRuleFields("15:00", "11:00", 3, "MODERATE", new BigDecimal("80.00"))
        );

        assertEquals(ListingKindSupport.HOUSE_ROOM_TYPE, room.getRoomType());
        assertEquals(PropertyKind.HOUSE, room.getPropertyKind());
        assertEquals(LocalTime.of(15, 0), room.getCheckInTime());
        assertEquals(LocalTime.of(11, 0), room.getCheckOutTime());
        assertEquals(3, room.getMinNights());
        assertEquals(CancellationPolicy.MODERATE, room.getCancellationPolicy());
        assertEquals(new BigDecimal("80.00"), room.getSecurityDeposit());
    }

    @Test
    void hotelClearsHouseRulesAndKeepsRoomType() {
        Room room = new Room();
        room.setMinNights(3);
        ListingKindSupport.applyOnCreate(
                room,
                PropertyKind.HOTEL,
                "Suite",
                new StayRuleFields("15:00", "11:00", 3, "FLEXIBLE", new BigDecimal("50.00"))
        );

        assertEquals("Suite", room.getRoomType());
        assertEquals(PropertyKind.HOTEL, room.getPropertyKind());
        assertNull(room.getMinNights());
        assertNull(room.getCheckInTime());
        assertNull(room.getCancellationPolicy());
        assertNull(room.getSecurityDeposit());
    }
}
