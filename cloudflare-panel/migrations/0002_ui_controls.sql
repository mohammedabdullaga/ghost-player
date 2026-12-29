-- Phase 2 UI Controls Migration
-- Adds remote-driven shape, logo overlay, navbar label, theme switcher, and Home row order controls
-- with safe defaults so existing brand rows continue working seamlessly.

ALTER TABLE brands
    ADD COLUMN button_shape TEXT NOT NULL DEFAULT 'pill'
        CHECK (button_shape IN ('pill', 'rounded', 'sharp'));

ALTER TABLE brands
    ADD COLUMN card_radius_dp INTEGER NOT NULL DEFAULT 12;

ALTER TABLE brands
    ADD COLUMN hero_logo_enabled INTEGER NOT NULL DEFAULT 1
        CHECK (hero_logo_enabled IN (0, 1));

ALTER TABLE brands
    ADD COLUMN navbar_show_labels INTEGER NOT NULL DEFAULT 1
        CHECK (navbar_show_labels IN (0, 1));

ALTER TABLE brands
    ADD COLUMN allow_user_theme_switch INTEGER NOT NULL DEFAULT 1
        CHECK (allow_user_theme_switch IN (0, 1));

ALTER TABLE brands
    ADD COLUMN home_row_order_json TEXT NOT NULL
        DEFAULT '["continue_watching","brand_cards","trending_turkish","arabic_drama","because_you_watched","movies"]';

-- Align placeholder arena_live default colors with the Phase 2 Velvet Rose & Champagne palette
-- (only updates rows still using the Phase 1 seed values).
UPDATE brands
   SET background_hex = '#140B14',
       surface_hex = '#221322',
       primary_hex = '#E879A9',
       secondary_hex = '#E6C29F'
 WHERE brand_id = 'arena_live'
   AND default_preset = 'velvet_rose'
   AND background_hex = '#120911'
   AND primary_hex = '#E11D48';
