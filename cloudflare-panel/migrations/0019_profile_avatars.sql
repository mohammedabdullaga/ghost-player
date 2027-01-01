-- Migration 0019: Profile Avatars management per brand
-- Allows admins to add, reorder, replace, or delete profile avatars at any time,
-- and choose which avatars are defaults for Main (regular) and Kids profiles.

CREATE TABLE IF NOT EXISTS brand_profile_avatars (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  brand_id TEXT NOT NULL,
  avatar_key TEXT NOT NULL,
  label TEXT NOT NULL DEFAULT '',
  image_url TEXT NOT NULL DEFAULT '',
  is_kids INTEGER NOT NULL DEFAULT 0,
  is_default_main INTEGER NOT NULL DEFAULT 0,
  is_default_kids INTEGER NOT NULL DEFAULT 0,
  sort_order INTEGER NOT NULL DEFAULT 0,
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
  UNIQUE(brand_id, avatar_key),
  FOREIGN KEY (brand_id) REFERENCES brands(brand_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_brand_profile_avatars_brand_sort
  ON brand_profile_avatars(brand_id, sort_order, id);
