-- Migration 0007: Custom Control Panel Hero Banner (Image + Badge + Title + Message)

ALTER TABLE brands ADD COLUMN hero_banner_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE brands ADD COLUMN hero_banner_image_url TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN hero_banner_badge TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN hero_banner_title TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN hero_banner_message TEXT NOT NULL DEFAULT '';
