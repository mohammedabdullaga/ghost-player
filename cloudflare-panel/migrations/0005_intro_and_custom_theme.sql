-- Opening Intro Media (Image or Video, strictly capped at 5 seconds max)
-- and Custom Buyer/Owner Theme support.

ALTER TABLE brands
    ADD COLUMN intro_enabled INTEGER NOT NULL DEFAULT 0
        CHECK (intro_enabled IN (0, 1));

ALTER TABLE brands
    ADD COLUMN intro_media_type TEXT NOT NULL DEFAULT 'none'
        CHECK (intro_media_type IN ('none', 'image', 'video'));

ALTER TABLE brands
    ADD COLUMN intro_media_url TEXT NOT NULL DEFAULT '';

ALTER TABLE brands
    ADD COLUMN intro_duration_sec INTEGER NOT NULL DEFAULT 3
        CHECK (intro_duration_sec BETWEEN 1 AND 5);

ALTER TABLE brands
    ADD COLUMN custom_theme_name TEXT NOT NULL DEFAULT '';
