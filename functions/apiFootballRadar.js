"use strict";

/**
 * API-Football v3 Sports Radar Poller & Firestore Cache Engine
 *
 * Target Firebase project: `meem-tv-control` (account: safarestore@gmail.com)
 * Base URL: `https://v3.football.api-sports.io/` (GET only; ONLY `x-apisports-key` header)
 * Daily Quota Budget: <= 85 requests/day (100/day Free plan with >= 15-request safety buffer)
 *
 * Firestore collections used (Admin SDK / server-side only):
 *  - `sports_radar/{YYYY-MM-DD}`          Normalized daily match slate (dynamic famous leagues)
 *  - `sports_radar_meta/quota_guard`      Daily request counter, header-derived rate-limit quota, and cooldown guard
 *  - `meem_control/sports_radar_config`   Optional remote league overrides (extraLeagueIds, disabledLeagueIds, customLeagues)
 */

const API_FOOTBALL_BASE_URL = "https://v3.football.api-sports.io";
const PROVIDER_API_FOOTBALL = "api_football_v3";
const SCHEMA_VERSION = 3;

const DEFAULT_DAILY_BUDGET_CAP = 85;
const DEFAULT_MIN_REMAINING_RESERVE = 15;
const ACTIVE_WINDOW_COOLDOWN_MS = 12 * 60 * 1000; // 12 min guard for 15-min scheduler
const DAILY_REFRESH_COOLDOWN_MS = 4 * 60 * 60 * 1000; // 4h guard for daily refresh
const TOMORROW_DOC_REFRESH_MS = 6 * 60 * 60 * 1000; // Refresh tomorrow slate at most every 6h
const MAX_MATCHES_PER_DAY = 180;

/**
 * Curated global catalog of famous competitions (international tournaments, continental clubs,
 * top European & MENA/global leagues, major domestic cups, and Super Cups).
 *
 * Because `fixtures?date=YYYY-MM-DD` returns all world fixtures in 1 single API call, any
 * competition in this catalog automatically appears in Sports Radar whenever it has matches
 * — at ZERO additional API-Football quota cost.
 *
 * Core 15 competitions retain their canonical `id` ("4328", "4335", ...) for full backward
 * compatibility; additional famous tournaments use `"af_league_<apiFootballId>"`.
 */
