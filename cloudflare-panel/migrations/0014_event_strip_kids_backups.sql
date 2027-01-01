-- 0014: Featured Match / Event Strip, Kids Profile Catalog Controls, and Brand Config Backup Snapshots

ALTER TABLE brands ADD COLUMN featured_event_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE brands ADD COLUMN featured_event_badge TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN featured_event_title TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN featured_event_subtitle TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN featured_event_channel_id TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN featured_event_channel_name TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN featured_event_image_url TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN featured_event_cta_label TEXT NOT NULL DEFAULT '';

ALTER TABLE brands ADD COLUMN kids_enabled INTEGER NOT NULL DEFAULT 1;
ALTER TABLE brands ADD COLUMN kids_live_category_ids_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE brands ADD COLUMN kids_vod_category_ids_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE brands ADD COLUMN kids_series_category_ids_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE brands ADD COLUMN kids_brand_card_ids_json TEXT NOT NULL DEFAULT '[]';

CREATE TABLE IF NOT EXISTS brand_config_snapshots (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  brand_id TEXT NOT NULL,
  label TEXT NOT NULL DEFAULT '',
  snapshot_json TEXT NOT NULL,
  created_at TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_brand_config_snapshots_brand_created
  ON brand_config_snapshots (brand_id, id DESC);
