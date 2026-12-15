package com.armastay.trust;

/** Why a review weighs less in the honesty check. Admins see the flags; hosts and guests never do. */
public enum TrustFlag {
    /** The author rents out the same kind of place nearby: weight 0. */
    COMPETITOR,
    /** The account was young when the stay was booked. */
    NEW_ACCOUNT,
    /** The author's first stay on the platform. */
    FIRST_STAY,
    /** The author gives almost everyone 1-2 stars. */
    SERIAL_NEGATIVE,
    /** Shares a card, a rare device, or an IP address with overlapping dates with another author: one vote together. */
    LINKED_ACCOUNTS,
    /** Written during an unusual wave of bad reviews of this listing. */
    BURST,
    /** An admin decided the review counts in full. */
    COUNTED_BY_ADMIN,
    /** An admin decided the review does not count in the honesty check: weight 0. */
    EXCLUDED_BY_ADMIN
}
