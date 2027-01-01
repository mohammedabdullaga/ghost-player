-- Allow opening intro durations up to 15 seconds without rebuilding `brands`
-- (preserves all foreign keys on brand_cards, commentary_channels, and brand_catalog_cache).
ALTER TABLE brands ADD COLUMN intro_duration_sec_ext INTEGER;
UPDATE brands SET intro_duration_sec_ext = intro_duration_sec WHERE intro_duration_sec_ext IS NULL;
