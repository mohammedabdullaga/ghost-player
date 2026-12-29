"use strict";

const test = require("node:test");
const assert = require("node:assert/strict");
const {
  FAMOUS_LEAGUES,
  WHITELISTED_LEAGUES,
  resolveActiveLeagueCatalog,
  callApiFootball,
  formatApiFootballRawStatus,
  normalizeApiFootballFixture,
  evaluateQuotaGuard,
  runApiFootballRadarSync,
} = require("./apiFootballRadar");

function makeFixture({
  id = 9001,
  leagueId = 39,
  leagueName = "Premier League",
  date = "2026-12-23T19:45:00+00:00",
  statusShort = "2H",
  statusLong = "Second Half",
  elapsed = 67,
  extra = null,
  homeName = "Arsenal",
  awayName = "Chelsea",
  homeGoals = 2,
  awayGoals = 1,
  events = [],
} = {}) {
  return {
    fixture: {
      id,
      date,
      venue: { name: "Emirates Stadium", city: "London" },
      status: { short: statusShort, long: statusLong, elapsed, extra },
    },
    league: {
      id: leagueId,
      name: leagueName,
      logo: `https://media.api-sports.io/football/leagues/${leagueId}.png`,
      round: "Regular Season - 18",
    },
    teams: {
      home: { id: 42, name: homeName, logo: "https://media.api-sports.io/football/teams/42.png" },
      away: { id: 49, name: awayName, logo: "https://media.api-sports.io/football/teams/49.png" },
    },
    goals: { home: homeGoals, away: awayGoals },
    score: { halftime: { home: 1, away: 0 }, fulltime: { home: homeGoals, away: awayGoals } },
    events,
  };
}

test("famous leagues catalog includes core 15 plus major international, regional, and super cup competitions", () => {
  assert.equal(WHITELISTED_LEAGUES.length, 15);
  assert.ok(FAMOUS_LEAGUES.length >= 40);
  const catalog = resolveActiveLeagueCatalog();
  assert.equal(catalog.byApiFootballId.get(1)?.name, "FIFA World Cup");
  assert.equal(catalog.byApiFootballId.get(307)?.name, "Saudi Pro League");
  assert.equal(catalog.byApiFootballId.get(848)?.name, "Conference League");
  assert.equal(catalog.byApiFootballId.get(6)?.name, "Africa Cup of Nations");
  assert.equal(catalog.byApiFootballId.get(39)?.id, "4328");
});

test("resolveActiveLeagueCatalog supports remote extraLeagueIds, customLeagues, and disabledLeagueIds", () => {
  const catalog = resolveActiveLeagueCatalog({
    useDefaultFamousLeagues: true,
    disabledLeagueIds: [253], // disable MLS
    extraLeagueIds: [206], // Türkiye Kupası (auto-uses API-Football name)
    customLeagues: [
      { apiFootballId: 179, name: "Scottish Premiership", nameAr: "الدوري الإسكتلندي", priority: 35, isCup: false },
    ],
  });

  assert.equal(catalog.byApiFootballId.has(253), false);
  assert.equal(catalog.byApiFootballId.has(206), true);
  assert.equal(catalog.byApiFootballId.get(179)?.nameAr, "الدوري الإسكتلندي");

  const dynamicTurkishCup = normalizeApiFootballFixture(
    makeFixture({ id: 777, leagueId: 206, leagueName: "Türkiye Kupası" }),
    null,
    catalog
  );
  assert.equal(dynamicTurkishCup.idLeague, "af_league_206");
  assert.equal(dynamicTurkishCup.strLeague, "Türkiye Kupası");
  assert.equal(dynamicTurkishCup.leagueNameAr, "Türkiye Kupası");
  assert.equal(dynamicTurkishCup.leaguePriority, 90);

  const customScottish = normalizeApiFootballFixture(
    makeFixture({ id: 778, leagueId: 179, leagueName: "Premiership" }),
    null,
    catalog
  );
  assert.equal(customScottish.idLeague, "af_league_179");
  assert.equal(customScottish.strLeague, "Scottish Premiership");
  assert.equal(customScottish.leagueNameAr, "الدوري الإسكتلندي");
  assert.equal(customScottish.leaguePriority, 35);
});

