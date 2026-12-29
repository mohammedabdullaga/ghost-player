-- Phase 3 Sports Radar Cron Metadata & Quota Guard
-- Preserves existing `brands`, `brand_cards`, and `sports_radar_cache` tables untouched.

CREATE TABLE IF NOT EXISTS sports_radar_meta (
    meta_key TEXT PRIMARY KEY,
    payload_json TEXT NOT NULL,
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
);

CREATE INDEX IF NOT EXISTS idx_sports_radar_cache_updated_at
    ON sports_radar_cache (updated_at);
