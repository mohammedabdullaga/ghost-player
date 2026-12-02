const { onSchedule } = require("firebase-functions/v2/scheduler");
const { defineSecret } = require("firebase-functions/params");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const THESPORTSDB_API_KEY = defineSecret("THESPORTSDB_API_KEY");

// Whitelisted major football leagues, continental tournaments, and domestic cups
const WHITELISTED_LEAGUES = [
  // Leagues & Continental
  { id: "4328", slug: "eng.1", name: "Premier League" },
  { id: "4335", slug: "esp.1", name: "La Liga" },
  { id: "4332", slug: "ita.1", name: "Serie A" },
  { id: "4331", slug: "ger.1", name: "Bundesliga" },
  { id: "4334", slug: "fra.1", name: "Ligue 1" },
  { id: "4480", slug: "uefa.champions", name: "UEFA Champions League" },
  { id: "4481", slug: "uefa.europa", name: "UEFA Europa League" },
  { id: "4804", slug: "afc.champions", name: "AFC Champions League Elite" },
  // Domestic Cups
  { id: "4482", slug: "eng.fa", name: "English FA Cup" },
  { id: "4570", slug: "eng.league_cup", name: "EFL Carabao Cup" },
  { id: "4483", slug: "esp.copa_del_rey", name: "Spanish Copa del Rey" },
  { id: "4506", slug: "ita.coppa_italia", name: "Coppa Italia" },
  { id: "4484", slug: "ger.dfb_pokal", name: "German DFB-Pokal" },
  { id: "4485", slug: "fra.coupe_de_france", name: "Coupe de France" },
  { id: "4898", slug: "ksa.kings_cup", name: "Saudi King Cup" },
];
const WHITELISTED_LEAGUE_IDS = new Set(WHITELISTED_LEAGUES.map((l) => l.id));

function getUtcDateString(date = new Date()) {
  const year = date.getUTCFullYear();
  const month = String(date.getUTCMonth() + 1).padStart(2, "0");
  const day = String(date.getUTCDate()).padStart(2, "0");
  return `${year}-${month}-${day}`;
}

function toEspnDateParam(date = new Date()) {
  return getUtcDateString(date).replace(/-/g, "");
}

async function fetchJsonWithTimeout(url, headers = {}, timeoutMs = 12000) {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, { headers, signal: controller.signal });
    if (!res.ok) {
      throw new Error(`HTTP ${res.status} for ${url}`);
    }
    return await res.json();
  } finally {
    clearTimeout(timer);
  }
}

function dedupeTvBroadcasters(items) {
  const seen = new Set();
  const channels = [];
  for (const item of items) {
    const channelName = String(item?.strChannel || "").trim();
    if (!channelName) continue;
    const country = String(item?.strCountry || "").trim();
    const key = `${channelName.toLowerCase()}|${country.toLowerCase()}`;
    if (seen.has(key)) continue;
    seen.add(key);
    channels.push({
      strChannel: channelName,
      strCountry: country,
      strLogo: String(item?.strLogo || "").trim(),
    });
  }
  return channels;
}

/**
 * Fetches exact worldwide TV broadcasters for an event using pure TheSportsDB API v2
 * (`X-API-KEY` header).
 */
async function fetchTheSportsDbTvV2(premiumKey, eventId) {
  try {
    const v2Url = `https://www.thesportsdb.com/api/v2/json/lookup/event_tv/${encodeURIComponent(eventId)}`;
    const payload = await fetchJsonWithTimeout(v2Url, {
      "X-API-KEY": premiumKey,
      Accept: "application/json",
    });
    const raw = payload?.lookup || payload?.tvevent || [];
    return dedupeTvBroadcasters(Array.isArray(raw) ? raw : []);
  } catch (err) {
    logger.warn(`v2 lookup/event_tv/${eventId} failed: ${err.message}`);
    return [];
  }
}

async function fetchTheSportsDbLiveScoresV2(premiumKey) {
  try {
    const payload = await fetchJsonWithTimeout("https://www.thesportsdb.com/api/v2/json/livescore/soccer", {
      "X-API-KEY": premiumKey,
      Accept: "application/json",
    });
    const map = new Map();
    for (const item of Array.isArray(payload?.livescore) ? payload.livescore : []) {
      if (item?.idEvent) map.set(String(item.idEvent).trim(), item);
    }
    return map;
  } catch (err) {
    logger.warn(`v2 livescore/soccer failed: ${err.message}`);
    return new Map();
  }
}

