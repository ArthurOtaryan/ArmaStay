CREATE TABLE hotels (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(255) NOT NULL,
    city VARCHAR(255) NULL,
    address VARCHAR(512) NULL,
    latitude DOUBLE NULL,
    longitude DOUBLE NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hotels_name_city (name, city)
);

ALTER TABLE rooms
    ADD COLUMN hotel_id BIGINT NULL,
    ADD CONSTRAINT fk_rooms_hotel FOREIGN KEY (hotel_id) REFERENCES hotels (id);

INSERT INTO hotels (name, city, address, latitude, longitude)
SELECT r.hotel_name, r.city, MIN(r.address), MIN(r.latitude), MIN(r.longitude)
FROM rooms r
WHERE r.property_kind = 'HOTEL'
  AND r.hotel_name IS NOT NULL
  AND TRIM(r.hotel_name) <> ''
GROUP BY r.hotel_name, r.city;

UPDATE rooms r
INNER JOIN hotels h
    ON h.name = r.hotel_name
   AND ((h.city IS NULL AND r.city IS NULL) OR h.city = r.city)
SET r.hotel_id = h.id
WHERE r.property_kind = 'HOTEL';
