package com.armastay.entity;

import org.junit.jupiter.api.Test;

import com.armastay.exception.OurException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModerationNotesTest {

    @Test
    void requireRejectReason_TrimsNote() {
        assertEquals("Photos are stock images", ModerationNotes.requireRejectReason("  Photos are stock images  "));
    }

    @Test
    void requireRejectReason_BlankIsRequired() {
        OurException blank = assertThrows(OurException.class, () -> ModerationNotes.requireRejectReason("   "));
        assertEquals("Rejection reason is required", blank.getMessage());
        OurException missing = assertThrows(OurException.class, () -> ModerationNotes.requireRejectReason(null));
        assertEquals("Rejection reason is required", missing.getMessage());
    }

    @Test
    void requireRejectReason_RejectsTooLong() {
        String tooLong = "x".repeat(ModerationNotes.MAX_LENGTH + 1);
        OurException error = assertThrows(OurException.class, () -> ModerationNotes.requireRejectReason(tooLong));
        assertEquals("Rejection reason is too long", error.getMessage());
    }
}
