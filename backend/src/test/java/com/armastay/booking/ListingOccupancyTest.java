package com.armastay.booking;

import com.armastay.dto.CalendarStayDTO;
import com.armastay.dto.ListingCalendarDTO;
import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingOccupancyTest {

    @Test
    void occupiedNightsIncludeConfirmedAndFreshPendingOnly() {
        Booking confirmed = stay(LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 13), BookingStatus.CONFIRMED, Instant.now());
        Booking pending = stay(LocalDate.of(2026, 9, 20), LocalDate.of(2026, 9, 22), BookingStatus.PENDING_PAYMENT, Instant.now());
        Booking cancelled = stay(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 5), BookingStatus.CANCELLED, Instant.now());
        Booking expired = stay(LocalDate.of(2026, 9, 25), LocalDate.of(2026, 9, 27), BookingStatus.PENDING_PAYMENT, Instant.now().minus(Duration.ofMinutes(16)));

        List<LocalDate> nights = ListingOccupancy.occupiedNights(
                List.of(confirmed, pending, cancelled, expired),
                YearMonth.of(2026, 9)
        );

        assertEquals(List.of(
                LocalDate.of(2026, 9, 10),
                LocalDate.of(2026, 9, 11),
                LocalDate.of(2026, 9, 12),
                LocalDate.of(2026, 9, 20),
                LocalDate.of(2026, 9, 21)
        ), nights);
    }

    @Test
    void checkoutMorningIsFreeAndMonthIsClipped() {
        Booking spanning = stay(LocalDate.of(2026, 8, 30), LocalDate.of(2026, 9, 2), BookingStatus.CONFIRMED, Instant.now());

        List<LocalDate> nights = ListingOccupancy.occupiedNights(List.of(spanning), YearMonth.of(2026, 9));

        assertEquals(List.of(LocalDate.of(2026, 9, 1)), nights);
    }

    @Test
    void occupyingStaysSkipCancelled() {
        Booking confirmed = stay(LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 12), BookingStatus.CONFIRMED, Instant.now());
        Booking cancelled = stay(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 3), BookingStatus.CANCELLED, Instant.now());

        List<CalendarStayDTO> stays = ListingOccupancy.occupyingStays(
                List.of(confirmed, cancelled),
                YearMonth.of(2026, 9)
        );

        assertEquals(1, stays.size());
        assertEquals(BookingStatus.CONFIRMED, stays.get(0).getStatus());
        assertEquals(LocalDate.of(2026, 9, 10), stays.get(0).getCheckInDate());
    }

    @Test
    void occupancyPercentIsOccupiedNightsOverLengthOfMonth() {
        assertEquals(6.7, ListingOccupancy.occupancyPercent(2, YearMonth.of(2026, 9)));
        assertEquals(0.0, ListingOccupancy.occupancyPercent(0, YearMonth.of(2026, 9)));
        assertEquals(100.0, ListingOccupancy.occupancyPercent(28, YearMonth.of(2026, 2)));
    }

    @Test
    void upcomingCheckInsAreFromTodaySortedAndCapped() {
        Booking past = stay(LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 12), BookingStatus.CONFIRMED, Instant.now());
        Booking cancelled = stay(LocalDate.of(2026, 9, 25), LocalDate.of(2026, 9, 27), BookingStatus.CANCELLED, Instant.now());
        Booking first = stay(LocalDate.of(2026, 9, 22), LocalDate.of(2026, 9, 24), BookingStatus.CONFIRMED, Instant.now());
        first.setBookingConfirmationCode("NEXT-1");
        Booking second = stay(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 3), BookingStatus.PENDING_PAYMENT, Instant.now());
        second.setBookingConfirmationCode("NEXT-2");

        List<CalendarStayDTO> upcoming = ListingOccupancy.upcomingCheckIns(
                List.of(second, cancelled, past, first),
                LocalDate.of(2026, 9, 21),
                5
        );

        assertEquals(2, upcoming.size());
        assertEquals(LocalDate.of(2026, 9, 22), upcoming.get(0).getCheckInDate());
        assertEquals("NEXT-1", upcoming.get(0).getBookingConfirmationCode());
        assertEquals(LocalDate.of(2026, 10, 1), upcoming.get(1).getCheckInDate());
    }

    @Test
    void toCalendarFillsPercentAndUpcomingCheckIns() {
        Booking occupied = stay(LocalDate.of(2026, 9, 10), LocalDate.of(2026, 9, 12), BookingStatus.CONFIRMED, Instant.now());
        Booking future = stay(LocalDate.of(2026, 9, 25), LocalDate.of(2026, 9, 27), BookingStatus.CONFIRMED, Instant.now());
        future.setBookingConfirmationCode("SEED-IN");

        ListingCalendarDTO calendar = ListingOccupancy.toCalendar(
                11L,
                YearMonth.of(2026, 9),
                List.of(occupied, future),
                LocalDate.of(2026, 9, 21)
        );

        assertEquals(11L, calendar.getRoomId());
        assertEquals(4, calendar.getOccupiedNightCount());
        assertEquals(30, calendar.getNightsInMonth());
        assertEquals(13.3, calendar.getOccupancyPercent());
        assertEquals(1, calendar.getUpcomingCheckIns().size());
        assertEquals("SEED-IN", calendar.getUpcomingCheckIns().get(0).getBookingConfirmationCode());
    }

    @Test
    void resolveMonthRejectsInvalidMonth() {
        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> ListingOccupancy.resolveMonth(2026, 13, YearMonth.of(2026, 9))
        );
        assertTrue(error.getMessage().contains("calendar month"));
    }

    private static Booking stay(LocalDate checkIn, LocalDate checkOut, BookingStatus status, Instant createdAt) {
        Booking booking = new Booking();
        booking.setCheckInDate(checkIn);
        booking.setCheckOutDate(checkOut);
        booking.setStatus(status);
        booking.setCreatedAt(createdAt);
        return booking;
    }
}
