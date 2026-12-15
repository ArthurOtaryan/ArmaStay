-- Landlord ownership, listing moderation, and a proper image gallery.
-- Existing catalog rooms stay publicly visible: APPROVED, no owner.

ALTER TABLE rooms
    ADD COLUMN owner_id BIGINT NULL,
    ADD COLUMN moderation_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED';

ALTER TABLE rooms
    ADD CONSTRAINT fk_rooms_owner FOREIGN KEY (owner_id) REFERENCES users (id) ON DELETE SET NULL;

CREATE INDEX idx_rooms_owner_id ON rooms (owner_id);
CREATE INDEX idx_rooms_moderation_status ON rooms (moderation_status);

ALTER TABLE rooms
    MODIFY COLUMN room_photo_url VARCHAR(512),
    MODIFY COLUMN room_description VARCHAR(2000);

CREATE TABLE room_images (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    url VARCHAR(512) NOT NULL,
    cloudinary_public_id VARCHAR(255) NULL,
    display_order INT NOT NULL DEFAULT 0,
    is_primary TINYINT(1) NOT NULL DEFAULT 0,
    CONSTRAINT fk_room_images_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE
);

CREATE INDEX idx_room_images_room_id ON room_images (room_id);

INSERT INTO room_images (room_id, url, display_order, is_primary)
SELECT id, room_photo_url, 0, 1
FROM rooms
WHERE room_photo_url IS NOT NULL
  AND TRIM(room_photo_url) <> '';