const FAMOUS_LEAGUES = [
  // ---- Tier 1: Major International Tournaments (priority 1..11) ----
  { id: "af_league_1", apiFootballId: 1, espnSlug: "fifa.world", name: "FIFA World Cup", nameAr: "كأس العالم", isCup: true, priority: 1 },
  { id: "af_league_4", apiFootballId: 4, espnSlug: "uefa.euro", name: "UEFA Euro", nameAr: "كأس أمم أوروبا", isCup: true, priority: 2 },
  { id: "af_league_9", apiFootballId: 9, espnSlug: "conmebol.america", name: "Copa América", nameAr: "كوبا أمريكا", isCup: true, priority: 3 },
  { id: "af_league_6", apiFootballId: 6, espnSlug: "caf.nations", name: "Africa Cup of Nations", nameAr: "كأس أمم أفريقيا", isCup: true, priority: 4 },
  { id: "af_league_7", apiFootballId: 7, espnSlug: "afc.cup", name: "AFC Asian Cup", nameAr: "كأس آسيا", isCup: true, priority: 5 },
  { id: "af_league_5", apiFootballId: 5, espnSlug: "uefa.nations", name: "UEFA Nations League", nameAr: "دوري الأمم الأوروبية", isCup: true, priority: 6 },
  { id: "af_league_15", apiFootballId: 15, espnSlug: "fifa.cwc", name: "FIFA Club World Cup", nameAr: "كأس العالم للأندية", isCup: true, priority: 7 },
  { id: "af_league_32", apiFootballId: 32, espnSlug: "fifa.worldq.uefa", name: "World Cup Qualifiers - Europe", nameAr: "تصفيات كأس العالم - أوروبا", isCup: false, priority: 8 },
  { id: "af_league_34", apiFootballId: 34, espnSlug: "fifa.worldq.conmebol", name: "World Cup Qualifiers - South America", nameAr: "تصفيات كأس العالم - أمريكا الجنوبية", isCup: false, priority: 9 },
  { id: "af_league_30", apiFootballId: 30, espnSlug: "fifa.worldq.afc", name: "World Cup Qualifiers - Asia", nameAr: "تصفيات كأس العالم - آسيا", isCup: false, priority: 10 },
  { id: "af_league_29", apiFootballId: 29, espnSlug: "fifa.worldq.caf", name: "World Cup Qualifiers - Africa", nameAr: "تصفيات كأس العالم - أفريقيا", isCup: false, priority: 11 },

  // ---- Tier 2: Continental Club Competitions (priority 12..19) ----
  { id: "4480", apiFootballId: 2, espnSlug: "uefa.champions", name: "Champions League", nameAr: "دوري أبطال أوروبا", isCup: false, priority: 12 },
  { id: "4481", apiFootballId: 3, espnSlug: "uefa.europa", name: "Europa League", nameAr: "الدوري الأوروبي", isCup: false, priority: 13 },
  { id: "af_league_848", apiFootballId: 848, espnSlug: "uefa.europa.conf", name: "Conference League", nameAr: "دوري المؤتمر الأوروبي", isCup: false, priority: 14 },
  { id: "4804", apiFootballId: 17, espnSlug: "afc.champions", name: "AFC Champions League", nameAr: "دوري أبطال آسيا للنخبة", isCup: false, priority: 15 },
  { id: "af_league_12", apiFootballId: 12, espnSlug: "caf.champions", name: "CAF Champions League", nameAr: "دوري أبطال أفريقيا", isCup: false, priority: 16 },
  { id: "af_league_13", apiFootballId: 13, espnSlug: "conmebol.libertadores", name: "Copa Libertadores", nameAr: "كوبا ليبرتادوريس", isCup: false, priority: 17 },
  { id: "af_league_531", apiFootballId: 531, espnSlug: "uefa.super_cup", name: "UEFA Super Cup", nameAr: "كأس السوبر الأوروبي", isCup: true, priority: 18 },

  // ---- Tier 3: Top 5 European Leagues & Major Regional Leagues (priority 20..36) ----
  { id: "4328", apiFootballId: 39, espnSlug: "eng.1", name: "Premier League", nameAr: "الدوري الإنجليزي", isCup: false, priority: 20 },
  { id: "4335", apiFootballId: 140, espnSlug: "esp.1", name: "La Liga", nameAr: "الدوري الإسباني", isCup: false, priority: 21 },
  { id: "4332", apiFootballId: 135, espnSlug: "ita.1", name: "Serie A", nameAr: "الدوري الإيطالي", isCup: false, priority: 22 },
  { id: "4331", apiFootballId: 78, espnSlug: "ger.1", name: "Bundesliga", nameAr: "الدوري الألماني", isCup: false, priority: 23 },
  { id: "4334", apiFootballId: 61, espnSlug: "fra.1", name: "Ligue 1", nameAr: "الدوري الفرنسي", isCup: false, priority: 24 },
  { id: "af_league_307", apiFootballId: 307, espnSlug: "ksa.1", name: "Saudi Pro League", nameAr: "دوري روشن السعودي", isCup: false, priority: 25 },
  { id: "af_league_88", apiFootballId: 88, espnSlug: "ned.1", name: "Eredivisie", nameAr: "الدوري الهولندي", isCup: false, priority: 26 },
  { id: "af_league_94", apiFootballId: 94, espnSlug: "por.1", name: "Primeira Liga", nameAr: "الدوري البرتغالي", isCup: false, priority: 27 },
  { id: "af_league_203", apiFootballId: 203, espnSlug: "tur.1", name: "Süper Lig", nameAr: "الدوري التركي", isCup: false, priority: 28 },
  { id: "af_league_233", apiFootballId: 233, espnSlug: "", name: "Egyptian Premier League", nameAr: "الدوري المصري", isCup: false, priority: 29 },
  { id: "af_league_305", apiFootballId: 305, espnSlug: "", name: "Qatar Stars League", nameAr: "دوري نجوم قطر", isCup: false, priority: 30 },
  { id: "af_league_301", apiFootballId: 301, espnSlug: "", name: "UAE Pro League", nameAr: "الدوري الإماراتي", isCup: false, priority: 31 },
  { id: "af_league_253", apiFootballId: 253, espnSlug: "usa.1", name: "MLS", nameAr: "الدوري الأمريكي", isCup: false, priority: 32 },
  { id: "af_league_71", apiFootballId: 71, espnSlug: "bra.1", name: "Brasileirão Série A", nameAr: "الدوري البرازيلي", isCup: false, priority: 33 },
  { id: "af_league_128", apiFootballId: 128, espnSlug: "arg.1", name: "Liga Profesional Argentina", nameAr: "الدوري الأرجنتيني", isCup: false, priority: 34 },

  // ---- Tier 4: Major Domestic Cups & Super Cups (priority 40..55) ----
  { id: "4482", apiFootballId: 45, espnSlug: "eng.fa", name: "English FA Cup", nameAr: "كأس الاتحاد الإنجليزي", isCup: true, priority: 40 },
  { id: "4570", apiFootballId: 48, espnSlug: "eng.league_cup", name: "EFL Carabao Cup", nameAr: "كأس الرابطة الإنجليزية", isCup: true, priority: 41 },
  { id: "4483", apiFootballId: 143, espnSlug: "esp.copa_del_rey", name: "Copa del Rey", nameAr: "كأس ملك إسبانيا", isCup: true, priority: 42 },
  { id: "4506", apiFootballId: 137, espnSlug: "ita.coppa_italia", name: "Coppa Italia", nameAr: "كأس إيطاليا", isCup: true, priority: 43 },
  { id: "4484", apiFootballId: 81, espnSlug: "ger.dfb_pokal", name: "DFB-Pokal", nameAr: "كأس ألمانيا", isCup: true, priority: 44 },
  { id: "4485", apiFootballId: 66, espnSlug: "fra.coupe_de_france", name: "Coupe de France", nameAr: "كأس فرنسا", isCup: true, priority: 45 },
  { id: "4898", apiFootballId: 504, espnSlug: "ksa.kings_cup", name: "Saudi King Cup", nameAr: "كأس خادم الحرمين", isCup: true, priority: 46 },
  { id: "af_league_528", apiFootballId: 528, espnSlug: "", name: "FA Community Shield", nameAr: "الدرع الخيرية", isCup: true, priority: 47 },
  { id: "af_league_556", apiFootballId: 556, espnSlug: "esp.super_cup", name: "Supercopa de España", nameAr: "كأس السوبر الإسباني", isCup: true, priority: 48 },
  { id: "af_league_547", apiFootballId: 547, espnSlug: "ita.super_cup", name: "Supercoppa Italiana", nameAr: "كأس السوبر الإيطالي", isCup: true, priority: 49 },
  { id: "af_league_529", apiFootballId: 529, espnSlug: "ger.super_cup", name: "DFL-Supercup", nameAr: "كأس السوبر الألماني", isCup: true, priority: 50 },
  { id: "af_league_526", apiFootballId: 526, espnSlug: "fra.super_cup", name: "Trophée des Champions", nameAr: "كأس السوبر الفرنسي", isCup: true, priority: 51 },
  { id: "af_league_826", apiFootballId: 826, espnSlug: "", name: "Saudi Super Cup", nameAr: "كأس السوبر السعودي", isCup: true, priority: 52 },
];

// Backward-compatible alias for core 15 competitions
const CORE_15_IDS = new Set([
  "4328", "4335", "4332", "4331", "4334", "4480", "4481", "4804",
  "4482", "4570", "4483", "4506", "4484", "4485", "4898",
]);
const WHITELISTED_LEAGUES = FAMOUS_LEAGUES.filter((l) => CORE_15_IDS.has(l.id));

const DEFAULT_LEAGUE_BY_API_FOOTBALL_ID = new Map(FAMOUS_LEAGUES.map((l) => [l.apiFootballId, l]));
const DEFAULT_LEAGUE_BY_CANONICAL_ID = new Map(FAMOUS_LEAGUES.map((l) => [l.id, l]));
const UNSUPPORTED_ESPN_SLUGS = new Set(["ksa.kings_cup", ""]);

