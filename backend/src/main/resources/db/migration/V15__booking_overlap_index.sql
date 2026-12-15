CREATE INDEX idx_bookings_room_status_dates
    ON bookings (room_id, status, check_in_date, check_out_date);

CREATE INDEX idx_bookings_status_created
    ON bookings (status, created_at);
