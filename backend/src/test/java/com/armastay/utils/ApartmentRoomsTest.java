package com.armastay.utils;

import com.armastay.exception.OurException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApartmentRoomsTest {

    @Test
    void requireValid_acceptsOneThroughFour() {
        assertEquals(1, ApartmentRooms.requireValid(1));
        assertEquals(4, ApartmentRooms.requireValid(4));
    }

    @Test
    void requireValidOrDefault_usesOneWhenMissing() {
        assertEquals(1, ApartmentRooms.requireValidOrDefault(null));
        assertEquals(3, ApartmentRooms.requireValidOrDefault(3));
    }

    @Test
    void optionalValid_returnsNullWhenMissing() {
        assertNull(ApartmentRooms.optionalValid(null));
        assertEquals(2, ApartmentRooms.optionalValid(2));
    }

    @Test
    void requireValid_rejectsOutOfRange() {
        assertThrows(OurException.class, () -> ApartmentRooms.requireValid(0));
        assertThrows(OurException.class, () -> ApartmentRooms.requireValid(5));
        assertThrows(OurException.class, () -> ApartmentRooms.requireValid(null));
    }
}