const LIVE_STATUS_SHORTS = new Set(["1H", "2H", "ET", "P", "LIVE", "INT", "SUSP"]);
const HALFTIME_STATUS_SHORTS = new Set(["HT", "BT"]);
const FINISHED_STATUS_SHORTS = new Set(["FT", "AET", "PEN", "AWD", "WO"]);
const POSTPONED_STATUS_SHORTS = new Set(["PST", "CANC", "ABD"]);

/**
 * Merges the built-in famous competitions catalog with optional remote Firestore overrides
 * from `meem_control/sports_radar_config`.
 *
 * Supported remote config fields:
 *  - `useDefaultFamousLeagues` (boolean, default true)
 *  - `disabledLeagueIds` (number[] of API-Football league IDs to hide)
 *  - `extraLeagueIds` (number[] of additional API-Football league IDs to accept dynamically)
 *  - `customLeagues` (array of `{ apiFootballId, name?, nameAr?, isCup?, priority?, espnSlug? }`)
 */
function resolveActiveLeagueCatalog(remoteConfig = null) {
  const useDefaults = remoteConfig?.useDefaultFamousLeagues !== false;
  const disabledSet = new Set(
    (Array.isArray(remoteConfig?.disabledLeagueIds) ? remoteConfig.disabledLeagueIds : [])
      .map((n) => Number(n))
      .filter((n) => Number.isInteger(n) && n > 0)
  );

  const byApiFootballId = new Map();
  if (useDefaults) {
    for (const league of FAMOUS_LEAGUES) {
      if (!disabledSet.has(league.apiFootballId)) {
        byApiFootballId.set(league.apiFootballId, { ...league });
      }
    }
  }

  // Apply custom league metadata overrides/additions
  const customList = Array.isArray(remoteConfig?.customLeagues) ? remoteConfig.customLeagues : [];
  for (const raw of customList) {
    const apiId = Number(raw?.apiFootballId);
    if (!Number.isInteger(apiId) || apiId <= 0 || disabledSet.has(apiId)) continue;
    const base = byApiFootballId.get(apiId) || DEFAULT_LEAGUE_BY_API_FOOTBALL_ID.get(apiId);
    byApiFootballId.set(apiId, {
      id: base?.id || `af_league_${apiId}`,
      apiFootballId: apiId,
      espnSlug: String(raw?.espnSlug ?? base?.espnSlug ?? "").trim(),
      name: String(raw?.name ?? base?.name ?? "").trim(),
      nameAr: String(raw?.nameAr ?? base?.nameAr ?? "").trim(),
      isCup: typeof raw?.isCup === "boolean" ? raw.isCup : Boolean(base?.isCup),
      priority:
        typeof raw?.priority === "number" && Number.isFinite(raw.priority)
          ? raw.priority
          : base?.priority ?? 80,
    });
  }

  // Apply plain extra API-Football league IDs (names/logos auto-populated from API-Football payload)
  const extraIds = Array.isArray(remoteConfig?.extraLeagueIds) ? remoteConfig.extraLeagueIds : [];
  for (const rawId of extraIds) {
    const apiId = Number(rawId);
    if (!Number.isInteger(apiId) || apiId <= 0 || disabledSet.has(apiId)) continue;
    if (!byApiFootballId.has(apiId)) {
      const base = DEFAULT_LEAGUE_BY_API_FOOTBALL_ID.get(apiId);
      byApiFootballId.set(
        apiId,
        base
          ? { ...base }
          : {
              id: `af_league_${apiId}`,
              apiFootballId: apiId,
              espnSlug: "",
              name: "",
              nameAr: "",
              isCup: false,
              priority: 90,
            }
      );
    }
  }

  const byCanonicalId = new Map();
  for (const league of byApiFootballId.values()) {
    byCanonicalId.set(league.id, league);
  }

  return { byApiFootballId, byCanonicalId };
}

