/**
 * Phase 3: Cloudflare Workers Scheduled API-Football v3 Sports Radar Engine
 *
 * Security & Budget Invariants:
 * - Reads `API_FOOTBALL_KEY` strictly from Worker secret (`env.API_FOOTBALL_KEY`), never hardcoded.
 * - Uses strict GET-only requests to `https://v3.football.api-sports.io/fixtures` with ONLY `x-apisports-key`.
 * - Hard 100 req/day safety budget (default cap 85/day + >= 15 reserve via `x-ratelimit-requests-remaining`).
 * - Skips external polling when no fixtures are live or imminent (within 20m before kickoff / 150m after kickoff).
 * - Persists compact 2-day window (`today` + `tomorrow` in UTC/Asia-Bahrain alignment) into D1 `sports_radar_cache`.
 */

export const API_FOOTBALL_BASE_URL = "https://v3.football.api-sports.io";
export const SPORTS_RADAR_PROVIDER = "api_football_v3";
export const DEFAULT_RADAR_TIMEZONE = "Asia/Bahrain";
export const DEFAULT_DAILY_BUDGET_CAP = 85;
export const DEFAULT_MIN_REMAINING_RESERVE = 15;
export const ACTIVE_POLL_COOLDOWN_MS = 12 * 60 * 1000; // 12 min cooldown for 15-min Cron
export const IDLE_TODAY_REFRESH_MS = 4 * 60 * 60 * 1000; // 4h light refresh when no live/imminent games
export const TOMORROW_REFRESH_MS = 12 * 60 * 60 * 1000; // 12h refresh for tomorrow slate (saves daily quota)
export const IMMINENT_BEFORE_KICKOFF_MS = 20 * 60 * 1000; // Start polling 20m pre-kickoff
export const IMMINENT_AFTER_KICKOFF_MS = 150 * 60 * 1000; // Keep polling up to 150m post-kickoff
export const MAX_MATCHES_PER_DAY = 160;

