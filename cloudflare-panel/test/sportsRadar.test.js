import test from "node:test";
import assert from "node:assert/strict";
import { handleRequest, handleScheduled } from "../src/worker.js";
import {
  hasLiveOrImminentMatches,
  normalizeFixturesForDate,
  syncSportsRadarWindow,
} from "../src/sportsRadar.js";

function createSportsRadarFakeD1() {
  const cache = new Map();
  const meta = new Map();

  return {
    cache,
    meta,
    prepare(sql) {
      const normalized = sql.replace(/\s+/g, " ").trim();
      return {
        args: [],
        bind(...args) {
          this.args = args;
          return this;
        },
        async first() {
          if (normalized.startsWith("SELECT payload_json, updated_at FROM sports_radar_meta WHERE meta_key = ?")) {
            return meta.get(this.args[0]) || null;
          }
          if (normalized.startsWith("SELECT date_key, payload_json, updated_at FROM sports_radar_cache WHERE date_key = ?")) {
            return cache.get(this.args[0]) || null;
          }
          return null;
        },
        async all() {
          if (normalized.includes("FROM sports_radar_cache WHERE date_key IN")) {
            const results = this.args
              .map((k) => cache.get(k))
              .filter(Boolean)
              .sort((a, b) => a.date_key.localeCompare(b.date_key));
            return { results };
          }
          return { results: [] };
        },
        async run() {
          if (normalized.startsWith("INSERT INTO sports_radar_meta")) {
            const [meta_key, payload_json, updated_at] = this.args;
            meta.set(meta_key, { meta_key, payload_json, updated_at });
            return { success: true };
          }
          if (normalized.startsWith("INSERT INTO sports_radar_cache")) {
            const [date_key, payload_json, updated_at] = this.args;
            cache.set(date_key, { date_key, payload_json, updated_at });
            return { success: true };
          }
          return { success: true };
        },
      };
    },
  };
}

function makeFixture({
  id,
  leagueId,
  leagueName,
  home,
  away,
  isoDate,
  statusShort = "NS",
  elapsed = null,
  homeGoals = null,
  awayGoals = null,
}) {
  return {
    fixture: {
      id,
      date: isoDate,
      venue: { name: "Test Stadium" },
      status: { short: statusShort, elapsed, extra: null },
    },
    league: {
      id: leagueId,
      name: leagueName,
      logo: `https://media.api-sports.io/football/leagues/${leagueId}.png`,
      round: "Quarter-finals",
    },
    teams: {
      home: { name: home, logo: "https://media.api-sports.io/football/teams/1.png" },
      away: { name: away, logo: "https://media.api-sports.io/football/teams/2.png" },
    },
    goals: { home: homeGoals, away: awayGoals },
  };
}

test("normalizeFixturesForDate keeps famous leagues & cups and drops unknown minor leagues", () => {
  const fixtures = [
    makeFixture({
      id: 1001,
      leagueId: 45, // English FA Cup
      leagueName: "FA Cup",
      home: "Arsenal",
      away: "Chelsea",
      isoDate: "2026-04-10T18:00:00+03:00",
      statusShort: "1H",
      elapsed: 34,
      homeGoals: 1,
      awayGoals: 0,
    }),
    makeFixture({
      id: 1002,
      leagueId: 99999, // Unknown minor league -> dropped
      leagueName: "Local Amateur Cup",
      home: "Club A",
      away: "Club B",
      isoDate: "2026-04-10T18:00:00+03:00",
    }),
    makeFixture({
      id: 1003,
      leagueId: 2, // UEFA Champions League
      leagueName: "Champions League",
      home: "Real Madrid",
      away: "Bayern Munich",
      isoDate: "2026-04-10T22:00:00+03:00",
    }),
  ];

  const normalized = normalizeFixturesForDate(fixtures, "2026-04-10");
  assert.equal(normalized.length, 2);
  // Live FA Cup match sorts before NS Champions League match
  assert.equal(normalized[0].idEvent, "af_1001");
  assert.equal(normalized[0].isCup, true);
  assert.equal(normalized[0].strStatus, "34'");
  assert.equal(normalized[0].intHomeScore, "1");
  assert.ok(normalized[0].tvChannels.some((c) => c.strChannel === "beIN Sports"));

  assert.equal(normalized[1].idEvent, "af_1003");
  assert.equal(normalized[1].idLeague, "4480");
});