function statusProgressionRank(rawStatus) {
  const s = String(rawStatus || "").trim().toUpperCase();
  if (["FT", "AET", "PEN", "FT-PENS", "FINAL", "FULL TIME", "MATCH FINISHED"].includes(s)) return 4;
  if (["1H", "2H", "HT", "BT", "ET", "P", "LIVE", "IN PLAY", "HALF TIME", "HALFTIME"].includes(s) || s.endsWith("'")) return 3;
  if (["PST", "CANC", "ABD", "POSTPONED", "CANCELED"].includes(s)) return 2;
  return 1;
}

function pickMoreProgressedEvent(a, b) {
  const rankA = statusProgressionRank(a?.strStatus);
  const rankB = statusProgressionRank(b?.strStatus);
  if (rankA !== rankB) return rankB > rankA ? b : a;
  const aHasScore = a?.intHomeScore !== null && a?.intHomeScore !== undefined && String(a.intHomeScore).trim() !== "";
  const bHasScore = b?.intHomeScore !== null && b?.intHomeScore !== undefined && String(b.intHomeScore).trim() !== "";
  return bHasScore && !aHasScore ? b : a;
}

function normalizeSportsDbEvent(event, tvChannels, live) {
  let rawStatus = String(event.strStatus || "NS");
  let homeScore = event.intHomeScore !== null && event.intHomeScore !== undefined ? String(event.intHomeScore) : "";
  let awayScore = event.intAwayScore !== null && event.intAwayScore !== undefined ? String(event.intAwayScore) : "";

  if (live) {
    const liveStatus = String(live.strStatus || "").trim();
    const isScheduleFinished = statusProgressionRank(rawStatus) === 4;
    const isLiveFinished = statusProgressionRank(liveStatus) === 4;

    // Monotonic guard: never regress a FINISHED match back to live/not-started
    if (!isScheduleFinished || isLiveFinished) {
      const progress = String(live.strProgress || "").trim();
      if (["1H", "2H", "ET", "LIVE", "IN PLAY"].includes(liveStatus.toUpperCase()) && progress && progress !== "0") {
        rawStatus = progress.endsWith("'") ? progress : `${progress}'`;
      } else if (liveStatus) {
        rawStatus = liveStatus;
      }
      if (live.intHomeScore !== null && live.intHomeScore !== undefined && String(live.intHomeScore).trim() !== "") {
        homeScore = String(live.intHomeScore).trim();
      }
      if (live.intAwayScore !== null && live.intAwayScore !== undefined && String(live.intAwayScore).trim() !== "") {
        awayScore = String(live.intAwayScore).trim();
      }
    }
  }

  return {
    idEvent: String(event.idEvent || ""),
    idLeague: String(event.idLeague || ""),
    strLeague: String(event.strLeague || ""),
    strLeagueBadge: String(event.strLeagueBadge || ""),
    strEvent: String(event.strEvent || ""),
    strHomeTeam: String(event.strHomeTeam || ""),
    strAwayTeam: String(event.strAwayTeam || ""),
    strHomeTeamBadge: String(event.strHomeTeamBadge || ""),
    strAwayTeamBadge: String(event.strAwayTeamBadge || ""),
    strTimestamp: String(event.strTimestamp || ""),
    dateEvent: String(event.dateEvent || ""),
    strTime: String(event.strTime || ""),
    strStatus: rawStatus,
    intHomeScore: homeScore,
    intAwayScore: awayScore,
    strVenue: String(event.strVenue || ""),
    tvChannels: tvChannels || [],
  };
}

/**
 * Fetches Today + Tomorrow matches using 100% pure TheSportsDB API v2:
 * - `api/v2/json/schedule/previous/league/{id}` + `api/v2/json/schedule/next/league/{id}`
 * - `api/v2/json/livescore/soccer` overlaid for real-time goals and match minutes
 * - `api/v2/json/lookup/event_tv/{id}` for official broadcasters
 */
