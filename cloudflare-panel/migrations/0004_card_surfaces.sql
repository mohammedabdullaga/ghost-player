-- Surface placement controls for brand_cards and Classic MeeM TV theme restoration.
-- Ensures Live TV network brands stay visible on Home & Live TV while Movies (VOD)
-- and Series catalog cards remain strictly scoped to their dedicated tabs unless pinned.
ALTER TABLE brand_cards ADD COLUMN surface_scope TEXT NOT NULL DEFAULT '';
ALTER TABLE brand_cards ADD COLUMN show_on_home INTEGER NOT NULL DEFAULT 0;

-- Backfill surface_scope from existing content_type so Live, Movies, and Series route cleanly
UPDATE brand_cards
   SET surface_scope = CASE
     WHEN LOWER(content_type) = 'vod' THEN 'movies'
     WHEN LOWER(content_type) = 'series' THEN 'series'
     ELSE 'live'
   END
 WHERE TRIM(COALESCE(surface_scope, '')) = '';

-- Pin Live TV network brand cards to Home (matching original MeeM TV Explore-by-Brand shelf)
-- while keeping VOD Movies and Series catalog cards OFF Home by default.
UPDATE brand_cards
   SET show_on_home = 1
 WHERE LOWER(content_type) = 'live';

-- Pin seasonal/editorial campaigns (e.g., Ramadan) to Home automatically
UPDATE brand_cards
   SET surface_scope = 'home',
       show_on_home = 1
 WHERE LOWER(title) LIKE '%ramadan%'
    OR title LIKE '%رمضان%';

CREATE INDEX IF NOT EXISTS idx_brand_cards_brand_surface
  ON brand_cards (brand_id, enabled, surface_scope, show_on_home, sort_order);

-- Add unconstrained theme_preset column so MeeM Classic (#0B0E14 / #00D2C4) coexists
-- cleanly alongside Midnight Navy and Velvet Rose without rebuilding brands table.
ALTER TABLE brands ADD COLUMN theme_preset TEXT NOT NULL DEFAULT '';

UPDATE brands
   SET theme_preset = 'meem_classic',
       primary_hex = '#00D2C4',
       secondary_hex = '#00E5FF',
       background_hex = '#0B0E14',
       surface_hex = '#1A202C'
 WHERE brand_id = 'meem_tv';

UPDATE brands
   SET theme_preset = default_preset
 WHERE TRIM(COALESCE(theme_preset, '')) = '';