test("callApiFootball sends strict GET with ONLY x-apisports-key header and parses quota headers", async () => {
  let capturedUrl = "";
  let capturedInit = null;
  const mockFetch = async (url, init) => {
    capturedUrl = url;
    capturedInit = init;
    return {
      ok: true,
      status: 200,
      headers: new Headers({
        "x-ratelimit-requests-limit": "100",
        "x-ratelimit-requests-remaining": "88",
        "x-ratelimit-limit": "10",
        "x-ratelimit-remaining": "9",
      }),
      json: async () => ({ results: 1, errors: [], response: [makeFixture()] }),
    };
  };

  const res = await callApiFootball("/fixtures?date=2026-12-23", "test-secret-key", mockFetch);
  assert.equal(capturedUrl, "https://v3.football.api-sports.io/fixtures?date=2026-12-23");
  assert.equal(capturedInit.method, "GET");
  assert.deepEqual(Object.keys(capturedInit.headers), ["x-apisports-key"]);
  assert.equal(capturedInit.headers["x-apisports-key"], "test-secret-key");
  assert.equal(res.quota.requestsRemaining, 88);
  assert.equal(res.quota.requestsLimit, 100);
  assert.equal(res.response.length, 1);
});

test("formatApiFootballRawStatus formats elapsed, stoppage time, HT, FT, and NS accurately", () => {
  assert.equal(formatApiFootballRawStatus({ short: "2H", elapsed: 74, extra: null }), "74'");
  assert.equal(formatApiFootballRawStatus({ short: "1H", elapsed: 45, extra: 3 }), "45+3'");
  assert.equal(formatApiFootballRawStatus({ short: "HT", elapsed: 45, extra: null }), "HT");
  assert.equal(formatApiFootballRawStatus({ short: "FT", elapsed: 90, extra: null }), "FT");
  assert.equal(formatApiFootballRawStatus({ short: "AET", elapsed: 120, extra: null }), "AET");
  assert.equal(formatApiFootballRawStatus({ short: "PEN", elapsed: 120, extra: null }), "PEN");
  assert.equal(formatApiFootballRawStatus({ short: "NS", elapsed: null, extra: null }), "NS");
  assert.equal(formatApiFootballRawStatus({ short: "PST", elapsed: null, extra: null }), "PST");
});

test("normalizeApiFootballFixture maps whitelisted leagues, goals, and enforces monotonic FT guard", () => {
  const nonWhitelisted = normalizeApiFootballFixture(makeFixture({ leagueId: 9999 }));
  assert.equal(nonWhitelisted, null);

  const liveFixture = makeFixture({
    id: 12345,
    leagueId: 39,
    statusShort: "2H",
    elapsed: 67,
    events: [
      { type: "Card", detail: "Yellow Card", time: { elapsed: 20 }, team: { id: 42 }, player: { name: "Rice" } },
      { type: "Goal", detail: "Normal Goal", time: { elapsed: 12 }, team: { id: 42 }, player: { name: "Saka" }, assist: { name: "Odegaard" } },
      { type: "Goal", detail: "Penalty", time: { elapsed: 45, extra: 2 }, team: { id: 49 }, player: { name: "Palmer" }, assist: { name: null } },
      { type: "Goal", detail: "Missed Penalty", time: { elapsed: 55 }, team: { id: 42 }, player: { name: "Havertz" } },
    ],
  });
  const normalized = normalizeApiFootballFixture(liveFixture);
  assert.equal(normalized.idEvent, "af_12345");
  assert.equal(normalized.idLeague, "4328");
  assert.equal(normalized.apiFootballLeagueId, 39);
  assert.equal(normalized.strStatus, "67'");
  assert.equal(normalized.intHomeScore, "2");
  assert.equal(normalized.intAwayScore, "1");
  assert.equal(normalized.goals.length, 2);
  assert.equal(normalized.goals[0].playerName, "Saka");
  assert.equal(normalized.goals[0].isHome, true);
  assert.equal(normalized.goals[1].minute, "45+2");
  assert.equal(normalized.goals[1].isHome, false);

  // Monotonic guard: FT existing match must never regress to 1H
  const existingFinished = {
    ...normalized,
    strStatus: "FT",
    intHomeScore: "3",
    intAwayScore: "1",
    tvChannels: [{ strChannel: "beIN Sports 1", strCountry: "QA", strLogo: "" }],
  };
  const staleOverlay = normalizeApiFootballFixture(
    makeFixture({ id: 12345, statusShort: "1H", elapsed: 15, homeGoals: 0, awayGoals: 0 }),
    existingFinished
  );
  assert.equal(staleOverlay.strStatus, "FT");
  assert.equal(staleOverlay.intHomeScore, "3");
  assert.equal(staleOverlay.tvChannels.length, 1);
  assert.equal(staleOverlay.goals.length, 2);
});

