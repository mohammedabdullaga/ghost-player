-- Hero image framing controller: layout mode, top crop percentage, and extra zoom
ALTER TABLE brands ADD COLUMN hero_image_fit TEXT NOT NULL DEFAULT 'fit_16_9';
ALTER TABLE brands ADD COLUMN hero_image_top_crop_pct INTEGER NOT NULL DEFAULT 30;
ALTER TABLE brands ADD COLUMN hero_image_zoom_pct INTEGER NOT NULL DEFAULT 100;