function getUtcDateString(date = new Date()) {
  const year = date.getUTCFullYear();
  const month = String(date.getUTCMonth() + 1).padStart(2, "0");
  const day = String(date.getUTCDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function shiftUtcDays(date, offsetDays) {
  return new Date(date.getTime() + offsetDays * 24 * 60 * 60 * 1000);
}

function isInActiveMatchWindowUtc(utcHour) {
  return utcHour >= 13 || utcHour < 4;
}

function parseIntHeader(headers, name) {
  if (!headers) return null;
  const raw = typeof headers.get === "function" ? headers.get(name) : headers[name];
  if (raw === null || raw === undefined || String(raw).trim() === "") return null;
  const parsed = Number.parseInt(String(raw).trim(), 10);
  return Number.isFinite(parsed) ? parsed : null;
}

function extractApiFootballErrors(payload) {
  const errs = payload?.errors;
  if (!errs) return [];
  if (Array.isArray(errs)) {
    return errs.map((e) => String(e || "").trim()).filter(Boolean);
  }
  if (typeof errs === "object") {
    return Object.entries(errs)
      .map(([k, v]) => `${k}: ${String(v || "").trim()}`)
      .filter((s) => !s.endsWith(": "));
  }
  return [String(errs)];
}

/**
 * Performs a strict GET-only API-Football v3 request with ONLY `x-apisports-key`.
 * Never adds extra non-allowed headers.
 */
async function callApiFootball(pathWithQuery, apiKey, fetchImpl = fetch, timeoutMs = 15000) {
  const cleanKey = String(apiKey || "").trim();
  if (!cleanKey) {
    throw new Error("API_FOOTBALL_KEY is not configured");
  }

  const url = `${API_FOOTBALL_BASE_URL}${pathWithQuery.startsWith("/") ? "" : "/"}${pathWithQuery}`;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);

  try {
    const res = await fetchImpl(url, {
      method: "GET",
      headers: {
        "x-apisports-key": cleanKey,
      },
      signal: controller.signal,
    });

    const quota = {
      requestsRemaining: parseIntHeader(res.headers, "x-ratelimit-requests-remaining"),
      requestsLimit: parseIntHeader(res.headers, "x-ratelimit-requests-limit"),
      perMinuteRemaining: parseIntHeader(res.headers, "x-ratelimit-remaining"),
      perMinuteLimit: parseIntHeader(res.headers, "x-ratelimit-limit"),
      httpStatus: res.status,
    };

    if (!res.ok) {
      const err = new Error(`API-Football HTTP ${res.status} for ${pathWithQuery}`);
      err.quota = quota;
      throw err;
    }

    const payload = await res.json();
    const apiErrors = extractApiFootballErrors(payload);
    if (apiErrors.length > 0) {
      const err = new Error(`API-Football error (${pathWithQuery}): ${apiErrors.join("; ")}`);
      err.quota = quota;
      err.apiErrors = apiErrors;
      throw err;
    }

    return {
      response: Array.isArray(payload?.response) ? payload.response : [],
      results: Number(payload?.results || 0),
      quota,
    };
  } finally {
    clearTimeout(timer);
  }
}

function statusProgressionRank(rawStatus) {
  const s = String(rawStatus || "").trim().toUpperCase();
  if (FINISHED_STATUS_SHORTS.has(s) || ["FT-PENS", "FINAL", "FULL TIME", "MATCH FINISHED"].includes(s)) return 4;
  if (LIVE_STATUS_SHORTS.has(s) || HALFTIME_STATUS_SHORTS.has(s) || ["HALF TIME", "HALFTIME", "IN PLAY"].includes(s) || s.endsWith("'")) {
    return 3;
  }
  if (POSTPONED_STATUS_SHORTS.has(s) || ["POSTPONED", "CANCELED", "CANCELLED"].includes(s)) return 2;
  return 1;
}

function formatApiFootballRawStatus(statusObj) {
  const short = String(statusObj?.short || "NS").trim().toUpperCase();
  const elapsed = statusObj?.elapsed;
  const extra = statusObj?.extra;

  if (HALFTIME_STATUS_SHORTS.has(short)) return short;
  if (FINISHED_STATUS_SHORTS.has(short)) return short;
  if (POSTPONED_STATUS_SHORTS.has(short)) return short;

  if (LIVE_STATUS_SHORTS.has(short)) {
    if (short === "P") return "P";
    if (typeof elapsed === "number" && elapsed > 0) {
      if (typeof extra === "number" && extra > 0) {
        return `${elapsed}+${extra}'`;
      }
      return `${elapsed}'`;
    }
    return short;
  }

  return short || "NS";
}

function parseApiFootballGoals(events, homeTeamId, awayTeamId, homeTeamName, awayTeamName) {
  if (!Array.isArray(events) || events.length === 0) return [];
  const goals = [];
  for (const ev of events) {
    const type = String(ev?.type || "").trim().toLowerCase();
    const detail = String(ev?.detail || "").trim();
    const detailLower = detail.toLowerCase();
    if (type !== "goal") continue;
    if (detailLower.includes("missed") || detailLower.includes("cancelled") || detailLower.includes("disallowed")) {
      continue;
    }

    const playerName = String(ev?.player?.name || "").trim();
    if (!playerName) continue;
    const assistName = String(ev?.assist?.name || "").trim();

    const elapsed = ev?.time?.elapsed;
    const extra = ev?.time?.extra;
    let minute = "";
    if (typeof elapsed === "number" && elapsed >= 0) {
      minute = typeof extra === "number" && extra > 0 ? `${elapsed}+${extra}` : String(elapsed);
    }

    const teamId = ev?.team?.id;
    const teamName = String(ev?.team?.name || "").trim().toLowerCase();
    let isHome = true;
    if (teamId !== undefined && teamId !== null && homeTeamId !== undefined && awayTeamId !== undefined) {
      isHome = Number(teamId) === Number(homeTeamId);
    } else if (teamName && awayTeamName) {
      isHome = teamName === homeTeamName.toLowerCase();
    }

    goals.push({
      playerName,
      assistName,
      minute,
      detail: detail || "Normal Goal",
      isHome,
      playerCutoutUrl: "",
    });
  }

  return goals.sort((a, b) => {
    const [am, ae = 0] = a.minute.split("+").map((n) => Number.parseInt(n, 10) || 999);
    const [bm, be = 0] = b.minute.split("+").map((n) => Number.parseInt(n, 10) || 999);
    return am !== bm ? am - bm : ae - be;
  });
}

/**
 * Maps a single API-Football v3 fixture object into our normalized Firestore match schema.
 * Accepts an optional dynamic league catalog (from `resolveActiveLeagueCatalog`).
 * Returns null for leagues outside the active catalog or malformed records.
 */
function normalizeApiFootballFixture(item, existingMatch = null, leagueCatalog = null) {
  const apiLeagueId = Number(item?.league?.id);
  const leagueMap = leagueCatalog?.byApiFootballId || DEFAULT_LEAGUE_BY_API_FOOTBALL_ID;
  const league = leagueMap.get(apiLeagueId);
  if (!league) return null;

  const fixture = item?.fixture || {};
  const teams = item?.teams || {};
  const goalsObj = item?.goals || {};
  const scoreObj = item?.score || {};
  const statusObj = fixture?.status || {};

  const fixtureId = Number(fixture?.id);
  const homeTeam = String(teams?.home?.name || "").trim();
  const awayTeam = String(teams?.away?.name || "").trim();
  if (!Number.isFinite(fixtureId) || fixtureId <= 0 || !homeTeam || !awayTeam) return null;

  const isoTimestamp = String(fixture?.date || "").trim();
  const dateEvent = isoTimestamp.length >= 10 ? isoTimestamp.slice(0, 10) : "";
  const timeMatch = isoTimestamp.match(/T(\d{2}:\d{2}(?::\d{2})?)/);
  let strTime = timeMatch ? timeMatch[1] : "";
  if (strTime.length === 5) strTime = `${strTime}:00`;

  const statusShort = String(statusObj?.short || "NS").trim().toUpperCase();
  const statusLong = String(statusObj?.long || "").trim();
  const elapsedMinute = typeof statusObj?.elapsed === "number" ? statusObj.elapsed : null;
  const extraMinute = typeof statusObj?.extra === "number" ? statusObj.extra : null;
  let strStatus = formatApiFootballRawStatus(statusObj);

  const hasStarted = statusProgressionRank(statusShort) >= 3;
  let intHomeScore =
    hasStarted && goalsObj?.home !== null && goalsObj?.home !== undefined ? String(goalsObj.home) : "";
  let intAwayScore =
    hasStarted && goalsObj?.away !== null && goalsObj?.away !== undefined ? String(goalsObj.away) : "";

  // Monotonic guard: never regress an already-FINISHED existing match back to live/not-started
  if (existingMatch && statusProgressionRank(existingMatch.strStatus) === 4 && statusProgressionRank(strStatus) < 4) {
    strStatus = existingMatch.strStatus;
    intHomeScore = existingMatch.intHomeScore || intHomeScore;
    intAwayScore = existingMatch.intAwayScore || intAwayScore;
  }

  const venueParts = [fixture?.venue?.name, fixture?.venue?.city]
    .map((v) => String(v || "").trim())
    .filter(Boolean);
  const strVenue = venueParts[0] || "";

  const parsedGoals = parseApiFootballGoals(
    item?.events,
    teams?.home?.id,
    teams?.away?.id,
    homeTeam,
    awayTeam
  );
  const preservedGoals =
    parsedGoals.length > 0 ? parsedGoals : Array.isArray(existingMatch?.goals) ? existingMatch.goals : [];

  const preservedTvChannels = Array.isArray(existingMatch?.tvChannels) ? existingMatch.tvChannels : [];

  const resolvedLeagueName = league.name || String(item?.league?.name || "").trim() || `League ${apiLeagueId}`;
  const resolvedLeagueNameAr = league.nameAr || resolvedLeagueName;

  return {
    idEvent: `af_${fixtureId}`,
    apiFootballFixtureId: fixtureId,
    apiFootballLeagueId: apiLeagueId,
    idLeague: league.id,
    strLeague: resolvedLeagueName,
    leagueNameAr: resolvedLeagueNameAr,
    leaguePriority: Number.isFinite(league.priority) ? league.priority : 90,
    isCup: Boolean(league.isCup),
    strLeagueBadge: String(item?.league?.logo || "").trim(),
    leagueRound: String(item?.league?.round || "").trim(),
    strEvent: `${homeTeam} vs ${awayTeam}`,
    strHomeTeam: homeTeam,
    strAwayTeam: awayTeam,
    strHomeTeamBadge: String(teams?.home?.logo || "").trim(),
    strAwayTeamBadge: String(teams?.away?.logo || "").trim(),
    strTimestamp: isoTimestamp,
    dateEvent,
    strTime,
    strStatus,
    statusShort,
    statusLong,
    elapsedMinute,
    extraMinute,
    intHomeScore,
    intAwayScore,
    halftimeHomeScore:
      scoreObj?.halftime?.home !== null && scoreObj?.halftime?.home !== undefined
        ? String(scoreObj.halftime.home)
        : "",
    halftimeAwayScore:
      scoreObj?.halftime?.away !== null && scoreObj?.halftime?.away !== undefined
        ? String(scoreObj.halftime.away)
        : "",
    strVenue,
    tvChannels: preservedTvChannels,
    goals: preservedGoals,
  };
}

function normalizeTeamKey(name) {
  return String(name || "")
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/\b(fc|cf|sc|ac|as|ssc|rcd|cd|ud|sd|afc|sv|vfl|vfb|rb|tsg|fsv|1\.)\b/g, " ")
    .replace(/[^a-z0-9]+/g, " ")
    .trim();
}

