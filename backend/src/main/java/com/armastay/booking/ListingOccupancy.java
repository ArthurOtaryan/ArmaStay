package com.armastay.booking;

import com.armastay.dto.CalendarStayDTO;
import com.armastay.dto.ListingCalendarDTO;
import com.armastay.entity.Booking;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

public final class ListingOccupancy {

    public static final int UPCOMING_CHECKIN_LIMIT = 5;

    private ListingOccupancy() {
    }

    public static YearMonth resolveMonth(Integer year, Integer month, YearMonth fallback) {
        YearMonth now = fallback != null ? fallback : YearMonth.now();
        int resolvedYear = year != null ? year : now.getYear();
        int resolvedMonth = month != null ? month : now.getMonthValue();
        try {
            return YearMonth.of(resolvedYear, resolvedMonth);
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("year and month must be a real calendar month");
        }
    }

    public static ListingCalendarDTO toCalendar(Long roomId, YearMonth month, List<Booking> bookings, LocalDate today) {
        if (month == null) {
            throw new IllegalArgumentException("year and month must be a real calendar month");
        }
        List<LocalDate> nights = occupiedNights(bookings, month);
        ListingCalendarDTO calendar = new ListingCalendarDTO();
        calendar.setRoomId(roomId);
        calendar.setYear(month.getYear());
        calendar.setMonth(month.getMonthValue());
        calendar.setOccupiedDates(nights.stream().map(LocalDate::toString).toList());
        calendar.setOccupiedNightCount(nights.size());
        calendar.setNightsInMonth(month.lengthOfMonth());
        calendar.setOccupancyPercent(occupancyPercent(nights.size(), month));
        calendar.setStays(occupyingStays(bookings, month));
        calendar.setUpcomingCheckIns(upcomingCheckIns(bookings, today != null ? today : LocalDate.now(), UPCOMING_CHECKIN_LIMIT));
        return calendar;
    }

    public static double occupancyPercent(int occupiedNightCount, YearMonth month) {
        if (month == null) {
            return 0d;
        }
        int days = month.lengthOfMonth();
        if (days <= 0 || occupiedNightCount <= 0) {
            return 0d;
        }
        int occupied = Math.min(occupiedNightCount, days);
        return Math.round(occupied * 1000.0 / days) / 10.0;
    }

    public static List<LocalDate> occupiedNights(List<Booking> bookings, YearMonth month) {
        if (bookings == null || month == null) {
            return List.of();
        }
        TreeSet<LocalDate> nights = new TreeSet<>();
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.plusMonths(1).atDay(1);
        for (Booking booking : bookings) {
            if (booking == null || !booking.occupiesDates()) {
                continue;
            }
            LocalDate checkIn = booking.getCheckInDate();
            LocalDate checkOut = booking.getCheckOutDate();
            if (checkIn == null || checkOut == null || !checkIn.isBefore(checkOut)) {
                continue;
            }
            LocalDate day = checkIn.isBefore(monthStart) ? monthStart : checkIn;
            LocalDate last = checkOut.isAfter(monthEnd) ? monthEnd : checkOut;
            while (day.isBefore(last)) {
                nights.add(day);
                day = day.plusDays(1);
            }
        }
        return List.copyOf(nights);
    }

    public static List<CalendarStayDTO> occupyingStays(List<Booking> bookings, YearMonth month) {
        if (bookings == null || month == null) {
            return List.of();
        }
        LocalDate monthStart = month.atDay(1);
        LocalDate monthEnd = month.plusMonths(1).atDay(1);
        List<CalendarStayDTO> stays = new ArrayList<>();
        for (Booking booking : bookings) {
            if (booking == null || !booking.occupiesDates()) {
                continue;
            }
            LocalDate checkIn = booking.getCheckInDate();
            LocalDate checkOut = booking.getCheckOutDate();
            if (checkIn == null || checkOut == null || !checkIn.isBefore(checkOut)) {
                continue;
            }
            if (!checkIn.isBefore(monthEnd) || !monthStart.isBefore(checkOut)) {
                continue;
            }
            stays.add(toStay(booking));
        }
        return List.copyOf(stays);
    }

    public static List<CalendarStayDTO> upcomingCheckIns(List<Booking> bookings, LocalDate fromDate, int limit) {
        if (bookings == null || fromDate == null || limit <= 0) {
            return List.of();
        }
        return bookings.stream()
                .filter(booking -> booking != null && booking.occupiesDates())
                .filter(booking -> {
                    LocalDate checkIn = booking.getCheckInDate();
                    LocalDate checkOut = booking.getCheckOutDate();
                    return checkIn != null && checkOut != null && checkIn.isBefore(checkOut) && !checkIn.isBefore(fromDate);
                })
                .sorted(Comparator.comparing(Booking::getCheckInDate)
                        .thenComparing(Booking::getCheckOutDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(limit)
                .map(ListingOccupancy::toStay)
                .toList();
    }

    private static CalendarStayDTO toStay(Booking booking) {
        CalendarStayDTO stay = new CalendarStayDTO();
        stay.setCheckInDate(booking.getCheckInDate());
        stay.setCheckOutDate(booking.getCheckOutDate());
        stay.setStatus(booking.getStatus());
        stay.setBookingConfirmationCode(booking.getBookingConfirmationCode());
        return stay;
    }
}