export const FAMOUS_LEAGUES = [
  // ---- Tier 1: Major International Tournaments (priority 1..11) ----
  { id: "af_league_1", apiFootballId: 1, name: "FIFA World Cup", nameAr: "كأس العالم", isCup: true, priority: 1, networks: ["beIN Sports", "Alkass", "SSC"] },
  { id: "af_league_4", apiFootballId: 4, name: "UEFA Euro", nameAr: "كأس أمم أوروبا", isCup: true, priority: 2, networks: ["beIN Sports", "Sky Sports", "TNT Sports"] },
  { id: "af_league_9", apiFootballId: 9, name: "Copa América", nameAr: "كوبا أمريكا", isCup: true, priority: 3, networks: ["beIN Sports", "Fox Sports"] },
  { id: "af_league_6", apiFootballId: 6, name: "Africa Cup of Nations", nameAr: "كأس أمم أفريقيا", isCup: true, priority: 4, networks: ["beIN Sports", "Sky Sports"] },
  { id: "af_league_7", apiFootballId: 7, name: "AFC Asian Cup", nameAr: "كأس آسيا", isCup: true, priority: 5, networks: ["beIN Sports", "Alkass", "SSC", "AD Sports"] },
  { id: "af_league_5", apiFootballId: 5, name: "UEFA Nations League", nameAr: "دوري الأمم الأوروبية", isCup: true, priority: 6, networks: ["beIN Sports", "DAZN", "Sky Sports"] },
  { id: "af_league_15", apiFootballId: 15, name: "FIFA Club World Cup", nameAr: "كأس العالم للأندية", isCup: true, priority: 7, networks: ["DAZN", "beIN Sports", "MBC"] },
  { id: "af_league_32", apiFootballId: 32, name: "World Cup Qualifiers - Europe", nameAr: "تصفيات كأس العالم - أوروبا", isCup: false, priority: 8, networks: ["beIN Sports", "DAZN"] },
  { id: "af_league_34", apiFootballId: 34, name: "World Cup Qualifiers - South America", nameAr: "تصفيات كأس العالم - أمريكا الجنوبية", isCup: false, priority: 9, networks: ["SSC", "beIN Sports"] },
  { id: "af_league_30", apiFootballId: 30, name: "World Cup Qualifiers - Asia", nameAr: "تصفيات كأس العالم - آسيا", isCup: false, priority: 10, networks: ["beIN Sports", "Alkass", "SSC"] },
  { id: "af_league_29", apiFootballId: 29, name: "World Cup Qualifiers - Africa", nameAr: "تصفيات كأس العالم - أفريقيا", isCup: false, priority: 11, networks: ["SSC", "beIN Sports"] },

  // ---- Tier 2: Continental Club Competitions (priority 12..18) ----
  { id: "4480", apiFootballId: 2, name: "Champions League", nameAr: "دوري أبطال أوروبا", isCup: false, priority: 12, networks: ["beIN Sports", "TNT Sports", "Canal+ Foot", "DAZN", "Sky Sport"] },
  { id: "4481", apiFootballId: 3, name: "Europa League", nameAr: "الدوري الأوروبي", isCup: false, priority: 13, networks: ["beIN Sports", "TNT Sports", "Canal+ Foot", "DAZN", "Sky Sport"] },
  { id: "af_league_848", apiFootballId: 848, name: "Conference League", nameAr: "دوري المؤتمر الأوروبي", isCup: false, priority: 14, networks: ["beIN Sports", "TNT Sports", "Canal+ Foot", "DAZN"] },
  { id: "4804", apiFootballId: 17, name: "AFC Champions League", nameAr: "دوري أبطال آسيا للنخبة", isCup: false, priority: 15, networks: ["beIN Sports", "Alkass", "SSC", "AD Sports", "Thmanyah"] },
  { id: "af_league_12", apiFootballId: 12, name: "CAF Champions League", nameAr: "دوري أبطال أفريقيا", isCup: false, priority: 16, networks: ["beIN Sports"] },
  { id: "af_league_13", apiFootballId: 13, name: "Copa Libertadores", nameAr: "كوبا ليبرتادوريس", isCup: false, priority: 17, networks: ["beIN Sports", "ESPN"] },
  { id: "af_league_531", apiFootballId: 531, name: "UEFA Super Cup", nameAr: "كأس السوبر الأوروبي", isCup: true, priority: 18, networks: ["beIN Sports", "TNT Sports", "Canal+"] },

  // ---- Tier 3: Top European & Regional Leagues (priority 20..34) ----
  { id: "4328", apiFootballId: 39, name: "Premier League", nameAr: "الدوري الإنجليزي", isCup: false, priority: 20, networks: ["beIN Sports", "Sky Sports", "TNT Sports", "Canal+ Foot", "DAZN"] },
  { id: "4335", apiFootballId: 140, name: "La Liga", nameAr: "الدوري الإسباني", isCup: false, priority: 21, networks: ["beIN Sports", "Movistar LaLiga", "DAZN"] },
  { id: "4332", apiFootballId: 135, name: "Serie A", nameAr: "الدوري الإيطالي", isCup: false, priority: 22, networks: ["AD Sports", "STARZPLAY", "DAZN", "Sky Sport", "TNT Sports"] },
  { id: "4331", apiFootballId: 78, name: "Bundesliga", nameAr: "الدوري الألماني", isCup: false, priority: 23, networks: ["beIN Sports", "Sky Sport", "DAZN"] },
  { id: "4334", apiFootballId: 61, name: "Ligue 1", nameAr: "الدوري الفرنسي", isCup: false, priority: 24, networks: ["beIN Sports", "DAZN", "Canal+ Foot"] },
  { id: "af_league_307", apiFootballId: 307, name: "Saudi Pro League", nameAr: "دوري روشن السعودي", isCup: false, priority: 25, networks: ["SSC", "Thmanyah", "Shahid"] },
  { id: "af_league_88", apiFootballId: 88, name: "Eredivisie", nameAr: "الدوري الهولندي", isCup: false, priority: 26, networks: ["ESPN", "beIN Sports"] },
  { id: "af_league_94", apiFootballId: 94, name: "Primeira Liga", nameAr: "الدوري البرتغالي", isCup: false, priority: 27, networks: ["Sport TV", "SSC"] },
  { id: "af_league_203", apiFootballId: 203, name: "Süper Lig", nameAr: "الدوري التركي", isCup: false, priority: 28, networks: ["beIN Sports", "beIN Sports TR"] },
  { id: "af_league_233", apiFootballId: 233, name: "Egyptian Premier League", nameAr: "الدوري المصري", isCup: false, priority: 29, networks: ["ON Time Sports"] },
  { id: "af_league_305", apiFootballId: 305, name: "Qatar Stars League", nameAr: "دوري نجوم قطر", isCup: false, priority: 30, networks: ["Alkass", "beIN Sports"] },
  { id: "af_league_301", apiFootballId: 301, name: "UAE Pro League", nameAr: "الدوري الإماراتي", isCup: false, priority: 31, networks: ["AD Sports", "Dubai Sports"] },
  { id: "af_league_253", apiFootballId: 253, name: "MLS", nameAr: "الدوري الأمريكي", isCup: false, priority: 32, networks: ["Apple TV", "MLS Season Pass"] },
  { id: "af_league_71", apiFootballId: 71, name: "Brasileirão Série A", nameAr: "الدوري البرازيلي", isCup: false, priority: 33, networks: ["Premiere", "SporTV"] },
  { id: "af_league_128", apiFootballId: 128, name: "Liga Profesional Argentina", nameAr: "الدوري الأرجنتيني", isCup: false, priority: 34, networks: ["ESPN", "TNT Sports"] },

  // ---- Tier 4: Major Domestic Cups & Super Cups (priority 40..52) ----
  { id: "4482", apiFootballId: 45, name: "English FA Cup", nameAr: "كأس الاتحاد الإنجليزي", isCup: true, priority: 40, networks: ["beIN Sports", "TNT Sports", "BBC", "ITV"] },
  { id: "4570", apiFootballId: 48, name: "EFL Carabao Cup", nameAr: "كأس الرابطة الإنجليزية", isCup: true, priority: 41, networks: ["beIN Sports", "Sky Sports"] },
  { id: "4483", apiFootballId: 143, name: "Copa del Rey", nameAr: "كأس ملك إسبانيا", isCup: true, priority: 42, networks: ["SSC", "Shahid", "beIN Sports", "Movistar"] },
  { id: "4506", apiFootballId: 137, name: "Coppa Italia", nameAr: "كأس إيطاليا", isCup: true, priority: 43, networks: ["AD Sports", "STARZPLAY", "Canale 5"] },
  { id: "4484", apiFootballId: 81, name: "DFB-Pokal", nameAr: "كأس ألمانيا", isCup: true, priority: 44, networks: ["Dubai Sports", "Sky Sport", "beIN Sports"] },
  { id: "4485", apiFootballId: 66, name: "Coupe de France", nameAr: "كأس فرنسا", isCup: true, priority: 45, networks: ["beIN Sports"] },
  { id: "4898", apiFootballId: 504, name: "Saudi King Cup", nameAr: "كأس خادم الحرمين", isCup: true, priority: 46, networks: ["SSC", "Thmanyah", "Shahid"] },
  { id: "af_league_528", apiFootballId: 528, name: "FA Community Shield", nameAr: "الدرع الخيرية", isCup: true, priority: 47, networks: ["beIN Sports", "TNT Sports"] },
  { id: "af_league_556", apiFootballId: 556, name: "Supercopa de España", nameAr: "كأس السوبر الإسباني", isCup: true, priority: 48, networks: ["SSC", "Shahid", "Movistar"] },
  { id: "af_league_547", apiFootballId: 547, name: "Supercoppa Italiana", nameAr: "كأس السوبر الإيطالي", isCup: true, priority: 49, networks: ["AD Sports", "STARZPLAY", "SSC"] },
  { id: "af_league_529", apiFootballId: 529, name: "DFL-Supercup", nameAr: "كأس السوبر الألماني", isCup: true, priority: 50, networks: ["beIN Sports", "Sky Sport"] },
  { id: "af_league_526", apiFootballId: 526, name: "Trophée des Champions", nameAr: "كأس السوبر الفرنسي", isCup: true, priority: 51, networks: ["beIN Sports"] },
  { id: "af_league_826", apiFootballId: 826, name: "Saudi Super Cup", nameAr: "كأس السوبر السعودي", isCup: true, priority: 52, networks: ["SSC", "Thmanyah", "Shahid"] },
];