function teamsLookEquivalent(a, b) {
  const na = normalizeTeamKey(a);
  const nb = normalizeTeamKey(b);
  if (!na || !nb) return false;
  if (na === nb) return true;
  if (na.includes(nb) || nb.includes(na)) return true;
  const tokA = new Set(na.split(" ").filter((t) => t.length >= 3));
  const tokB = new Set(nb.split(" ").filter((t) => t.length >= 3));
  if (tokA.size === 0 || tokB.size === 0) return false;
  let overlap = 0;
  for (const t of tokA) if (tokB.has(t)) overlap++;
  return overlap >= Math.min(tokA.size, tokB.size);
}

function normalizeBroadcasterAlias(name) {
  const clean = String(name || "").trim();
  if (!clean) return "";
  const lower = clean.toLowerCase();
  if (lower === "usa net") return "USA Network";
  if (lower === "fubo") return "fuboTV";
  return clean;
}

function extractEspnBroadcasters(comp) {
  const seen = new Set();
  const channels = [];
  for (const geo of Array.isArray(comp?.geoBroadcasts) ? comp.geoBroadcasts : []) {
    const name = normalizeBroadcasterAlias(geo?.media?.shortName);
    if (!name || seen.has(name.toLowerCase())) continue;
    seen.add(name.toLowerCase());
    channels.push({
      strChannel: name,
      strCountry: String(geo?.region || "").trim().toUpperCase(),
      strLogo: String(geo?.media?.logo || "").trim(),
    });
  }
  for (const b of Array.isArray(comp?.broadcasts) ? comp.broadcasts : []) {
    for (const rawName of Array.isArray(b?.names) ? b.names : []) {
      const name = normalizeBroadcasterAlias(rawName);
      if (!name || seen.has(name.toLowerCase())) continue;
      seen.add(name.toLowerCase());
      channels.push({
        strChannel: name,
        strCountry: String(b?.market || "").trim(),
        strLogo: "",
      });
    }
  }
  return channels;
}

/**
 * Best-effort server-side broadcaster enrichment from ESPN's free public scoreboard API
 * (zero API-Football quota cost). Only queries leagues that actually have matches on `dateUtc`
 * and have a known ESPN slug.
 */
