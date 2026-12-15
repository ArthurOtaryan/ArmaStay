-- Listing amenities (docs/agent-tasks/07c_amenities.md, AMN-1).
-- The catalog itself lives in code (resources/amenities/catalog.json): a new amenity needs no migration,
-- so code is a plain VARCHAR without a CHECK list. detail is the host's short note (Wi-Fi speed, FREE/PAID parking,
-- ALL_ROOMS/ONE_ROOM air conditioning), checked against the catalog in AmenityCatalog.

CREATE TABLE room_amenities (
    room_id BIGINT      NOT NULL,
    code    VARCHAR(40) NOT NULL,
    detail  VARCHAR(40) NULL,
    PRIMARY KEY (room_id, code),
    CONSTRAINT fk_room_amenities_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE
);
-- Search "with Wi-Fi AND parking": WHERE code IN (...) GROUP BY room_id reads this index only.
CREATE INDEX idx_room_amenities_code_room ON room_amenities (code, room_id);

-- What the admin last approved: the moderation card shows the difference to room_amenities.
CREATE TABLE room_amenities_approved (
    room_id BIGINT      NOT NULL,
    code    VARCHAR(40) NOT NULL,
    detail  VARCHAR(40) NULL,
    PRIMARY KEY (room_id, code),
    CONSTRAINT fk_room_amenities_approved_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE
);
