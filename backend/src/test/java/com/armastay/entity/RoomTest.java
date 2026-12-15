package com.armastay.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoomTest {

    private Room room;

    @BeforeEach
    void setUp() {
        room = new Room();
        room.setId(1L);
        room.setRoomType("Deluxe");
        room.setRoomPrice(new BigDecimal("150.00"));
        room.setRoomPhotoUrl("https://example.com/room.jpg");
        room.setRoomDescription("Spacious room with ocean view");
        room.setAddress("123 Main St");
        room.setCity("New York");
        room.setLatitude(40.7128);
        room.setLongitude(-74.006);
        room.setMaxAdults(2);
        room.setMaxChildren(2);
        room.setMaxCapacity(4);
        room.setHotelName("Grand Hotel");
        room.setReviews(new ArrayList<>());
    }

    @Test
    void testRoomCreation() {
        assertNotNull(room);
        assertEquals(1L, room.getId());
        assertEquals("Deluxe", room.getRoomType());
        assertEquals(new BigDecimal("150.00"), room.getRoomPrice());
        assertEquals("https://example.com/room.jpg", room.getRoomPhotoUrl());
        assertEquals("Spacious room with ocean view", room.getRoomDescription());
        assertEquals("123 Main St", room.getAddress());
        assertEquals("New York", room.getCity());
        assertEquals(40.7128, room.getLatitude());
        assertEquals(-74.006, room.getLongitude());
        assertEquals(2, room.getMaxAdults());
        assertEquals(2, room.getMaxChildren());
        assertEquals(4, room.getMaxCapacity());
        assertEquals(1, room.getApartmentRooms());
        assertEquals("Grand Hotel", room.getHotelName());
    }

    @Test
    void testBookingsListInitialization() {
        assertNotNull(room.getBookings());
        assertTrue(room.getBookings().isEmpty());
    }

    @Test
    void testImagesListAndDefaultModerationStatus() {
        assertNotNull(room.getImages());
        assertTrue(room.getImages().isEmpty());
        assertEquals(RoomModerationStatus.APPROVED, room.getModerationStatus());
        assertNull(room.getOwner());
    }

    @Test
    void testSetPrimaryPhotoCreatesGalleryImageAndSyncsUrl() {
        room.setPrimaryPhoto("https://cdn.example.com/new.jpg", "public-id-1");

        assertEquals("https://cdn.example.com/new.jpg", room.getRoomPhotoUrl());
        assertEquals(1, room.getImages().size());
        RoomImage image = room.getImages().get(0);
        assertTrue(image.isPrimary());
        assertEquals(0, image.getDisplayOrder());
        assertEquals("https://cdn.example.com/new.jpg", image.getUrl());
        assertEquals("public-id-1", image.getCloudinaryPublicId());
        assertEquals(room, image.getRoom());

        room.setPrimaryPhoto("https://cdn.example.com/replaced.jpg", "public-id-2");
        assertEquals(1, room.getImages().size());
        assertEquals("https://cdn.example.com/replaced.jpg", room.getRoomPhotoUrl());
        assertEquals("https://cdn.example.com/replaced.jpg", room.getImages().get(0).getUrl());
        assertEquals("public-id-2", room.getImages().get(0).getCloudinaryPublicId());
    }

    @Test
    void testReviewsListInitialization() {
        assertNotNull(room.getReviews());
        assertTrue(room.getReviews().isEmpty());
    }

    @Test
    void testToString() {
        String expected = "Room{id=1, roomType='Deluxe', roomPrice=150.00, roomPhotoUrl='https://example.com/room.jpg', " +
                "roomDescription='Spacious room with ocean view', address='123 Main St', city='New York', " +
                "latitude=40.7128, longitude=-74.006}";
        assertEquals(expected, room.toString());
    }

    @Test
    void testCapacityValidation() {
        assertTrue(room.getMaxCapacity() >= room.getMaxAdults() + room.getMaxChildren());
    }

    @Test
    void testCoordinatesValidation() {
        assertTrue(room.getLatitude() >= -90 && room.getLatitude() <= 90);
        assertTrue(room.getLongitude() >= -180 && room.getLongitude() <= 180);
    }
} 