package com.armastay.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PropertyKindTest {

    @Test
    void fromParam_DefaultsBlankToHotel() {
        assertEquals(PropertyKind.HOTEL, PropertyKind.fromParam(null));
        assertEquals(PropertyKind.HOTEL, PropertyKind.fromParam(""));
        assertEquals(PropertyKind.HOTEL, PropertyKind.fromParam("hotel"));
    }

    @Test
    void fromParam_AcceptsHouseAliases() {
        assertEquals(PropertyKind.HOUSE, PropertyKind.fromParam("HOUSE"));
        assertEquals(PropertyKind.HOUSE, PropertyKind.fromParam("home"));
        assertEquals(PropertyKind.HOUSE, PropertyKind.fromParam("Homes"));
    }

    @Test
    void fromParam_RejectsUnknown() {
        assertThrows(IllegalArgumentException.class, () -> PropertyKind.fromParam("villa"));
    }

    @Test
    void fromSearchParam_BlankMeansBothKinds() {
        assertEquals(null, PropertyKind.fromSearchParam(null));
        assertEquals(null, PropertyKind.fromSearchParam(""));
        assertEquals(null, PropertyKind.fromSearchParam("all"));
        assertEquals(null, PropertyKind.fromSearchParam("BOTH"));
    }

    @Test
    void fromSearchParam_ParsesHotelAndHouse() {
        assertEquals(PropertyKind.HOUSE, PropertyKind.fromSearchParam("house"));
        assertEquals(PropertyKind.HOTEL, PropertyKind.fromSearchParam("hotels"));
        assertEquals(PropertyKind.HOUSE, PropertyKind.fromSearchParam("дом"));
        assertEquals(PropertyKind.HOTEL, PropertyKind.fromSearchParam("отель"));
    }

    @Test
    void fromSearchParam_RejectsUnknown() {
        assertThrows(IllegalArgumentException.class, () -> PropertyKind.fromSearchParam("villa"));
    }
}
