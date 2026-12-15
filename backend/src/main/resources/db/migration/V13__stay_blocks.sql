CREATE TABLE stay_blocks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    room_id BIGINT NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    reason VARCHAR(20) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_stay_blocks_room_dates (room_id, start_date, end_date),
    CONSTRAINT fk_stay_blocks_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE
);
