-- Migration 0006: Brand-wide Media Server (Xtream) admin connection, Brand Card item ordering, and D1 Catalog Cache
--
-- Security invariant:
--   catalog_host, catalog_username, catalog_password, catalog_relay_url are strictly admin-only
--   and MUST NEVER be serialized into public GET /api/v1/config/:brandId responses.

ALTER TABLE brands ADD COLUMN catalog_host TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN catalog_username TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN catalog_password TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN catalog_relay_url TEXT NOT NULL DEFAULT '';

-- Ordered list of Xtream stream_id (live/vod) or series_id (series) strings pinned inside a Brand Card.
ALTER TABLE brand_cards ADD COLUMN item_order_json TEXT NOT NULL DEFAULT '[]';

-- Per-brand cached catalog snapshots (categories & category items) synced either directly via Worker
-- or via the browser/local sync fallback when an upstream provider blocks datacenter ASNs (HTTP 403).
CREATE TABLE IF NOT EXISTS brand_catalog_cache (
  brand_id TEXT NOT NULL,
  cache_key TEXT NOT NULL,
  payload_json TEXT NOT NULL DEFAULT '[]',
  item_count INTEGER NOT NULL DEFAULT 0,
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
  PRIMARY KEY (brand_id, cache_key),
  FOREIGN KEY (brand_id) REFERENCES brands(brand_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_brand_catalog_cache_brand
  ON brand_catalog_cache (brand_id, updated_at DESC);
