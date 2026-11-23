-- Trainings are empty when this migration is introduced; every new row requires all three languages.
-- Existing title/location/description columns hold the Russian version.
ALTER TABLE trainings
    ADD COLUMN title_kk VARCHAR(150) NOT NULL,
    ADD COLUMN title_en VARCHAR(150) NOT NULL,
    ADD COLUMN location_kk VARCHAR(255) NOT NULL,
    ADD COLUMN location_en VARCHAR(255) NOT NULL,
    ADD COLUMN description_kk TEXT,
    ADD COLUMN description_en TEXT,
    ADD CONSTRAINT ck_trainings_descriptions_all_languages CHECK (
        (description IS NULL AND description_kk IS NULL AND description_en IS NULL)
        OR (description IS NOT NULL AND description_kk IS NOT NULL AND description_en IS NOT NULL)
    );