test("Cron poller seeds 2-day window, skips when idle, and enforces 100 req/day reserve guard", async () => {
  const db = createSportsRadarFakeD1();
  const env = {
    DB: db,
    API_FOOTBALL_KEY: "test-secret-football-key",
    SPORTS_RADAR_TIMEZONE: "Asia/Bahrain",
    SPORTS_RADAR_DAILY_BUDGET: "85",
    SPORTS_RADAR_RESERVE: "15",
  };

  let fetchCalls = 0;
  let mockRemaining = 98;
  const baseNowMs = Date.parse("2026-04-10T10:00:00Z"); // 13:00 Asia/Bahrain

  const fakeFetch = async (url, init) => {
    fetchCalls++;
    assert.equal(init.method, "GET");
    assert.equal(init.headers["x-apisports-key"], "test-secret-football-key");
    const parsedUrl = new URL(url);
    const dateParam = parsedUrl.searchParams.get("date");
    const list =
      dateParam === "2026-04-10"
        ? [
            makeFixture({
              id: 5001,
              leagueId: 39,
              leagueName: "Premier League",
              home: "Liverpool",
              away: "Manchester City",
              isoDate: "2026-04-10T21:00:00+03:00", // 8 hours later -> NOT imminent yet
              statusShort: "NS",
            }),
          ]
        : [
            makeFixture({
              id: 5002,
              leagueId: 140,
              leagueName: "La Liga",
              home: "Barcelona",
              away: "Atletico Madrid",
              isoDate: "2026-04-11T22:00:00+03:00",
              statusShort: "NS",
            }),
          ];
    return new Response(JSON.stringify({ response: list }), {
      status: 200,
      headers: {
        "Content-Type": "application/json",
        "x-ratelimit-requests-remaining": String(mockRemaining--),
        "x-ratelimit-requests-limit": "100",
      },
    });
  };

  // 1. Cold start Cron tick: seeds today + tomorrow (2 requests)
  const firstRun = await handleScheduled({ scheduledTime: baseNowMs }, env, null, fakeFetch);
  assert.equal(firstRun.ok, true);
  assert.equal(firstRun.requestsMade, 2);
  assert.equal(fetchCalls, 2);

  // 2. 15 minutes later, match is still 7h45m away -> SKIP completely (0 external calls!)
  const idleRun = await handleScheduled({ scheduledTime: baseNowMs + 15 * 60 * 1000 }, env, null, fakeFetch);
  assert.equal(idleRun.skipped, true);
  assert.equal(idleRun.reason, "no_live_or_imminent_matches");
  assert.equal(fetchCalls, 2);

  // 3. 10 minutes before kickoff (17:50 UTC = 20:50 Bahrain) -> imminent! Polls today (1 request)
  const imminentMs = Date.parse("2026-04-10T17:50:00Z");
  assert.equal(hasLiveOrImminentMatches(JSON.parse(db.cache.get("2026-04-10").payload_json).matches, imminentMs), true);
  const imminentRun = await syncSportsRadarWindow(env, { nowMs: imminentMs, fetchImpl: fakeFetch });
  assert.equal(imminentRun.requestsMade, 1);
  assert.equal(fetchCalls, 3);

  // 4. Public GET /api/v1/sports-radar serves cached 2-day window with Cache-Control and ZERO external calls
  const apiRes = await handleRequest(
    new Request("https://meem-control-panel.workers.dev/api/v1/sports-radar?date=2026-04-10"),
    env,
    null,
    fakeFetch
  );
  assert.equal(apiRes.status, 200);
  assert.ok(apiRes.headers.get("Cache-Control").includes("max-age=120"));
  const body = await apiRes.json();
  assert.equal(body.match_count, 2);
  assert.deepEqual(body.dates, ["2026-04-10", "2026-04-11"]);
  assert.equal(fetchCalls, 3); // Zero external calls on client reads!

  // 5. Low remaining quota (<= 15 reserve) stops external calls immediately
  mockRemaining = 14;
  await syncSportsRadarWindow(env, { nowMs: imminentMs + 15 * 60 * 1000, fetchImpl: fakeFetch });
  const beforeBlocked = fetchCalls;
  const blocked = await syncSportsRadarWindow(env, { nowMs: imminentMs + 30 * 60 * 1000, force: true, fetchImpl: fakeFetch });
  assert.equal(blocked.requestsMade, 0);
  assert.equal(fetchCalls, beforeBlocked);
});
