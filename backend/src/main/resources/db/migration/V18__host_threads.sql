CREATE TABLE IF NOT EXISTS host_threads (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    guest_id BIGINT NOT NULL,
    host_id BIGINT NOT NULL,
    room_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    last_message_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_host_threads_guest FOREIGN KEY (guest_id) REFERENCES users(id),
    CONSTRAINT fk_host_threads_host FOREIGN KEY (host_id) REFERENCES users(id),
    CONSTRAINT fk_host_threads_room FOREIGN KEY (room_id) REFERENCES rooms(id),
    CONSTRAINT uk_host_threads_guest_room UNIQUE (guest_id, room_id)
);

CREATE INDEX idx_host_threads_host_last ON host_threads(host_id, last_message_at);

CREATE TABLE IF NOT EXISTS host_thread_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    thread_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    read_at DATETIME(6) NULL,
    CONSTRAINT fk_host_thread_messages_thread FOREIGN KEY (thread_id) REFERENCES host_threads(id),
    CONSTRAINT fk_host_thread_messages_sender FOREIGN KEY (sender_id) REFERENCES users(id)
);

CREATE INDEX idx_host_thread_messages_thread_id ON host_thread_messages(thread_id, id);