test("evaluateQuotaGuard stops calls when remaining quota is low, daily cap hit, or cooldown active", () => {
  const nowMs = Date.parse("2026-12-23T18:00:00Z");

  // Low remaining header stops calls
  const lowRem = evaluateQuotaGuard(
    { dateUtc: "2026-12-23", requestsUsedToday: 40, rateLimitRemaining: 15, lastUpdatedMs: nowMs - 20 * 60 * 1000 },
    { todayUtc: "2026-12-23", nowMs, mode: "active_window" }
  );
  assert.equal(lowRem.allowed, false);
  assert.match(lowRem.reason, /rate_limit_low/);

  // Daily cap stops calls
  const capHit = evaluateQuotaGuard(
    { dateUtc: "2026-12-23", requestsUsedToday: 85, rateLimitRemaining: 20, lastUpdatedMs: nowMs - 20 * 60 * 1000 },
    { todayUtc: "2026-12-23", nowMs, mode: "active_window" }
  );
  assert.equal(capHit.allowed, false);
  assert.match(capHit.reason, /daily_budget_cap_reached/);

  // Active cooldown blocks duplicate trigger within 12 minutes
  const cooldown = evaluateQuotaGuard(
    { dateUtc: "2026-12-23", requestsUsedToday: 10, rateLimitRemaining: 90, lastUpdatedMs: nowMs - 5 * 60 * 1000 },
    { todayUtc: "2026-12-23", nowMs, mode: "active_window" }
  );
  assert.equal(cooldown.allowed, false);
  assert.match(cooldown.reason, /active_cooldown/);

  // New UTC day resets counters even if yesterday hit cap
  const nextDay = evaluateQuotaGuard(
    { dateUtc: "2026-12-22", requestsUsedToday: 85, rateLimitRemaining: 10, lastUpdatedMs: nowMs - 20 * 60 * 1000 },
    { todayUtc: "2026-12-23", nowMs, mode: "active_window" }
  );
  assert.equal(nextDay.allowed, true);
  assert.equal(nextDay.usedToday, 0);
});

