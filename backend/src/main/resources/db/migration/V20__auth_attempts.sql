CREATE TABLE auth_attempts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    attempt_key VARCHAR(190) NOT NULL,
    attempted_at DATETIME(6) NOT NULL,
    INDEX idx_auth_attempt_key_time (attempt_key, attempted_at)
);
