-- Event-protected bookings (docs/agent-tasks/03_event_protected_booking.md, EVP-1).
-- Only an admin cancels or reschedules an event; the collector may only flag that an event disappeared from its source.

-- Events: two new statuses and who changed the status, when and why.
-- On a reschedule starts_on/ends_on move to the new dates (search, demand and pricing follow them as they are);
-- original_starts_on/original_ends_on keep the dates the event had when it was first rescheduled.
ALTER TABLE events DROP CHECK chk_events_status;
ALTER TABLE events ADD CONSTRAINT chk_events_status
    CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'CANCELLED', 'RESCHEDULED'));
ALTER TABLE events
    ADD COLUMN original_starts_on        DATE         NULL,
    ADD COLUMN original_ends_on          DATE         NULL,
    ADD COLUMN status_changed_at         DATETIME     NULL,
    ADD COLUMN status_changed_by         BIGINT       NULL,
    ADD COLUMN status_reason             VARCHAR(500) NULL,
    -- the collector no longer sees this approved event at its source: a hint for the admin, nothing changes by itself
    ADD COLUMN missing_from_source_since DATE         NULL,
    ADD CONSTRAINT fk_events_status_changed_by FOREIGN KEY (status_changed_by) REFERENCES users (id) ON DELETE SET NULL;

-- Listings: the host agreed to the event protection rules (off by default).
ALTER TABLE rooms ADD COLUMN event_protection BOOLEAN NOT NULL DEFAULT FALSE;

-- Bookings: the event the guest travels for, and a snapshot of the listing's protection flag at booking time.
ALTER TABLE bookings
    ADD COLUMN linked_event_id BIGINT  NULL,
    ADD COLUMN event_protected BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT fk_bookings_linked_event FOREIGN KEY (linked_event_id) REFERENCES events (id) ON DELETE SET NULL;
CREATE INDEX idx_bookings_linked_event ON bookings (linked_event_id, status);

-- One case per protected booking whose event was cancelled or rescheduled: what was offered, what the guest chose,
-- how it ended. Money operations look at this row first, so running them twice never refunds twice.
CREATE TABLE event_protection_cases (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id      BIGINT        NOT NULL,
    event_id        BIGINT        NOT NULL,
    kind            VARCHAR(20)   NOT NULL,
    -- JSON list of what the guest may choose, e.g. ["REFUND","KEEP"] or ["MOVE","REFUND"]
    offered_options VARCHAR(200)  NOT NULL,
    guest_choice    VARCHAR(10)   NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'OFFERED',
    decide_by       DATE          NOT NULL,
    refund_id       VARCHAR(100)  NULL,
    refund_amount   DECIMAL(10, 2) NULL,
    new_check_in    DATE          NULL,
    new_check_out   DATE          NULL,
    attempts        INT           NOT NULL DEFAULT 0,
    last_error      VARCHAR(500)  NULL,
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at     DATETIME      NULL,
    CONSTRAINT uk_event_protection_cases_booking UNIQUE (booking_id),
    CONSTRAINT fk_event_protection_cases_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE CASCADE,
    CONSTRAINT fk_event_protection_cases_event FOREIGN KEY (event_id) REFERENCES events (id),
    CONSTRAINT chk_event_protection_cases_kind CHECK (kind IN ('CANCELLED', 'RESCHEDULED')),
    CONSTRAINT chk_event_protection_cases_choice CHECK (guest_choice IS NULL OR guest_choice IN ('REFUND', 'MOVE', 'KEEP')),
    CONSTRAINT chk_event_protection_cases_status CHECK (status IN
        ('OFFERED', 'RESOLVED_REFUND', 'RESOLVED_MOVED', 'RESOLVED_KEPT', 'EXPIRED_REFUNDED', 'FAILED')),
    CONSTRAINT chk_event_protection_cases_dates CHECK (new_check_in IS NULL OR new_check_out > new_check_in)
);
CREATE INDEX idx_event_protection_cases_status ON event_protection_cases (status, decide_by);
CREATE INDEX idx_event_protection_cases_event ON event_protection_cases (event_id);
