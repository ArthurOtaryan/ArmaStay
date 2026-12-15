-- Already applied on existing local databases as this version.
-- Kept so Flyway can resolve version 17. New databases get the same unique index.
CREATE UNIQUE INDEX uk_bookings_payment_intent_id ON bookings (payment_intent_id);