async function fetchTwoDaysFromTheSportsDbV2(premiumKey, todayUtc, tomorrowUtc) {
  const headers = { "X-API-KEY": premiumKey, Accept: "application/json" };
  const targetDates = new Set([todayUtc, tomorrowUtc]);
  logger.info(`Fetching pure TheSportsDB API v2 schedules + livescore for ${todayUtc}..${tomorrowUtc}`);

  const livePromise = fetchTheSportsDbLiveScoresV2(premiumKey);
  const rawEvents = [];

  for (let i = 0; i < WHITELISTED_LEAGUES.length; i += 5) {
    const batch = WHITELISTED_LEAGUES.slice(i, i + 5);
    const batchResults = await Promise.all(
      batch.flatMap((league) => [
        fetchJsonWithTimeout(
          `https://www.thesportsdb.com/api/v2/json/schedule/previous/league/${league.id}`,
          headers
        )
          .then((p) => (Array.isArray(p?.schedule) ? p.schedule : []))
          .catch((err) => {
            logger.warn(`v2 schedule/previous/league/${league.id} failed: ${err.message}`);
            return [];
          }),
        fetchJsonWithTimeout(
          `https://www.thesportsdb.com/api/v2/json/schedule/next/league/${league.id}`,
          headers
        )
          .then((p) => (Array.isArray(p?.schedule) ? p.schedule : []))
          .catch((err) => {
            logger.warn(`v2 schedule/next/league/${league.id} failed: ${err.message}`);
            return [];
          }),
      ])
    );
    rawEvents.push(...batchResults.flat());
  }

  const liveByEventId = await livePromise;
  const deduped = new Map();
  for (const ev of rawEvents) {
    if (!WHITELISTED_LEAGUE_IDS.has(String(ev?.idLeague || ""))) continue;
    const d = String(ev?.dateEvent || "").trim();
    if (!targetDates.has(d)) continue;
    const id = String(ev?.idEvent || "").trim() || `${d}_${ev?.strHomeTeam}_${ev?.strAwayTeam}`;
    const existing = deduped.get(id);
    deduped.set(id, existing ? pickMoreProgressedEvent(existing, ev) : ev);
  }

  const filteredEvents = Array.from(deduped.values());
  logger.info(`TheSportsDB pure v2: ${filteredEvents.length} whitelisted 2-day matches, ${liveByEventId.size} v2 live scores`);

  const byDate = { [todayUtc]: [], [tomorrowUtc]: [] };
  const batchSize = 4;
  for (let i = 0; i < filteredEvents.length; i += batchSize) {
    const batch = filteredEvents.slice(i, i + batchSize);
    const batchResults = await Promise.all(
      batch.map(async (ev) => {
        const tvChannels = await fetchTheSportsDbTvV2(premiumKey, ev.idEvent);
        return normalizeSportsDbEvent(ev, tvChannels, liveByEventId.get(String(ev.idEvent || "").trim()));
      })
    );
    for (const match of batchResults) {
      if (byDate[match.dateEvent]) {
        byDate[match.dateEvent].push(match);
      }
    }
    if (i + batchSize < filteredEvents.length) {
      await new Promise((resolve) => setTimeout(resolve, 250));
    }
  }

  for (const d of [todayUtc, tomorrowUtc]) {
    byDate[d].sort((a, b) => (a.strTimestamp || "").localeCompare(b.strTimestamp || ""));
  }
  return byDate;
}

// ---- ESPN Public Scoreboard Fallback (when THESPORTSDB_API_KEY is not set) ----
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

function normalizeEspnEvent(event, league) {
  const comp = Array.isArray(event?.competitions) ? event.competitions[0] : null;
  if (!comp) return null;
  const competitors = Array.isArray(comp.competitors) ? comp.competitors : [];
  const home = competitors.find((c) => c?.homeAway === "home");
  const away = competitors.find((c) => c?.homeAway === "away");
  const homeName = String(home?.team?.displayName || "").trim();
  const awayName = String(away?.team?.displayName || "").trim();
  if (!homeName || !awayName) return null;

  const effStatus = comp.status || event.status || {};
  const state = String(effStatus?.type?.state || "").toLowerCase();
  const typeName = String(effStatus?.type?.name || "").toUpperCase();
  let strStatus = "NS";
  if (state === "in") {
    strStatus = typeName.includes("HALFTIME") ? "HT" : String(effStatus.displayClock || "LIVE").trim();
  } else if (state === "post") {
    strStatus = String(effStatus?.type?.shortDetail || "FT").trim() || "FT";
  } else if (typeName.includes("POSTPONED") || typeName.includes("CANCELED")) {
    strStatus = "PST";
  }

  const hasStarted = state === "in" || state === "post";
  const isoTimestamp = String(comp.date || event.date || "").trim();
  const dateEvent = isoTimestamp.length >= 10 ? isoTimestamp.slice(0, 10) : "";
  let strTime = isoTimestamp.includes("T") ? isoTimestamp.split("T")[1].replace("Z", "") : "";
  if (strTime.length === 5) strTime = `${strTime}:00`;

  return {
    idEvent: `espn_${event.id || ""}`,
    idLeague: league.id,
    strLeague: league.name,
    strEvent: `${homeName} vs ${awayName}`,
    strHomeTeam: homeName,
    strAwayTeam: awayName,
    strHomeTeamBadge: String(home?.team?.logo || "").trim(),
    strAwayTeamBadge: String(away?.team?.logo || "").trim(),
    strTimestamp: isoTimestamp,
    dateEvent,
    strTime,
    strStatus,
    intHomeScore: hasStarted && home?.score !== undefined ? String(home.score) : "",
    intAwayScore: hasStarted && away?.score !== undefined ? String(away.score) : "",
    strVenue: String(comp?.venue?.fullName || "").trim(),
    tvChannels: extractEspnBroadcasters(comp),
  };
}

