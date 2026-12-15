-- "This review text was already tagged" for listing honesty. Each review is tagged by the model once per text
-- (review_hash); a review with no aspects leaves no rows in review_aspect_mentions, so without this marker it
-- would be sent to the model again on every recompute.
CREATE TABLE review_tagging_state (
    review_id     BIGINT       NOT NULL PRIMARY KEY,
    room_id       BIGINT       NOT NULL,
    review_hash   CHAR(64)     NOT NULL,
    mention_count INT          NOT NULL DEFAULT 0,
    model         VARCHAR(100) NULL,
    tagged_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_review_tagging_review FOREIGN KEY (review_id) REFERENCES reviews (id) ON DELETE CASCADE,
    CONSTRAINT fk_review_tagging_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT chk_review_tagging_count CHECK (mention_count >= 0)
);
CREATE INDEX idx_review_tagging_room ON review_tagging_state (room_id);
