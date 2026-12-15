-- One spelling per city: the English canonical name used by search (CityAliasResolver).
-- V23 renamed house cities to Russian, so a city filter ("Yerevan") missed those houses.
-- Rows already in English are untouched; on a fresh database this changes nothing.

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
    WHEN 'Երևան' THEN 'Yerevan'
    WHEN 'Սևան' THEN 'Sevan'
    WHEN 'Դիլիջան' THEN 'Dilijan'
    WHEN 'Գյումրի' THEN 'Gyumri'
    ELSE city
END
WHERE city IN ('Ереван', 'Севан', 'Дилижан', 'Гюмри', 'Ванадзор', 'Капан', 'Джермук', 'Цахкадзор',
               'Горис', 'Аштарак', 'Иджеван', 'Երևան', 'Սևան', 'Դիլիջան', 'Գյումրի');

-- hotels has UNIQUE (name, city): rename only where the English pair does not exist yet.
UPDATE hotels h
SET h.city = CASE h.city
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
    ELSE h.city
END
WHERE h.city IN ('Ереван', 'Севан', 'Дилижан', 'Гюмри', 'Ванадзор', 'Капан', 'Джермук', 'Цахкадзор',
                 'Горис', 'Аштарак', 'Иджеван')
  AND NOT EXISTS (
      SELECT 1 FROM (SELECT name, city FROM hotels) existing
      WHERE existing.name = h.name
        AND existing.city = CASE h.city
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
        END
  );
