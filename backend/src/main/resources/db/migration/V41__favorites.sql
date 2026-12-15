-- Saved listings (docs/agent-tasks/07f_favorites.md, FAV-1).
-- The saved_* columns are a snapshot of what the guest saw when saving: they tell what has changed since then
-- ("-15 USD", a new honesty flag) and keep the card when the listing is hidden or deleted (room_id becomes NULL).
CREATE TABLE favorites (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id             BIGINT         NOT NULL,
    room_id             BIGINT         NULL,
    created_at          DATETIME       NOT NULL,
    note                VARCHAR(200)   NULL,
    saved_title         VARCHAR(255)   NULL,
    saved_city          VARCHAR(255)   NULL,
    saved_photo_url     VARCHAR(255)   NULL,
    saved_price         DECIMAL(19, 2) NULL,
    saved_honesty_index TINYINT        NULL,
    -- {"NOISE": "CONFIRMED", "WIFI": "FLAG"}: what a published honesty report showed guests; {} = nothing
    saved_aspects       JSON           NOT NULL,
    CONSTRAINT uq_favorites_user_room UNIQUE (user_id, room_id),
    CONSTRAINT fk_favorites_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_favorites_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE SET NULL
);
CREATE INDEX idx_favorites_user_created ON favorites (user_id, created_at);
