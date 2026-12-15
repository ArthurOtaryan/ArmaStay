package com.armastay.entity;

/** Life of an event protection case (state diagram: README.md). */
public enum ProtectionCaseStatus {
    OFFERED, RESOLVED_REFUND, RESOLVED_MOVED, RESOLVED_KEPT, EXPIRED_REFUNDED, FAILED,
    /** Ended without money: the booking had been cancelled another way, or the stay had started. */
    CLOSED;

    public boolean isFinal() {
        return this != OFFERED && this != FAILED;
    }
}
