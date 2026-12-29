-- Migrate TMDB API key, proxy hosts, ByeDPI availability, announcement banner,
-- and support contact fields into the Cloudflare D1 Control Panel so Android
-- no longer depends on legacy api.dropremax.site, Firebase Remote Config, or Firestore public_config.

ALTER TABLE brands ADD COLUMN tmdb_api_key TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN proxy_hosts_json TEXT NOT NULL DEFAULT '[]';
ALTER TABLE brands ADD COLUMN byedpi_available INTEGER NOT NULL DEFAULT 1;
ALTER TABLE brands ADD COLUMN announcement_banner TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN support_whatsapp TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN support_telegram TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN support_website TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN support_message TEXT NOT NULL DEFAULT '';
