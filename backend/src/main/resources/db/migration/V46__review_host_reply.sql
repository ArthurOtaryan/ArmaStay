-- The host's public answer under a guest review (one per review; the host may edit or remove it).
ALTER TABLE reviews
    ADD COLUMN host_reply    VARCHAR(1000) NULL,
    ADD COLUMN host_reply_at DATETIME      NULL;
