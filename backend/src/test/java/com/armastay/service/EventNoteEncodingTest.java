package com.armastay.service;

import com.armastay.service.hostchat.HostThreadBookingNote;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** EVP-4: event notes in the guest-host thread survive a round trip and never look like a booking status line. */
class EventNoteEncodingTest {

    @Test
    void eventNotesRoundTripAndAreNotReadAsBookingLines() {
        String note = HostThreadBookingNote.encodeEvent("MOVED", "ABC123", "Rock | Night", LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 22));
        HostThreadBookingNote.EventLine line = HostThreadBookingNote.decodeEvent(note).orElseThrow();
        assertEquals("MOVED", line.kind());
        assertEquals("ABC123", line.code());
        assertEquals("Rock / Night", line.eventTitle(), "the separator cannot break the note");
        assertEquals(LocalDate.of(2026, 12, 20), line.newCheckIn());
        assertTrue(HostThreadBookingNote.decode(note).isEmpty(), "not a booking status line");

        HostThreadBookingNote.EventLine noDates = HostThreadBookingNote.decodeEvent(
                HostThreadBookingNote.encodeEvent("REFUNDED", "X1", "Gala", null, null)).orElseThrow();
        assertNull(noDates.newCheckIn());
        assertTrue(HostThreadBookingNote.decodeEvent("CONFIRMED|2026-12-01|2026-12-03|X1").isEmpty());
    }
}
