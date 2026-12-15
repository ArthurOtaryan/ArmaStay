-- Moderator reason shown to the host after REJECTED. Cleared on approve.
ALTER TABLE rooms
    ADD COLUMN moderation_note VARCHAR(500) NULL;
