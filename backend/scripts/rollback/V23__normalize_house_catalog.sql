-- Manual rollback for db/migration/V23__normalize_house_catalog.sql.
-- Run only against the database state produced by V23.

DELETE FROM room_images
WHERE url REGEXP '^https://picsum\\.photos/seed/(yerevan|sevan|dilijan|gyumri|vanadzor|kapan|jermuk|tsaghkadzor|goris|ashtarak|ijevan|house)-[0-9]+-b/800/600$';

UPDATE rooms
SET city = CASE city
    WHEN 'Ереван' THEN 'Yerevan'
    WHEN 'Севан' THEN 'Sevan'
    WHEN 'Дилижан' THEN 'Dilijan'
    WHEN 'Гюмри' THEN 'Gyumri'
    WHEN 'Ванадзор' THEN 'Vanadzor'
    WHEN 'Капан' THEN 'Kapan'
    WHEN 'Джермук' THEN 'Jermuk'
    WHEN 'Цахкадзор' THEN 'Tsaghkadzor'
    WHEN 'Горис' THEN 'Goris'
    WHEN 'Аштарак' THEN 'Ashtarak'
    WHEN 'Иджеван' THEN 'Ijevan'
    ELSE city
END
WHERE property_kind = 'HOUSE';

UPDATE rooms
SET room_description = NULL
WHERE id = 103
  AND property_kind = 'HOUSE'
  AND room_description = 'Дом в Иджеване рядом с железнодорожным тоннелем, в общине Иджеван Тавушской области. Подходит для спокойной короткой остановки и знакомства с природой региона.';