async function enrichMatchesWithEspnBroadcasters(
  dateUtc,
  matches,
  fetchImpl = fetch,
  logger = console,
  leagueCatalog = null
) {
  if (!Array.isArray(matches) || matches.length === 0) return matches;
  const espnDate = dateUtc.replace(/-/g, "");
  const activeLeagueIds = [...new Set(matches.map((m) => m.idLeague))];
  const byCanonicalId = leagueCatalog?.byCanonicalId || DEFAULT_LEAGUE_BY_CANONICAL_ID;

  const espnByLeague = new Map();
  await Promise.all(
    activeLeagueIds.map(async (leagueId) => {
      const league = byCanonicalId.get(leagueId);
      if (!league || !league.espnSlug || UNSUPPORTED_ESPN_SLUGS.has(league.espnSlug)) return;
      const url = `https://site.api.espn.com/apis/site/v2/sports/soccer/${league.espnSlug}/scoreboard?dates=${espnDate}`;
      try {
        const controller = new AbortController();
        const timer = setTimeout(() => controller.abort(), 8000);
        try {
          const res = await fetchImpl(url, { method: "GET", signal: controller.signal });
          if (!res.ok) return;
          const payload = await res.json();
          const events = Array.isArray(payload?.events) ? payload.events : [];
          const parsed = [];
          for (const ev of events) {
            const comp = Array.isArray(ev?.competitions) ? ev.competitions[0] : null;
            if (!comp) continue;
            const competitors = Array.isArray(comp.competitors) ? comp.competitors : [];
            const home = competitors.find((c) => c?.homeAway === "home")?.team?.displayName || "";
            const away = competitors.find((c) => c?.homeAway === "away")?.team?.displayName || "";
            const tv = extractEspnBroadcasters(comp);
            if (home && away && tv.length > 0) {
              parsed.push({ home, away, tv });
            }
          }
          espnByLeague.set(leagueId, parsed);
        } finally {
          clearTimeout(timer);
        }
      } catch (err) {
        logger.warn?.(`ESPN broadcaster enrichment skipped for ${league.espnSlug}: ${err.message}`);
      }
    })
  );

  return matches.map((match) => {
    const candidates = espnByLeague.get(match.idLeague);
    if (!candidates || candidates.length === 0) return match;
    const hit = candidates.find(
      (c) => teamsLookEquivalent(c.home, match.strHomeTeam) && teamsLookEquivalent(c.away, match.strAwayTeam)
    );
    if (!hit) return match;

    const seen = new Set();
    const merged = [];
    for (const ch of [...(match.tvChannels || []), ...hit.tv]) {
      const key = `${String(ch.strChannel || "").toLowerCase()}|${String(ch.strCountry || "").toLowerCase()}`;
      if (!ch.strChannel || seen.has(key)) continue;
      seen.add(key);
      merged.push(ch);
    }
    return { ...match, tvChannels: merged };
  });
}

function sortMatches(matches) {
  return [...matches].sort((a, b) => {
    const rankA = statusProgressionRank(a.strStatus);
    const rankB = statusProgressionRank(b.strStatus);
    // Order: LIVE/HT (3) -> NOT_STARTED (1) -> POSTPONED (2) -> FINISHED (4)
    const order = { 3: 0, 1: 1, 2: 2, 4: 3 };
    const oa = order[rankA] ?? 2;
    const ob = order[rankB] ?? 2;
    if (oa !== ob) return oa - ob;
    const pa = Number.isFinite(a.leaguePriority) ? a.leaguePriority : 90;
    const pb = Number.isFinite(b.leaguePriority) ? b.leaguePriority : 90;
    if (pa !== pb) return pa - pb;
    return String(a.strTimestamp || "").localeCompare(String(b.strTimestamp || ""));
  });
}

/**
 * Pure quota-guard decision helper (easy to unit test without Firestore).
 */
function evaluateQuotaGuard(guardDoc, { todayUtc, nowMs, mode, plannedCalls = 1, force = false, dailyCap = DEFAULT_DAILY_BUDGET_CAP, minReserve = DEFAULT_MIN_REMAINING_RESERVE }) {
  const isSameDay = guardDoc?.dateUtc === todayUtc;
  const usedToday = isSameDay ? Number(guardDoc?.requestsUsedToday || 0) : 0;
  const remaining = isSameDay && typeof guardDoc?.rateLimitRemaining === "number" ? guardDoc.rateLimitRemaining : null;
  const lastUpdatedMs = Number(guardDoc?.lastUpdatedMs || 0);
  const lastDailyRefreshMs = Number(guardDoc?.lastDailyRefreshMs || 0);

  if (remaining !== null && remaining <= minReserve) {
    return {
      allowed: false,
      reason: `rate_limit_low (remaining=${remaining} <= reserve=${minReserve})`,
      usedToday,
      remaining,
    };
  }

  if (usedToday + plannedCalls > dailyCap) {
    return {
      allowed: false,
      reason: `daily_budget_cap_reached (used=${usedToday}, planned=${plannedCalls}, cap=${dailyCap})`,
      usedToday,
      remaining,
    };
  }

  if (!force) {
    if (mode === "active_window" && lastUpdatedMs > 0 && nowMs - lastUpdatedMs < ACTIVE_WINDOW_COOLDOWN_MS) {
      return {
        allowed: false,
        reason: `active_cooldown (${Math.round((nowMs - lastUpdatedMs) / 1000)}s < ${ACTIVE_WINDOW_COOLDOWN_MS / 1000}s)`,
        usedToday,
        remaining,
      };
    }
    if (mode === "daily_refresh" && lastDailyRefreshMs > 0 && nowMs - lastDailyRefreshMs < DAILY_REFRESH_COOLDOWN_MS) {
      return {
        allowed: false,
        reason: `daily_refresh_cooldown (${Math.round((nowMs - lastDailyRefreshMs) / 1000)}s < ${DAILY_REFRESH_COOLDOWN_MS / 1000}s)`,
        usedToday,
        remaining,
      };
    }
  }

  return {
    allowed: true,
    reason: "ok",
    usedToday,
    remaining,
  };
}

/**
 * Executes an API-Football v3 Sports Radar sync against a Firestore-like storage adapter.
 *
 * Storage adapter contract:
 *  - `getQuotaGuard(): Promise<object | null>`
 *  - `saveQuotaGuard(data: object): Promise<void>`
 *  - `getRadarConfig?(): Promise<object | null>` (optional `meem_control/sports_radar_config`)
 *  - `getDayDoc(dateUtc: string): Promise<{ matches?: array, lastUpdated?: number } | null>`
 *  - `saveDayDoc(dateUtc: string, doc: object): Promise<void>`
 */
