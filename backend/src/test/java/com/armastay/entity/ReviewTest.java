package com.armastay.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class ReviewTest {

    private Review review;
    private User user;
    private Room room;

    @BeforeEach
    void setUp() {
        // Create and setup user
        user = new User();
        user.setId(1L);
        user.setEmail("test@example.com");
        user.setFirstName("John");
        user.setLastName("Doe");
        user.setCountryCode("+374");
        user.setPhoneNumber("12345678");
        user.setPassword("password123");
        user.setRole("ROLE_USER");
        user.updateFullPhoneNumber();

        // Create and setup room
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

        // Create and setup review
        review = new Review();
        review.setId(1L);
        review.setRating(5);
        review.setComment("Great experience! The room was clean and comfortable.");
        review.setUser(user);
        review.setRoom(room);
        review.onCreate(); // Initialize createdAt
    }

    @Test
    void testReviewCreation() {
        assertNotNull(review);
        assertEquals(1L, review.getId());
        assertEquals(5, review.getRating());
        assertEquals("Great experience! The room was clean and comfortable.", review.getComment());
        assertNotNull(review.getUser());
        assertNotNull(review.getRoom());
        assertNotNull(review.getCreatedAt());
    }

    @Test
    void testRatingValidation() {
        review.setRating(3);
        assertTrue(review.getRating() >= 1 && review.getRating() <= 5);
    }

    @Test
    void testCommentLength() {
        String longComment = "a".repeat(1000);
        review.setComment(longComment);
        assertEquals(1000, review.getComment().length());
    }

    @Test
    void testCreatedAtTimestamp() {
        LocalDateTime now = LocalDateTime.now();
        assertNotNull(review.getCreatedAt());
        assertTrue(review.getCreatedAt().isBefore(now.plusSeconds(1)) || 
                  review.getCreatedAt().isEqual(now));
    }

    @Test
    void testUserAssociation() {
        assertEquals(user, review.getUser());
        assertEquals(1L, review.getUser().getId());
        assertEquals("test@example.com", review.getUser().getEmail());
    }

    @Test
    void testRoomAssociation() {
        assertEquals(room, review.getRoom());
        assertEquals(1L, review.getRoom().getId());
        assertEquals("Deluxe", review.getRoom().getRoomType());
    }

    @Test
    void testRatingBoundaries() {
        // Test minimum rating
        review.setRating(1);
        assertEquals(1, review.getRating());

        // Test maximum rating
        review.setRating(5);
        assertEquals(5, review.getRating());
    }

    @Test
    void testInvalidRating() {
        assertThrows(IllegalArgumentException.class, () -> review.setRating(0));
        assertThrows(IllegalArgumentException.class, () -> review.setRating(6));
    }
} 