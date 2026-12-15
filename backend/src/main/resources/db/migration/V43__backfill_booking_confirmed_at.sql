-- V42 filled confirmed_at once, but until now no code set it, so bookings made after V42 have no value. Same rule as V42:
-- a cancelled row does not say whether it was ever confirmed, so it counts as settled and nothing is refunded twice.
-- A real late payment among these cancelled rows has to be refunded by hand.
UPDATE bookings SET confirmed_at = created_at WHERE confirmed_at IS NULL AND status IN ('CONFIRMED', 'CANCELLED');
