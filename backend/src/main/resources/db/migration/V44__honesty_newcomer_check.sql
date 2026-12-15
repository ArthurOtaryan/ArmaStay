-- TRU-6: the listing has a flag that only the new-account and first-stay factors took away. It waits for an admin instead
-- of disappearing. Filled when the report is computed again (after a review, an admin's decision or the weekly check).
ALTER TABLE listing_honesty_reports ADD COLUMN newcomer_check BOOLEAN NOT NULL DEFAULT FALSE;
