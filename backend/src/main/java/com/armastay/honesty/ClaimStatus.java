package com.armastay.honesty;

/** Verdict on one promise, computed by {@link HonestyAggregator} (never by the model). */
public enum ClaimStatus {
    /** Guests mostly agree with the promise. */
    CONFIRMED,
    /** At least min-contradictions guests and a clear weighted majority say otherwise. */
    CONTRADICTED,
    /** Some guests disagree, not enough to call it contradicted. */
    DISPUTED,
    /** Too few reviews talk about it. */
    NO_DATA
}
