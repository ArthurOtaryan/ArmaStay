-- EVP-3: every switch of a listing's event protection is kept (who, when, on/off). Switching does not send the listing
-- back to moderation (the description does not change), so this log is the record of what guests were promised when.
CREATE TABLE room_event_protection_log (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id    BIGINT   NOT NULL,
    enabled    BOOLEAN  NOT NULL,
    changed_by BIGINT   NULL,
    changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_room_protection_log_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_room_protection_log_user FOREIGN KEY (changed_by) REFERENCES users (id) ON DELETE SET NULL
);
CREATE INDEX idx_room_protection_log_room ON room_event_protection_log (room_id, changed_at);
