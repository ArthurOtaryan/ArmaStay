package com.armastay;

import com.armastay.ai.support.StayBudgetCalculator;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.PropertyKind;
import com.armastay.entity.Room;
import com.armastay.pricing.HouseStayRules;
import com.armastay.service.implementations.BookingService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeDomainTest {

    private final BookingService bookingService = new BookingService();

    @Test
    void kind_blankSearchKeepsHotelAndHouse() {
        assertEquals(null, PropertyKind.fromSearchParam(""));
        assertEquals(PropertyKind.HOTEL, PropertyKind.fromSearchParam("hotels"));
        assertEquals(PropertyKind.HOUSE, PropertyKind.fromSearchParam("house"));
    }

    @Test
    void nights_checkInToCheckOutIsOccupancyNotPlusOne() {
        assertEquals(5, StayBudgetCalculator.nights(
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 15)));
    }

    @Test
    void status_cancelledDoesNotOccupyDates() {
        Instant now = Instant.parse("2026-09-18T06:00:00Z");
        assertFalse(BookingStatus.CANCELLED.occupiesDates(now, now));
        assertTrue(BookingStatus.CONFIRMED.occupiesDates(now, now));
        assertTrue(BookingStatus.PENDING_PAYMENT.occupiesDates(now.minusSeconds(60), now));
    }

    @Test
    void minNights_houseRejectsShorterStay() {
        Room house = new Room();
        house.setPropertyKind(PropertyKind.HOUSE);
        house.setMinNights(3);

        assertEquals(
                "Stay must be at least 3 nights for this house",
                HouseStayRules.violationMessage(
                        house,
                        LocalDate.of(2026, 10, 10),
                        LocalDate.of(2026, 10, 11)));
        assertNull(HouseStayRules.violationMessage(
                house,
                LocalDate.of(2026, 10, 10),
                LocalDate.of(2026, 10, 13)));
    }

    @Test
    void overbooking_overlappingConfirmedStayBlocksRoom() {
        Booking existing = new Booking();
        existing.setCheckInDate(LocalDate.of(2026, 10, 10));
        existing.setCheckOutDate(LocalDate.of(2026, 10, 15));
        existing.setStatus(BookingStatus.CONFIRMED);

        Booking request = new Booking();
        request.setCheckInDate(LocalDate.of(2026, 10, 12));
        request.setCheckOutDate(LocalDate.of(2026, 10, 14));

        assertFalse(bookingService.roomIsAvailable(request, List.of(existing)));

        Booking afterCheckout = new Booking();
        afterCheckout.setCheckInDate(LocalDate.of(2026, 10, 15));
        afterCheckout.setCheckOutDate(LocalDate.of(2026, 10, 17));
        assertTrue(bookingService.roomIsAvailable(afterCheckout, List.of(existing)));
    }

    @Test
    void hotelRoomsShareOneHotelHouseHasNoHotel() {
        com.armastay.entity.Hotel hotel = new com.armastay.entity.Hotel();
        hotel.setName("Cascade Plaza Hotel");

        Room deluxe = new Room();
        deluxe.setPropertyKind(PropertyKind.HOTEL);
        deluxe.setRoomType("Deluxe");
        deluxe.setHotel(hotel);

        Room suite = new Room();
        suite.setPropertyKind(PropertyKind.HOTEL);
        suite.setRoomType("Suite");
        suite.setHotel(hotel);

        Room house = new Room();
        house.setPropertyKind(PropertyKind.HOUSE);

        assertEquals(deluxe.getHotel(), suite.getHotel());
        assertEquals("Cascade Plaza Hotel", deluxe.getHotel().getName());
        assertNull(house.getHotel());
    }
}
