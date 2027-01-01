-- 0016: Cross-host multi-app support
-- Allows linked brands (e.g. meem_tv <-> arena_live) to authenticate on each other's IPTV hosts
-- while preserving each installed app's identity/theme and showing only explicitly approved shared cards.

ALTER TABLE brands ADD COLUMN linked_brand_ids_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE brand_cards ADD COLUMN cross_host_enabled INTEGER NOT NULL DEFAULT 0;
ALTER TABLE brand_cards ADD COLUMN cross_host_key TEXT NOT NULL DEFAULT '';

-- Auto-link meem_tv <-> arena_live when both brands exist
UPDATE brands
   SET linked_brand_ids_json = '["arena_live"]'
 WHERE brand_id = 'meem_tv'
   AND EXISTS (SELECT 1 FROM brands WHERE brand_id = 'arena_live');

UPDATE brands
   SET linked_brand_ids_json = '["meem_tv"]'
 WHERE brand_id = 'arena_live'
   AND EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv');
