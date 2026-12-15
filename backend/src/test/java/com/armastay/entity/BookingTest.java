package com.armastay.entity;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class BookingTest {

    private Booking booking;
    private Room room;
    private User user;

    @BeforeEach
    void setUp() {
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

        // Create and setup booking
        booking = new Booking();
        booking.setId(1L);
        booking.setCheckInDate(LocalDate.now().plusDays(1));
        booking.setCheckOutDate(LocalDate.now().plusDays(3));
        booking.setNumOfAdults(2);
        booking.setNumOfChildren(1);
        booking.setRoom(room);
        booking.setUser(user);
        booking.setBookingConfirmationCode("ABC123");
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.calculateTotalNumberOfGuest();
        booking.calculateTotalPrice();
    }

    @Test
    void testBookingCreation() {
        assertNotNull(booking);
        assertEquals(1L, booking.getId());
        assertEquals(LocalDate.now().plusDays(1), booking.getCheckInDate());
        assertEquals(LocalDate.now().plusDays(3), booking.getCheckOutDate());
        assertEquals(2, booking.getNumOfAdults());
        assertEquals(1, booking.getNumOfChildren());
        assertEquals(3, booking.getTotalNumOfGuest());
        assertEquals("ABC123", booking.getBookingConfirmationCode());
        assertNotNull(booking.getRoom());
        assertNotNull(booking.getUser());
        assertNotNull(booking.getTotalPrice());
    }

    @Test
    void testTotalNumberOfGuestCalculation() {
        booking.setNumOfAdults(3);
        booking.setNumOfChildren(2);
        assertEquals(5, booking.getTotalNumOfGuest());
    }

    @Test
    void testTotalPriceCalculation() {
        booking.calculateTotalPrice();
        assertEquals(new BigDecimal("300.00"), booking.getTotalPrice());
        assertEquals(BigDecimal.ZERO, booking.getDiscount());
    }

    @Test
    void octoberTenToFifteenIsFiveNightsNotSix() {
        booking.setCheckInDate(LocalDate.of(2026, 10, 10));
        booking.setCheckOutDate(LocalDate.of(2026, 10, 15));
        booking.calculateTotalPrice();

        assertEquals(new BigDecimal("750.00"), booking.getTotalPrice());
        assertEquals(BigDecimal.ZERO, booking.getDiscount());
        assertEquals(
                com.armastay.ai.support.StayBudgetCalculator.estimatedStayTotal(
                        new BigDecimal("150.00"),
                        LocalDate.of(2026, 10, 10),
                        LocalDate.of(2026, 10, 15)),
                booking.getTotalPrice());
    }

    @Test
    void testTotalPriceWithDiscount() {
        booking.setNumOfAdults(4);
        booking.setNumOfChildren(1);
        booking.calculateTotalPrice();
        assertEquals(new BigDecimal("285.00"), booking.getTotalPrice());
        assertEquals(new BigDecimal("15.00"), booking.getDiscount());
    }

    @Test
    void testCheckOutDateValidation() {
        assertTrue(booking.getCheckOutDate().isAfter(booking.getCheckInDate()));
    }

    @Test
    void testInvalidCheckOutDate() {
        assertThrows(IllegalArgumentException.class, () -> {
            booking.setCheckOutDate(booking.getCheckInDate());
        });
    }

    @Test
    void testRoomCapacityValidation() {
        assertTrue(booking.getTotalNumOfGuest() <= booking.getRoom().getMaxCapacity());
    }

    @Test
    void testToString() {
        String expected = "Booking{id=1, checkInDate=" + booking.getCheckInDate() + 
                ", checkOutDate=" + booking.getCheckOutDate() + 
                ", numOfAdults=2, numOfChildren=1, totalNumOfGuest=3, " +
                "bookingConfirmationCode='ABC123', totalPrice=300.00, discount=0, status=CONFIRMED}";
        assertEquals(expected, booking.toString());
    }

    @Test
    void testRoomAssociation() {
        assertEquals(room, booking.getRoom());
        assertEquals(1L, booking.getRoom().getId());
        assertEquals("Deluxe", booking.getRoom().getRoomType());
    }

    @Test
    void testUserAssociation() {
        assertEquals(user, booking.getUser());
        assertEquals(1L, booking.getUser().getId());
        assertEquals("test@example.com", booking.getUser().getEmail());
    }
} 