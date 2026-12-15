package com.armastay.service.hostchat;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HostThreadBookingPickerTest {

    private final Instant now = Instant.parse("2026-10-30T10:00:00Z");

    @Test
    void emptyListYieldsNothing() {
        assertTrue(HostThreadBookingPicker.pick(List.of(), now).isEmpty());
        assertTrue(HostThreadBookingPicker.pick(null, now).isEmpty());
    }

    @Test
    void liveBookingBeatsCancelled() {
        Booking cancelled = booking(4L, BookingStatus.CANCELLED, now.minus(1, ChronoUnit.DAYS));
        Booking confirmed = booking(2L, BookingStatus.CONFIRMED, now.minus(2, ChronoUnit.DAYS));

        Optional<Booking> picked = HostThreadBookingPicker.pick(List.of(cancelled, confirmed), now);

        assertTrue(picked.isPresent());
        assertEquals(2L, picked.get().getId());
    }

    @Test
    void twoLiveBookingsUseTheHigherId() {
        Booking confirmed = booking(2L, BookingStatus.CONFIRMED, now.minus(2, ChronoUnit.DAYS));
        Booking pending = booking(5L, BookingStatus.PENDING_PAYMENT, now.minus(5, ChronoUnit.MINUTES));

        Optional<Booking> picked = HostThreadBookingPicker.pick(List.of(confirmed, pending), now);

        assertTrue(picked.isPresent());
        assertEquals(5L, picked.get().getId());
    }

    @Test
    void onlyCancelledUsesTheHigherId() {
        Booking older = booking(3L, BookingStatus.CANCELLED, now.minus(3, ChronoUnit.DAYS));
        Booking newer = booking(9L, BookingStatus.CANCELLED, now.minus(1, ChronoUnit.HOURS));

        Optional<Booking> picked = HostThreadBookingPicker.pick(List.of(older, newer), now);

        assertTrue(picked.isPresent());
        assertEquals(9L, newer.getId());
        assertEquals(9L, picked.get().getId());
    }

    @Test
    void expiredPendingDoesNotBeatConfirmed() {
        Booking expired = booking(8L, BookingStatus.PENDING_PAYMENT, now.minus(20, ChronoUnit.MINUTES));
        Booking confirmed = booking(1L, BookingStatus.CONFIRMED, now.minus(5, ChronoUnit.DAYS));

        Optional<Booking> picked = HostThreadBookingPicker.pick(List.of(expired, confirmed), now);

        assertTrue(picked.isPresent());
        assertEquals(1L, picked.get().getId());
    }

    private Booking booking(Long id, BookingStatus status, Instant createdAt) {
        Booking booking = new Booking();
        booking.setId(id);
        booking.setStatus(status);
        booking.setCreatedAt(createdAt);
        booking.setBookingConfirmationCode("CODE-" + id);
        return booking;
    }
}
