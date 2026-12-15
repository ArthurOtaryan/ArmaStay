package com.armastay.service.hostchat;

import com.armastay.entity.Booking;
import com.armastay.entity.BookingStatus;
import com.armastay.entity.HostThread;
import com.armastay.entity.HostThreadMessage;
import com.armastay.entity.Room;
import com.armastay.entity.User;
import com.armastay.repository.HostThreadMessageRepository;
import com.armastay.repository.HostThreadRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HostThreadBookingNoteTest {

    @Mock
    private HostThreadRepository hostThreadRepository;
    @Mock
    private HostThreadMessageRepository hostThreadMessageRepository;

    @Test
    void writesASystemLineWhenTheThreadExists() {
        HostThreadBookingNote note = new HostThreadBookingNote(hostThreadRepository, hostThreadMessageRepository);
        User guest = new User();
        guest.setId(1L);
        Room room = new Room();
        room.setId(8L);
        HostThread thread = new HostThread();
        thread.setId(10L);
        thread.setGuest(guest);
        thread.setRoom(room);
        when(hostThreadRepository.findByGuestIdAndRoomId(1L, 8L)).thenReturn(Optional.of(thread));
        when(hostThreadMessageRepository.save(any(HostThreadMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        note.record(booking(guest, room, BookingStatus.CONFIRMED));

        ArgumentCaptor<HostThreadMessage> captor = ArgumentCaptor.forClass(HostThreadMessage.class);
        verify(hostThreadMessageRepository).save(captor.capture());
        HostThreadMessage saved = captor.getValue();
        assertTrue(saved.isSystemNote());
        assertNull(saved.getSender());
        assertEquals("CONFIRMED|2026-10-31|2026-11-03|SEED-HOST-INCOMING", saved.getContent());
        verify(hostThreadRepository).save(thread);
    }

    @Test
    void skipsWhenThereIsNoThread() {
        HostThreadBookingNote note = new HostThreadBookingNote(hostThreadRepository, hostThreadMessageRepository);
        User guest = new User();
        guest.setId(1L);
        Room room = new Room();
        room.setId(8L);
        when(hostThreadRepository.findByGuestIdAndRoomId(1L, 8L)).thenReturn(Optional.empty());

        note.record(booking(guest, room, BookingStatus.CANCELLED));

        verify(hostThreadMessageRepository, never()).save(any());
    }

    @Test
    void decodeRoundTrip() {
        String encoded = HostThreadBookingNote.encode(
                BookingStatus.CANCELLED,
                LocalDate.of(2026, 10, 31),
                LocalDate.of(2026, 11, 3),
                "SEED-HOST-INCOMING"
        );

        HostThreadBookingNote.StatusLine line = HostThreadBookingNote.decode(encoded).orElseThrow();

        assertEquals(BookingStatus.CANCELLED, line.status());
        assertEquals(LocalDate.of(2026, 10, 31), line.checkIn());
        assertEquals(LocalDate.of(2026, 11, 3), line.checkOut());
        assertEquals("SEED-HOST-INCOMING", line.code());
        assertFalse(HostThreadBookingNote.decode("hello").isPresent());
    }

    private Booking booking(User guest, Room room, BookingStatus status) {
        Booking booking = new Booking();
        booking.setId(4L);
        booking.setUser(guest);
        booking.setRoom(room);
        booking.setStatus(status);
        booking.setCheckInDate(LocalDate.of(2026, 10, 31));
        booking.setCheckOutDate(LocalDate.of(2026, 11, 3));
        booking.setBookingConfirmationCode("SEED-HOST-INCOMING");
        return booking;
    }
}
