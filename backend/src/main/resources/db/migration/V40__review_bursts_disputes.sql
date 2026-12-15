-- Waves of bad reviews, host disputes and admin decisions (docs/agent-tasks/07b_review_trust.md, TRU-4).

-- An unusual wave of 1-2 star reviews. While it is OPEN, the bad reviews written since window_start do not vote in the
-- honesty check; everything guests already saw stays. After the admin's check they vote like any other review.
CREATE TABLE listing_review_bursts (
    room_id         BIGINT       NOT NULL PRIMARY KEY,
    status          VARCHAR(10)  NOT NULL,
    window_start    DATETIME     NOT NULL,
    negative_count  INT          NOT NULL,
    -- bad reviews per window this listing usually gets (previous 90 days)
    usual_count     DECIMAL(6, 2) NOT NULL,
    detected_at     DATETIME     NOT NULL,
    closed_at       DATETIME     NULL,
    closed_by       BIGINT       NULL,
    note            VARCHAR(500) NULL,
    CONSTRAINT fk_review_bursts_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_bursts_admin FOREIGN KEY (closed_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_review_bursts_status CHECK (status IN ('OPEN', 'CLOSED'))
);

-- One dispute per review; the host sees only its status and the admin's reason.
CREATE TABLE review_disputes (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id    BIGINT       NOT NULL,
    review_id  BIGINT       NOT NULL,
    host_id    BIGINT       NULL,
    text       VARCHAR(500) NOT NULL,
    status     VARCHAR(10)  NOT NULL DEFAULT 'OPEN',
    created_at DATETIME     NOT NULL,
    decided_at DATETIME     NULL,
    reason     VARCHAR(500) NULL,
    CONSTRAINT uq_review_disputes_review UNIQUE (review_id),
    CONSTRAINT fk_review_disputes_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_disputes_review FOREIGN KEY (review_id) REFERENCES reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_disputes_host FOREIGN KEY (host_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_review_disputes_status CHECK (status IN ('OPEN', 'COUNTED', 'EXCLUDED'))
);
CREATE INDEX idx_review_disputes_room ON review_disputes (room_id, created_at);
CREATE INDEX idx_review_disputes_status ON review_disputes (status, created_at);

-- Journal of admin decisions, never updated; the newest one of a review is in force.
CREATE TABLE review_trust_decisions (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    review_id  BIGINT       NOT NULL,
    counts     BOOLEAN      NOT NULL,
    reason     VARCHAR(500) NOT NULL,
    admin_id   BIGINT       NULL,
    created_at DATETIME     NOT NULL,
    CONSTRAINT fk_trust_decisions_review FOREIGN KEY (review_id) REFERENCES reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_trust_decisions_admin FOREIGN KEY (admin_id) REFERENCES users (id) ON DELETE SET NULL
);
CREATE INDEX idx_trust_decisions_review ON review_trust_decisions (review_id, id);