async function runApiFootballRadarSync({
  storage,
  apiKey,
  mode = "active_window",
  now = new Date(),
  force = false,
  targetDate = null,
  enrichBroadcasters = true,
  dailyCap = DEFAULT_DAILY_BUDGET_CAP,
  minReserve = DEFAULT_MIN_REMAINING_RESERVE,
  fetchImpl = fetch,
  logger = console,
}) {
  const nowMs = now.getTime();
  // Quota guard is always keyed by the real UTC calendar day (not by `targetDate`),
  // so manual seeding of other dates can't reset the daily request counter.
  const todayUtc = getUtcDateString(now);
  const tomorrowUtc = getUtcDateString(shiftUtcDays(now, 1));
  const yesterdayUtc = getUtcDateString(shiftUtcDays(now, -1));
  const utcHour = now.getUTCHours();

  const guardDoc = (await storage.getQuotaGuard()) || {};
  const decision = evaluateQuotaGuard(guardDoc, {
    todayUtc,
    nowMs,
    mode,
    plannedCalls: mode === "daily_refresh" ? 2 : 1,
    force,
    dailyCap,
    minReserve,
  });

  if (!decision.allowed) {
    logger.info?.(`[API-Football Radar] Skipped (${mode}): ${decision.reason}`);
    return {
      skipped: true,
      reason: decision.reason,
      apiCallsMade: 0,
      datesWritten: [],
      quotaRemaining: decision.remaining,
      requestsUsedToday: decision.usedToday,
    };
  }

  // Load optional remote league overrides (`meem_control/sports_radar_config`)
  let remoteConfig = null;
  if (typeof storage.getRadarConfig === "function") {
    try {
      remoteConfig = await storage.getRadarConfig();
    } catch (err) {
      logger.warn?.(`[API-Football Radar] Optional sports_radar_config read skipped: ${err.message}`);
    }
  }
  const leagueCatalog = resolveActiveLeagueCatalog(remoteConfig);

  let requestsUsedToday = decision.usedToday;
  let lastQuota = {
    requestsRemaining: decision.remaining,
    requestsLimit: guardDoc?.rateLimitLimit ?? 100,
    perMinuteRemaining: null,
  };
  let apiCallsMade = 0;
  const datesWritten = [];
  let lastError = "";

  const canMakeAnotherCall = () => {
    if (requestsUsedToday >= dailyCap) return false;
    if (lastQuota.requestsRemaining !== null && lastQuota.requestsRemaining <= minReserve) return false;
    return true;
  };

  const trackedCall = async (pathWithQuery) => {
    if (!canMakeAnotherCall()) {
      throw new Error(
        `Quota guard halted call ${pathWithQuery} (used=${requestsUsedToday}/${dailyCap}, remaining=${lastQuota.requestsRemaining})`
      );
    }
    const result = await callApiFootball(pathWithQuery, apiKey, fetchImpl);
    apiCallsMade += 1;
    requestsUsedToday += 1;
    if (result.quota.requestsRemaining !== null) {
      lastQuota.requestsRemaining = result.quota.requestsRemaining;
    }
    if (result.quota.requestsLimit !== null) {
      lastQuota.requestsLimit = result.quota.requestsLimit;
    }
    if (result.quota.perMinuteRemaining !== null) {
      lastQuota.perMinuteRemaining = result.quota.perMinuteRemaining;
    }
    return result;
  };

  const syncFullDate = async (dateUtc) => {
    const existingDoc = await storage.getDayDoc(dateUtc);
    const existingById = new Map(
      (Array.isArray(existingDoc?.matches) ? existingDoc.matches : []).map((m) => [String(m.idEvent || ""), m])
    );

    const apiRes = await trackedCall(`/fixtures?date=${encodeURIComponent(dateUtc)}`);
    let normalized = apiRes.response
      .map((item) => {
        const key = `af_${item?.fixture?.id}`;
        return normalizeApiFootballFixture(item, existingById.get(key) || null, leagueCatalog);
      })
      .filter(Boolean);

    // Prioritize top competitions before capping if a busy matchday has > MAX_MATCHES_PER_DAY
    normalized = sortMatches(normalized).slice(0, MAX_MATCHES_PER_DAY);

    if (enrichBroadcasters && normalized.length > 0) {
      normalized = await enrichMatchesWithEspnBroadcasters(
        dateUtc,
        normalized,
        fetchImpl,
        logger,
        leagueCatalog
      );
    }

    normalized = sortMatches(normalized);

    await storage.saveDayDoc(dateUtc, {
      date: dateUtc,
      provider: PROVIDER_API_FOOTBALL,
      schemaVersion: SCHEMA_VERSION,
      lastUpdated: nowMs,
      match_count: normalized.length,
      matches: normalized,
    });
    datesWritten.push({ dateUtc, matchCount: normalized.length });
    logger.info?.(`[API-Football Radar] Wrote ${normalized.length} matches to sports_radar/${dateUtc}`);
  };

  const overlayLiveFixtures = async (candidateDates) => {
    const docsByDate = new Map();
    for (const d of candidateDates) {
      const existing = await storage.getDayDoc(d);
      if (existing && Array.isArray(existing.matches)) {
        docsByDate.set(d, existing);
      }
    }

    const liveRes = await trackedCall("/fixtures?live=all");
    const liveByDate = new Map();
    for (const item of liveRes.response) {
      const existingAll = candidateDates
        .flatMap((d) => docsByDate.get(d)?.matches || [])
        .find((m) => m.idEvent === `af_${item?.fixture?.id}`);
      const norm = normalizeApiFootballFixture(item, existingAll || null, leagueCatalog);
      if (!norm || !norm.dateEvent) continue;
      if (!liveByDate.has(norm.dateEvent)) liveByDate.set(norm.dateEvent, []);
      liveByDate.get(norm.dateEvent).push(norm);
    }

    for (const d of candidateDates) {
      const existing = docsByDate.get(d);
      const liveUpdates = liveByDate.get(d) || [];
      if (!existing && liveUpdates.length === 0) continue;

      const mergedMap = new Map();
      for (const m of existing?.matches || []) {
        mergedMap.set(m.idEvent, m);
      }
      for (const liveMatch of liveUpdates) {
        mergedMap.set(liveMatch.idEvent, liveMatch);
      }
      const merged = sortMatches(Array.from(mergedMap.values())).slice(0, MAX_MATCHES_PER_DAY);
      await storage.saveDayDoc(d, {
        date: d,
        provider: PROVIDER_API_FOOTBALL,
        schemaVersion: SCHEMA_VERSION,
        lastUpdated: nowMs,
        match_count: merged.length,
        matches: merged,
      });
      datesWritten.push({ dateUtc: d, matchCount: merged.length, liveOverlayCount: liveUpdates.length });
      logger.info?.(
        `[API-Football Radar] Live overlay updated sports_radar/${d} (${merged.length} matches, ${liveUpdates.length} live)`
      );
    }
  };

  try {
    if (targetDate) {
      await syncFullDate(targetDate);
    } else if (mode === "daily_refresh") {
      await syncFullDate(todayUtc);
      if (canMakeAnotherCall()) {
        await syncFullDate(tomorrowUtc);
      }
    } else {
      const isLateNightUtc = utcHour < 4;
      const todayDoc = await storage.getDayDoc(todayUtc);
      const yesterdayDoc = isLateNightUtc ? await storage.getDayDoc(yesterdayUtc) : null;
      const yesterdayHasActive = Boolean(
        yesterdayDoc?.matches?.some((m) => {
          const r = statusProgressionRank(m.strStatus);
          return r === 3 || r === 1;
        })
      );

      if (isLateNightUtc && yesterdayHasActive && todayDoc) {
        await overlayLiveFixtures([yesterdayUtc, todayUtc]);
      } else {
        await syncFullDate(todayUtc);
      }

      const tomorrowDoc = await storage.getDayDoc(tomorrowUtc);
      const tomorrowStale = !tomorrowDoc || nowMs - Number(tomorrowDoc.lastUpdated || 0) > TOMORROW_DOC_REFRESH_MS;
      if (tomorrowStale && canMakeAnotherCall()) {
        await syncFullDate(tomorrowUtc);
      }
    }
  } catch (err) {
    lastError = String(err?.message || err);
    if (err?.quota?.requestsRemaining !== null && err?.quota?.requestsRemaining !== undefined) {
      lastQuota.requestsRemaining = err.quota.requestsRemaining;
    }
    if (err?.quota?.requestsLimit !== null && err?.quota?.requestsLimit !== undefined) {
      lastQuota.requestsLimit = err.quota.requestsLimit;
    }
    logger.warn?.(`[API-Football Radar] Sync error: ${lastError}`);
  } finally {
    const nextGuard = {
      dateUtc: todayUtc,
      provider: PROVIDER_API_FOOTBALL,
      requestsUsedToday,
      dailyBudgetCap: dailyCap,
      minRemainingReserve: minReserve,
      rateLimitRemaining: lastQuota.requestsRemaining,
      rateLimitLimit: lastQuota.requestsLimit,
      perMinuteRemaining: lastQuota.perMinuteRemaining,
      lastUpdatedMs: nowMs,
      lastDailyRefreshMs: mode === "daily_refresh" ? nowMs : Number(guardDoc?.lastDailyRefreshMs || 0),
      lastPollMode: mode,
      activeLeagueCount: leagueCatalog.byApiFootballId.size,
      lastDatesSynced: datesWritten.map((d) => d.dateUtc),
      lastError,
    };
    await storage.saveQuotaGuard(nextGuard);
  }

  return {
    skipped: false,
    reason: lastError ? `partial_or_error: ${lastError}` : "ok",
    apiCallsMade,
    activeLeagueCount: leagueCatalog.byApiFootballId.size,
    datesWritten,
    quotaRemaining: lastQuota.requestsRemaining,
    quotaLimit: lastQuota.requestsLimit,
    requestsUsedToday,
    lastError,
  };
}

