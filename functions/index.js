"use strict";

const { onSchedule } = require("firebase-functions/v2/scheduler");
const { defineSecret } = require("firebase-functions/params");
const { logger } = require("firebase-functions");
const admin = require("firebase-admin");
const {
  runApiFootballRadarSync,
  createAdminFirestoreStorage,
} = require("./apiFootballRadar");

admin.initializeApp();
const db = admin.firestore();
const storage = createAdminFirestoreStorage(db, admin.firestore.FieldValue);

// Stored securely in Google Cloud Secret Manager on `meem-tv-control` (never in Android APK):
//   npx firebase-tools@latest --account safarestore@gmail.com --project meem-tv-control functions:secrets:set API_FOOTBALL_KEY
const API_FOOTBALL_KEY = defineSecret("API_FOOTBALL_KEY");

/**
 * Active-window Sports Radar poller (API-Football v3 -> Firestore `sports_radar/{date}`).
 *
 * Runs every 15 minutes ONLY during active match windows (13:00–04:00 GMT = 60 ticks/day).
 * Uses 1 batched call per tick (`fixtures?date=YYYY-MM-DD` or `fixtures?live=all`), guarded by
 * `sports_radar_meta/quota_guard` so daily usage stays <= 85 requests/day (100/day Free cap).
 */
exports.syncSportsRadarApiFootball = onSchedule(
  {
    schedule: "*/15 0-3,13-23 * * *",
    timeZone: "UTC",
    region: "me-central1",
    timeoutSeconds: 120,
    memory: "256MiB",
    secrets: [API_FOOTBALL_KEY],
  },
  async () => {
    const apiKey = (API_FOOTBALL_KEY.value() || process.env.API_FOOTBALL_KEY || "").trim();
    const summary = await runApiFootballRadarSync({
      storage,
      apiKey,
      mode: "active_window",
      logger,
    });
    logger.info("syncSportsRadarApiFootball completed", summary);
  }
);

/**
 * Light daily fixture refresh (04:15 UTC + 12:15 UTC = 2 ticks/day, 4 requests/day total)
 * to lock in final overnight results and pre-seed today's + tomorrow's fixtures before
 * the 13:00 UTC active match window starts.
 */
exports.refreshSportsRadarDailyApiFootball = onSchedule(
  {
    schedule: "15 4,12 * * *",
    timeZone: "UTC",
    region: "me-central1",
    timeoutSeconds: 120,
    memory: "256MiB",
    secrets: [API_FOOTBALL_KEY],
  },
  async () => {
    const apiKey = (API_FOOTBALL_KEY.value() || process.env.API_FOOTBALL_KEY || "").trim();
    const summary = await runApiFootballRadarSync({
      storage,
      apiKey,
      mode: "daily_refresh",
      logger,
    });
    logger.info("refreshSportsRadarDailyApiFootball completed", summary);
  }
);
