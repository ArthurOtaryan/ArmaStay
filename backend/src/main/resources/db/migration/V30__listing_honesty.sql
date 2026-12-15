-- Listing honesty: what the host promises in the description, what guests say about it in reviews,
-- and the report the code builds from both. The model only fills claims and mentions (with exact quotes);
-- statuses and the index are computed by HonestyAggregator, never by the model.

-- One row per checkable promise found in rooms.room_description.
CREATE TABLE listing_claims (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id          BIGINT       NOT NULL,
    aspect           VARCHAR(30)  NOT NULL,
    claim_text       VARCHAR(300) NOT NULL,
    -- exact substring of the description the claim was read from
    source_quote     VARCHAR(500) NOT NULL,
    -- SHA-256 of the description the claims were extracted from; a new hash means re-extract
    description_hash CHAR(64)     NOT NULL,
    model            VARCHAR(100) NULL,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_listing_claims_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT chk_listing_claims_aspect CHECK (aspect IN ('NOISE', 'CLEANLINESS', 'WIFI', 'LOCATION', 'VIEW',
        'HEATING_COOLING', 'PARKING', 'KITCHEN_EQUIPMENT', 'SPACE_CAPACITY', 'BEDS_COMFORT', 'HOST_COMMUNICATION',
        'PHOTOS_MATCH', 'BREAKFAST_FOOD', 'CHECK_IN'))
);
CREATE INDEX idx_listing_claims_room ON listing_claims (room_id);

-- What one review says about one aspect. Each review is tagged once (cached by review_hash).
CREATE TABLE review_aspect_mentions (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    review_id   BIGINT       NOT NULL,
    room_id     BIGINT       NOT NULL,
    aspect      VARCHAR(30)  NOT NULL,
    stance      VARCHAR(20)  NOT NULL,
    -- exact substring of the review text
    quote       VARCHAR(500) NOT NULL,
    review_hash CHAR(64)     NOT NULL,
    model       VARCHAR(100) NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_review_mentions_review FOREIGN KEY (review_id) REFERENCES reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_mentions_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT chk_review_mentions_aspect CHECK (aspect IN ('NOISE', 'CLEANLINESS', 'WIFI', 'LOCATION', 'VIEW',
        'HEATING_COOLING', 'PARKING', 'KITCHEN_EQUIPMENT', 'SPACE_CAPACITY', 'BEDS_COMFORT', 'HOST_COMMUNICATION',
        'PHOTOS_MATCH', 'BREAKFAST_FOOD', 'CHECK_IN')),
    CONSTRAINT chk_review_mentions_stance CHECK (stance IN ('SUPPORTS', 'CONTRADICTS', 'NEUTRAL'))
);
CREATE INDEX idx_review_mentions_room_aspect ON review_aspect_mentions (room_id, aspect);
CREATE INDEX idx_review_mentions_review ON review_aspect_mentions (review_id);

-- The computed report: the host sees DRAFT_FOR_HOST first; guests only see PUBLISHED.
CREATE TABLE listing_honesty_reports (
    room_id          BIGINT      NOT NULL PRIMARY KEY,
    -- 0..100, NULL when fewer than two promises have enough reviews
    honesty_index    TINYINT     NULL,
    report_json      TEXT        NOT NULL,
    status           VARCHAR(20) NOT NULL DEFAULT 'DRAFT_FOR_HOST',
    host_notified_at DATETIME    NULL,
    publish_after    DATE        NULL,
    generated_at     DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_honesty_reports_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT chk_honesty_reports_index CHECK (honesty_index IS NULL OR honesty_index BETWEEN 0 AND 100),
    CONSTRAINT chk_honesty_reports_status CHECK (status IN ('DRAFT_FOR_HOST', 'PUBLISHED'))
);
CREATE INDEX idx_honesty_reports_status ON listing_honesty_reports (status, publish_after);

-- Human decisions on a flag: an admin dismissed it, or the host replied publicly.
CREATE TABLE honesty_flag_overrides (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id    BIGINT       NOT NULL,
    aspect     VARCHAR(30)  NOT NULL,
    action     VARCHAR(20)  NOT NULL,
    text       VARCHAR(500) NULL,
    user_id    BIGINT       NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_honesty_overrides_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_honesty_overrides_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_honesty_overrides_aspect CHECK (aspect IN ('NOISE', 'CLEANLINESS', 'WIFI', 'LOCATION', 'VIEW',
        'HEATING_COOLING', 'PARKING', 'KITCHEN_EQUIPMENT', 'SPACE_CAPACITY', 'BEDS_COMFORT', 'HOST_COMMUNICATION',
        'PHOTOS_MATCH', 'BREAKFAST_FOOD', 'CHECK_IN')),
    CONSTRAINT chk_honesty_overrides_action CHECK (action IN ('DISMISSED', 'HOST_REPLY'))
);
CREATE INDEX idx_honesty_overrides_room_aspect ON honesty_flag_overrides (room_id, aspect);
