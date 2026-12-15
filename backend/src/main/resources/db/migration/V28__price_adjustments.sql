-- Event-based price suggestions for hosts. The system only suggests; a price changes only after
-- the host accepts (status ACCEPTED), and only for that night of that listing.
CREATE TABLE price_adjustments (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id         BIGINT        NOT NULL,
    stay_date       DATE          NOT NULL,
    base_price      DECIMAL(19, 2) NOT NULL,
    multiplier      DECIMAL(4, 2) NOT NULL,
    suggested_price DECIMAL(19, 2) NOT NULL,
    reason_text     VARCHAR(500)  NULL,
    event_id        BIGINT        NULL,
    event_km        DOUBLE        NULL,
    status          VARCHAR(20)   NOT NULL DEFAULT 'SUGGESTED',
    created_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_at      DATETIME      NULL,
    CONSTRAINT uk_price_adjustments_room_date UNIQUE (room_id, stay_date),
    CONSTRAINT fk_price_adjustments_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_price_adjustments_event FOREIGN KEY (event_id) REFERENCES events (id) ON DELETE SET NULL,
    CONSTRAINT chk_price_adjustments_status CHECK (status IN ('SUGGESTED', 'ACCEPTED', 'REJECTED', 'EXPIRED')),
    CONSTRAINT chk_price_adjustments_multiplier CHECK (multiplier >= 1.00 AND multiplier <= 3.00),
    CONSTRAINT chk_price_adjustments_prices CHECK (base_price > 0 AND suggested_price > 0)
);

CREATE INDEX idx_price_adjustments_room_status ON price_adjustments (room_id, status, stay_date);
