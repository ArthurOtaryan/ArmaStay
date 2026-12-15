package com.armastay.service.hostchat;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class HostThreadBookingPicker {

    private HostThreadBookingPicker() {
    }

    public static Optional<Booking> pick(List<Booking> bookings, Instant now) {
        if (bookings == null || bookings.isEmpty()) {
            return Optional.empty();
        }
        Instant at = now != null ? now : Instant.now();
        List<Booking> live = bookings.stream()
                .filter(booking -> isLive(booking, at))
                .toList();
        List<Booking> pool = live.isEmpty() ? bookings : live;
        return pool.stream().max(Comparator.comparing(Booking::getId, Comparator.nullsLast(Long::compareTo)));
    }

    private static boolean isLive(Booking booking, Instant now) {
        if (booking == null || booking.getStatus() == null) {
            return false;
        }
        BookingStatus status = booking.getStatus();
        return status.occupiesDates(booking.getCreatedAt(), now);
    }
}
