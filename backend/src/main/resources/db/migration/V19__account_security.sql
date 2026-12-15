ALTER TABLE users
    ADD COLUMN token_version INT NOT NULL DEFAULT 0;

CREATE TABLE password_reset_codes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    code_hash VARCHAR(255) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_password_reset_email UNIQUE (email)
);
