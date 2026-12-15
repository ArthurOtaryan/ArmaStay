package com.armastay.dto;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class RoomDTOTest {

    @Test
    void testDefaultConstructor() {
        RoomDTO roomDTO = new RoomDTO();
        assertNull(roomDTO.getId());
        assertNull(roomDTO.getRoomType());
        assertNull(roomDTO.getRoomPrice());
        assertNull(roomDTO.getRoomDescription());
        assertNull(roomDTO.getAddress());
        assertNull(roomDTO.getCity());
        assertNull(roomDTO.getLatitude());
        assertNull(roomDTO.getLongitude());
        assertEquals(0, roomDTO.getMaxAdults());
        assertEquals(0, roomDTO.getMaxChildren());
        assertNull(roomDTO.getHotelName());
        assertNull(roomDTO.getRoomPhotoUrl());
    }

    @Test
    void testSettersAndGetters() {
        RoomDTO roomDTO = new RoomDTO();
        
        roomDTO.setId(1L);
        roomDTO.setRoomType("Deluxe");
        roomDTO.setRoomPrice(new BigDecimal("200.00"));
        roomDTO.setRoomDescription("Spacious room with ocean view");
        roomDTO.setAddress("123 Beach Road");
        roomDTO.setCity("Miami");
        roomDTO.setLatitude(25.7617);
        roomDTO.setLongitude(-80.1918);
        roomDTO.setMaxAdults(2);
        roomDTO.setMaxChildren(1);
        roomDTO.setHotelName("Ocean View Hotel");
        roomDTO.setRoomPhotoUrl("http://example.com/photo.jpg");

        assertEquals(1L, roomDTO.getId());
        assertEquals("Deluxe", roomDTO.getRoomType());
        assertEquals(new BigDecimal("200.00"), roomDTO.getRoomPrice());
        assertEquals("Spacious room with ocean view", roomDTO.getRoomDescription());
        assertEquals("123 Beach Road", roomDTO.getAddress());
        assertEquals("Miami", roomDTO.getCity());
        assertEquals(25.7617, roomDTO.getLatitude());
        assertEquals(-80.1918, roomDTO.getLongitude());
        assertEquals(2, roomDTO.getMaxAdults());
        assertEquals(1, roomDTO.getMaxChildren());
        assertEquals(0, roomDTO.getApartmentRooms());
        assertEquals("Ocean View Hotel", roomDTO.getHotelName());
        assertEquals("http://example.com/photo.jpg", roomDTO.getRoomPhotoUrl());
    }

    @Test
    void testEqualsAndHashCode() {
        RoomDTO roomDTO1 = new RoomDTO();
        roomDTO1.setId(1L);
        roomDTO1.setRoomType("Deluxe");
        roomDTO1.setRoomPrice(new BigDecimal("200.00"));

        RoomDTO roomDTO2 = new RoomDTO();
        roomDTO2.setId(1L);
        roomDTO2.setRoomType("Deluxe");
        roomDTO2.setRoomPrice(new BigDecimal("200.00"));

        RoomDTO roomDTO3 = new RoomDTO();
        roomDTO3.setId(2L);
        roomDTO3.setRoomType("Standard");
        roomDTO3.setRoomPrice(new BigDecimal("150.00"));

        assertEquals(roomDTO1, roomDTO2);
        assertNotEquals(roomDTO1, roomDTO3);
        assertEquals(roomDTO1.hashCode(), roomDTO2.hashCode());
        assertNotEquals(roomDTO1.hashCode(), roomDTO3.hashCode());
    }

    @Test
    void testToString() {
        RoomDTO roomDTO = new RoomDTO();
        roomDTO.setId(1L);
        roomDTO.setRoomType("Deluxe");
        roomDTO.setRoomPrice(new BigDecimal("200.00"));
        roomDTO.setHotelName("Ocean View Hotel");

        String expected = "RoomDTO(id=1, roomType=Deluxe, roomPrice=200.00, " +
                         "roomPhotoUrl=null, roomDescription=null, address=null, city=null, " +
                         "marz=null, stayTags=null, latitude=null, longitude=null, maxAdults=0, " +
                         "maxChildren=0, apartmentRooms=0, hotelName=Ocean View Hotel, hotelId=null, siblingRooms=null, propertyKind=null, " +
                         "checkInTime=null, checkOutTime=null, minNights=null, cancellationPolicy=null, securityDeposit=null, " +
                         "bookings=null, stayBlocks=null, avgRating=null, reviewCount=null, townRating=null, eventProtection=false, guestChecked=false, favorite=null, distanceKm=null, " +
                         "moderationStatus=null, moderationNote=null, images=null, ownerId=null, " +
                         "ownerEmail=null, ownerFirstName=null, ownerLastName=null, nextCheckIn=null, unreadMessages=null, amenities=null, amenityChanges=null)";
        assertEquals(expected, roomDTO.toString());
    }
} 