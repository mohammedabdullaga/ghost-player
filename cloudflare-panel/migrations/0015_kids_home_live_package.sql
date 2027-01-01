-- Dedicated Live TV package (category_id) displayed as the Live Channels row on Kids Home
ALTER TABLE brands ADD COLUMN kids_home_live_category_id TEXT NOT NULL DEFAULT '';
