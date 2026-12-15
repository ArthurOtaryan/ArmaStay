package com.armastay.entity;

public enum EventStatus {
    PENDING_REVIEW, APPROVED, REJECTED,
    /** Set only by an admin: the event will not happen. Hidden from guests. */
    CANCELLED,
    /** Set only by an admin: moved to new dates (starts_on/ends_on hold them). Still shown, with a note. */
    RESCHEDULED;

    /** Shown to guests and used by search, demand and pricing. */
    public boolean isActive() {
        return this == APPROVED || this == RESCHEDULED;
    }
}
