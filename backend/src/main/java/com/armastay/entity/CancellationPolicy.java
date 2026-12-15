package com.armastay.entity;

public enum CancellationPolicy {
    FLEXIBLE,
    MODERATE,
    STRICT;

    public static CancellationPolicy fromParam(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return CancellationPolicy.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ignored) {
            throw new IllegalArgumentException("Cancellation policy must be FLEXIBLE, MODERATE or STRICT");
        }
    }
}
