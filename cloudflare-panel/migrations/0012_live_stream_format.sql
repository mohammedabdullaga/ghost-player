-- Default Live TV stream format per brand: "hls" (adaptive .m3u8), "m3u8" (standard .m3u8 playlist), or "ts" (MPEG-TS).
-- Defaults to "hls" so brands immediately use HLS unless changed in the Control Panel.

ALTER TABLE brands ADD COLUMN live_stream_format TEXT NOT NULL DEFAULT 'hls';
