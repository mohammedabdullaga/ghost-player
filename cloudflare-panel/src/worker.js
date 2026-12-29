/**
 * Multi-Tenant Cloudflare Control Panel Worker (Workers + D1 + R2 + Static Assets)
 *
 * Security invariants:
 * - ADMIN_TOKEN is read strictly from Worker secret (`env.ADMIN_TOKEN`), never hardcoded.
 * - Admin media server credentials (`catalog_host`, `catalog_username`, `catalog_password`,
 *   `catalog_relay_url`) are strictly admin-only and NEVER included in public `/api/v1/config/:brandId`.
 * - Public config endpoint returns only non-secret brand config & enabled cards with
 *   short cache headers to protect D1 free-tier read budgets (or `no-store` when `?fresh=1` is requested).
 */

import {
  DEFAULT_RADAR_TIMEZONE,
  getCachedSportsRadarWindow,
  getSportsRadarQuotaStatus,
  syncSportsRadarWindow,
} from "./sportsRadar.js";

export const THEME_PRESETS = Object.freeze({
  meem_classic: Object.freeze({
    background_hex: "#0B0E14",
    surface_hex: "#1A202C",
    primary_hex: "#00D2C4",
    secondary_hex: "#00E5FF",
  }),
  midnight_navy: Object.freeze({
    background_hex: "#090E1A",
    surface_hex: "#111A2E",
    primary_hex: "#38BDF8",
    secondary_hex: "#F59E0B",
  }),
  velvet_rose: Object.freeze({
    background_hex: "#140B14",
    surface_hex: "#221322",
    primary_hex: "#E879A9",
    secondary_hex: "#E6C29F",
  }),
});

export const DEFAULT_HOME_ROW_ORDER = Object.freeze([
  "brand_cards",
  "top_matches",
  "trending_now",
  "continue_watching",
  "trending_turkish",
  "arabic_drama",
  "because_you_watched",
  "movies",
]);

const BRAND_ID_REGEX = /^[a-z0-9][a-z0-9_-]{1,47}$/;
const HEX_COLOR_REGEX = /^#[0-9A-Fa-f]{6}$/;
const ROW_KEY_REGEX = /^[a-z0-9_]{2,48}$/;
const ALLOWED_CONTENT_TYPES = new Set(["live", "vod", "series"]);
const ALLOWED_SURFACE_SCOPES = new Set(["home", "live", "movies", "series"]);
const ALLOWED_PRESETS = new Set(["meem_classic", "midnight_navy", "velvet_rose", "custom"]);
const ALLOWED_INTRO_MEDIA_TYPES = new Set(["none", "image", "video"]);
const ALLOWED_BUTTON_SHAPES = new Set(["pill", "rounded", "sharp"]);
const ALLOWED_HERO_IMAGE_FITS = new Set(["fit_16_9", "full_bleed"]);
const ALLOWED_UPLOAD_FOLDERS = new Set(["logos", "cards", "apks", "intros", "heroes"]);
export const MAX_INTRO_DURATION_SEC = 5;

const ALLOWED_IMAGE_MIME_TYPES = new Map([
  ["image/webp", "webp"],
  ["image/png", "png"],
  ["image/jpeg", "jpg"],
  ["image/jpg", "jpg"],
  ["image/gif", "gif"],
  ["image/svg+xml", "svg"],
]);
const ALLOWED_VIDEO_MIME_TYPES = new Map([
  ["video/mp4", "mp4"],
  ["video/webm", "webm"],
]);
const ALLOWED_APK_MIME_TYPES = new Map([
  ["application/vnd.android.package-archive", "apk"],
  ["application/octet-stream", "apk"],
]);

const MAX_IMAGE_BYTES = 10 * 1024 * 1024; // 10 MB
const MAX_VIDEO_BYTES = 20 * 1024 * 1024; // 20 MB (<= 5s intro clip)
const MAX_APK_BYTES = 150 * 1024 * 1024; // 150 MB

export function jsonResponse(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "X-Content-Type-Options": "nosniff",
      ...extraHeaders,
    },
  });
}

export function errorResponse(message, status = 400, extraHeaders = {}) {
  return jsonResponse({ error: message }, status, {
    "Cache-Control": "no-store",
    ...extraHeaders,
  });
}

export function constantTimeEquals(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const encoder = new TextEncoder();
  const aBytes = encoder.encode(a);
  const bBytes = encoder.encode(b);
  const maxLen = Math.max(aBytes.length, bBytes.length);
  let diff = aBytes.length ^ bBytes.length;
  for (let i = 0; i < maxLen; i++) {
    diff |= (aBytes[i] || 0) ^ (bBytes[i] || 0);
  }
  return diff === 0;
}

export function isValidBrandId(brandId) {
  return typeof brandId === "string" && BRAND_ID_REGEX.test(brandId);
}

export function normalizeHex(raw, fallback) {
  if (typeof raw !== "string") return fallback;
  const trimmed = raw.trim();
  return HEX_COLOR_REGEX.test(trimmed) ? trimmed.toUpperCase() : fallback;
}

export function isSafeHttpUrl(raw, allowEmpty = true) {
  if (raw === undefined || raw === null) return allowEmpty;
  const trimmed = String(raw).trim();
  if (!trimmed) return allowEmpty;
  if (trimmed.includes("@") || /\s/.test(trimmed)) return false;
  try {
    const parsed = new URL(trimmed);
    return parsed.protocol === "http:" || parsed.protocol === "https:";
  } catch {
    return false;
  }
}

export function normalizeHosts(rawHosts) {
  let list = [];
  if (Array.isArray(rawHosts)) {
    list = rawHosts;
  } else if (typeof rawHosts === "string") {
    const trimmed = rawHosts.trim();
    if (trimmed.startsWith("[")) {
      try {
        const parsed = JSON.parse(trimmed);
        if (Array.isArray(parsed)) list = parsed;
      } catch {
        list = [];
      }
    } else if (trimmed.length > 0) {
      list = trimmed.split(/[\n,;]+/);
    }
  }

  const seen = new Set();
  const cleaned = [];
  for (const item of list) {
    const candidate = String(item ?? "").trim().replace(/\/+$/, "");
    if (!candidate) continue;
    const withScheme = /^https?:\/\//i.test(candidate) ? candidate : `http://${candidate}`;
    if (!isSafeHttpUrl(withScheme, false)) continue;
    const key = withScheme.toLowerCase();
    if (seen.has(key)) continue;
    seen.add(key);
    cleaned.push(withScheme);
  }
  return cleaned;
}

export function normalizeCategoryIds(rawIds) {
  let list = [];
  if (Array.isArray(rawIds)) {
    list = rawIds;
  } else if (typeof rawIds === "string") {
    const trimmed = rawIds.trim();
    if (trimmed.startsWith("[")) {
      try {
        const parsed = JSON.parse(trimmed);
        if (Array.isArray(parsed)) list = parsed;
      } catch {
        list = [];
      }
    } else if (trimmed.length > 0) {
      list = trimmed.split(/[\n,;]+/);
    }
  }

  const seen = new Set();
  const cleaned = [];
  for (const item of list) {
    const val =
      item && typeof item === "object" && "category_id" in item
        ? String(item.category_id ?? "").trim()
        : String(item ?? "").trim();
    if (!val || seen.has(val)) continue;
    seen.add(val);
    cleaned.push(val);
  }
  return cleaned;
}

