-- Normalize existing house catalog records only.
-- No rows are inserted into rooms.

UPDATE rooms
SET city = CASE city
    WHEN 'Yerevan' THEN 'Ереван'
    WHEN 'Sevan' THEN 'Севан'
    WHEN 'Dilijan' THEN 'Дилижан'
    WHEN 'Gyumri' THEN 'Гюмри'
    WHEN 'Vanadzor' THEN 'Ванадзор'
    WHEN 'Kapan' THEN 'Капан'
    WHEN 'Jermuk' THEN 'Джермук'
    WHEN 'Tsaghkadzor' THEN 'Цахкадзор'
    WHEN 'Goris' THEN 'Горис'
    WHEN 'Ashtarak' THEN 'Аштарак'
    WHEN 'Ijevan' THEN 'Иджеван'
    ELSE city
END
WHERE property_kind = 'HOUSE';

UPDATE rooms
SET room_description = 'Дом в Иджеване рядом с железнодорожным тоннелем, в общине Иджеван Тавушской области. Подходит для спокойной короткой остановки и знакомства с природой региона.'
WHERE id = 103
  AND property_kind = 'HOUSE'
  AND (room_description IS NULL OR CHAR_LENGTH(TRIM(room_description)) < 40);

INSERT INTO room_images (room_id, url, display_order, is_primary)
SELECT r.id,
       CONCAT(
           'https://picsum.photos/seed/',
           CASE r.city
               WHEN 'Ереван' THEN 'yerevan'
               WHEN 'Севан' THEN 'sevan'
               WHEN 'Дилижан' THEN 'dilijan'
               WHEN 'Гюмри' THEN 'gyumri'
               WHEN 'Ванадзор' THEN 'vanadzor'
               WHEN 'Капан' THEN 'kapan'
               WHEN 'Джермук' THEN 'jermuk'
               WHEN 'Цахкадзор' THEN 'tsaghkadzor'
               WHEN 'Горис' THEN 'goris'
               WHEN 'Аштарак' THEN 'ashtarak'
               WHEN 'Иджеван' THEN 'ijevan'
               ELSE 'house'
           END,
           '-', r.id, '-b/800/600'
       ),
       1,
       0
FROM rooms r
WHERE r.property_kind = 'HOUSE'
  AND (SELECT COUNT(*) FROM room_images i WHERE i.room_id = r.id) < 2
  AND NOT EXISTS (
      SELECT 1
      FROM room_images existing
      WHERE existing.url = CONCAT(
          'https://picsum.photos/seed/',
          CASE r.city
              WHEN 'Ереван' THEN 'yerevan'
              WHEN 'Севан' THEN 'sevan'
              WHEN 'Дилижан' THEN 'dilijan'
              WHEN 'Гюмри' THEN 'gyumri'
              WHEN 'Ванадзор' THEN 'vanadzor'
              WHEN 'Капан' THEN 'kapan'
              WHEN 'Джермук' THEN 'jermuk'
              WHEN 'Цахкадзор' THEN 'tsaghkadzor'
              WHEN 'Горис' THEN 'goris'
              WHEN 'Аштарак' THEN 'ashtarak'
              WHEN 'Иджеван' THEN 'ijevan'
              ELSE 'house'
          END,
          '-', r.id, '-b/800/600'
      )
  );
