-- Events in Armenia (concerts, festivals, sport) found by the LLM extractor or entered by an admin.
-- Nothing reaches guests or hosts until an admin approves it (status APPROVED).
CREATE TABLE events (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    title                 VARCHAR(255)  NOT NULL,
    title_normalized      VARCHAR(255)  NOT NULL,
    category              VARCHAR(20)   NOT NULL,
    starts_on             DATE          NOT NULL,
    ends_on               DATE          NOT NULL,
    city                  VARCHAR(100)  NOT NULL,
    venue_name            VARCHAR(255)  NULL,
    latitude              DOUBLE        NULL,
    longitude             DOUBLE        NULL,
    -- true when the venue is not in the catalog and the coordinates are the city centre
    venue_approximate     BOOLEAN       NOT NULL DEFAULT FALSE,
    expected_attendance   INT           NULL,
    audience_scope        VARCHAR(20)   NOT NULL DEFAULT 'LOCAL',
    popularity            TINYINT       NOT NULL DEFAULT 1,
    extraction_confidence DECIMAL(3, 2) NULL,
    popularity_reason     VARCHAR(500)  NULL,
    source_name           VARCHAR(100)  NULL,
    source_url            VARCHAR(1000) NULL,
    source_excerpt        TEXT          NULL,
    status                VARCHAR(20)   NOT NULL DEFAULT 'PENDING_REVIEW',
    is_demo               BOOLEAN       NOT NULL DEFAULT FALSE,
    created_at            DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_events_title_date_city UNIQUE (title_normalized, starts_on, city),
    CONSTRAINT chk_events_category CHECK (category IN ('CONCERT', 'FESTIVAL', 'SPORT', 'CONFERENCE', 'HOLIDAY', 'OTHER')),
    CONSTRAINT chk_events_scope CHECK (audience_scope IN ('LOCAL', 'NATIONAL', 'INTERNATIONAL', 'DIASPORA')),
    CONSTRAINT chk_events_status CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_events_popularity CHECK (popularity BETWEEN 1 AND 5),
    CONSTRAINT chk_events_confidence CHECK (extraction_confidence IS NULL OR extraction_confidence BETWEEN 0 AND 1),
    CONSTRAINT chk_events_dates CHECK (ends_on >= starts_on),
    CONSTRAINT chk_events_attendance CHECK (expected_attendance IS NULL OR expected_attendance > 0)
);

CREATE INDEX idx_events_status_starts ON events (status, starts_on);
CREATE INDEX idx_events_city_starts ON events (city, starts_on);