export function parseJsonArraySafe(rawJson) {
  if (Array.isArray(rawJson)) return rawJson;
  if (typeof rawJson !== "string" || !rawJson.trim()) return [];
  try {
    const parsed = JSON.parse(rawJson);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

export function normalizeButtonShape(raw, fallback = "pill") {
  if (typeof raw !== "string") return fallback;
  const trimmed = raw.trim().toLowerCase();
  return ALLOWED_BUTTON_SHAPES.has(trimmed) ? trimmed : fallback;
}

export function normalizeCardRadiusDp(raw, fallback = 12) {
  const num = Number.parseInt(String(raw ?? ""), 10);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(0, Math.min(32, num));
}

export function normalizeHeroImageFit(raw, fallback = "fit_16_9") {
  if (typeof raw !== "string") return fallback;
  const trimmed = raw.trim().toLowerCase();
  return ALLOWED_HERO_IMAGE_FITS.has(trimmed) ? trimmed : fallback;
}

export function normalizeHeroImageTopCropPct(raw, fallback = 30) {
  const num = Number.parseInt(String(raw ?? ""), 10);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(0, Math.min(55, num));
}

export function normalizeHeroImageZoomPct(raw, fallback = 100) {
  const num = Number.parseInt(String(raw ?? ""), 10);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(100, Math.min(160, num));
}

export function normalizeTmdbApiKey(raw, fallback = "") {
  if (raw === undefined || raw === null) return fallback;
  const trimmed = String(raw).trim();
  if (!trimmed) return "";
  if (/\s/.test(trimmed)) return fallback;
  return trimmed.slice(0, 256);
}

export function normalizeLiveStreamFormat(raw, fallback = "hls") {
  const normalizedFallback = ["hls", "m3u8", "ts"].includes(String(fallback || "").trim().toLowerCase())
    ? String(fallback).trim().toLowerCase()
    : "hls";
  if (raw === undefined || raw === null) return normalizedFallback;
  const cleaned = String(raw).trim().toLowerCase();
  if (cleaned === "hls") return "hls";
  if (cleaned === "m3u8") return "m3u8";
  if (cleaned === "ts" || cleaned === "mpeg_ts" || cleaned === "mpegts" || cleaned === "mpeg-ts") {
    return "ts";
  }
  return normalizedFallback;
}

export function normalizeProxyHosts(raw) {
  let list = [];
  if (Array.isArray(raw)) {
    list = raw;
  } else if (typeof raw === "string") {
    const trimmed = raw.trim();
    if (trimmed.startsWith("[")) {
      try {
        const parsed = JSON.parse(trimmed);
        if (Array.isArray(parsed)) list = parsed;
      } catch {
        list = [];
      }
    } else if (trimmed.length > 0) {
      list = trimmed.split(/[\n,;]+/);
    }
  }
  const seen = new Set();
  const out = [];
  for (const item of list) {
    let host = String(item ?? "").trim();
    if (!host) continue;
    host = host.replace(/^https?:\/\//i, "").split("/")[0].split(":")[0].trim().toLowerCase();
    if (!host || /\s/.test(host) || host.includes("@") || host.length > 253) continue;
    if (seen.has(host)) continue;
    seen.add(host);
    out.push(host);
    if (out.length >= 20) break;
  }
  return out;
}

export function normalizeHomeRowOrder(raw, fallback = DEFAULT_HOME_ROW_ORDER) {
  let list = [];
  if (Array.isArray(raw)) {
    list = raw;
  } else if (typeof raw === "string") {
    const trimmed = raw.trim();
    if (trimmed.startsWith("[")) {
      try {
        const parsed = JSON.parse(trimmed);
        if (Array.isArray(parsed)) list = parsed;
      } catch {
        list = [];
      }
    } else if (trimmed.length > 0) {
      list = trimmed.split(/[\n,;]+/);
    }
  }

  const seen = new Set();
  const cleaned = [];
  for (const item of list) {
    const key = String(item ?? "").trim().toLowerCase();
    if (!ROW_KEY_REGEX.test(key) || seen.has(key)) continue;
    seen.add(key);
    cleaned.push(key);
  }
  return cleaned.length > 0 ? cleaned : [...fallback];
}

export function defaultSurfaceForContentType(contentType) {
  const normalized = String(contentType || "").trim().toLowerCase();
  if (normalized === "vod") return "movies";
  if (normalized === "series") return "series";
  return "live";
}

export function normalizeSurfaceScope(raw, contentType = "live") {
  const fallback = defaultSurfaceForContentType(contentType);
  if (typeof raw !== "string") return fallback;
  const trimmed = raw.trim().toLowerCase();
  if (trimmed === "vod") return "movies";
  return ALLOWED_SURFACE_SCOPES.has(trimmed) ? trimmed : fallback;
}

export function normalizeItemOrder(rawIds) {
  let list = [];
  if (Array.isArray(rawIds)) {
    list = rawIds;
  } else if (typeof rawIds === "string") {
    const trimmed = rawIds.trim();
    if (trimmed.startsWith("[")) {
      try {
        const parsed = JSON.parse(trimmed);
        if (Array.isArray(parsed)) list = parsed;
      } catch {
        list = [];
      }
    } else if (trimmed.length > 0) {
      list = trimmed.split(/[\n,;]+/);
    }
  }

  const seen = new Set();
  const cleaned = [];
  for (const item of list) {
    const rawVal =
      item && typeof item === "object"
        ? item.id ?? item.stream_id ?? item.series_id ?? ""
        : item ?? "";
    const val = String(rawVal).trim();
    if (!val || seen.has(val)) continue;
    seen.add(val);
    cleaned.push(val);
    if (cleaned.length >= 5000) break;
  }
  return cleaned;
}

export function applyItemOrder(items, orderedIds = []) {
  if (!Array.isArray(items) || items.length === 0) return [];
  const normalizedOrder = normalizeItemOrder(orderedIds);
  if (normalizedOrder.length === 0) return [...items];

  const rank = new Map();
  normalizedOrder.forEach((id, idx) => rank.set(id, idx));

  return items
    .map((item, originalIdx) => ({
      item,
      originalIdx,
      orderRank: rank.has(String(item.id)) ? rank.get(String(item.id)) : Number.MAX_SAFE_INTEGER,
    }))
    .sort((a, b) => a.orderRank - b.orderRank || a.originalIdx - b.originalIdx)
    .map((entry) => entry.item);
}

export function serializeCardRow(row) {
  const surfaceScope = normalizeSurfaceScope(row.surface_scope, row.content_type);
  const showOnHome = surfaceScope === "home" || Boolean(Number(row.show_on_home ?? 0));
  return {
    id: Number(row.id),
    brand_id: row.brand_id,
    title: row.title,
    image_url: row.image_url || "",
    content_type: row.content_type,
    surface_scope: surfaceScope,
    show_on_home: showOnHome,
    category_ids: normalizeCategoryIds(parseJsonArraySafe(row.category_ids_json)),
    item_order: normalizeItemOrder(parseJsonArraySafe(row.item_order_json)),
    sort_order: Number(row.sort_order ?? 0),
    enabled: Boolean(Number(row.enabled ?? 0)),
  };
}

export function normalizeIntroMediaType(raw, fallback = "none") {
  if (typeof raw !== "string") return fallback;
  const trimmed = raw.trim().toLowerCase();
  return ALLOWED_INTRO_MEDIA_TYPES.has(trimmed) ? trimmed : fallback;
}

export function normalizeIntroDurationSec(raw, fallback = 3) {
  const num = Number.parseInt(String(raw ?? ""), 10);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(1, Math.min(MAX_INTRO_DURATION_SEC, num));
}

export function serializeCommentaryChannelRow(row) {
  return {
    id: Number(row.id),
    brand_id: row.brand_id,
    name: String(row.name || "").trim(),
    short_label: String(row.short_label || "").trim(),
    stream_url: String(row.stream_url || "").trim(),
    sort_order: Number(row.sort_order ?? 0),
    enabled: Boolean(Number(row.enabled ?? 1)),
    created_at: row.created_at || "",
    updated_at: row.updated_at || "",
  };
}

async function queryCommentaryChannelsSafe(db, brandId, enabledOnly = false) {
  try {
    const sql = enabledOnly
      ? "SELECT * FROM commentary_channels WHERE brand_id = ? AND enabled = 1 ORDER BY sort_order ASC, id ASC"
      : "SELECT * FROM commentary_channels WHERE brand_id = ? ORDER BY sort_order ASC, id ASC";
    const result = await db.prepare(sql).bind(brandId).all();
    return result?.results || [];
  } catch {
    return [];
  }
}

export function serializeBrandRow(row, cards = [], commentaryChannels = []) {
  const hosts = normalizeHosts(parseJsonArraySafe(row.hosts_json));
  const buttonShape = normalizeButtonShape(row.button_shape, "pill");
  const cardRadiusDp = normalizeCardRadiusDp(row.card_radius_dp, 12);
  const heroLogoEnabled = row.hero_logo_enabled === undefined ? true : Boolean(Number(row.hero_logo_enabled));
  const heroImageFit = normalizeHeroImageFit(row.hero_image_fit, "fit_16_9");
  const heroImageTopCropPct = normalizeHeroImageTopCropPct(row.hero_image_top_crop_pct, 30);
  const heroImageZoomPct = normalizeHeroImageZoomPct(row.hero_image_zoom_pct, 100);
  const navbarShowLabels = row.navbar_show_labels === undefined ? true : Boolean(Number(row.navbar_show_labels));
  const allowUserThemeSwitch =
    row.allow_user_theme_switch === undefined ? true : Boolean(Number(row.allow_user_theme_switch));
  const homeRowOrder = normalizeHomeRowOrder(
    parseJsonArraySafe(row.home_row_order_json),
    DEFAULT_HOME_ROW_ORDER
  );

  const resolvedPresetRaw = (row.theme_preset && String(row.theme_preset).trim()) || row.default_preset;
  const defaultPreset = ALLOWED_PRESETS.has(resolvedPresetRaw) ? resolvedPresetRaw : "meem_classic";
  const customThemeName = String(row.custom_theme_name || "").trim();

  const introRawEnabled = Boolean(Number(row.intro_enabled ?? 0));
  const introMediaType = normalizeIntroMediaType(row.intro_media_type, "none");
  const introMediaUrl = String(row.intro_media_url || "").trim();
  const introDurationSec = normalizeIntroDurationSec(row.intro_duration_sec, 3);
  const introEffectiveEnabled = introRawEnabled && introMediaType !== "none" && Boolean(introMediaUrl);

  const heroBannerRawEnabled = Boolean(Number(row.hero_banner_enabled ?? 0));
  const heroBannerImageUrl = String(row.hero_banner_image_url || "").trim();
  const heroBannerBadge = String(row.hero_banner_badge || "").trim();
  const heroBannerTitle = String(row.hero_banner_title || "").trim();
  const heroBannerMessage = String(row.hero_banner_message || "").trim();
  const heroBannerEffectiveEnabled =
    heroBannerRawEnabled &&
    Boolean(heroBannerImageUrl || heroBannerTitle || heroBannerMessage);

  const commentaryStudioEnabled =
    row.commentary_studio_enabled === undefined ? true : Boolean(Number(row.commentary_studio_enabled));
  const commentaryStudioTitle = String(row.commentary_studio_title || "").trim().slice(0, 80);
  const commentaryStudioButtonLabel = String(row.commentary_studio_button_label || "").trim().slice(0, 24);
  const commentaryStudioWelcomeDesc = String(row.commentary_studio_welcome_desc || "").trim().slice(0, 300);
  const commentaryStudioShowWelcome =
    row.commentary_studio_show_welcome === undefined ? true : Boolean(Number(row.commentary_studio_show_welcome));
  const commentaryStudioAutoSync =
    row.commentary_studio_auto_sync === undefined ? true : Boolean(Number(row.commentary_studio_auto_sync));
  const commentaryStudioResyncMinRaw = Number(row.commentary_studio_resync_min ?? 5);
  const commentaryStudioResyncMin = Number.isFinite(commentaryStudioResyncMinRaw)
    ? Math.max(0, Math.min(30, Math.trunc(commentaryStudioResyncMinRaw)))
    : 5;
  const commentaryStudioDriftMsRaw = Number(row.commentary_studio_drift_ms ?? 400);
  const commentaryStudioDriftMs = Number.isFinite(commentaryStudioDriftMsRaw)
    ? Math.max(150, Math.min(2000, Math.trunc(commentaryStudioDriftMsRaw)))
    : 400;
  const commentaryStudioStepMsRaw = Number(row.commentary_studio_step_ms ?? 500);
  const commentaryStudioStepMs = Number.isFinite(commentaryStudioStepMsRaw)
    ? Math.max(100, Math.min(2000, Math.trunc(commentaryStudioStepMsRaw)))
    : 500;
  const commentaryStudioAutoPrompt =
    row.commentary_studio_auto_prompt === undefined ? false : Boolean(Number(row.commentary_studio_auto_prompt));
  const sortedCommentaryChannels = [...commentaryChannels]
    .map(serializeCommentaryChannelRow)
    .sort((a, b) => a.sort_order - b.sort_order || a.id - b.id);

  const sortedCards = [...cards]
    .map(serializeCardRow)
    .sort((a, b) => a.sort_order - b.sort_order || a.id - b.id);

  const tmdbApiKey = normalizeTmdbApiKey(row.tmdb_api_key, "");
  const liveStreamFormat = normalizeLiveStreamFormat(row.live_stream_format, "hls");
  const proxyHosts = normalizeProxyHosts(parseJsonArraySafe(row.proxy_hosts_json));
  const byedpiAvailable =
    row.byedpi_available === undefined ? true : Boolean(Number(row.byedpi_available));
  const announcementBanner = String(row.announcement_banner || "").trim();
  const supportWhatsapp = String(row.support_whatsapp || "").trim();
  const supportTelegram = String(row.support_telegram || "").trim();
  const supportWebsite = String(row.support_website || "").trim();
  const supportMessage = String(row.support_message || "").trim();

  return {
    brand_id: row.brand_id,
    app_name: row.app_name,
    inside_logo_url: row.inside_logo_url || "",
    tmdb_api_key: tmdbApiKey,
    live_stream_format: liveStreamFormat,
    proxy_hosts: proxyHosts,
    byedpi_available: byedpiAvailable,
    announcement_banner: announcementBanner,
    support: {
      whatsapp: supportWhatsapp,
      telegram: supportTelegram,
      website: supportWebsite,
      message: supportMessage,
    },
    theme: {
      primary_hex: row.primary_hex,
      secondary_hex: row.secondary_hex,
      background_hex: row.background_hex,
      surface_hex: row.surface_hex,
      default_preset: defaultPreset,
      custom_theme_name: customThemeName,
    },
    intro: {
      enabled: introEffectiveEnabled,
      raw_enabled: introRawEnabled,
      media_type: introMediaType,
      media_url: introMediaUrl,
      duration_sec: introDurationSec,
    },
    hero_banner: {
      enabled: heroBannerEffectiveEnabled,
      raw_enabled: heroBannerRawEnabled,
      image_url: heroBannerImageUrl,
      badge: heroBannerBadge,
      title: heroBannerTitle,
      message: heroBannerMessage,
    },
    commentary_studio: {
      enabled: commentaryStudioEnabled,
      title: commentaryStudioTitle,
      button_label: commentaryStudioButtonLabel,
      welcome_description: commentaryStudioWelcomeDesc,
      show_welcome_dialog: commentaryStudioShowWelcome,
      auto_sync_enabled: commentaryStudioAutoSync,
      periodic_resync_minutes: commentaryStudioResyncMin,
      drift_threshold_ms: commentaryStudioDriftMs,
      default_delay_step_ms: commentaryStudioStepMs,
      auto_prompt_foreign_channels: commentaryStudioAutoPrompt,
      channels: sortedCommentaryChannels,
    },
    ui: {
      button_shape: buttonShape,
      card_radius_dp: cardRadiusDp,
      hero_logo_enabled: heroLogoEnabled,
      hero_image_fit: heroImageFit,
      hero_image_top_crop_pct: heroImageTopCropPct,
      hero_image_zoom_pct: heroImageZoomPct,
      navbar_show_labels: navbarShowLabels,
      allow_user_theme_switch: allowUserThemeSwitch,
      home_row_order: homeRowOrder,
    },
    // Top-level aliases for direct D1-column parity
    button_shape: buttonShape,
    card_radius_dp: cardRadiusDp,
    hero_logo_enabled: heroLogoEnabled,
    hero_image_fit: heroImageFit,
    hero_image_top_crop_pct: heroImageTopCropPct,
    hero_image_zoom_pct: heroImageZoomPct,
    navbar_show_labels: navbarShowLabels,
    allow_user_theme_switch: allowUserThemeSwitch,
    home_row_order: homeRowOrder,
    hosts,
    update: {
      latest_version_code: Number(row.latest_version_code ?? 1),
      min_version_code: Number(row.min_version_code ?? 1),
      apk_url: row.apk_url || "",
      force_update: Boolean(Number(row.force_update ?? 0)),
    },
    maintenance: {
      enabled: Boolean(Number(row.maintenance_mode ?? 0)),
      message: row.maintenance_message || "",
    },
    brand_cards: sortedCards,
    updated_at: row.updated_at,
  };
}

export function serializeAdminCatalogConnection(row, cacheSummary = null) {
  const hosts = normalizeHosts(parseJsonArraySafe(row?.hosts_json));
  const savedHost = String(row?.catalog_host || "").trim();
  const effectiveHost = savedHost || hosts[0] || "";
  const username = String(row?.catalog_username || "").trim();
  const hasPassword = Boolean(String(row?.catalog_password || "").length > 0);
  const relayUrl = String(row?.catalog_relay_url || "").trim();
  return {
    host: effectiveHost,
    username,
    has_password: hasPassword,
    relay_url: relayUrl,
    configured: Boolean(effectiveHost && username && hasPassword),
    cache: cacheSummary || { categories: {}, item_buckets: 0, last_synced_at: null },
  };
}

export function serializeAdminBrandRow(row, cards = [], cacheSummary = null, commentaryChannels = []) {
  return {
    ...serializeBrandRow(row, cards, commentaryChannels),
    catalog_connection: serializeAdminCatalogConnection(row, cacheSummary),
  };
}

function isDisallowedProxyHost(hostname) {
  const h = String(hostname || "").trim().toLowerCase().replace(/^\[|\]$/g, "");
  if (!h) return true;
  if (h === "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) {
    return true;
  }
  if (h === "::1" || h === "0.0.0.0") return true;
  if (/^127\./.test(h) || /^10\./.test(h) || /^169\.254\./.test(h) || /^192\.168\./.test(h)) {
    return true;
  }
  if (/^172\.(1[6-9]|2[0-9]|3[0-1])\./.test(h)) return true;
  return false;
}

export function buildCatalogApiUrl({ host, username, password, action = "", categoryId = "" }) {
  const cleanHost = String(host || "").trim().replace(/\/+$/, "");
  if (!cleanHost) {
    throw new Error("Server host is required");
  }
  const withScheme = /^https?:\/\//i.test(cleanHost) ? cleanHost : `http://${cleanHost}`;
  let parsedUrl;
  try {
    parsedUrl = new URL(withScheme);
  } catch {
    throw new Error("Invalid server host URL");
  }
  if (parsedUrl.protocol !== "http:" && parsedUrl.protocol !== "https:") {
    throw new Error("Only http:// and https:// server hosts are supported");
  }
  if (isDisallowedProxyHost(parsedUrl.hostname)) {
    throw new Error("Private or loopback server host addresses are not allowed");
  }
  const cleanUser = String(username || "").trim();
  const cleanPass = String(password || "");
  if (!cleanUser || !cleanPass) {
    throw new Error("Username and password are required");
  }

  const basePath = parsedUrl.pathname.replace(/\/player_api\.php$/i, "").replace(/\/+$/, "");
  const endpoint = new URL(`${parsedUrl.origin}${basePath}/player_api.php`);
  endpoint.searchParams.set("username", cleanUser);
  endpoint.searchParams.set("password", cleanPass);
  if (action) {
    endpoint.searchParams.set("action", String(action).trim());
  }
  if (categoryId !== undefined && categoryId !== null && String(categoryId).trim() !== "") {
    endpoint.searchParams.set("category_id", String(categoryId).trim());
  }
  return endpoint.toString();
}

export function buildCatalogCategoriesUrl({ host, username, password, type }) {
  const cleanType = String(type || "").trim().toLowerCase();
  if (!ALLOWED_CONTENT_TYPES.has(cleanType)) {
    throw new Error("Invalid type: expected 'live', 'vod', or 'series'");
  }
  return buildCatalogApiUrl({
    host,
    username,
    password,
    action: `get_${cleanType}_categories`,
  });
}

export function catalogItemsActionForType(type) {
  const cleanType = String(type || "").trim().toLowerCase();
  if (cleanType === "live") return "get_live_streams";
  if (cleanType === "vod") return "get_vod_streams";
  if (cleanType === "series") return "get_series";
  throw new Error("Invalid content_type: expected 'live', 'vod', or 'series'");
}

export function normalizeCatalogCategories(rawData) {
  if (!Array.isArray(rawData)) return [];
  const seen = new Set();
  const out = [];
  for (const item of rawData) {
    if (!item || typeof item !== "object") continue;
    const categoryId = String(item.category_id ?? "").trim();
    if (!categoryId || seen.has(categoryId)) continue;
    seen.add(categoryId);
    out.push({
      category_id: categoryId,
      category_name: String(item.category_name ?? "").trim(),
    });
  }
  return out;
}

export function normalizeCatalogItems(rawData, contentType) {
  if (!Array.isArray(rawData)) return [];
  const cleanType = String(contentType || "live").trim().toLowerCase();
  const seen = new Set();
  const out = [];
  for (const item of rawData) {
    if (!item || typeof item !== "object") continue;
    const rawId =
      cleanType === "series"
        ? item.series_id ?? item.id ?? item.stream_id
        : item.stream_id ?? item.id ?? item.series_id;
    const id = String(rawId ?? "").trim();
    if (!id || seen.has(id)) continue;
    seen.add(id);
    const name = String(item.name ?? item.title ?? "").trim() || `#${id}`;
    const icon = String(
      cleanType === "series"
        ? item.cover ?? item.icon ?? item.stream_icon ?? ""
        : item.stream_icon ?? item.icon ?? item.cover ?? ""
    ).trim();
    const categoryId = String(item.category_id ?? "").trim();
    const rating = item.rating !== undefined && item.rating !== null ? String(item.rating).trim() : "";
    const num = Number.isFinite(Number(item.num)) ? Number(item.num) : out.length + 1;
    out.push({
      id,
      name,
      icon,
      category_id: categoryId,
      rating,
      num,
      content_type: cleanType,
    });
  }
  return out;
}

const UPSTREAM_HEADER_PROFILES = [
  {
    Accept: "*/*",
    "User-Agent": "okhttp/4.12.0",
  },
  {
    Accept: "application/json, text/plain, */*",
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
    "Accept-Language": "en-US,en;q=0.9",
  },
  {
    Accept: "*/*",
    "User-Agent": "VLC/3.0.18 LibVLC/3.0.18",
  },
];

function buildRelayTargetUrl(relayUrl, targetUrl) {
  const cleanRelay = String(relayUrl || "").trim();
  if (!cleanRelay) return null;
  if (!isSafeHttpUrl(cleanRelay, false)) return null;
  try {
    const parsed = new URL(cleanRelay);
    if (isDisallowedProxyHost(parsed.hostname)) return null;
  } catch {
    return null;
  }
  if (cleanRelay.includes("{url}")) {
    return cleanRelay.replace("{url}", encodeURIComponent(targetUrl));
  }
  const sep = cleanRelay.includes("?") ? "&" : "?";
  return `${cleanRelay}${sep}url=${encodeURIComponent(targetUrl)}`;
}

async function fetchCatalogUpstream({ targetUrl, relayUrl = "", env = {}, fetchImpl = fetch }) {
  let lastStatus = 0;
  let lastError = "";

  for (const headers of UPSTREAM_HEADER_PROFILES) {
    try {
      const upstream = await fetchImpl(targetUrl, {
        method: "GET",
        headers,
        redirect: "follow",
        cf: { cacheTtl: 0, cacheEverything: false },
      });
      if (upstream.ok) {
        try {
          const data = await upstream.json();
          return { ok: true, status: upstream.status, data, source: "live" };
        } catch {
          return {
            ok: false,
            status: 502,
            code: "UPSTREAM_INVALID_JSON",
            error: "Catalog server returned invalid JSON (check credentials/host)",
          };
        }
      }
      lastStatus = upstream.status;
      if (upstream.status !== 403 && upstream.status !== 406 && upstream.status !== 429) {
        return {
          ok: false,
          status: 502,
          upstream_status: upstream.status,
          code: `UPSTREAM_HTTP_${upstream.status}`,
          error: `Catalog server returned HTTP ${upstream.status}`,
        };
      }
    } catch (err) {
      lastError = err?.message || String(err);
    }
  }

  const effectiveRelay = String(relayUrl || env?.CATALOG_RELAY_URL || "").trim();
  const relayTarget = buildRelayTargetUrl(effectiveRelay, targetUrl);
  if (relayTarget) {
    try {
      const relayed = await fetchImpl(relayTarget, {
        method: "GET",
        headers: { Accept: "application/json, */*" },
        redirect: "follow",
      });
      if (relayed.ok) {
        const data = await relayed.json();
        return { ok: true, status: relayed.status, data, source: "relay" };
      }
      lastStatus = relayed.status;
    } catch (err) {
      lastError = err?.message || String(err);
    }
  }

  if (lastStatus === 403) {
    return {
      ok: false,
      status: 502,
      upstream_status: 403,
      code: "UPSTREAM_403_DATACENTER_BLOCKED",
      error:
        "Catalog server blocked Cloudflare edge IP (HTTP 403). Configure a Relay URL, or sync catalog from your local machine / browser.",
    };
  }

  return {
    ok: false,
    status: 502,
    upstream_status: lastStatus || 0,
    code: lastStatus ? `UPSTREAM_HTTP_${lastStatus}` : "UPSTREAM_UNREACHABLE",
    error: lastStatus
      ? `Catalog server returned HTTP ${lastStatus}`
      : `Failed to reach catalog server: ${lastError || "network error"}`,
  };
}

async function readCatalogCache(db, brandId, cacheKey) {
  try {
    const row = await db
      .prepare(
        "SELECT payload_json, item_count, updated_at FROM brand_catalog_cache WHERE brand_id = ? AND cache_key = ?"
      )
      .bind(brandId, cacheKey)
      .first();
    if (!row) return null;
    const items = parseJsonArraySafe(row.payload_json);
    return {
      items,
      item_count: Number(row.item_count ?? items.length),
      updated_at: row.updated_at || null,
    };
  } catch {
    return null;
  }
}

async function writeCatalogCache(db, brandId, cacheKey, items) {
  if (!Array.isArray(items)) return;
  const nowIso = new Date().toISOString();
  try {
    await db
      .prepare(
        `INSERT INTO brand_catalog_cache (brand_id, cache_key, payload_json, item_count, updated_at)
         VALUES (?, ?, ?, ?, ?)
         ON CONFLICT(brand_id, cache_key) DO UPDATE SET
           payload_json = excluded.payload_json,
           item_count = excluded.item_count,
           updated_at = excluded.updated_at`
      )
      .bind(brandId, cacheKey, JSON.stringify(items), items.length, nowIso)
      .run();
  } catch {
    // Cache table may not exist on unmigrated environments; ignore safely.
  }
}

async function getCatalogCacheSummary(db, brandId) {
  const summary = { categories: {}, item_buckets: 0, total_cached_items: 0, last_synced_at: null };
  try {
    const rows = await db
      .prepare(
        "SELECT cache_key, item_count, updated_at FROM brand_catalog_cache WHERE brand_id = ?"
      )
      .bind(brandId)
      .all();
    for (const row of rows?.results || []) {
      const key = String(row.cache_key || "");
      const count = Number(row.item_count ?? 0);
      const updated = row.updated_at || null;
      if (updated && (!summary.last_synced_at || updated > summary.last_synced_at)) {
        summary.last_synced_at = updated;
      }
      if (key.startsWith("categories:")) {
        summary.categories[key.slice("categories:".length)] = { count, updated_at: updated };
      } else if (key.startsWith("items:")) {
        summary.item_buckets += 1;
        summary.total_cached_items += count;
      }
    }
  } catch {
    // Ignore if table not migrated yet
  }
  return summary;
}

function getCorsHeaders(request) {
  const origin = request.headers.get("Origin");
  if (!origin) return {};
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, POST, PUT, DELETE, OPTIONS",
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    Vary: "Origin",
  };
}

function checkAdminAuth(request, env) {
  const expectedToken = typeof env.ADMIN_TOKEN === "string" ? env.ADMIN_TOKEN.trim() : "";
  if (!expectedToken) {
    return {
      ok: false,
      response: errorResponse(
        "ADMIN_TOKEN secret is not configured on this Worker. Run: wrangler secret put ADMIN_TOKEN",
        503
      ),
    };
  }
  const authHeader = request.headers.get("Authorization") || "";
  if (!authHeader.startsWith("Bearer ")) {
    return { ok: false, response: errorResponse("Unauthorized: missing Bearer token", 401) };
  }
  const provided = authHeader.slice(7).trim();
  if (!constantTimeEquals(provided, expectedToken)) {
    return { ok: false, response: errorResponse("Unauthorized: invalid admin token", 401) };
  }
  return { ok: true };
}

async function readJsonBody(request) {
  try {
    return await request.json();
  } catch {
    return null;
  }
}

async function handlePublicBrandConfig(brandId, request, url, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id format", 400, corsHeaders);
  }
  const brandRow = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!brandRow) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }
  const cardsResult = await env.DB.prepare(
    "SELECT * FROM brand_cards WHERE brand_id = ? AND enabled = 1 ORDER BY sort_order ASC, id ASC"
  )
    .bind(brandId)
    .all();
  const commentaryRows = await queryCommentaryChannelsSafe(env.DB, brandId, true);

  const payload = serializeBrandRow(brandRow, cardsResult?.results || [], commentaryRows);
  const wantsFresh =
    url.searchParams.get("fresh") === "1" ||
    url.searchParams.has("_ts") ||
    /no-cache|no-store/i.test(request.headers.get("Cache-Control") || "");
  return jsonResponse(payload, 200, {
    ...corsHeaders,
    // Short CDN/client cache headers to protect D1 free-tier read limits;
    // bypass cache when app requests instant fresh config (e.g. opening a Brand Card).
    "Cache-Control": wantsFresh
      ? "no-store, no-cache, must-revalidate"
      : "public, max-age=120, s-maxage=300, stale-while-revalidate=600",
  });
}

