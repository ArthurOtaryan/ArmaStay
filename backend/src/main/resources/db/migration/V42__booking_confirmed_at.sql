-- When the booking was paid and confirmed. A CANCELLED booking with a value was cancelled after payment, under the
-- cancellation policy (or by the host, an admin, event protection), so its money is settled. Without this mark a repeated
-- payment confirmation or webhook looked like a late payment for an unpaid hold and refunded everything.
ALTER TABLE bookings ADD COLUMN confirmed_at DATETIME(6) NULL;

-- Older cancelled rows do not say whether they were ever confirmed. They are marked as settled, so nothing is refunded
-- automatically twice; a real late payment among them has to be refunded by hand.
UPDATE bookings SET confirmed_at = created_at WHERE status IN ('CONFIRMED', 'CANCELLED');
