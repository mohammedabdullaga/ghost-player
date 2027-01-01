-- Ephemeral cross-network QR login pairing sessions.
-- Credentials live transiently only between phone submit and TV claim, then are wiped to NULL.
CREATE TABLE IF NOT EXISTS qr_pairing_sessions (
  token TEXT PRIMARY KEY,
  poll_secret TEXT NOT NULL,
  brand_id TEXT NOT NULL DEFAULT 'meem_tv',
  lang TEXT NOT NULL DEFAULT 'en',
  status TEXT NOT NULL DEFAULT 'pending',
  username TEXT,
  password TEXT,
  error_message TEXT,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_qr_pairing_expires_at
  ON qr_pairing_sessions(expires_at);
