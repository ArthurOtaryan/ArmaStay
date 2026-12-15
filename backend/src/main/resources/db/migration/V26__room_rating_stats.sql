-- Stored review average and count per listing. Search used two correlated AVG/COUNT
-- subqueries per room for every rating filter and rating sort.
-- Kept current by ReviewService (add, update, delete) and DevDataSeeder.

ALTER TABLE rooms
    ADD COLUMN avg_rating DOUBLE NULL,
    ADD COLUMN review_count INT NOT NULL DEFAULT 0;

UPDATE rooms r
SET r.avg_rating = (SELECT AVG(v.rating) FROM reviews v WHERE v.room_id = r.id),
    r.review_count = (SELECT COUNT(*) FROM reviews v WHERE v.room_id = r.id);

CREATE INDEX idx_rooms_rating ON rooms (moderation_status, review_count, avg_rating);
