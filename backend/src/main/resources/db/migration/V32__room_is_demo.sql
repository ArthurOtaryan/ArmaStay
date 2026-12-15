-- HON-8: invented demo listings (dev profile only) are marked like demo events, so they can be told apart and removed.
ALTER TABLE rooms ADD COLUMN is_demo BOOLEAN NOT NULL DEFAULT FALSE;
