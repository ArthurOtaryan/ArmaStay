CREATE INDEX idx_rooms_city ON rooms(city);
CREATE INDEX idx_rooms_room_price ON rooms(room_price);
CREATE INDEX idx_rooms_room_type ON rooms(room_type);
CREATE INDEX idx_reviews_room_id ON reviews(room_id);
