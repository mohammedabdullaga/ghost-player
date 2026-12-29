-- Phase 1 Multi-Tenant Control Panel D1 Schema (SQLite)
-- Scoped by `brand_id` for MeeM TV, Arena Live, and future buyer flavors.

PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS brands (
    brand_id TEXT PRIMARY KEY,
    app_name TEXT NOT NULL,
    inside_logo_url TEXT NOT NULL DEFAULT '',
    primary_hex TEXT NOT NULL DEFAULT '#38BDF8',
    secondary_hex TEXT NOT NULL DEFAULT '#F59E0B',
    background_hex TEXT NOT NULL DEFAULT '#090E1A',
    surface_hex TEXT NOT NULL DEFAULT '#111A2E',
    default_preset TEXT NOT NULL DEFAULT 'midnight_navy'
        CHECK (default_preset IN ('midnight_navy', 'velvet_rose')),
    hosts_json TEXT NOT NULL DEFAULT '[]',
    latest_version_code INTEGER NOT NULL DEFAULT 1,
    min_version_code INTEGER NOT NULL DEFAULT 1,
    apk_url TEXT NOT NULL DEFAULT '',
    force_update INTEGER NOT NULL DEFAULT 0
        CHECK (force_update IN (0, 1)),
    maintenance_mode INTEGER NOT NULL DEFAULT 0
        CHECK (maintenance_mode IN (0, 1)),
    maintenance_message TEXT NOT NULL DEFAULT '',
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
);

CREATE TABLE IF NOT EXISTS brand_cards (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    brand_id TEXT NOT NULL,
    title TEXT NOT NULL,
    image_url TEXT NOT NULL DEFAULT '',
    content_type TEXT NOT NULL
        CHECK (content_type IN ('live', 'vod', 'series')),
    category_ids_json TEXT NOT NULL DEFAULT '[]',
    sort_order INTEGER NOT NULL DEFAULT 0,
    enabled INTEGER NOT NULL DEFAULT 1
        CHECK (enabled IN (0, 1)),
    FOREIGN KEY (brand_id) REFERENCES brands(brand_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_brand_cards_brand_id
    ON brand_cards (brand_id, sort_order, id);

CREATE TABLE IF NOT EXISTS sports_radar_cache (
    date_key TEXT PRIMARY KEY,
    payload_json TEXT NOT NULL,
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now'))
);

-- Seed initial brand: MeeM TV (Midnight Navy preset)
INSERT OR IGNORE INTO brands (
    brand_id,
    app_name,
    inside_logo_url,
    primary_hex,
    secondary_hex,
    background_hex,
    surface_hex,
    default_preset,
    hosts_json,
    latest_version_code,
    min_version_code,
    apk_url,
    force_update,
    maintenance_mode,
    maintenance_message
) VALUES (
    'meem_tv',
    'MeeM TV',
    '',
    '#38BDF8',
    '#F59E0B',
    '#090E1A',
    '#111A2E',
    'midnight_navy',
    '["http://newbh4k.store"]',
    35,
    1,
    '',
    0,
    0,
    ''
);

-- Seed placeholder brand: Arena Live (Velvet Rose & Champagne preset)
INSERT OR IGNORE INTO brands (
    brand_id,
    app_name,
    inside_logo_url,
    primary_hex,
    secondary_hex,
    background_hex,
    surface_hex,
    default_preset,
    hosts_json,
    latest_version_code,
    min_version_code,
    apk_url,
    force_update,
    maintenance_mode,
    maintenance_message
) VALUES (
    'arena_live',
    'Arena Live',
    '',
    '#E11D48',
    '#EAB308',
    '#120911',
    '#1F111E',
    'velvet_rose',
    '["http://newbh4k.store"]',
    1,
    1,
    '',
    0,
    0,
    ''
);