const LEAGUE_BY_API_ID = new Map(FAMOUS_LEAGUES.map((l) => [l.apiFootballId, l]));

const LIVE_STATUS_SHORTS = new Set(["1H", "2H", "ET", "P", "LIVE", "INT", "SUSP"]);
const HALFTIME_STATUS_SHORTS = new Set(["HT", "BT"]);
const FINISHED_STATUS_SHORTS = new Set(["FT", "AET", "PEN", "AWD", "WO"]);
const DATE_KEY_REGEX = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Formats a Date into `YYYY-MM-DD` in the requested IANA timezone (default `Asia/Bahrain` / UTC+3).
 * Falls back cleanly to UTC if the runtime doesn't support the timezone.
 */
export function formatDateKeyInTimezone(date = new Date(), timeZone = DEFAULT_RADAR_TIMEZONE) {
  try {
    const parts = new Intl.DateTimeFormat("en-CA", {
      timeZone,
      year: "numeric",
      month: "2-digit",
      day: "2-digit",
    }).formatToParts(date);
    const y = parts.find((p) => p.type === "year")?.value;
    const m = parts.find((p) => p.type === "month")?.value;
    const d = parts.find((p) => p.type === "day")?.value;
    if (y && m && d) return `${y}-${m}-${d}`;
  } catch {
    // Fallback to UTC
  }
  const y = date.getUTCFullYear();
  const m = String(date.getUTCMonth() + 1).padStart(2, "0");
  const d = String(date.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

export function addDaysToDateKey(dateKey, deltaDays) {
  const [y, m, d] = String(dateKey).split("-").map((n) => parseInt(n, 10));
  const dt = new Date(Date.UTC(y, (m || 1) - 1, (d || 1) + deltaDays));
  return `${dt.getUTCFullYear()}-${String(dt.getUTCMonth() + 1).padStart(2, "0")}-${String(
    dt.getUTCDate()
  ).padStart(2, "0")}`;
}

export function isValidDateKey(value) {
  return DATE_KEY_REGEX.test(String(value || "").trim());
}

function parseIntHeader(headers, name) {
  if (!headers) return null;
  const raw = typeof headers.get === "function" ? headers.get(name) : headers[name];
  if (raw === null || raw === undefined || String(raw).trim() === "") return null;
  const parsed = Number.parseInt(String(raw).trim(), 10);
  return Number.isFinite(parsed) ? parsed : null;
}

function parseJsonSafe(raw, fallback = null) {
  if (!raw || typeof raw !== "string") return fallback;
  try {
    return JSON.parse(raw);
  } catch {
    return fallback;
  }
}

/**
 * Normalizes a single API-Football v3 fixture into the compact MeeM TV RadarMatch schema.
 * Drops non-famous leagues so payloads stay tiny and strictly matched to broadcastable competitions.
 */
export function normalizeApiFootballFixture(fixture, fallbackDateKey) {
  const apiLeagueId = Number(fixture?.league?.id || 0);
  const leagueMeta = LEAGUE_BY_API_ID.get(apiLeagueId);
  if (!leagueMeta) return null;

  const fixtureObj = fixture?.fixture || {};
  const teamsObj = fixture?.teams || {};
  const goalsObj = fixture?.goals || {};
  const statusObj = fixtureObj?.status || {};

  const homeTeam = String(teamsObj?.home?.name || "").trim();
  const awayTeam = String(teamsObj?.away?.name || "").trim();
  if (!homeTeam || !awayTeam) return null;

  const apiFixtureId = Number(fixtureObj.id || 0);
  const statusShort = String(statusObj.short || "NS").trim().toUpperCase();
  const elapsed = typeof statusObj.elapsed === "number" ? statusObj.elapsed : null;
  const extra = typeof statusObj.extra === "number" ? statusObj.extra : null;

  let strStatus = statusShort;
  if (LIVE_STATUS_SHORTS.has(statusShort) && elapsed !== null && elapsed > 0) {
    strStatus = extra !== null && extra > 0 ? `${elapsed}+${extra}'` : `${elapsed}'`;
  } else if (HALFTIME_STATUS_SHORTS.has(statusShort)) {
    strStatus = "HT";
  }

  const rawDateIso = String(fixtureObj.date || "").trim();
  const dateEvent = rawDateIso.length >= 10 ? rawDateIso.slice(0, 10) : fallbackDateKey;
  const timeUtc = rawDateIso.length >= 19 ? rawDateIso.slice(11, 19) : "";

  const homeScore = goalsObj.home !== null && goalsObj.home !== undefined ? String(goalsObj.home) : "";
  const awayScore = goalsObj.away !== null && goalsObj.away !== undefined ? String(goalsObj.away) : "";

  // Attach strict official broadcaster hints for this competition (never unrelated channels)
  const tvChannels = (leagueMeta.networks || []).map((name) => ({
    strChannel: name,
    strCountry: "",
    strLogo: "",
  }));

  return {
    idEvent: apiFixtureId > 0 ? `af_${apiFixtureId}` : `${dateEvent}_${homeTeam}_${awayTeam}`,
    apiFootballFixtureId: apiFixtureId,
    idLeague: leagueMeta.id,
    apiFootballLeagueId: apiLeagueId,
    strLeague: leagueMeta.name || String(fixture?.league?.name || "").trim(),
    leagueNameAr: leagueMeta.nameAr || leagueMeta.name,
    strLeagueBadge: String(fixture?.league?.logo || "").trim(),
    leagueRound: String(fixture?.league?.round || "").trim(),
    leaguePriority: leagueMeta.priority,
    isCup: Boolean(leagueMeta.isCup),
    strHomeTeam: homeTeam,
    strAwayTeam: awayTeam,
    strHomeTeamBadge: String(teamsObj?.home?.logo || "").trim(),
    strAwayTeamBadge: String(teamsObj?.away?.logo || "").trim(),
    strTimestamp: rawDateIso,
    dateEvent,
    strTime: timeUtc,
    statusShort,
    elapsedMinute: elapsed,
    extraMinute: extra,
    strStatus,
    intHomeScore: homeScore,
    intAwayScore: awayScore,
    strVenue: String(fixtureObj?.venue?.name || "").trim(),
    tvChannels,
  };
}

export function normalizeFixturesForDate(rawFixtures, dateKey) {
  const list = Array.isArray(rawFixtures) ? rawFixtures : [];
  const dedup = new Map();
  for (const fx of list) {
    const item = normalizeApiFootballFixture(fx, dateKey);
    if (!item) continue;
    dedup.set(item.idEvent, item);
  }
  const matches = Array.from(dedup.values()).sort((a, b) => {
    const liveA = LIVE_STATUS_SHORTS.has(a.statusShort) || HALFTIME_STATUS_SHORTS.has(a.statusShort) ? 0 : 1;
    const liveB = LIVE_STATUS_SHORTS.has(b.statusShort) || HALFTIME_STATUS_SHORTS.has(b.statusShort) ? 0 : 1;
    if (liveA !== liveB) return liveA - liveB;
    if (a.leaguePriority !== b.leaguePriority) return a.leaguePriority - b.leaguePriority;
    return String(a.strTimestamp || "").localeCompare(String(b.strTimestamp || ""));
  });
  return matches.slice(0, MAX_MATCHES_PER_DAY);
}

/**
 * Returns true if any cached fixture is currently live/halftime or within the imminent kickoff window.
 * Allows the Cron trigger to skip polling completely (0 API requests) during quiet windows.
 */
export function hasLiveOrImminentMatches(matches, nowMs = Date.now()) {
  if (!Array.isArray(matches) || matches.length === 0) return false;
  for (const m of matches) {
    const status = String(m?.statusShort || m?.strStatus || "").trim().toUpperCase();
    if (LIVE_STATUS_SHORTS.has(status) || HALFTIME_STATUS_SHORTS.has(status)) {
      return true;
    }
    if (FINISHED_STATUS_SHORTS.has(status) || status === "PST" || status === "CANC" || status === "ABD") {
      continue;
    }
    const tsMs = Date.parse(m?.strTimestamp || "");
    if (!Number.isFinite(tsMs)) continue;
    const delta = nowMs - tsMs; // negative before kickoff, positive after kickoff
    if (delta >= -IMMINENT_BEFORE_KICKOFF_MS && delta <= IMMINENT_AFTER_KICKOFF_MS) {
      return true;
    }
  }
  return false;
}

/**
 * Strict GET-only API-Football v3 call using ONLY `x-apisports-key`.
 */
export async function fetchApiFootballFixturesByDate(dateKey, apiKey, timeZone = DEFAULT_RADAR_TIMEZONE, fetchImpl = fetch) {
  const cleanKey = String(apiKey || "").trim();
  if (!cleanKey) {
    throw new Error("API_FOOTBALL_KEY secret is not configured");
  }
  const params = new URLSearchParams({ date: dateKey });
  if (timeZone) params.set("timezone", timeZone);
  const url = `${API_FOOTBALL_BASE_URL}/fixtures?${params.toString()}`;

  const response = await fetchImpl(url, {
    method: "GET",
    headers: {
      "x-apisports-key": cleanKey,
    },
  });

  const quota = {
    remaining: parseIntHeader(response.headers, "x-ratelimit-requests-remaining"),
    limit: parseIntHeader(response.headers, "x-ratelimit-requests-limit"),
  };

  if (!response.ok) {
    throw new Error(`API-Football HTTP ${response.status}`);
  }

  const body = await response.json();
  const errors = body?.errors;
  if (Array.isArray(errors) && errors.length > 0) {
    throw new Error(`API-Football error: ${errors.join("; ")}`);
  }
  if (errors && typeof errors === "object" && Object.keys(errors).length > 0) {
    throw new Error(`API-Football error: ${Object.values(errors).join("; ")}`);
  }

  return {
    fixtures: Array.isArray(body?.response) ? body.response : [],
    quota,
  };
}

async function readMetaRow(db, metaKey) {
  try {
    const row = await db
      .prepare("SELECT payload_json, updated_at FROM sports_radar_meta WHERE meta_key = ?")
      .bind(metaKey)
      .first();
    if (!row) return null;
    return {
      data: parseJsonSafe(row.payload_json, {}),
      updatedAt: row.updated_at,
    };
  } catch {
    return null;
  }
}

async function writeMetaRow(db, metaKey, data, nowIso) {
  try {
    await db
      .prepare(
        `INSERT INTO sports_radar_meta (meta_key, payload_json, updated_at)
         VALUES (?, ?, ?)
         ON CONFLICT(meta_key) DO UPDATE SET payload_json = excluded.payload_json, updated_at = excluded.updated_at`
      )
      .bind(metaKey, JSON.stringify(data), nowIso)
      .run();
  } catch {
    // Graceful degradation if migration 0003 hasn't been applied yet
  }
}

async function readCacheRow(db, dateKey) {
  const row = await db
    .prepare("SELECT date_key, payload_json, updated_at FROM sports_radar_cache WHERE date_key = ?")
    .bind(dateKey)
    .first();
  if (!row) return null;
  return {
    dateKey: row.date_key,
    payload: parseJsonSafe(row.payload_json, null),
    updatedAt: row.updated_at,
    updatedAtMs: Date.parse(row.updated_at || "") || 0,
  };
}

async function writeCacheRow(db, dateKey, payload, nowIso) {
  await db
    .prepare(
      `INSERT INTO sports_radar_cache (date_key, payload_json, updated_at)
       VALUES (?, ?, ?)
       ON CONFLICT(date_key) DO UPDATE SET payload_json = excluded.payload_json, updated_at = excluded.updated_at`
    )
    .bind(dateKey, JSON.stringify(payload), nowIso)
    .run();
}

/**
 * Executes a quota-guarded, skip-when-idle API-Football v3 sync for the 2-day window (`today` + `tomorrow`).
 * Designed to be called safely from Cloudflare Workers Cron (`scheduled`) or Admin manual sync.
 */
export async function syncSportsRadarWindow(env, options = {}) {
  const nowMs = typeof options.nowMs === "number" ? options.nowMs : Date.now();
  const nowDate = new Date(nowMs);
  const nowIso = nowDate.toISOString();
  const force = Boolean(options.force);
  const fetchImpl = options.fetchImpl || fetch;

  const timeZone = String(env.SPORTS_RADAR_TIMEZONE || DEFAULT_RADAR_TIMEZONE).trim() || DEFAULT_RADAR_TIMEZONE;
  const dailyBudgetCap = Math.min(
    95,
    Math.max(10, parseInt(env.SPORTS_RADAR_DAILY_BUDGET || DEFAULT_DAILY_BUDGET_CAP, 10) || DEFAULT_DAILY_BUDGET_CAP)
  );
  const minRemainingReserve = Math.max(
    5,
    parseInt(env.SPORTS_RADAR_RESERVE || DEFAULT_MIN_REMAINING_RESERVE, 10) || DEFAULT_MIN_REMAINING_RESERVE
  );

  const apiKey = String(env.API_FOOTBALL_KEY || "").trim();
  if (!apiKey) {
    return {
      ok: false,
      skipped: true,
      reason: "API_FOOTBALL_KEY secret is not configured",
      requestsMade: 0,
    };
  }

  const todayKey = formatDateKeyInTimezone(nowDate, timeZone);
  const tomorrowKey = addDaysToDateKey(todayKey, 1);
  const utcDayKey = formatDateKeyInTimezone(nowDate, "UTC");
  const quotaMetaKey = `quota_${utcDayKey}`;

  const existingQuota = (await readMetaRow(env.DB, quotaMetaKey))?.data || {
    date_utc: utcDayKey,
    requests_used: 0,
    last_remaining: null,
    last_limit: 100,
    last_poll_at: null,
  };

  let requestsUsed = Number(existingQuota.requests_used || 0);
  let lastRemaining = existingQuota.last_remaining ?? null;
  let lastLimit = existingQuota.last_limit ?? 100;

  const canSpendRequest = () => {
    if (requestsUsed >= dailyBudgetCap) return false;
    if (lastRemaining !== null && lastRemaining <= minRemainingReserve) return false;
    return true;
  };

  const todayCache = await readCacheRow(env.DB, todayKey);
  const tomorrowCache = await readCacheRow(env.DB, tomorrowKey);

  const todayAgeMs = todayCache ? nowMs - todayCache.updatedAtMs : Number.POSITIVE_INFINITY;
  const tomorrowAgeMs = tomorrowCache ? nowMs - tomorrowCache.updatedAtMs : Number.POSITIVE_INFINITY;
  const todayMatches = todayCache?.payload?.matches || [];
  const todayActive = hasLiveOrImminentMatches(todayMatches, nowMs);

  const shouldPollToday =
    force ||
    !todayCache ||
    (todayActive && todayAgeMs >= ACTIVE_POLL_COOLDOWN_MS) ||
    (!todayActive && todayAgeMs >= IDLE_TODAY_REFRESH_MS);

  const shouldPollTomorrow =
    force ||
    !tomorrowCache ||
    tomorrowAgeMs >= TOMORROW_REFRESH_MS;

  const datesToPoll = [];
  if (shouldPollToday) datesToPoll.push(todayKey);
  if (shouldPollTomorrow) datesToPoll.push(tomorrowKey);

  if (datesToPoll.length === 0) {
    return {
      ok: true,
      skipped: true,
      reason: todayActive ? "cooldown_active" : "no_live_or_imminent_matches",
      todayKey,
      tomorrowKey,
      requestsMade: 0,
      quota: {
        requests_used: requestsUsed,
        daily_cap: dailyBudgetCap,
        last_remaining: lastRemaining,
      },
    };
  }

  let requestsMade = 0;
  const syncedDates = [];
  const errors = [];
  const interRequestDelayMs =
    typeof options.interRequestDelayMs === "number"
      ? options.interRequestDelayMs
      : options.fetchImpl
        ? 0
        : 6500;

  for (let i = 0; i < datesToPoll.length; i++) {
    const dateKey = datesToPoll[i];
    if (!canSpendRequest()) {
      errors.push(`Budget guard stopped poll before ${dateKey} (used=${requestsUsed}/${dailyBudgetCap}, remaining=${lastRemaining})`);
      break;
    }

    if (i > 0 && interRequestDelayMs > 0) {
      await new Promise((resolve) => setTimeout(resolve, interRequestDelayMs));
    }

    try {
      const { fixtures, quota } = await fetchApiFootballFixturesByDate(dateKey, apiKey, timeZone, fetchImpl);
      requestsUsed += 1;
      requestsMade += 1;
      if (quota.remaining !== null) lastRemaining = quota.remaining;
      if (quota.limit !== null) lastLimit = quota.limit;

      const normalizedMatches = normalizeFixturesForDate(fixtures, dateKey);
      const payload = {
        date: dateKey,
        timezone: timeZone,
        provider: SPORTS_RADAR_PROVIDER,
        schema_version: 3,
        updated_at: nowIso,
        match_count: normalizedMatches.length,
        matches: normalizedMatches,
      };
      await writeCacheRow(env.DB, dateKey, payload, nowIso);
      syncedDates.push({ dateKey, matchCount: normalizedMatches.length });
    } catch (err) {
      errors.push(`${dateKey}: ${err?.message || "Unknown fetch error"}`);
    }
  }

  await writeMetaRow(
    env.DB,
    quotaMetaKey,
    {
      date_utc: utcDayKey,
      requests_used: requestsUsed,
      daily_cap: dailyBudgetCap,
      last_remaining: lastRemaining,
      last_limit: lastLimit,
      last_poll_at: nowIso,
      last_synced_dates: syncedDates,
      last_errors: errors,
    },
    nowIso
  );

  return {
    ok: errors.length === 0,
    skipped: false,
    todayKey,
    tomorrowKey,
    syncedDates,
    requestsMade,
    errors,
    quota: {
      requests_used: requestsUsed,
      daily_cap: dailyBudgetCap,
      last_remaining: lastRemaining,
      last_limit: lastLimit,
    },
  };
}

/**
 * Reads cached Sports Radar fixtures from D1 (`sports_radar_cache`) for a 1-day or compact 2-day window.
 * Zero external API-Football requests on client reads.
 */
export async function getCachedSportsRadarWindow(db, requestedDate, days = 2, timeZone = DEFAULT_RADAR_TIMEZONE) {
  const startKey = isValidDateKey(requestedDate)
    ? String(requestedDate).trim()
    : formatDateKeyInTimezone(new Date(), timeZone);
  const clampedDays = Math.min(2, Math.max(1, parseInt(days, 10) || 2));

  const dateKeys = [];
  for (let i = 0; i < clampedDays; i++) {
    dateKeys.push(addDaysToDateKey(startKey, i));
  }

  const placeholders = dateKeys.map(() => "?").join(", ");
  const queryRes = await db
    .prepare(
      `SELECT date_key, payload_json, updated_at
         FROM sports_radar_cache
        WHERE date_key IN (${placeholders})
        ORDER BY date_key ASC`
    )
    .bind(...dateKeys)
    .all();

  const rows = queryRes?.results || [];
  const mergedMap = new Map();
  let latestUpdatedAt = "";

  for (const row of rows) {
    if (row.updated_at && row.updated_at > latestUpdatedAt) {
      latestUpdatedAt = row.updated_at;
    }
    const parsed = parseJsonSafe(row.payload_json, null);
    const list = Array.isArray(parsed?.matches) ? parsed.matches : [];
    for (const match of list) {
      if (match?.idEvent) {
        mergedMap.set(match.idEvent, match);
      }
    }
  }

  const matches = Array.from(mergedMap.values()).sort((a, b) => {
    const liveA = LIVE_STATUS_SHORTS.has(a.statusShort) || HALFTIME_STATUS_SHORTS.has(a.statusShort) ? 0 : 1;
    const liveB = LIVE_STATUS_SHORTS.has(b.statusShort) || HALFTIME_STATUS_SHORTS.has(b.statusShort) ? 0 : 1;
    if (liveA !== liveB) return liveA - liveB;
    if ((a.leaguePriority ?? 99) !== (b.leaguePriority ?? 99)) {
      return (a.leaguePriority ?? 99) - (b.leaguePriority ?? 99);
    }
    return String(a.strTimestamp || "").localeCompare(String(b.strTimestamp || ""));
  });

  return {
    date: startKey,
    end_date: dateKeys[dateKeys.length - 1],
    dates: dateKeys,
    timezone: timeZone,
    provider: SPORTS_RADAR_PROVIDER,
    updated_at: latestUpdatedAt || null,
    match_count: matches.length,
    matches,
  };
}

export async function getSportsRadarQuotaStatus(env) {
  const nowDate = new Date();
  const timeZone = String(env.SPORTS_RADAR_TIMEZONE || DEFAULT_RADAR_TIMEZONE).trim() || DEFAULT_RADAR_TIMEZONE;
  const todayKey = formatDateKeyInTimezone(nowDate, timeZone);
  const tomorrowKey = addDaysToDateKey(todayKey, 1);
  const utcDayKey = formatDateKeyInTimezone(nowDate, "UTC");
  const quotaRow = await readMetaRow(env.DB, `quota_${utcDayKey}`);
  const todayRow = await readCacheRow(env.DB, todayKey);
  const tomorrowRow = await readCacheRow(env.DB, tomorrowKey);

  return {
    configured: Boolean(String(env.API_FOOTBALL_KEY || "").trim()),
    timezone: timeZone,
    today_key: todayKey,
    tomorrow_key: tomorrowKey,
    today_cached_matches: todayRow?.payload?.matches?.length ?? 0,
    today_updated_at: todayRow?.updatedAt || null,
    tomorrow_cached_matches: tomorrowRow?.payload?.matches?.length ?? 0,
    tomorrow_updated_at: tomorrowRow?.updatedAt || null,
    quota: quotaRow?.data || {
      date_utc: utcDayKey,
      requests_used: 0,
      daily_cap: DEFAULT_DAILY_BUDGET_CAP,
      last_remaining: null,
    },
  };
}
