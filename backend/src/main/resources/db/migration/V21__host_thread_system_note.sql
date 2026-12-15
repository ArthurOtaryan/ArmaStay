ALTER TABLE host_thread_messages
    MODIFY sender_id BIGINT NULL,
    ADD COLUMN system_note TINYINT(1) NOT NULL DEFAULT 0;
