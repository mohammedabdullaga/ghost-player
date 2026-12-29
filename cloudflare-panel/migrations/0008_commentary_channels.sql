-- Managed Arabic Commentary Studio channels per brand (replaces hardcoded stream URLs in Android app)
ALTER TABLE brands ADD COLUMN commentary_studio_enabled INTEGER NOT NULL DEFAULT 1;

CREATE TABLE IF NOT EXISTS commentary_channels (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  brand_id TEXT NOT NULL,
  name TEXT NOT NULL,
  short_label TEXT NOT NULL DEFAULT '',
  stream_url TEXT NOT NULL,
  sort_order INTEGER NOT NULL DEFAULT 0,
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ', 'now')),
  FOREIGN KEY (brand_id) REFERENCES brands(brand_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_commentary_channels_brand_order
  ON commentary_channels (brand_id, sort_order ASC, id ASC);

-- Seed the 7 existing Arabic Commentary Studio channels for meem_tv if not already populated
INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'beIN SD 1 (Arabic)', 'beIN 1', 'http://v-77.life/timeshiftaccount/timeshiftghost/208189', 0, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv');

INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'beIN SD 2 (Arabic)', 'beIN 2', 'http://v-77.life/timeshiftaccount/timeshiftghost/208190', 1, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv' AND stream_url = 'http://v-77.life/timeshiftaccount/timeshiftghost/208190');

INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'beIN SD 3 (Arabic)', 'beIN 3', 'http://v-77.life/timeshiftaccount/timeshiftghost/208191', 2, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv' AND stream_url = 'http://v-77.life/timeshiftaccount/timeshiftghost/208191');

INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'beIN SD 4 (Arabic)', 'beIN 4', 'http://v-77.life/timeshiftaccount/timeshiftghost/208192', 3, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv' AND stream_url = 'http://v-77.life/timeshiftaccount/timeshiftghost/208192');

INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'beIN SD 5 (Arabic)', 'beIN 5', 'http://v-77.life/timeshiftaccount/timeshiftghost/208193', 4, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv' AND stream_url = 'http://v-77.life/timeshiftaccount/timeshiftghost/208193');

INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'STARZPLAY SPORTS 1', 'STARZ 1', 'http://v-77.life/timeshiftaccount/timeshiftghost/180321', 5, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv' AND stream_url = 'http://v-77.life/timeshiftaccount/timeshiftghost/180321');

INSERT INTO commentary_channels (brand_id, name, short_label, stream_url, sort_order, enabled)
SELECT 'meem_tv', 'STARZPLAY SPORTS 2', 'STARZ 2', 'http://v-77.life/timeshiftaccount/timeshiftghost/180322', 6, 1
WHERE EXISTS (SELECT 1 FROM brands WHERE brand_id = 'meem_tv')
  AND NOT EXISTS (SELECT 1 FROM commentary_channels WHERE brand_id = 'meem_tv' AND stream_url = 'http://v-77.life/timeshiftaccount/timeshiftghost/180322');