/**
 * Wraps `firebase-admin` Firestore into the storage adapter expected by `runApiFootballRadarSync`.
 */
function createAdminFirestoreStorage(db, FieldValue) {
  return {
    async getQuotaGuard() {
      const snap = await db.collection("sports_radar_meta").doc("quota_guard").get();
      return snap.exists ? snap.data() : null;
    },
    async saveQuotaGuard(data) {
      await db
        .collection("sports_radar_meta")
        .doc("quota_guard")
        .set(
          {
            ...data,
            lastUpdated: FieldValue.serverTimestamp(),
            ...(data.lastError ? {} : { lastSuccessAt: FieldValue.serverTimestamp() }),
          },
          { merge: true }
        );
    },
    async getRadarConfig() {
      const snap = await db.collection("meem_control").doc("sports_radar_config").get();
      return snap.exists ? snap.data() : null;
    },
    async getDayDoc(dateUtc) {
      const snap = await db.collection("sports_radar").doc(dateUtc).get();
      return snap.exists ? snap.data() : null;
    },
    async saveDayDoc(dateUtc, doc) {
      await db
        .collection("sports_radar")
        .doc(dateUtc)
        .set({
          ...doc,
          updated_at: FieldValue.serverTimestamp(),
        });
    },
  };
}

module.exports = {
  API_FOOTBALL_BASE_URL,
  PROVIDER_API_FOOTBALL,
  SCHEMA_VERSION,
  DEFAULT_DAILY_BUDGET_CAP,
  DEFAULT_MIN_REMAINING_RESERVE,
  ACTIVE_WINDOW_COOLDOWN_MS,
  DAILY_REFRESH_COOLDOWN_MS,
  FAMOUS_LEAGUES,
  WHITELISTED_LEAGUES,
  resolveActiveLeagueCatalog,
  getUtcDateString,
  shiftUtcDays,
  isInActiveMatchWindowUtc,
  callApiFootball,
  statusProgressionRank,
  formatApiFootballRawStatus,
  parseApiFootballGoals,
  normalizeApiFootballFixture,
  enrichMatchesWithEspnBroadcasters,
  evaluateQuotaGuard,
  runApiFootballRadarSync,
  createAdminFirestoreStorage,
};
