-- Review trust (docs/agent-tasks/07b_review_trust.md, TRU-1): how independent the authors of reviews are. Reviews are
-- never hidden or deleted because of this; only their weight in the honesty check changes.

-- When the account was made / the listing was first approved. NULL = before this migration: unknown, never suspicious.
ALTER TABLE users ADD COLUMN created_at DATETIME NULL;
ALTER TABLE rooms ADD COLUMN approved_at DATETIME NULL;

-- Salted SHA-256 hashes only: no IP address, no browser string, no card number. Kept apart from bookings so nothing
-- that reads a booking ever sees them, and so they can be deleted on schedule (trust.retention-days).
CREATE TABLE booking_signals (
    booking_id       BIGINT   NOT NULL PRIMARY KEY,
    ip_hash          CHAR(64) NULL,
    device_hash      CHAR(64) NULL,
    card_fingerprint CHAR(64) NULL,
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_booking_signals_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE CASCADE
);
CREATE INDEX idx_booking_signals_created ON booking_signals (created_at);

-- The computed weight of one review in the honesty check, with the reasons (admins only).
CREATE TABLE review_trust (
    review_id   BIGINT        NOT NULL PRIMARY KEY,
    weight      DECIMAL(4, 3) NOT NULL,
    -- the smallest review id of the group of linked reviews of the same listing; its own id when independent
    cluster_id  BIGINT        NOT NULL,
    flags       JSON          NOT NULL,
    computed_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_review_trust_review FOREIGN KEY (review_id) REFERENCES reviews (id) ON DELETE CASCADE,
    CONSTRAINT chk_review_trust_weight CHECK (weight BETWEEN 0 AND 1)
);
