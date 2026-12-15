package com.armastay.entity;

import com.armastay.exception.OurException;

public final class ModerationNotes {

    public static final int MAX_LENGTH = 500;

    private ModerationNotes() {
    }

    public static String requireRejectReason(String note) {
        if (note == null || note.isBlank()) {
            throw new OurException("Rejection reason is required");
        }
        String trimmed = note.trim();
        if (trimmed.length() > MAX_LENGTH) {
            throw new OurException("Rejection reason is too long");
        }
        return trimmed;
    }
}
