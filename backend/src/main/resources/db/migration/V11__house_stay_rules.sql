ALTER TABLE rooms
    ADD COLUMN check_in_time TIME NULL,
    ADD COLUMN check_out_time TIME NULL,
    ADD COLUMN min_nights INT NULL,
    ADD COLUMN cancellation_policy VARCHAR(16) NULL,
    ADD COLUMN security_deposit DECIMAL(12, 2) NULL;
