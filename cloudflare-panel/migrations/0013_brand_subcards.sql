-- Migration 0013: Hierarchical Brand Sub-Cards (1-level parent -> sub-cards)
-- Allows any top-level Main Card (e.g. Netflix) to contain nested Sub-Cards
-- (e.g. Netflix Kids, Netflix Action, Netflix Arabic) managed from the Cloudflare Panel.

ALTER TABLE brand_cards ADD COLUMN parent_card_id INTEGER DEFAULT NULL;

CREATE INDEX IF NOT EXISTS idx_brand_cards_parent
  ON brand_cards (brand_id, parent_card_id, sort_order, id);