async function fetchEspnMatchesForDates(datesParam) {
  const results = await Promise.all(
    WHITELISTED_LEAGUES.map(async (league) => {
      const url = `https://site.api.espn.com/apis/site/v2/sports/soccer/${league.slug}/scoreboard?dates=${datesParam}`;
      try {
        const payload = await fetchJsonWithTimeout(url);
        const events = Array.isArray(payload?.events) ? payload.events : [];
        return events.map((ev) => normalizeEspnEvent(ev, league)).filter(Boolean);
      } catch (err) {
        logger.warn(`ESPN fetch failed for ${league.slug} (${datesParam}): ${err.message}`);
        return [];
      }
    })
  );
  const deduped = new Map();
  for (const m of results.flat()) deduped.set(m.idEvent, m);
  return Array.from(deduped.values()).sort((a, b) => (a.strTimestamp || "").localeCompare(b.strTimestamp || ""));
}

async function writeDayToFirestore(dateUtc, matches, provider) {
  await db.collection("sports_radar").doc(dateUtc).set({
    date: dateUtc,
    provider,
    updated_at: admin.firestore.FieldValue.serverTimestamp(),
    match_count: matches.length,
    matches,
  });

  logger.info(`Wrote ${matches.length} matches (${provider}) to sports_radar/${dateUtc}`);
}

/**
 * Scheduled every 5 minutes during live match hours (13:00 GMT -> 04:00 GMT)
 * to keep sports_radar/{todayUtc} and sports_radar/{tomorrowUtc} fresh in Firestore
 * across all 15 major leagues, continental tournaments, and domestic cups.
 * Uses 100% pure TheSportsDB API v2 (`X-API-KEY` header) when `THESPORTSDB_API_KEY` secret is configured;
 * otherwise falls back to ESPN's free public scoreboard API.
 */
exports.syncSportsRadar = onSchedule(
  {
    schedule: "*/5 0-3,13-23 * * *",
    timeZone: "UTC",
    region: "me-central1",
    timeoutSeconds: 240,
    memory: "256MiB",
    secrets: [THESPORTSDB_API_KEY],
  },
  async () => {
    const today = new Date();
    const tomorrow = new Date(today.getTime() + 24 * 60 * 60 * 1000);
    const todayUtc = getUtcDateString(today);
    const tomorrowUtc = getUtcDateString(tomorrow);
    const premiumKey = (THESPORTSDB_API_KEY.value() || process.env.THESPORTSDB_API_KEY || "").trim();

    if (premiumKey && premiumKey !== "123") {
      try {
        const byDate = await fetchTwoDaysFromTheSportsDbV2(premiumKey, todayUtc, tomorrowUtc);
        const total = (byDate[todayUtc]?.length || 0) + (byDate[tomorrowUtc]?.length || 0);
        if (total > 0) {
          await writeDayToFirestore(todayUtc, byDate[todayUtc] || [], "thesportsdb_v2");
          await writeDayToFirestore(tomorrowUtc, byDate[tomorrowUtc] || [], "thesportsdb_v2");
          return;
        }
      } catch (err) {
        logger.warn(`TheSportsDB pure v2 failed, falling back to ESPN: ${err.message}`);
      }
    }

    const [todayEspn, tomorrowEspn] = await Promise.all([
      fetchEspnMatchesForDates(toEspnDateParam(today)),
      fetchEspnMatchesForDates(toEspnDateParam(tomorrow)),
    ]);
    await writeDayToFirestore(todayUtc, todayEspn, "espn");
    await writeDayToFirestore(tomorrowUtc, tomorrowEspn, "espn");
  }
);
