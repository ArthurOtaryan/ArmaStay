-- LLM summary of a listing's reviews ("what guests praise / complain about"), in EN, RU and HY.
-- One row per listing, rebuilt after reviews change. If the provider is down the old row stays or none exists.
CREATE TABLE review_summaries (
    room_id      BIGINT       NOT NULL PRIMARY KEY,
    summary_json TEXT         NOT NULL,
    review_count INT          NOT NULL,
    model        VARCHAR(100) NULL,
    generated_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_review_summaries_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT chk_review_summaries_count CHECK (review_count >= 0)
);
