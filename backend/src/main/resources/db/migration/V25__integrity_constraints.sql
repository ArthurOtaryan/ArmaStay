-- Rules the application already enforces, now also guaranteed by the database (MySQL 8.0.16+).
-- Each cleanup statement below only touches rows that would block its constraint.

-- One review per guest per listing (ReviewService checked this only in code, so two parallel
-- requests could both pass). Keep the oldest review of any duplicate pair.
DELETE r FROM reviews r
JOIN reviews older ON older.user_id = r.user_id AND older.room_id = r.room_id AND older.id < r.id;
ALTER TABLE reviews ADD CONSTRAINT uk_reviews_user_room UNIQUE (user_id, room_id);

ALTER TABLE reviews
    ADD CONSTRAINT chk_reviews_rating CHECK (rating BETWEEN 1 AND 5);

UPDATE rooms SET max_adults = 1 WHERE max_adults < 1;
UPDATE rooms SET max_children = 0 WHERE max_children < 0;
UPDATE rooms SET apartment_rooms = LEAST(GREATEST(apartment_rooms, 1), 4) WHERE apartment_rooms NOT BETWEEN 1 AND 4;
ALTER TABLE rooms
    ADD CONSTRAINT chk_rooms_price CHECK (room_price IS NULL OR room_price > 0),
    ADD CONSTRAINT chk_rooms_adults CHECK (max_adults >= 1),
    ADD CONSTRAINT chk_rooms_children CHECK (max_children >= 0),
    ADD CONSTRAINT chk_rooms_apartment_rooms CHECK (apartment_rooms BETWEEN 1 AND 4),
    ADD CONSTRAINT chk_rooms_min_nights CHECK (min_nights IS NULL OR min_nights >= 1),
    ADD CONSTRAINT chk_rooms_deposit CHECK (security_deposit IS NULL OR security_deposit >= 0),
    ADD CONSTRAINT chk_rooms_property_kind CHECK (property_kind IN ('HOTEL', 'HOUSE')),
    ADD CONSTRAINT chk_rooms_moderation CHECK (moderation_status IN ('PENDING', 'APPROVED', 'REJECTED')),
    ADD CONSTRAINT chk_rooms_cancellation CHECK (cancellation_policy IS NULL OR cancellation_policy IN ('FLEXIBLE', 'MODERATE', 'STRICT'));

ALTER TABLE bookings
    ADD CONSTRAINT chk_bookings_dates CHECK (check_out_date IS NULL OR check_out_date > check_in_date),
    ADD CONSTRAINT chk_bookings_adults CHECK (num_of_adults >= 1),
    ADD CONSTRAINT chk_bookings_children CHECK (num_of_children >= 0),
    ADD CONSTRAINT chk_bookings_total CHECK (total_price IS NULL OR total_price >= 0),
    ADD CONSTRAINT chk_bookings_status CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED'));

ALTER TABLE stay_blocks
    ADD CONSTRAINT chk_stay_blocks_dates CHECK (end_date > start_date);

ALTER TABLE users
    ADD CONSTRAINT chk_users_role CHECK (role IN ('USER', 'LANDLORD', 'ADMIN'));