test("runApiFootballRadarSync batches date queries, updates quota_guard, and respects cooldown", async () => {
  const store = new Map();
  const storage = {
    async getQuotaGuard() { return store.get("quota_guard") || null; },
    async saveQuotaGuard(doc) { store.set("quota_guard", doc); },
    async getDayDoc(dateUtc) { return store.get(`day:${dateUtc}`) || null; },
    async saveDayDoc(dateUtc, doc) { store.set(`day:${dateUtc}`, doc); },
  };

  let remaining = 95;
  const calledUrls = [];
  const mockFetch = async (url) => {
    calledUrls.push(url);
    remaining -= 1;
    const isTomorrow = url.includes("2026-12-24");
    return {
      ok: true,
      status: 200,
      headers: new Headers({
        "x-ratelimit-requests-limit": "100",
        "x-ratelimit-requests-remaining": String(remaining),
      }),
      json: async () => ({
        results: 1,
        errors: [],
        response: [
          makeFixture({
            id: isTomorrow ? 2002 : 2001,
            leagueId: 140,
            leagueName: "La Liga",
            date: isTomorrow ? "2026-12-24T20:00:00+00:00" : "2026-12-23T19:00:00+00:00",
            homeName: "Real Madrid",
            awayName: "Barcelona",
            statusShort: isTomorrow ? "NS" : "1H",
            elapsed: isTomorrow ? null : 33,
          }),
        ],
      }),
    };
  };

  const now = new Date("2026-12-23T19:33:00Z");
  const first = await runApiFootballRadarSync({
    storage,
    apiKey: "dummy-key",
    mode: "active_window",
    now,
    enrichBroadcasters: false,
    fetchImpl: mockFetch,
    logger: { info() {}, warn() {} },
  });

  assert.equal(first.skipped, false);
  assert.equal(first.apiCallsMade, 2); // today + initial tomorrow seed
  assert.equal(first.quotaRemaining, 93);
  assert.equal(store.get("day:2026-12-23").matches[0].idLeague, "4335");
  assert.equal(store.get("day:2026-12-24").matches[0].idEvent, "af_2002");

  // Immediate retry 2 minutes later MUST be skipped by cooldown guard (0 API calls)
  const retry = await runApiFootballRadarSync({
    storage,
    apiKey: "dummy-key",
    mode: "active_window",
    now: new Date(now.getTime() + 2 * 60 * 1000),
    enrichBroadcasters: false,
    fetchImpl: mockFetch,
    logger: { info() {}, warn() {} },
  });
  assert.equal(retry.skipped, true);
  assert.equal(retry.apiCallsMade, 0);
  assert.equal(calledUrls.length, 2);

  // Next scheduled tick 15 minutes later uses ONLY 1 call (tomorrow is still fresh < 6h)
  const nextTick = await runApiFootballRadarSync({
    storage,
    apiKey: "dummy-key",
    mode: "active_window",
    now: new Date(now.getTime() + 15 * 60 * 1000),
    enrichBroadcasters: false,
    fetchImpl: mockFetch,
    logger: { info() {}, warn() {} },
  });
  assert.equal(nextTick.skipped, false);
  assert.equal(nextTick.apiCallsMade, 1);
  assert.equal(calledUrls.length, 3);
});

test("manual targetDate seeding keeps quota_guard keyed by real UTC day (counter never resets)", async () => {
  const store = new Map();
  const storage = {
    async getQuotaGuard() { return store.get("quota_guard") || null; },
    async saveQuotaGuard(doc) { store.set("quota_guard", doc); },
    async getDayDoc(dateUtc) { return store.get(`day:${dateUtc}`) || null; },
    async saveDayDoc(dateUtc, doc) { store.set(`day:${dateUtc}`, doc); },
  };
  const mockFetch = async () => ({
    ok: true,
    status: 200,
    headers: new Headers({
      "x-ratelimit-requests-limit": "100",
      "x-ratelimit-requests-remaining": "90",
    }),
    json: async () => ({ results: 0, errors: [], response: [] }),
  });
  const now = new Date("2026-12-23T08:00:00Z");
  const common = {
    storage,
    apiKey: "dummy-key",
    mode: "daily_refresh",
    force: true,
    enrichBroadcasters: false,
    fetchImpl: mockFetch,
    logger: { info() {}, warn() {} },
  };

  await runApiFootballRadarSync({ ...common, now, targetDate: "2026-12-23" });
  const second = await runApiFootballRadarSync({
    ...common,
    now: new Date(now.getTime() + 60 * 1000),
    targetDate: "2026-12-24",
  });

  assert.equal(second.requestsUsedToday, 2);
  assert.equal(store.get("quota_guard").dateUtc, "2026-12-23");
});
