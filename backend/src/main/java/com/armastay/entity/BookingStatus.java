package com.armastay.entity;

import java.time.Duration;
import java.time.Instant;

public enum BookingStatus {
    PENDING_PAYMENT,
    CONFIRMED,
    CANCELLED;

    public static final Duration PENDING_HOLD = Duration.ofMinutes(15);

    public boolean occupiesDates(Instant createdAt, Instant now) {
        Instant at = now != null ? now : Instant.now();
        return switch (this) {
            case CONFIRMED -> true;
            case PENDING_PAYMENT -> createdAt != null && createdAt.plus(PENDING_HOLD).isAfter(at);
            case CANCELLED -> false;
        };
    }
}
