ALTER TABLE rooms
    ADD COLUMN apartment_rooms INT NOT NULL DEFAULT 1;

UPDATE rooms
SET apartment_rooms = 1 + MOD(id - 1, 4);