async function handleAdminLogin(request, env, corsHeaders) {
  const expectedToken = typeof env.ADMIN_TOKEN === "string" ? env.ADMIN_TOKEN.trim() : "";
  if (!expectedToken) {
    return errorResponse(
      "ADMIN_TOKEN secret is not configured on this Worker. Run: wrangler secret put ADMIN_TOKEN",
      503,
      corsHeaders
    );
  }
  const body = await readJsonBody(request);
  const candidate =
    typeof body?.token === "string"
      ? body.token.trim()
      : (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "").trim();

  if (!candidate || !constantTimeEquals(candidate, expectedToken)) {
    return errorResponse("Invalid admin token", 401, corsHeaders);
  }
  return jsonResponse(
    { ok: true, token_type: "Bearer" },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleListBrands(env, corsHeaders) {
  const rows = await env.DB.prepare(
    `SELECT b.*,
            (SELECT COUNT(*) FROM brand_cards c WHERE c.brand_id = b.brand_id) AS card_count
       FROM brands b
      ORDER BY CASE WHEN b.brand_id = 'meem_tv' THEN 0 ELSE 1 END, b.brand_id ASC`
  ).all();

  const brands = (rows?.results || []).map((row) => ({
    ...serializeBrandRow(row, []),
    card_count: Number(row.card_count ?? 0),
  }));
  return jsonResponse({ brands }, 200, { ...corsHeaders, "Cache-Control": "no-store" });
}

async function handleCreateBrand(request, env, corsHeaders) {
  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const brandId = String(body.brand_id || "").trim().toLowerCase();
  if (!isValidBrandId(brandId)) {
    return errorResponse(
      "brand_id must be 2-48 lowercase letters, digits, underscores, or hyphens",
      400,
      corsHeaders
    );
  }

  const appName = String(body.app_name || "").trim();
  if (!appName || appName.length > 80) {
    return errorResponse("app_name is required (max 80 chars)", 400, corsHeaders);
  }

  const existing = await env.DB.prepare("SELECT brand_id FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (existing) {
    return errorResponse(`Brand '${brandId}' already exists`, 409, corsHeaders);
  }

  const requestedPreset = body.theme?.default_preset ?? body.default_preset;
  const presetName = ALLOWED_PRESETS.has(requestedPreset) ? requestedPreset : "meem_classic";
  const legacyPreset = presetName === "velvet_rose" ? "velvet_rose" : "midnight_navy";
  const preset = THEME_PRESETS[presetName] || THEME_PRESETS.meem_classic;
  const customThemeName = String(body.theme?.custom_theme_name ?? body.custom_theme_name ?? "")
    .trim()
    .slice(0, 60);
  const introInput = body.intro && typeof body.intro === "object" ? body.intro : body;
  const introMediaType = normalizeIntroMediaType(
    introInput.media_type ?? body.intro_media_type,
    "none"
  );
  const introMediaUrl = String(introInput.media_url ?? body.intro_media_url ?? "").trim();
  if (!isSafeHttpUrl(introMediaUrl, true)) {
    return errorResponse("intro.media_url must be a valid http(s) URL", 400, corsHeaders);
  }
  const rawIntroDuration = introInput.duration_sec ?? body.intro_duration_sec;
  if (rawIntroDuration !== undefined && Number(rawIntroDuration) > MAX_INTRO_DURATION_SEC) {
    return errorResponse(`Opening intro duration cannot exceed ${MAX_INTRO_DURATION_SEC} seconds`, 400, corsHeaders);
  }
  const introDurationSec = normalizeIntroDurationSec(rawIntroDuration, 3);
  const introEnabled = (introInput.enabled ?? body.intro_enabled) ? 1 : 0;

  const hosts = normalizeHosts(body.hosts ?? body.hosts_json ?? ["http://newbh4k.store"]);
  const homeRowOrder = normalizeHomeRowOrder(
    body.ui?.home_row_order ?? body.home_row_order ?? body.home_row_order_json,
    DEFAULT_HOME_ROW_ORDER
  );
  const nowIso = new Date().toISOString();

  const tmdbApiKey = normalizeTmdbApiKey(body.tmdb_api_key, "");
  const liveStreamFormat = normalizeLiveStreamFormat(body.live_stream_format, "hls");
  const proxyHosts = normalizeProxyHosts(body.proxy_hosts ?? body.proxy_hosts_json ?? []);
  const byedpiAvailable = body.byedpi_available === undefined ? 1 : body.byedpi_available ? 1 : 0;
  const announcementBanner = String(body.announcement_banner || "").trim().slice(0, 500);
  const supportInput = body.support && typeof body.support === "object" ? body.support : {};
  const supportWhatsapp = String(supportInput.whatsapp ?? body.support_whatsapp ?? "").trim().slice(0, 64);
  const supportTelegram = String(supportInput.telegram ?? body.support_telegram ?? "").trim().slice(0, 256);
  const supportWebsite = String(supportInput.website ?? body.support_website ?? "").trim().slice(0, 256);
  const supportMessage = String(supportInput.message ?? body.support_message ?? "").trim().slice(0, 300);

  await env.DB.prepare(
    `INSERT INTO brands (
       brand_id, app_name, inside_logo_url,
       primary_hex, secondary_hex, background_hex, surface_hex, default_preset, theme_preset,
       custom_theme_name, intro_enabled, intro_media_type, intro_media_url, intro_duration_sec,
       home_row_order_json,
       hosts_json, latest_version_code, min_version_code, apk_url, force_update,
       maintenance_mode, maintenance_message,
       tmdb_api_key, live_stream_format, proxy_hosts_json, byedpi_available, announcement_banner,
       support_whatsapp, support_telegram, support_website, support_message,
       updated_at
     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
  )
    .bind(
      brandId,
      appName,
      isSafeHttpUrl(body.inside_logo_url) ? String(body.inside_logo_url || "").trim() : "",
      normalizeHex(body.theme?.primary_hex ?? body.primary_hex, preset.primary_hex),
      normalizeHex(body.theme?.secondary_hex ?? body.secondary_hex, preset.secondary_hex),
      normalizeHex(body.theme?.background_hex ?? body.background_hex, preset.background_hex),
      normalizeHex(body.theme?.surface_hex ?? body.surface_hex, preset.surface_hex),
      legacyPreset,
      presetName,
      customThemeName,
      introEnabled,
      introMediaType,
      introMediaUrl,
      introDurationSec,
      JSON.stringify(homeRowOrder),
      JSON.stringify(hosts),
      Math.max(1, parseInt(body.latest_version_code ?? 1, 10) || 1),
      Math.max(1, parseInt(body.min_version_code ?? 1, 10) || 1),
      isSafeHttpUrl(body.apk_url) ? String(body.apk_url || "").trim() : "",
      body.force_update ? 1 : 0,
      body.maintenance_mode ? 1 : 0,
      String(body.maintenance_message || "").trim().slice(0, 500),
      tmdbApiKey,
      liveStreamFormat,
      JSON.stringify(proxyHosts),
      byedpiAvailable,
      announcementBanner,
      supportWhatsapp,
      supportTelegram,
      supportWebsite,
      supportMessage,
      nowIso
    )
    .run();

  const created = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?").bind(brandId).first();
  return jsonResponse(serializeBrandRow(created, []), 201, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleGetAdminBrand(brandId, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const brandRow = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!brandRow) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }
  const cardsResult = await env.DB.prepare(
    "SELECT * FROM brand_cards WHERE brand_id = ? ORDER BY sort_order ASC, id ASC"
  )
    .bind(brandId)
    .all();
  const commentaryRows = await queryCommentaryChannelsSafe(env.DB, brandId, false);
  const cacheSummary = await getCatalogCacheSummary(env.DB, brandId);

  return jsonResponse(
    serializeAdminBrandRow(brandRow, cardsResult?.results || [], cacheSummary, commentaryRows),
    200,
    {
      ...corsHeaders,
      "Cache-Control": "no-store",
    }
  );
}

async function handleUpdateAdminBrand(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const existing = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!existing) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const themeInput = body.theme && typeof body.theme === "object" ? body.theme : body;
  const introInput = body.intro && typeof body.intro === "object" ? body.intro : body;
  const heroBannerInput =
    body.hero_banner && typeof body.hero_banner === "object" ? body.hero_banner : body;
  const uiInput = body.ui && typeof body.ui === "object" ? body.ui : body;
  const updateInput = body.update && typeof body.update === "object" ? body.update : body;
  const maintInput = body.maintenance && typeof body.maintenance === "object" ? body.maintenance : body;

  const appName =
    body.app_name !== undefined ? String(body.app_name).trim() : existing.app_name;
  if (!appName || appName.length > 80) {
    return errorResponse("app_name must be 1-80 characters", 400, corsHeaders);
  }

  const insideLogoUrl =
    body.inside_logo_url !== undefined
      ? String(body.inside_logo_url || "").trim()
      : existing.inside_logo_url;
  if (!isSafeHttpUrl(insideLogoUrl, true)) {
    return errorResponse("inside_logo_url must be a valid http(s) URL", 400, corsHeaders);
  }

  const apkUrl =
    updateInput.apk_url !== undefined
      ? String(updateInput.apk_url || "").trim()
      : existing.apk_url;
  if (!isSafeHttpUrl(apkUrl, true)) {
    return errorResponse("apk_url must be a valid http(s) URL", 400, corsHeaders);
  }

  const existingPreset = (existing.theme_preset && String(existing.theme_preset).trim()) || existing.default_preset;
  const presetRaw = themeInput.default_preset ?? existingPreset;
  const defaultPreset = ALLOWED_PRESETS.has(presetRaw) ? presetRaw : existingPreset;
  const legacyDefaultPreset = defaultPreset === "velvet_rose" ? "velvet_rose" : "midnight_navy";

  const primaryHex = normalizeHex(themeInput.primary_hex, existing.primary_hex);
  const secondaryHex = normalizeHex(themeInput.secondary_hex, existing.secondary_hex);
  const backgroundHex = normalizeHex(themeInput.background_hex, existing.background_hex);
  const surfaceHex = normalizeHex(themeInput.surface_hex, existing.surface_hex);
  const customThemeName = String(
    themeInput.custom_theme_name !== undefined
      ? themeInput.custom_theme_name
      : body.custom_theme_name !== undefined
      ? body.custom_theme_name
      : existing.custom_theme_name || ""
  )
    .trim()
    .slice(0, 60);

  const hasIntroEnabledInput =
    introInput.enabled !== undefined || body.intro_enabled !== undefined;
  const introEnabled = hasIntroEnabledInput
    ? (introInput.enabled !== undefined ? introInput.enabled : body.intro_enabled)
      ? 1
      : 0
    : Number(existing.intro_enabled ?? 0);

  const introMediaType = normalizeIntroMediaType(
    introInput.media_type ?? body.intro_media_type,
    normalizeIntroMediaType(existing.intro_media_type, "none")
  );
  const introMediaUrl =
    introInput.media_url !== undefined
      ? String(introInput.media_url || "").trim()
      : body.intro_media_url !== undefined
      ? String(body.intro_media_url || "").trim()
      : String(existing.intro_media_url || "");
  if (!isSafeHttpUrl(introMediaUrl, true)) {
    return errorResponse("intro.media_url must be a valid http(s) URL", 400, corsHeaders);
  }
  const rawIntroDuration =
    introInput.duration_sec !== undefined ? introInput.duration_sec : body.intro_duration_sec;
  if (rawIntroDuration !== undefined) {
    const parsedDur = Number(rawIntroDuration);
    if (!Number.isFinite(parsedDur) || parsedDur < 1 || parsedDur > MAX_INTRO_DURATION_SEC) {
      return errorResponse(
        `Opening intro duration must be between 1 and ${MAX_INTRO_DURATION_SEC} seconds`,
        400,
        corsHeaders
      );
    }
  }
  const introDurationSec = normalizeIntroDurationSec(
    rawIntroDuration,
    normalizeIntroDurationSec(existing.intro_duration_sec, 3)
  );
  if (introEnabled === 1 && (introMediaType === "none" || !introMediaUrl)) {
    return errorResponse(
      "Opening intro requires an image or video URL when enabled",
      400,
      corsHeaders
    );
  }

  const hasHeroBannerEnabled =
    (body.hero_banner && body.hero_banner.enabled !== undefined) ||
    body.hero_banner_enabled !== undefined;
  const heroBannerEnabled = hasHeroBannerEnabled
    ? ((body.hero_banner && body.hero_banner.enabled !== undefined)
        ? body.hero_banner.enabled
        : body.hero_banner_enabled)
      ? 1
      : 0
    : Number(existing.hero_banner_enabled ?? 0);

  const heroBannerImageUrl =
    body.hero_banner && body.hero_banner.image_url !== undefined
      ? String(body.hero_banner.image_url || "").trim()
      : body.hero_banner_image_url !== undefined
      ? String(body.hero_banner_image_url || "").trim()
      : String(existing.hero_banner_image_url || "");
  if (!isSafeHttpUrl(heroBannerImageUrl, true)) {
    return errorResponse("hero_banner.image_url must be a valid http(s) URL", 400, corsHeaders);
  }

  const heroBannerBadge = String(
    body.hero_banner && body.hero_banner.badge !== undefined
      ? body.hero_banner.badge
      : body.hero_banner_badge !== undefined
      ? body.hero_banner_badge
      : existing.hero_banner_badge || ""
  )
    .trim()
    .slice(0, 40);

  const heroBannerTitle = String(
    body.hero_banner && body.hero_banner.title !== undefined
      ? body.hero_banner.title
      : body.hero_banner_title !== undefined
      ? body.hero_banner_title
      : existing.hero_banner_title || ""
  )
    .trim()
    .slice(0, 120);

  const heroBannerMessage = String(
    body.hero_banner && body.hero_banner.message !== undefined
      ? body.hero_banner.message
      : body.hero_banner_message !== undefined
      ? body.hero_banner_message
      : existing.hero_banner_message || ""
  )
    .trim()
    .slice(0, 400);

  if (
    heroBannerEnabled === 1 &&
    !heroBannerImageUrl &&
    !heroBannerTitle &&
    !heroBannerMessage
  ) {
    return errorResponse(
      "Custom Hero Banner requires an image URL, title, or message when enabled",
      400,
      corsHeaders
    );
  }

  const buttonShape = normalizeButtonShape(
    uiInput.button_shape ?? body.button_shape,
    normalizeButtonShape(existing.button_shape, "pill")
  );
  const cardRadiusDp = normalizeCardRadiusDp(
    uiInput.card_radius_dp ?? body.card_radius_dp,
    normalizeCardRadiusDp(existing.card_radius_dp, 12)
  );
  const heroLogoRaw =
    uiInput.hero_logo_enabled !== undefined
      ? uiInput.hero_logo_enabled
      : body.hero_logo_enabled !== undefined
      ? body.hero_logo_enabled
      : existing.hero_logo_enabled === undefined
      ? true
      : Boolean(Number(existing.hero_logo_enabled));
  const heroLogoEnabled = heroLogoRaw ? 1 : 0;

  const heroImageFit = normalizeHeroImageFit(
    uiInput.hero_image_fit ?? body.hero_image_fit,
    normalizeHeroImageFit(existing.hero_image_fit, "fit_16_9")
  );
  const heroImageTopCropPct = normalizeHeroImageTopCropPct(
    uiInput.hero_image_top_crop_pct ?? body.hero_image_top_crop_pct,
    normalizeHeroImageTopCropPct(existing.hero_image_top_crop_pct, 30)
  );
  const heroImageZoomPct = normalizeHeroImageZoomPct(
    uiInput.hero_image_zoom_pct ?? body.hero_image_zoom_pct,
    normalizeHeroImageZoomPct(existing.hero_image_zoom_pct, 100)
  );

  const navbarLabelsRaw =
    uiInput.navbar_show_labels !== undefined
      ? uiInput.navbar_show_labels
      : body.navbar_show_labels !== undefined
      ? body.navbar_show_labels
      : existing.navbar_show_labels === undefined
      ? true
      : Boolean(Number(existing.navbar_show_labels));
  const navbarShowLabels = navbarLabelsRaw ? 1 : 0;

  const allowSwitchRaw =
    uiInput.allow_user_theme_switch !== undefined
      ? uiInput.allow_user_theme_switch
      : body.allow_user_theme_switch !== undefined
      ? body.allow_user_theme_switch
      : existing.allow_user_theme_switch === undefined
      ? true
      : Boolean(Number(existing.allow_user_theme_switch));
  const allowUserThemeSwitch = allowSwitchRaw ? 1 : 0;

  const existingRowOrder = normalizeHomeRowOrder(
    parseJsonArraySafe(existing.home_row_order_json),
    DEFAULT_HOME_ROW_ORDER
  );
  const hasRowOrderInput =
    uiInput.home_row_order !== undefined ||
    body.home_row_order !== undefined ||
    body.home_row_order_json !== undefined;
  const homeRowOrder = hasRowOrderInput
    ? normalizeHomeRowOrder(
        uiInput.home_row_order ?? body.home_row_order ?? body.home_row_order_json,
        existingRowOrder
      )
    : existingRowOrder;

  const hosts =
    body.hosts !== undefined || body.hosts_json !== undefined
      ? normalizeHosts(body.hosts ?? body.hosts_json)
      : normalizeHosts(parseJsonArraySafe(existing.hosts_json));

  const latestVersionCode = Math.max(
    1,
    parseInt(updateInput.latest_version_code ?? existing.latest_version_code, 10) || 1
  );
  const minVersionCode = Math.max(
    1,
    parseInt(updateInput.min_version_code ?? existing.min_version_code, 10) || 1
  );
  const forceUpdate =
    updateInput.force_update !== undefined
      ? updateInput.force_update
        ? 1
        : 0
      : Number(existing.force_update ?? 0);

  const maintFlag =
    maintInput.enabled !== undefined
      ? maintInput.enabled
      : body.maintenance_mode !== undefined
      ? body.maintenance_mode
      : Boolean(Number(existing.maintenance_mode ?? 0));
  const maintenanceMode = maintFlag ? 1 : 0;

  const maintenanceMessage = String(
    maintInput.message !== undefined
      ? maintInput.message
      : body.maintenance_message !== undefined
      ? body.maintenance_message
      : existing.maintenance_message || ""
  )
    .trim()
    .slice(0, 500);

  const tmdbApiKey =
    body.tmdb_api_key !== undefined
      ? normalizeTmdbApiKey(body.tmdb_api_key, normalizeTmdbApiKey(existing.tmdb_api_key, ""))
      : normalizeTmdbApiKey(existing.tmdb_api_key, "");

  const existingLiveStreamFormat = normalizeLiveStreamFormat(existing.live_stream_format, "hls");
  const liveStreamFormat =
    body.live_stream_format !== undefined
      ? normalizeLiveStreamFormat(body.live_stream_format, existingLiveStreamFormat)
      : existingLiveStreamFormat;

  const proxyHosts =
    body.proxy_hosts !== undefined || body.proxy_hosts_json !== undefined
      ? normalizeProxyHosts(body.proxy_hosts ?? body.proxy_hosts_json)
      : normalizeProxyHosts(parseJsonArraySafe(existing.proxy_hosts_json));

  const byedpiRaw =
    body.byedpi_available !== undefined
      ? body.byedpi_available
      : existing.byedpi_available === undefined
      ? true
      : Boolean(Number(existing.byedpi_available));
  const byedpiAvailable = byedpiRaw ? 1 : 0;

  const announcementBanner = String(
    body.announcement_banner !== undefined
      ? body.announcement_banner
      : existing.announcement_banner || ""
  )
    .trim()
    .slice(0, 500);

  const supportInput = body.support && typeof body.support === "object" ? body.support : {};
  const supportWhatsapp = String(
    supportInput.whatsapp !== undefined
      ? supportInput.whatsapp
      : body.support_whatsapp !== undefined
      ? body.support_whatsapp
      : existing.support_whatsapp || ""
  )
    .trim()
    .slice(0, 64);
  const supportTelegram = String(
    supportInput.telegram !== undefined
      ? supportInput.telegram
      : body.support_telegram !== undefined
      ? body.support_telegram
      : existing.support_telegram || ""
  )
    .trim()
    .slice(0, 256);
  const supportWebsite = String(
    supportInput.website !== undefined
      ? supportInput.website
      : body.support_website !== undefined
      ? body.support_website
      : existing.support_website || ""
  )
    .trim()
    .slice(0, 256);
  const supportMessage = String(
    supportInput.message !== undefined
      ? supportInput.message
      : body.support_message !== undefined
      ? body.support_message
      : existing.support_message || ""
  )
    .trim()
    .slice(0, 300);

  const csInput =
    body.commentary_studio && typeof body.commentary_studio === "object"
      ? body.commentary_studio
      : {};
  const commentaryStudioRaw =
    csInput.enabled !== undefined
      ? csInput.enabled
      : body.commentary_studio_enabled !== undefined
      ? body.commentary_studio_enabled
      : existing.commentary_studio_enabled === undefined
      ? true
      : Boolean(Number(existing.commentary_studio_enabled));
  const commentaryStudioEnabled = commentaryStudioRaw ? 1 : 0;

  const commentaryStudioTitle = String(
    csInput.title !== undefined
      ? csInput.title
      : body.commentary_studio_title !== undefined
      ? body.commentary_studio_title
      : existing.commentary_studio_title || ""
  )
    .trim()
    .slice(0, 80);

  const commentaryStudioButtonLabel = String(
    csInput.button_label !== undefined
      ? csInput.button_label
      : body.commentary_studio_button_label !== undefined
      ? body.commentary_studio_button_label
      : existing.commentary_studio_button_label || ""
  )
    .trim()
    .slice(0, 24);

  const commentaryStudioWelcomeDesc = String(
    csInput.welcome_description !== undefined
      ? csInput.welcome_description
      : body.commentary_studio_welcome_desc !== undefined
      ? body.commentary_studio_welcome_desc
      : existing.commentary_studio_welcome_desc || ""
  )
    .trim()
    .slice(0, 300);

  const commentaryStudioShowWelcomeRaw =
    csInput.show_welcome_dialog !== undefined
      ? csInput.show_welcome_dialog
      : body.commentary_studio_show_welcome !== undefined
      ? body.commentary_studio_show_welcome
      : existing.commentary_studio_show_welcome === undefined
      ? true
      : Boolean(Number(existing.commentary_studio_show_welcome));
  const commentaryStudioShowWelcome = commentaryStudioShowWelcomeRaw ? 1 : 0;

  const commentaryStudioAutoSyncRaw =
    csInput.auto_sync_enabled !== undefined
      ? csInput.auto_sync_enabled
      : body.commentary_studio_auto_sync !== undefined
      ? body.commentary_studio_auto_sync
      : existing.commentary_studio_auto_sync === undefined
      ? true
      : Boolean(Number(existing.commentary_studio_auto_sync));
  const commentaryStudioAutoSync = commentaryStudioAutoSyncRaw ? 1 : 0;

  const resyncMinCandidate = Number(
    csInput.periodic_resync_minutes !== undefined
      ? csInput.periodic_resync_minutes
      : body.commentary_studio_resync_min !== undefined
      ? body.commentary_studio_resync_min
      : existing.commentary_studio_resync_min ?? 5
  );
  const commentaryStudioResyncMin = Number.isFinite(resyncMinCandidate)
    ? Math.max(0, Math.min(30, Math.trunc(resyncMinCandidate)))
    : 5;

  const driftMsCandidate = Number(
    csInput.drift_threshold_ms !== undefined
      ? csInput.drift_threshold_ms
      : body.commentary_studio_drift_ms !== undefined
      ? body.commentary_studio_drift_ms
      : existing.commentary_studio_drift_ms ?? 400
  );
  const commentaryStudioDriftMs = Number.isFinite(driftMsCandidate)
    ? Math.max(150, Math.min(2000, Math.trunc(driftMsCandidate)))
    : 400;

  const stepMsCandidate = Number(
    csInput.default_delay_step_ms !== undefined
      ? csInput.default_delay_step_ms
      : body.commentary_studio_step_ms !== undefined
      ? body.commentary_studio_step_ms
      : existing.commentary_studio_step_ms ?? 500
  );
  const commentaryStudioStepMs = Number.isFinite(stepMsCandidate)
    ? Math.max(100, Math.min(2000, Math.trunc(stepMsCandidate)))
    : 500;

  const commentaryStudioAutoPromptRaw =
    csInput.auto_prompt_foreign_channels !== undefined
      ? csInput.auto_prompt_foreign_channels
      : body.commentary_studio_auto_prompt !== undefined
      ? body.commentary_studio_auto_prompt
      : existing.commentary_studio_auto_prompt === undefined
      ? false
      : Boolean(Number(existing.commentary_studio_auto_prompt));
  const commentaryStudioAutoPrompt = commentaryStudioAutoPromptRaw ? 1 : 0;

  const updatedAt = new Date().toISOString();

  await env.DB.prepare(
    `UPDATE brands
        SET app_name = ?,
            inside_logo_url = ?,
            primary_hex = ?,
            secondary_hex = ?,
            background_hex = ?,
            surface_hex = ?,
            default_preset = ?,
            theme_preset = ?,
            custom_theme_name = ?,
            intro_enabled = ?,
            intro_media_type = ?,
            intro_media_url = ?,
            intro_duration_sec = ?,
            hero_banner_enabled = ?,
            hero_banner_image_url = ?,
            hero_banner_badge = ?,
            hero_banner_title = ?,
            hero_banner_message = ?,
            commentary_studio_enabled = ?,
            commentary_studio_title = ?,
            commentary_studio_button_label = ?,
            commentary_studio_welcome_desc = ?,
            commentary_studio_show_welcome = ?,
            commentary_studio_auto_sync = ?,
            commentary_studio_resync_min = ?,
            commentary_studio_drift_ms = ?,
            commentary_studio_step_ms = ?,
            commentary_studio_auto_prompt = ?,
            button_shape = ?,
            card_radius_dp = ?,
            hero_logo_enabled = ?,
            hero_image_fit = ?,
            hero_image_top_crop_pct = ?,
            hero_image_zoom_pct = ?,
            navbar_show_labels = ?,
            allow_user_theme_switch = ?,
            home_row_order_json = ?,
            hosts_json = ?,
            latest_version_code = ?,
            min_version_code = ?,
            apk_url = ?,
            force_update = ?,
            maintenance_mode = ?,
            maintenance_message = ?,
            tmdb_api_key = ?,
            live_stream_format = ?,
            proxy_hosts_json = ?,
            byedpi_available = ?,
            announcement_banner = ?,
            support_whatsapp = ?,
            support_telegram = ?,
            support_website = ?,
            support_message = ?,
            updated_at = ?
      WHERE brand_id = ?`
  )
    .bind(
      appName,
      insideLogoUrl,
      primaryHex,
      secondaryHex,
      backgroundHex,
      surfaceHex,
      legacyDefaultPreset,
      defaultPreset,
      customThemeName,
      introEnabled,
      introMediaType,
      introMediaUrl,
      introDurationSec,
      heroBannerEnabled,
      heroBannerImageUrl,
      heroBannerBadge,
      heroBannerTitle,
      heroBannerMessage,
      commentaryStudioEnabled,
      commentaryStudioTitle,
      commentaryStudioButtonLabel,
      commentaryStudioWelcomeDesc,
      commentaryStudioShowWelcome,
      commentaryStudioAutoSync,
      commentaryStudioResyncMin,
      commentaryStudioDriftMs,
      commentaryStudioStepMs,
      commentaryStudioAutoPrompt,
      buttonShape,
      cardRadiusDp,
      heroLogoEnabled,
      heroImageFit,
      heroImageTopCropPct,
      heroImageZoomPct,
      navbarShowLabels,
      allowUserThemeSwitch,
      JSON.stringify(homeRowOrder),
      JSON.stringify(hosts),
      latestVersionCode,
      minVersionCode,
      apkUrl,
      forceUpdate,
      maintenanceMode,
      maintenanceMessage,
      tmdbApiKey,
      liveStreamFormat,
      JSON.stringify(proxyHosts),
      byedpiAvailable,
      announcementBanner,
      supportWhatsapp,
      supportTelegram,
      supportWebsite,
      supportMessage,
      updatedAt,
      brandId
    )
    .run();

  return handleGetAdminBrand(brandId, env, corsHeaders);
}

async function handleListCards(brandId, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const rows = await env.DB.prepare(
    "SELECT * FROM brand_cards WHERE brand_id = ? ORDER BY sort_order ASC, id ASC"
  )
    .bind(brandId)
    .all();

  return jsonResponse(
    { brand_id: brandId, cards: (rows?.results || []).map(serializeCardRow) },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleCreateCard(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const brand = await env.DB.prepare("SELECT brand_id FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!brand) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const title = String(body.title || "").trim();
  if (!title || title.length > 80) {
    return errorResponse("Card title is required (max 80 chars)", 400, corsHeaders);
  }
  const contentType = String(body.content_type || "").trim().toLowerCase();
  if (!ALLOWED_CONTENT_TYPES.has(contentType)) {
    return errorResponse("content_type must be 'live', 'vod', or 'series'", 400, corsHeaders);
  }
  const imageUrl = String(body.image_url || "").trim();
  if (!isSafeHttpUrl(imageUrl, true)) {
    return errorResponse("image_url must be a valid http(s) URL", 400, corsHeaders);
  }

  const categoryIds = normalizeCategoryIds(body.category_ids ?? body.category_ids_json ?? []);
  const itemOrder = normalizeItemOrder(body.item_order ?? body.item_order_json ?? []);
  const sortOrder = parseInt(body.sort_order ?? 0, 10) || 0;
  const enabled = body.enabled === undefined ? 1 : body.enabled ? 1 : 0;
  const surfaceScope = normalizeSurfaceScope(body.surface_scope ?? body.surface, contentType);
  const showOnHome = surfaceScope === "home" ? 1 : body.show_on_home ? 1 : 0;

  if (enabled === 1 && categoryIds.length === 0) {
    return errorResponse(
      "Active cards must have at least one category_id assigned (or disable the card first)",
      400,
      corsHeaders
    );
  }

  const insertResult = await env.DB.prepare(
    `INSERT INTO brand_cards (
       brand_id, title, image_url, content_type, surface_scope, show_on_home,
       category_ids_json, item_order_json, sort_order, enabled
     )
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
  )
    .bind(
      brandId,
      title,
      imageUrl,
      contentType,
      surfaceScope,
      showOnHome,
      JSON.stringify(categoryIds),
      JSON.stringify(itemOrder),
      sortOrder,
      enabled
    )
    .run();

  const newId = insertResult?.meta?.last_row_id;
  await env.DB.prepare("UPDATE brands SET updated_at = ? WHERE brand_id = ?")
    .bind(new Date().toISOString(), brandId)
    .run();

  const created = await env.DB.prepare("SELECT * FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(newId, brandId)
    .first();

  return jsonResponse(serializeCardRow(created), 201, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleUpdateCard(brandId, cardIdParam, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const cardId = parseInt(cardIdParam ?? body.id, 10);
  if (!Number.isFinite(cardId) || cardId <= 0) {
    return errorResponse("Valid card id is required", 400, corsHeaders);
  }

  const existing = await env.DB.prepare("SELECT * FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(cardId, brandId)
    .first();
  if (!existing) {
    return errorResponse(`Card ${cardId} not found for brand '${brandId}'`, 404, corsHeaders);
  }

  const title = body.title !== undefined ? String(body.title).trim() : existing.title;
  if (!title || title.length > 80) {
    return errorResponse("Card title must be 1-80 characters", 400, corsHeaders);
  }
  const contentType =
    body.content_type !== undefined
      ? String(body.content_type).trim().toLowerCase()
      : existing.content_type;
  if (!ALLOWED_CONTENT_TYPES.has(contentType)) {
    return errorResponse("content_type must be 'live', 'vod', or 'series'", 400, corsHeaders);
  }
  const imageUrl =
    body.image_url !== undefined ? String(body.image_url || "").trim() : existing.image_url;
  if (!isSafeHttpUrl(imageUrl, true)) {
    return errorResponse("image_url must be a valid http(s) URL", 400, corsHeaders);
  }

  const categoryIds =
    body.category_ids !== undefined || body.category_ids_json !== undefined
      ? normalizeCategoryIds(body.category_ids ?? body.category_ids_json)
      : normalizeCategoryIds(parseJsonArraySafe(existing.category_ids_json));
  const itemOrder =
    body.item_order !== undefined || body.item_order_json !== undefined
      ? normalizeItemOrder(body.item_order ?? body.item_order_json)
      : normalizeItemOrder(parseJsonArraySafe(existing.item_order_json));
  const sortOrder =
    body.sort_order !== undefined
      ? parseInt(body.sort_order, 10) || 0
      : Number(existing.sort_order ?? 0);
  const enabled =
    body.enabled !== undefined ? (body.enabled ? 1 : 0) : Number(existing.enabled ?? 1);

  const existingSurface = normalizeSurfaceScope(existing.surface_scope, existing.content_type);
  let surfaceScope;
  if (body.surface_scope !== undefined || body.surface !== undefined) {
    surfaceScope = normalizeSurfaceScope(body.surface_scope ?? body.surface, contentType);
  } else if (body.content_type !== undefined && existingSurface !== "home") {
    surfaceScope = defaultSurfaceForContentType(contentType);
  } else {
    surfaceScope = existingSurface;
  }

  let showOnHome;
  if (surfaceScope === "home") {
    showOnHome = 1;
  } else if (body.show_on_home !== undefined) {
    showOnHome = body.show_on_home ? 1 : 0;
  } else {
    showOnHome = Number(existing.show_on_home ?? 0) ? 1 : 0;
  }

  if (enabled === 1 && categoryIds.length === 0) {
    return errorResponse(
      "Active cards must have at least one category_id assigned (or disable the card first)",
      400,
      corsHeaders
    );
  }

  await env.DB.prepare(
    `UPDATE brand_cards
        SET title = ?,
            image_url = ?,
            content_type = ?,
            surface_scope = ?,
            show_on_home = ?,
            category_ids_json = ?,
            item_order_json = ?,
            sort_order = ?,
            enabled = ?
      WHERE id = ? AND brand_id = ?`
  )
    .bind(
      title,
      imageUrl,
      contentType,
      surfaceScope,
      showOnHome,
      JSON.stringify(categoryIds),
      JSON.stringify(itemOrder),
      sortOrder,
      enabled,
      cardId,
      brandId
    )
    .run();

  await env.DB.prepare("UPDATE brands SET updated_at = ? WHERE brand_id = ?")
    .bind(new Date().toISOString(), brandId)
    .run();

  const updated = await env.DB.prepare("SELECT * FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(cardId, brandId)
    .first();

  return jsonResponse(serializeCardRow(updated), 200, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleDeleteCard(brandId, cardIdParam, url, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const cardId = parseInt(cardIdParam ?? url.searchParams.get("id"), 10);
  if (!Number.isFinite(cardId) || cardId <= 0) {
    return errorResponse("Valid card id is required", 400, corsHeaders);
  }

  const existing = await env.DB.prepare("SELECT id FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(cardId, brandId)
    .first();
  if (!existing) {
    return errorResponse(`Card ${cardId} not found for brand '${brandId}'`, 404, corsHeaders);
  }

  await env.DB.prepare("DELETE FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(cardId, brandId)
    .run();
  await env.DB.prepare("UPDATE brands SET updated_at = ? WHERE brand_id = ?")
    .bind(new Date().toISOString(), brandId)
    .run();

  return jsonResponse({ deleted: true, id: cardId, brand_id: brandId }, 200, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleReorderCards(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = await readJsonBody(request);
  const rawOrder = Array.isArray(body?.ordered_ids) ? body.ordered_ids : [];
  const orderedIds = rawOrder
    .map((id) => parseInt(id, 10))
    .filter((id) => Number.isFinite(id) && id > 0);
  if (orderedIds.length === 0) {
    return errorResponse("ordered_ids must be a non-empty array of card IDs", 400, corsHeaders);
  }

  for (let idx = 0; idx < orderedIds.length; idx++) {
    await env.DB.prepare("UPDATE brand_cards SET sort_order = ? WHERE id = ? AND brand_id = ?")
      .bind(idx, orderedIds[idx], brandId)
      .run();
  }
  await env.DB.prepare("UPDATE brands SET updated_at = ? WHERE brand_id = ?")
    .bind(new Date().toISOString(), brandId)
    .run();

  return handleListCards(brandId, env, corsHeaders);
}

async function handleUploadAsset(request, url, env, corsHeaders) {
  if (!env.ASSETS_BUCKET) {
    return errorResponse("R2 bucket binding ASSETS_BUCKET is not configured", 503, corsHeaders);
  }
  const contentTypeHeader = request.headers.get("Content-Type") || "";
  if (!contentTypeHeader.toLowerCase().includes("multipart/form-data")) {
    return errorResponse("Expected multipart/form-data with 'file' field", 400, corsHeaders);
  }

  let formData;
  try {
    formData = await request.formData();
  } catch {
    return errorResponse("Failed to parse multipart form data", 400, corsHeaders);
  }

  const file = formData.get("file");
  if (!file || typeof file.arrayBuffer !== "function") {
    return errorResponse("Missing 'file' upload field", 400, corsHeaders);
  }

  const brandIdRaw = String(formData.get("brand_id") || "meem_tv").trim().toLowerCase();
  const brandId = isValidBrandId(brandIdRaw) ? brandIdRaw : "shared";
  const folderRaw = String(formData.get("folder") || "cards").trim().toLowerCase();
  const folder = ALLOWED_UPLOAD_FOLDERS.has(folderRaw) ? folderRaw : "cards";

  const fileName = String(file.name || "asset").toLowerCase();
  const mime = String(file.type || "").toLowerCase();
  const isApk = folder === "apks" || fileName.endsWith(".apk") || ALLOWED_APK_MIME_TYPES.has(mime);

  let ext = ALLOWED_IMAGE_MIME_TYPES.get(mime) || ALLOWED_VIDEO_MIME_TYPES.get(mime);
  let resolvedContentType = mime;

  if (!ext && isApk) {
    ext = "apk";
    resolvedContentType = "application/vnd.android.package-archive";
  } else if (!ext) {
    if (fileName.endsWith(".webp")) {
      ext = "webp";
      resolvedContentType = "image/webp";
    } else if (fileName.endsWith(".png")) {
      ext = "png";
      resolvedContentType = "image/png";
    } else if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) {
      ext = "jpg";
      resolvedContentType = "image/jpeg";
    } else if (fileName.endsWith(".gif")) {
      ext = "gif";
      resolvedContentType = "image/gif";
    } else if (fileName.endsWith(".svg")) {
      ext = "svg";
      resolvedContentType = "image/svg+xml";
    } else if (fileName.endsWith(".mp4")) {
      ext = "mp4";
      resolvedContentType = "video/mp4";
    } else if (fileName.endsWith(".webm")) {
      ext = "webm";
      resolvedContentType = "video/webm";
    }
  }

  if (!ext) {
    return errorResponse(
      "Unsupported file type. Upload WebP, PNG, JPEG, GIF, SVG images, MP4/WebM intro videos, or APK files.",
      415,
      corsHeaders
    );
  }

  const isVideo = ext === "mp4" || ext === "webm";
  const maxSize = ext === "apk" ? MAX_APK_BYTES : isVideo ? MAX_VIDEO_BYTES : MAX_IMAGE_BYTES;
  const buffer = await file.arrayBuffer();
  if (buffer.byteLength === 0) {
    return errorResponse("Uploaded file is empty", 400, corsHeaders);
  }
  if (buffer.byteLength > maxSize) {
    return errorResponse(
      `File exceeds size limit (${Math.round(maxSize / (1024 * 1024))} MB)`,
      413,
      corsHeaders
    );
  }

  const baseName = fileName
    .replace(/\.[^.]+$/, "")
    .replace(/[^a-z0-9_-]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 40) || "asset";
  const key = `${brandId}/${folder}/${Date.now()}-${baseName}.${ext}`;

  await env.ASSETS_BUCKET.put(key, buffer, {
    httpMetadata: {
      contentType: resolvedContentType,
      cacheControl: "public, max-age=31536000, immutable",
    },
    customMetadata: {
      brandId,
      folder,
    },
  });

  const configuredBase = String(env.R2_PUBLIC_BASE_URL || "").trim().replace(/\/+$/, "");
  const publicUrl = configuredBase
    ? `${configuredBase}/${key}`
    : `${url.origin}/assets/${key}`;

  return jsonResponse(
    {
      url: publicUrl,
      key,
      size: buffer.byteLength,
      content_type: resolvedContentType,
      media_type: isVideo ? "video" : ext === "apk" ? "apk" : "image",
    },
    201,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleServeR2Asset(assetKey, request, env, corsHeaders) {
  if (!env.ASSETS_BUCKET) {
    return errorResponse("R2 bucket binding ASSETS_BUCKET is not configured", 503, corsHeaders);
  }
  const cleanKey = decodeURIComponent(assetKey).replace(/^\/+/, "");
  if (!cleanKey || cleanKey.includes("..")) {
    return errorResponse("Invalid asset key", 400, corsHeaders);
  }

  const rangeHeader = request?.headers?.get("Range") || "";
  const hasRange = Boolean(rangeHeader);
  const object = hasRange
    ? await env.ASSETS_BUCKET.get(cleanKey, { range: request.headers })
    : await env.ASSETS_BUCKET.get(cleanKey);
  if (!object) {
    return errorResponse("Asset not found", 404, corsHeaders);
  }

  const headers = new Headers(corsHeaders);
  if (typeof object.writeHttpMetadata === "function") {
    object.writeHttpMetadata(headers);
  }
  if (!headers.has("Content-Type")) {
    headers.set("Content-Type", object.httpMetadata?.contentType || "application/octet-stream");
  }
  headers.set("Cache-Control", "public, max-age=31536000, immutable");
  headers.set("Accept-Ranges", "bytes");
  if (object.httpEtag) {
    headers.set("ETag", object.httpEtag);
  }

  if (hasRange && object.range && typeof object.size === "number") {
    const start = object.range.offset ?? 0;
    const length = object.range.length ?? Math.max(0, object.size - start);
    const end = start + length - 1;
    headers.set("Content-Range", `bytes ${start}-${end}/${object.size}`);
    headers.set("Content-Length", String(length));
    return new Response(object.body, { status: 206, headers });
  }

  if (typeof object.size === "number") {
    headers.set("Content-Length", String(object.size));
  }
  return new Response(object.body, { status: 200, headers });
}

async function handleAdminLogoProxy(url, corsHeaders, fetchImpl = fetch) {
  const targetRaw = String(url.searchParams.get("url") || "").trim();
  if (!isSafeHttpUrl(targetRaw, false)) {
    return errorResponse("Invalid logo URL", 400, corsHeaders);
  }
  let parsed;
  try {
    parsed = new URL(targetRaw);
  } catch {
    return errorResponse("Invalid logo URL", 400, corsHeaders);
  }
  if (parsed.protocol !== "https:") {
    return errorResponse("Only HTTPS logo URLs can be proxied", 400, corsHeaders);
  }
  if (isDisallowedProxyHost(parsed.hostname)) {
    return errorResponse("Logo host is not allowed", 400, corsHeaders);
  }

  let upstream;
  try {
    upstream = await fetchImpl(parsed.toString(), {
      method: "GET",
      redirect: "follow",
      headers: {
        Accept: "image/*,*/*;q=0.8",
        "User-Agent": "ControlPanel-LogoPalette/1.0",
      },
    });
  } catch (err) {
    return errorResponse(`Unable to fetch logo URL: ${err.message}`, 502, corsHeaders);
  }

  if (!upstream.ok) {
    return errorResponse(`Upstream logo returned HTTP ${upstream.status}`, 502, corsHeaders);
  }
  const contentType = String(upstream.headers.get("Content-Type") || "").split(";")[0].trim().toLowerCase();
  if (!contentType.startsWith("image/")) {
    return errorResponse("Target URL did not return an image", 400, corsHeaders);
  }
  const buffer = await upstream.arrayBuffer();
  if (buffer.byteLength === 0 || buffer.byteLength > 5 * 1024 * 1024) {
    return errorResponse("Logo image exceeds 5 MB limit or is empty", 413, corsHeaders);
  }

  return new Response(buffer, {
    status: 200,
    headers: {
      ...corsHeaders,
      "Content-Type": contentType,
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff",
    },
  });
}

async function resolveBrandCatalogCreds(brandId, body, env) {
  let brandRow = null;
  if (brandId && isValidBrandId(brandId)) {
    brandRow = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?")
      .bind(brandId)
      .first();
  }
  const hosts = brandRow ? normalizeHosts(parseJsonArraySafe(brandRow.hosts_json)) : [];
  const host = String(body?.host || "").trim() || String(brandRow?.catalog_host || "").trim() || hosts[0] || "";
  const username = String(body?.username || "").trim() || String(brandRow?.catalog_username || "").trim();
  const password =
    body?.password !== undefined && String(body.password) !== ""
      ? String(body.password)
      : String(brandRow?.catalog_password || "");
  const relayUrl =
    body?.relay_url !== undefined && String(body.relay_url).trim() !== ""
      ? String(body.relay_url).trim()
      : String(brandRow?.catalog_relay_url || "").trim();
  return { brandRow, host, username, password, relayUrl };
}

async function handleUpdateCatalogConnection(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const existing = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!existing) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const rawHost =
    body.host !== undefined ? String(body.host || "").trim().replace(/\/+$/, "") : String(existing.catalog_host || "");
  const normalizedHost = rawHost ? (/^https?:\/\//i.test(rawHost) ? rawHost : `http://${rawHost}`) : "";
  if (normalizedHost && !isSafeHttpUrl(normalizedHost, true)) {
    return errorResponse("Server host must be a valid http:// or https:// URL", 400, corsHeaders);
  }
  if (normalizedHost) {
    try {
      const parsed = new URL(normalizedHost);
      if (isDisallowedProxyHost(parsed.hostname)) {
        return errorResponse("Private or loopback server host addresses are not allowed", 400, corsHeaders);
      }
    } catch {
      return errorResponse("Invalid server host URL", 400, corsHeaders);
    }
  }

  const username =
    body.username !== undefined
      ? String(body.username || "").trim().slice(0, 128)
      : String(existing.catalog_username || "");

  let password = String(existing.catalog_password || "");
  if (body.clear_password === true) {
    password = "";
  } else if (body.password !== undefined && String(body.password) !== "") {
    password = String(body.password).slice(0, 256);
  }

  const relayUrl =
    body.relay_url !== undefined
      ? String(body.relay_url || "").trim()
      : String(existing.catalog_relay_url || "");
  if (relayUrl) {
    if (!isSafeHttpUrl(relayUrl, true)) {
      return errorResponse("Relay URL must be a valid http(s) URL", 400, corsHeaders);
    }
    try {
      const parsedRelay = new URL(relayUrl);
      if (isDisallowedProxyHost(parsedRelay.hostname)) {
        return errorResponse("Private or loopback relay URLs are not allowed", 400, corsHeaders);
      }
    } catch {
      return errorResponse("Invalid relay URL", 400, corsHeaders);
    }
  }

  await env.DB.prepare(
    `UPDATE brands
        SET catalog_host = ?,
            catalog_username = ?,
            catalog_password = ?,
            catalog_relay_url = ?
      WHERE brand_id = ?`
  )
    .bind(normalizedHost, username, password, relayUrl, brandId)
    .run();

  const refreshed = await env.DB.prepare("SELECT * FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  const cacheSummary = await getCatalogCacheSummary(env.DB, brandId);

  return jsonResponse(
    {
      ok: true,
      brand_id: brandId,
      catalog_connection: serializeAdminCatalogConnection(refreshed, cacheSummary),
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleTestCatalogConnection(brandId, request, env, corsHeaders, fetchImpl = fetch) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = (await readJsonBody(request)) || {};
  const { brandRow, host, username, password, relayUrl } = await resolveBrandCatalogCreds(brandId, body, env);
  if (!brandRow) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  let authUrl;
  try {
    authUrl = buildCatalogApiUrl({ host, username, password });
  } catch (err) {
    return errorResponse(err.message || "Missing media server connection details", 400, corsHeaders);
  }

  const authRes = await fetchCatalogUpstream({ targetUrl: authUrl, relayUrl, env, fetchImpl });
  const cacheSummary = await getCatalogCacheSummary(env.DB, brandId);

  if (!authRes.ok) {
    return jsonResponse(
      {
        ok: false,
        code: authRes.code,
        upstream_status: authRes.upstream_status || 0,
        error: authRes.error,
        cache: cacheSummary,
      },
      authRes.status || 502,
      { ...corsHeaders, "Cache-Control": "no-store" }
    );
  }

  const userInfo = authRes.data?.user_info || {};
  const authOk = Number(userInfo.auth) === 1;
  if (!authOk) {
    return jsonResponse(
      {
        ok: false,
        code: "UPSTREAM_AUTH_FAILED",
        error: "Server rejected username or password (auth=0)",
        cache: cacheSummary,
      },
      401,
      { ...corsHeaders, "Cache-Control": "no-store" }
    );
  }

  const categoryCounts = {};
  if (body.sync_categories !== false) {
    for (const type of ["live", "vod", "series"]) {
      try {
        const catUrl = buildCatalogCategoriesUrl({ host, username, password, type });
        const catRes = await fetchCatalogUpstream({ targetUrl: catUrl, relayUrl, env, fetchImpl });
        if (catRes.ok && Array.isArray(catRes.data)) {
          const normalized = normalizeCatalogCategories(catRes.data);
          await writeCatalogCache(env.DB, brandId, `categories:${type}`, normalized);
          categoryCounts[type] = normalized.length;
        }
      } catch {
        // Non-fatal during test
      }
    }
  }

  const refreshedCache = await getCatalogCacheSummary(env.DB, brandId);
  return jsonResponse(
    {
      ok: true,
      source: authRes.source,
      account: {
        status: String(userInfo.status || "Active"),
        exp_date: userInfo.exp_date ? String(userInfo.exp_date) : "",
        max_connections: String(userInfo.max_connections || ""),
        active_cons: String(userInfo.active_cons || ""),
      },
      category_counts: categoryCounts,
      cache: refreshedCache,
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleBrandCatalogCategories(brandId, request, env, corsHeaders, fetchImpl = fetch) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = (await readJsonBody(request)) || {};
  const type = String(body.type || body.content_type || "live").trim().toLowerCase();
  if (!ALLOWED_CONTENT_TYPES.has(type)) {
    return errorResponse("Invalid type: expected 'live', 'vod', or 'series'", 400, corsHeaders);
  }

  const cacheKey = `categories:${type}`;
  const cached = await readCatalogCache(env.DB, brandId, cacheKey);
  if (body.prefer_cache && cached && cached.items.length > 0) {
    return jsonResponse(
      {
        categories: cached.items,
        count: cached.items.length,
        source: "cache",
        cached_at: cached.updated_at,
      },
      200,
      { ...corsHeaders, "Cache-Control": "no-store" }
    );
  }

  const { brandRow, host, username, password, relayUrl } = await resolveBrandCatalogCreds(brandId, body, env);
  if (!brandRow) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  let targetUrl;
  try {
    targetUrl = buildCatalogCategoriesUrl({ host, username, password, type });
  } catch (err) {
    if (cached && cached.items.length > 0) {
      return jsonResponse(
        {
          categories: cached.items,
          count: cached.items.length,
          source: "cache",
          cached_at: cached.updated_at,
          warning: err.message,
        },
        200,
        { ...corsHeaders, "Cache-Control": "no-store" }
      );
    }
    return errorResponse(err.message || "Invalid catalog request parameters", 400, corsHeaders);
  }

  const upstreamRes = await fetchCatalogUpstream({ targetUrl, relayUrl, env, fetchImpl });
  if (!upstreamRes.ok) {
    if (cached && cached.items.length > 0) {
      return jsonResponse(
        {
          categories: cached.items,
          count: cached.items.length,
          source: "cache",
          cached_at: cached.updated_at,
          warning: upstreamRes.error,
          upstream_code: upstreamRes.code,
        },
        200,
        { ...corsHeaders, "Cache-Control": "no-store" }
      );
    }
    return jsonResponse(
      {
        error: upstreamRes.error,
        code: upstreamRes.code,
        upstream_status: upstreamRes.upstream_status || 0,
        cached_available: false,
      },
      upstreamRes.status || 502,
      { ...corsHeaders, "Cache-Control": "no-store" }
    );
  }

  if (!Array.isArray(upstreamRes.data)) {
    return errorResponse(
      "Catalog server did not return a category list (check username, password, or server URL)",
      422,
      corsHeaders
    );
  }

  const categories = normalizeCatalogCategories(upstreamRes.data);
  await writeCatalogCache(env.DB, brandId, cacheKey, categories);

  return jsonResponse(
    {
      categories,
      count: categories.length,
      source: upstreamRes.source,
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleBrandCatalogItems(brandId, request, env, corsHeaders, fetchImpl = fetch) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = (await readJsonBody(request)) || {};
  const { brandRow, host, username, password, relayUrl } = await resolveBrandCatalogCreds(brandId, body, env);
  if (!brandRow) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  let cardRow = null;
  if (body.card_id !== undefined && body.card_id !== null && String(body.card_id).trim() !== "") {
    const parsedCardId = parseInt(body.card_id, 10);
    if (Number.isFinite(parsedCardId) && parsedCardId > 0) {
      cardRow = await env.DB.prepare("SELECT * FROM brand_cards WHERE id = ? AND brand_id = ?")
        .bind(parsedCardId, brandId)
        .first();
    }
  }

  const contentType = String(body.content_type || cardRow?.content_type || "live").trim().toLowerCase();
  if (!ALLOWED_CONTENT_TYPES.has(contentType)) {
    return errorResponse("content_type must be 'live', 'vod', or 'series'", 400, corsHeaders);
  }

  const categoryIds = normalizeCategoryIds(
    body.category_ids !== undefined
      ? body.category_ids
      : cardRow
      ? parseJsonArraySafe(cardRow.category_ids_json)
      : []
  );
  if (categoryIds.length === 0) {
    return errorResponse("Assign at least one category_id to this card first", 400, corsHeaders);
  }

  const savedItemOrder = cardRow
    ? normalizeItemOrder(parseJsonArraySafe(cardRow.item_order_json))
    : normalizeItemOrder(body.item_order || []);
  const forceRefresh = Boolean(body.force_refresh);
  const action = catalogItemsActionForType(contentType);

  const mergedById = new Map();
  const missingCategories = [];
  let usedLive = false;
  let usedCache = false;
  let latestCachedAt = null;
  let lastWarning = "";
  let lastUpstreamCode = "";
  let upstreamBlocked = false;

  for (const catId of categoryIds) {
    const cacheKey = `items:${contentType}:${catId}`;
    const cached = await readCatalogCache(env.DB, brandId, cacheKey);

    if (!forceRefresh && cached && cached.items.length > 0) {
      usedCache = true;
      if (cached.updated_at && (!latestCachedAt || cached.updated_at > latestCachedAt)) {
        latestCachedAt = cached.updated_at;
      }
      for (const item of cached.items) {
        if (item?.id && !mergedById.has(String(item.id))) {
          mergedById.set(String(item.id), item);
        }
      }
      continue;
    }

    let fetchedItems = null;
    if (!upstreamBlocked && host && username && password) {
      try {
        const targetUrl = buildCatalogApiUrl({
          host,
          username,
          password,
          action,
          categoryId: catId,
        });
        const upstreamRes = await fetchCatalogUpstream({ targetUrl, relayUrl, env, fetchImpl });
        if (upstreamRes.ok && Array.isArray(upstreamRes.data)) {
          fetchedItems = normalizeCatalogItems(upstreamRes.data, contentType);
          await writeCatalogCache(env.DB, brandId, cacheKey, fetchedItems);
          usedLive = true;
        } else {
          lastWarning = upstreamRes.error || "Upstream fetch failed";
          lastUpstreamCode = upstreamRes.code || "";
          if (upstreamRes.code === "UPSTREAM_403_DATACENTER_BLOCKED") {
            upstreamBlocked = true;
          }
        }
      } catch (err) {
        lastWarning = err?.message || "Invalid catalog credentials";
      }
    }

    if (fetchedItems) {
      for (const item of fetchedItems) {
        if (!mergedById.has(item.id)) {
          mergedById.set(item.id, item);
        }
      }
    } else if (cached && cached.items.length > 0) {
      usedCache = true;
      if (cached.updated_at && (!latestCachedAt || cached.updated_at > latestCachedAt)) {
        latestCachedAt = cached.updated_at;
      }
      for (const item of cached.items) {
        if (item?.id && !mergedById.has(String(item.id))) {
          mergedById.set(String(item.id), item);
        }
      }
    } else {
      missingCategories.push(catId);
    }
  }

  const orderedItems = applyItemOrder(Array.from(mergedById.values()), savedItemOrder);
  if (orderedItems.length === 0 && missingCategories.length > 0 && lastUpstreamCode) {
    return jsonResponse(
      {
        error: lastWarning || "Could not fetch items for these categories",
        code: lastUpstreamCode,
        missing_categories: missingCategories,
        item_order: savedItemOrder,
        cached_available: false,
      },
      502,
      { ...corsHeaders, "Cache-Control": "no-store" }
    );
  }

  const source = usedLive && usedCache ? "mixed" : usedLive ? "live" : "cache";
  return jsonResponse(
    {
      brand_id: brandId,
      card_id: cardRow ? Number(cardRow.id) : null,
      content_type: contentType,
      category_ids: categoryIds,
      items: orderedItems,
      count: orderedItems.length,
      item_order: savedItemOrder,
      source,
      cached_at: latestCachedAt,
      missing_categories: missingCategories,
      warning: lastWarning || undefined,
      upstream_code: lastUpstreamCode || undefined,
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleCatalogCacheUpload(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const brandRow = await env.DB.prepare("SELECT brand_id FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!brandRow) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const entries = [];
  if (Array.isArray(body.entries)) {
    for (const entry of body.entries) {
      if (entry && typeof entry === "object") entries.push(entry);
    }
  } else if (body.kind === "categories") {
    entries.push({
      kind: "categories",
      content_type: body.content_type || body.type,
      items: body.categories ?? body.items,
    });
  } else if (body.kind === "items") {
    entries.push({
      kind: "items",
      content_type: body.content_type || body.type,
      category_id: body.category_id,
      items: body.items,
    });
  }

  if (entries.length === 0) {
    return errorResponse("No cache entries supplied", 400, corsHeaders);
  }

  let savedBuckets = 0;
  let savedItems = 0;

  for (const entry of entries) {
    const kind = String(entry.kind || "").trim().toLowerCase();
    const contentType = String(entry.content_type || entry.type || "live").trim().toLowerCase();
    if (!ALLOWED_CONTENT_TYPES.has(contentType)) continue;

    if (kind === "categories") {
      const normalized = normalizeCatalogCategories(entry.items ?? entry.categories ?? []);
      await writeCatalogCache(env.DB, brandId, `categories:${contentType}`, normalized);
      savedBuckets += 1;
      savedItems += normalized.length;
    } else if (kind === "items") {
      const catId = String(entry.category_id || "").trim();
      if (!catId) continue;
      const normalized = normalizeCatalogItems(entry.items ?? [], contentType);
      await writeCatalogCache(env.DB, brandId, `items:${contentType}:${catId}`, normalized);
      savedBuckets += 1;
      savedItems += normalized.length;
    }
  }

  const cacheSummary = await getCatalogCacheSummary(env.DB, brandId);
  return jsonResponse(
    {
      ok: true,
      brand_id: brandId,
      saved_buckets: savedBuckets,
      saved_items: savedItems,
      cache: cacheSummary,
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleUpdateCardItemOrder(brandId, cardIdParam, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const cardId = parseInt(cardIdParam, 10);
  if (!Number.isFinite(cardId) || cardId <= 0) {
    return errorResponse("Valid card id is required", 400, corsHeaders);
  }
  const existing = await env.DB.prepare("SELECT * FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(cardId, brandId)
    .first();
  if (!existing) {
    return errorResponse(`Card ${cardId} not found for brand '${brandId}'`, 404, corsHeaders);
  }

  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const itemOrder = normalizeItemOrder(body.item_order ?? body.ordered_ids ?? []);
  await env.DB.prepare("UPDATE brand_cards SET item_order_json = ? WHERE id = ? AND brand_id = ?")
    .bind(JSON.stringify(itemOrder), cardId, brandId)
    .run();
  await env.DB.prepare("UPDATE brands SET updated_at = ? WHERE brand_id = ?")
    .bind(new Date().toISOString(), brandId)
    .run();

  const updated = await env.DB.prepare("SELECT * FROM brand_cards WHERE id = ? AND brand_id = ?")
    .bind(cardId, brandId)
    .first();

  return jsonResponse(serializeCardRow(updated), 200, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleCatalogCategoriesProxy(request, env, corsHeaders, fetchImpl = fetch) {
  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const brandId = body.brand_id ? String(body.brand_id).trim().toLowerCase() : "";
  const resolved = brandId && isValidBrandId(brandId)
    ? await resolveBrandCatalogCreds(brandId, body, env)
    : {
        host: body.host,
        username: body.username,
        password: body.password,
        relayUrl: body.relay_url || "",
      };

  const type = String(body.type || "").trim().toLowerCase();
  const cacheKey = `categories:${type}`;
  const cached = brandId && ALLOWED_CONTENT_TYPES.has(type)
    ? await readCatalogCache(env.DB, brandId, cacheKey)
    : null;

  let targetUrl;
  try {
    targetUrl = buildCatalogCategoriesUrl({
      host: resolved.host,
      username: resolved.username,
      password: resolved.password,
      type,
    });
  } catch (err) {
    if (cached && cached.items.length > 0) {
      return jsonResponse(
        { categories: cached.items, count: cached.items.length, source: "cache", cached_at: cached.updated_at },
        200,
        { ...corsHeaders, "Cache-Control": "no-store" }
      );
    }
    return errorResponse(err.message || "Invalid catalog request parameters", 400, corsHeaders);
  }

  const upstreamRes = await fetchCatalogUpstream({
    targetUrl,
    relayUrl: resolved.relayUrl,
    env,
    fetchImpl,
  });

  if (!upstreamRes.ok) {
    if (cached && cached.items.length > 0) {
      return jsonResponse(
        {
          categories: cached.items,
          count: cached.items.length,
          source: "cache",
          cached_at: cached.updated_at,
          warning: upstreamRes.error,
          upstream_code: upstreamRes.code,
        },
        200,
        { ...corsHeaders, "Cache-Control": "no-store" }
      );
    }
    return jsonResponse(
      {
        error: upstreamRes.error,
        code: upstreamRes.code,
        upstream_status: upstreamRes.upstream_status || 0,
      },
      upstreamRes.status || 502,
      { ...corsHeaders, "Cache-Control": "no-store" }
    );
  }

  if (!Array.isArray(upstreamRes.data)) {
    return errorResponse(
      "Catalog server did not return a category list (check username, password, or server URL)",
      422,
      corsHeaders
    );
  }

  const categories = normalizeCatalogCategories(upstreamRes.data);
  if (brandId) {
    await writeCatalogCache(env.DB, brandId, cacheKey, categories);
  }

  return jsonResponse({ categories, count: categories.length, source: upstreamRes.source }, 200, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

// ---------- Arabic Commentary Studio Channels Admin CRUD ----------
async function touchBrandUpdatedAt(db, brandId, nowIso = new Date().toISOString()) {
  await db.prepare("UPDATE brands SET updated_at = ? WHERE brand_id = ?").bind(nowIso, brandId).run();
}

async function handleListCommentaryChannels(brandId, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const rows = await queryCommentaryChannelsSafe(env.DB, brandId, false);
  return jsonResponse(
    { brand_id: brandId, channels: rows.map(serializeCommentaryChannelRow) },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleCreateCommentaryChannel(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const brand = await env.DB.prepare("SELECT brand_id FROM brands WHERE brand_id = ?")
    .bind(brandId)
    .first();
  if (!brand) {
    return errorResponse(`Brand '${brandId}' not found`, 404, corsHeaders);
  }

  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }

  const name = String(body.name || "").trim().slice(0, 80);
  if (!name) {
    return errorResponse("Channel name is required (max 80 chars)", 400, corsHeaders);
  }

  const shortLabel = String(body.short_label || "").trim().slice(0, 20);
  const streamUrl = String(body.stream_url || "").trim();
  if (!streamUrl || !isSafeHttpUrl(streamUrl, false)) {
    return errorResponse("stream_url must be a valid http:// or https:// URL", 400, corsHeaders);
  }

  const maxSortRow = await env.DB.prepare(
    "SELECT COALESCE(MAX(sort_order), -1) AS max_sort FROM commentary_channels WHERE brand_id = ?"
  )
    .bind(brandId)
    .first();
  const defaultSort = Number(maxSortRow?.max_sort ?? -1) + 1;
  const sortOrder =
    body.sort_order !== undefined && Number.isFinite(Number(body.sort_order))
      ? Math.max(0, parseInt(body.sort_order, 10))
      : defaultSort;
  const enabled = body.enabled === undefined ? 1 : body.enabled ? 1 : 0;
  const nowIso = new Date().toISOString();

  const insertRes = await env.DB.prepare(
    `INSERT INTO commentary_channels (
       brand_id, name, short_label, stream_url, sort_order, enabled, created_at, updated_at
     ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
  )
    .bind(brandId, name, shortLabel, streamUrl, sortOrder, enabled, nowIso, nowIso)
    .run();

  await touchBrandUpdatedAt(env.DB, brandId);

  const insertedId = insertRes?.meta?.last_row_id;
  const created = insertedId
    ? await env.DB.prepare("SELECT * FROM commentary_channels WHERE id = ?").bind(insertedId).first()
    : await env.DB.prepare(
        "SELECT * FROM commentary_channels WHERE brand_id = ? ORDER BY id DESC LIMIT 1"
      )
        .bind(brandId)
        .first();

  return jsonResponse(serializeCommentaryChannelRow(created), 201, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleUpdateCommentaryChannel(brandId, channelIdParam, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = await readJsonBody(request);
  if (!body || typeof body !== "object") {
    return errorResponse("Invalid JSON body", 400, corsHeaders);
  }
  const channelId = parseInt(channelIdParam ?? body.id, 10);
  if (!Number.isInteger(channelId) || channelId <= 0) {
    return errorResponse("Valid commentary channel id is required", 400, corsHeaders);
  }

  const existing = await env.DB.prepare(
    "SELECT * FROM commentary_channels WHERE id = ? AND brand_id = ?"
  )
    .bind(channelId, brandId)
    .first();
  if (!existing) {
    return errorResponse(`Commentary channel ${channelId} not found for brand '${brandId}'`, 404, corsHeaders);
  }

  const name =
    body.name !== undefined ? String(body.name || "").trim().slice(0, 80) : existing.name;
  if (!name) {
    return errorResponse("Channel name cannot be empty", 400, corsHeaders);
  }

  const shortLabel =
    body.short_label !== undefined
      ? String(body.short_label || "").trim().slice(0, 20)
      : String(existing.short_label || "");

  const streamUrl =
    body.stream_url !== undefined ? String(body.stream_url || "").trim() : String(existing.stream_url || "");
  if (!streamUrl || !isSafeHttpUrl(streamUrl, false)) {
    return errorResponse("stream_url must be a valid http:// or https:// URL", 400, corsHeaders);
  }

  const sortOrder =
    body.sort_order !== undefined && Number.isFinite(Number(body.sort_order))
      ? Math.max(0, parseInt(body.sort_order, 10))
      : Number(existing.sort_order ?? 0);
  const enabled =
    body.enabled !== undefined ? (body.enabled ? 1 : 0) : Number(existing.enabled ?? 1);
  const nowIso = new Date().toISOString();

  await env.DB.prepare(
    `UPDATE commentary_channels
        SET name = ?,
            short_label = ?,
            stream_url = ?,
            sort_order = ?,
            enabled = ?,
            updated_at = ?
      WHERE id = ? AND brand_id = ?`
  )
    .bind(name, shortLabel, streamUrl, sortOrder, enabled, nowIso, channelId, brandId)
    .run();

  await touchBrandUpdatedAt(env.DB, brandId);

  const updated = await env.DB.prepare(
    "SELECT * FROM commentary_channels WHERE id = ? AND brand_id = ?"
  )
    .bind(channelId, brandId)
    .first();

  return jsonResponse(serializeCommentaryChannelRow(updated), 200, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleDeleteCommentaryChannel(brandId, channelIdParam, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const channelId = parseInt(channelIdParam, 10);
  if (!Number.isInteger(channelId) || channelId <= 0) {
    return errorResponse("Valid commentary channel id is required", 400, corsHeaders);
  }

  const existing = await env.DB.prepare(
    "SELECT id FROM commentary_channels WHERE id = ? AND brand_id = ?"
  )
    .bind(channelId, brandId)
    .first();
  if (!existing) {
    return errorResponse(`Commentary channel ${channelId} not found`, 404, corsHeaders);
  }

  await env.DB.prepare("DELETE FROM commentary_channels WHERE id = ? AND brand_id = ?")
    .bind(channelId, brandId)
    .run();
  await touchBrandUpdatedAt(env.DB, brandId);

  return jsonResponse({ deleted: true, id: channelId, brand_id: brandId }, 200, {
    ...corsHeaders,
    "Cache-Control": "no-store",
  });
}

async function handleReorderCommentaryChannels(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = await readJsonBody(request);
  const rawOrder = Array.isArray(body?.ordered_ids) ? body.ordered_ids : null;
  if (!rawOrder || rawOrder.length === 0) {
    return errorResponse("ordered_ids array is required", 400, corsHeaders);
  }

  const orderedIds = rawOrder
    .map((v) => parseInt(String(v), 10))
    .filter((n) => Number.isInteger(n) && n > 0);
  if (orderedIds.length === 0) {
    return errorResponse("ordered_ids must contain valid channel IDs", 400, corsHeaders);
  }

  const nowIso = new Date().toISOString();
  for (let i = 0; i < orderedIds.length; i++) {
    await env.DB.prepare(
      "UPDATE commentary_channels SET sort_order = ?, updated_at = ? WHERE id = ? AND brand_id = ?"
    )
      .bind(i, nowIso, orderedIds[i], brandId)
      .run();
  }
  await touchBrandUpdatedAt(env.DB, brandId);

  const rows = await queryCommentaryChannelsSafe(env.DB, brandId, false);
  return jsonResponse(
    { brand_id: brandId, channels: rows.map(serializeCommentaryChannelRow) },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

async function handleBulkReplaceCommentaryPrefix(brandId, request, env, corsHeaders) {
  if (!isValidBrandId(brandId)) {
    return errorResponse("Invalid brand_id", 400, corsHeaders);
  }
  const body = await readJsonBody(request);
  const fromPrefix = String(body?.from_prefix || "").trim();
  const toPrefix = String(body?.to_prefix || "").trim();
  if (!fromPrefix || !toPrefix) {
    return errorResponse("Both from_prefix and to_prefix are required", 400, corsHeaders);
  }
  if (!isSafeHttpUrl(toPrefix.endsWith("/") ? `${toPrefix}1` : `${toPrefix}/1`, false)) {
    return errorResponse("to_prefix must start with a valid http:// or https:// base URL", 400, corsHeaders);
  }

  const rows = await queryCommentaryChannelsSafe(env.DB, brandId, false);
  const nowIso = new Date().toISOString();
  let updatedCount = 0;

  for (const row of rows) {
    const currentUrl = String(row.stream_url || "");
    if (currentUrl.startsWith(fromPrefix)) {
      const nextUrl = toPrefix + currentUrl.slice(fromPrefix.length);
      if (isSafeHttpUrl(nextUrl, false)) {
        await env.DB.prepare(
          "UPDATE commentary_channels SET stream_url = ?, updated_at = ? WHERE id = ? AND brand_id = ?"
        )
          .bind(nextUrl, nowIso, row.id, brandId)
          .run();
        updatedCount += 1;
      }
    }
  }

  if (updatedCount > 0) {
    await touchBrandUpdatedAt(env.DB, brandId);
  }

  const updatedRows = await queryCommentaryChannelsSafe(env.DB, brandId, false);
  return jsonResponse(
    {
      brand_id: brandId,
      updated_count: updatedCount,
      channels: updatedRows.map(serializeCommentaryChannelRow),
    },
    200,
    { ...corsHeaders, "Cache-Control": "no-store" }
  );
}

export async function handleRequest(request, env, ctx, fetchImpl = fetch) {
  const url = new URL(request.url);
  const path = url.pathname;
  const method = request.method.toUpperCase();
  const corsHeaders = getCorsHeaders(request);

  if (method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }

  // 1. Public R2 asset streaming route: GET /assets/:key+
  if (path.startsWith("/assets/") && (method === "GET" || method === "HEAD")) {
    const assetKey = path.slice("/assets/".length);
    return handleServeR2Asset(assetKey, request, env, corsHeaders);
  }

  // 2. Public read-only brand config: GET /api/v1/config/:brandId
  const publicConfigMatch = path.match(/^\/api\/v1\/config\/([^/]+)$/);
  if (publicConfigMatch && method === "GET") {
    return handlePublicBrandConfig(decodeURIComponent(publicConfigMatch[1]), request, url, env, corsHeaders);
  }

  // 2b. Public cached Sports Radar endpoint: GET /api/v1/sports-radar?date=YYYY-MM-DD&days=2
  if (path === "/api/v1/sports-radar" && method === "GET") {
    const requestedDate = url.searchParams.get("date") || "";
    const requestedDays = url.searchParams.get("days") || "2";
    const timeZone = String(env.SPORTS_RADAR_TIMEZONE || DEFAULT_RADAR_TIMEZONE).trim() || DEFAULT_RADAR_TIMEZONE;
    const payload = await getCachedSportsRadarWindow(env.DB, requestedDate, requestedDays, timeZone);
    return jsonResponse(payload, 200, {
      ...corsHeaders,
      "Cache-Control": "public, max-age=120, s-maxage=180, stale-while-revalidate=600",
    });
  }

  // 3. Admin token login check: POST /api/v1/admin/login
  if (path === "/api/v1/admin/login" && method === "POST") {
    return handleAdminLogin(request, env, corsHeaders);
  }

  // 4. Authenticated Admin API routes: /api/v1/admin/*
  if (path.startsWith("/api/v1/admin/")) {
    const auth = checkAdminAuth(request, env);
    if (!auth.ok) {
      return new Response(auth.response.body, {
        status: auth.response.status,
        headers: { ...Object.fromEntries(auth.response.headers.entries()), ...corsHeaders },
      });
    }

    if (path === "/api/v1/admin/brands" && method === "GET") {
      return handleListBrands(env, corsHeaders);
    }
    if (path === "/api/v1/admin/brands" && method === "POST") {
      return handleCreateBrand(request, env, corsHeaders);
    }
    if (path === "/api/v1/admin/upload" && method === "POST") {
      return handleUploadAsset(request, url, env, corsHeaders);
    }
    if (path === "/api/v1/admin/logo-proxy" && method === "GET") {
      return handleAdminLogoProxy(url, corsHeaders, fetchImpl);
    }
    if (path === "/api/v1/admin/catalog-categories" && method === "POST") {
      return handleCatalogCategoriesProxy(request, env, corsHeaders, fetchImpl);
    }
    if (path === "/api/v1/admin/sports-radar/status" && method === "GET") {
      const status = await getSportsRadarQuotaStatus(env);
      return jsonResponse(status, 200, { ...corsHeaders, "Cache-Control": "no-store" });
    }
    if (path === "/api/v1/admin/sports-radar/sync" && method === "POST") {
      const body = (await readJsonBody(request)) || {};
      const result = await syncSportsRadarWindow(env, {
        force: Boolean(body.force),
        fetchImpl,
      });
      return jsonResponse(result, result.ok ? 200 : 503, { ...corsHeaders, "Cache-Control": "no-store" });
    }

    const brandMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)$/);
    if (brandMatch) {
      const brandId = decodeURIComponent(brandMatch[1]);
      if (method === "GET") return handleGetAdminBrand(brandId, env, corsHeaders);
      if (method === "PUT") return handleUpdateAdminBrand(brandId, request, env, corsHeaders);
    }

    const catalogConnMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/catalog\/connection$/);
    if (catalogConnMatch && method === "PUT") {
      return handleUpdateCatalogConnection(decodeURIComponent(catalogConnMatch[1]), request, env, corsHeaders);
    }

    const catalogTestMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/catalog\/test$/);
    if (catalogTestMatch && method === "POST") {
      return handleTestCatalogConnection(decodeURIComponent(catalogTestMatch[1]), request, env, corsHeaders, fetchImpl);
    }

    const catalogCatsMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/catalog\/categories$/);
    if (catalogCatsMatch && method === "POST") {
      return handleBrandCatalogCategories(decodeURIComponent(catalogCatsMatch[1]), request, env, corsHeaders, fetchImpl);
    }

    const catalogItemsMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/catalog\/items$/);
    if (catalogItemsMatch && method === "POST") {
      return handleBrandCatalogItems(decodeURIComponent(catalogItemsMatch[1]), request, env, corsHeaders, fetchImpl);
    }

    const catalogCacheUploadMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/catalog\/cache-upload$/);
    if (catalogCacheUploadMatch && method === "POST") {
      return handleCatalogCacheUpload(decodeURIComponent(catalogCacheUploadMatch[1]), request, env, corsHeaders);
    }

    const cardsCollectionMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/cards$/);
    if (cardsCollectionMatch) {
      const brandId = decodeURIComponent(cardsCollectionMatch[1]);
      if (method === "GET") return handleListCards(brandId, env, corsHeaders);
      if (method === "POST") return handleCreateCard(brandId, request, env, corsHeaders);
      if (method === "PUT") return handleUpdateCard(brandId, null, request, env, corsHeaders);
      if (method === "DELETE") return handleDeleteCard(brandId, null, url, env, corsHeaders);
    }

    const cardsReorderMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/cards\/reorder$/);
    if (cardsReorderMatch && method === "PUT") {
      const brandId = decodeURIComponent(cardsReorderMatch[1]);
      return handleReorderCards(brandId, request, env, corsHeaders);
    }

    const cardItemOrderMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/cards\/([^/]+)\/item-order$/);
    if (cardItemOrderMatch && method === "PUT") {
      const brandId = decodeURIComponent(cardItemOrderMatch[1]);
      const cardId = decodeURIComponent(cardItemOrderMatch[2]);
      return handleUpdateCardItemOrder(brandId, cardId, request, env, corsHeaders);
    }

    const cardItemMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/cards\/([^/]+)$/);
    if (cardItemMatch) {
      const brandId = decodeURIComponent(cardItemMatch[1]);
      const cardId = decodeURIComponent(cardItemMatch[2]);
      if (method === "PUT") return handleUpdateCard(brandId, cardId, request, env, corsHeaders);
      if (method === "DELETE") return handleDeleteCard(brandId, cardId, url, env, corsHeaders);
    }

    const commentaryCollectionMatch = path.match(/^\/api\/v1\/admin\/brands\/([^/]+)\/commentary-channels$/);
    if (commentaryCollectionMatch) {
      const brandId = decodeURIComponent(commentaryCollectionMatch[1]);
      if (method === "GET") return handleListCommentaryChannels(brandId, env, corsHeaders);
      if (method === "POST") return handleCreateCommentaryChannel(brandId, request, env, corsHeaders);
    }

    const commentaryReorderMatch = path.match(
      /^\/api\/v1\/admin\/brands\/([^/]+)\/commentary-channels\/reorder$/
    );
    if (commentaryReorderMatch && method === "PUT") {
      return handleReorderCommentaryChannels(
        decodeURIComponent(commentaryReorderMatch[1]),
        request,
        env,
        corsHeaders
      );
    }

    const commentaryBulkPrefixMatch = path.match(
      /^\/api\/v1\/admin\/brands\/([^/]+)\/commentary-channels\/bulk-replace-prefix$/
    );
    if (commentaryBulkPrefixMatch && method === "POST") {
      return handleBulkReplaceCommentaryPrefix(
        decodeURIComponent(commentaryBulkPrefixMatch[1]),
        request,
        env,
        corsHeaders
      );
    }

    const commentaryItemMatch = path.match(
      /^\/api\/v1\/admin\/brands\/([^/]+)\/commentary-channels\/([^/]+)$/
    );
    if (commentaryItemMatch) {
      const brandId = decodeURIComponent(commentaryItemMatch[1]);
      const channelId = decodeURIComponent(commentaryItemMatch[2]);
      if (method === "PUT") return handleUpdateCommentaryChannel(brandId, channelId, request, env, corsHeaders);
      if (method === "DELETE") return handleDeleteCommentaryChannel(brandId, channelId, env, corsHeaders);
    }

    return errorResponse("Admin route not found", 404, corsHeaders);
  }

  // 5. Unknown /api/* routes return JSON 404
  if (path.startsWith("/api/")) {
    return errorResponse("API route not found", 404, corsHeaders);
  }

  // 6. Serve static Web Admin UI from Workers Static Assets binding
  if (env.ASSETS && typeof env.ASSETS.fetch === "function") {
    return env.ASSETS.fetch(request);
  }

  return errorResponse("Not found", 404, corsHeaders);
}

export async function handleScheduled(controller, env, ctx, fetchImpl = fetch) {
  const job = syncSportsRadarWindow(env, {
    nowMs: controller?.scheduledTime || Date.now(),
    force: false,
    fetchImpl,
  });
  if (ctx && typeof ctx.waitUntil === "function") {
    ctx.waitUntil(job);
  }
  return job;
}

export default {
  async fetch(request, env, ctx) {
    return handleRequest(request, env, ctx);
  },
  async scheduled(controller, env, ctx) {
    await handleScheduled(controller, env, ctx);
  },
};
