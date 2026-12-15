-- EVP-4: a case can end without money moving: the booking was already cancelled another way, or the stay has started.
ALTER TABLE event_protection_cases DROP CHECK chk_event_protection_cases_status;
ALTER TABLE event_protection_cases ADD CONSTRAINT chk_event_protection_cases_status CHECK (status IN
    ('OFFERED', 'RESOLVED_REFUND', 'RESOLVED_MOVED', 'RESOLVED_KEPT', 'EXPIRED_REFUNDED', 'FAILED', 'CLOSED'));
