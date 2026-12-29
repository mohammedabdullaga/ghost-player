#!/usr/bin/env node
"use strict";

/**
 * Lightweight Cron / CLI Fallback Poller for Sports Radar (API-Football v3 -> Firestore)
 *
 * Use this if `meem-tv-control` is still on the Firebase Spark (free) plan where
 * Cloud Functions v2 scheduled triggers cannot deploy yet (e.g., run via GitHub Actions,
 * Linux cron, or Windows Task Scheduler every 15 min during 13:00-04:00 GMT).
 *
 * Writes the EXACT same Firestore schema (`sports_radar/{YYYY-MM-DD}` and
 * `sports_radar_meta/quota_guard`) as `functions/index.js`.
 *
 * Authentication options (in order):
 *  1. `GOOGLE_APPLICATION_CREDENTIALS=/path/to/service-account.json` (uses firebase-admin if installed)
 *  2. `FIRESTORE_ACCESS_TOKEN=<google oauth2 token>` (zero external deps, uses Firestore REST API)
 *  3. Local Firebase CLI OAuth token from `~/.config/configstore/firebase-tools.json` for `safarestore@gmail.com`
 *
 * Environment variables:
 *  - `API_FOOTBALL_KEY`        (required) Your API-Football v3 key (x-apisports-key)
 *  - `FIREBASE_PROJECT_ID`     (optional, default: "meem-tv-control")
 *  - `FIREBASE_ACCOUNT_EMAIL`  (optional, default: "safarestore@gmail.com")
 *
 * Usage:
 *   set API_FOOTBALL_KEY=your_key_here
 *   node scripts/sync-sports-radar-apifootball.js --mode=active_window
 *   node scripts/sync-sports-radar-apifootball.js --mode=daily_refresh
 *   node scripts/sync-sports-radar-apifootball.js --date=2026-12-23 --force
 *   node scripts/sync-sports-radar-apifootball.js --dry-run
 */

const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const {
  runApiFootballRadarSync,
  createAdminFirestoreStorage,
} = require("../functions/apiFootballRadar");

function parseArgs(argv) {
  const args = {
    mode: "active_window",
    date: null,
    force: false,
    dryRun: false,
    projectId: process.env.FIREBASE_PROJECT_ID || "meem-tv-control",
    accountEmail: process.env.FIREBASE_ACCOUNT_EMAIL || "safarestore@gmail.com",
    noBroadcasters: false,
  };
  for (const raw of argv) {
    if (raw.startsWith("--mode=")) args.mode = raw.slice("--mode=".length);
    else if (raw.startsWith("--date=")) args.date = raw.slice("--date=".length);
    else if (raw.startsWith("--project=")) args.projectId = raw.slice("--project=".length);
    else if (raw.startsWith("--account=")) args.accountEmail = raw.slice("--account=".length);
    else if (raw === "--force") args.force = true;
    else if (raw === "--dry-run") args.dryRun = true;
    else if (raw === "--no-broadcasters") args.noBroadcasters = true;
  }
  return args;
}

// ---- Minimal Firestore REST Value Encoders/Decoders (zero npm deps needed) ----
function toFirestoreValue(val) {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === "boolean") return { booleanValue: val };
  if (typeof val === "number") {
    return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  }
  if (typeof val === "string") return { stringValue: val };
  if (val instanceof Date) return { timestampValue: val.toISOString() };
  if (Array.isArray(val)) {
    return { arrayValue: { values: val.map((v) => toFirestoreValue(v)) } };
  }
  if (typeof val === "object") {
    const fields = {};
    for (const [k, v] of Object.entries(val)) {
      if (v !== undefined) fields[k] = toFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

function fromFirestoreValue(val) {
  if (!val || typeof val !== "object") return null;
  if ("nullValue" in val) return null;
  if ("booleanValue" in val) return Boolean(val.booleanValue);
  if ("integerValue" in val) return Number.parseInt(val.integerValue, 10);
  if ("doubleValue" in val) return Number(val.doubleValue);
  if ("stringValue" in val) return val.stringValue;
  if ("timestampValue" in val) return val.timestampValue;
  if ("arrayValue" in val) {
    return (val.arrayValue?.values || []).map((v) => fromFirestoreValue(v));
  }
  if ("mapValue" in val) {
    const out = {};
    for (const [k, v] of Object.entries(val.mapValue?.fields || {})) {
      out[k] = fromFirestoreValue(v);
    }
    return out;
  }
  return null;
}

function fromFirestoreDoc(docJson) {
  if (!docJson || !docJson.fields) return null;
  const out = {};
  for (const [k, v] of Object.entries(docJson.fields)) {
    out[k] = fromFirestoreValue(v);
  }
  return out;
}

function readFirebaseCliToken(accountEmail) {
  const configPath = path.join(os.homedir(), ".config", "configstore", "firebase-tools.json");
  if (!fs.existsSync(configPath)) return null;
  try {
    const cfg = JSON.parse(fs.readFileSync(configPath, "utf8"));
    const candidates = [];
    if (cfg?.user?.email && cfg?.tokens?.access_token) {
      candidates.push({ email: cfg.user.email, tokens: cfg.tokens });
    }
    if (Array.isArray(cfg?.additionalAccounts)) {
      for (const acc of cfg.additionalAccounts) {
        if (acc?.user?.email && acc?.tokens?.access_token) {
          candidates.push({ email: acc.user.email, tokens: acc.tokens });
        }
      }
    }
    const match = candidates.find(
      (c) => c.email.toLowerCase() === String(accountEmail || "").toLowerCase()
    );
    if (!match) return null;
    const expiresAt = Number(match.tokens.expires_at || 0);
    if (expiresAt > 0 && expiresAt < Date.now() + 60_000) {
      return null;
    }
    return match.tokens.access_token;
  } catch {
    return null;
  }
}

function createRestFirestoreStorage(projectId, accessToken) {
  const baseUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/databases/(default)/documents`;
  const authHeaders = {
    Authorization: `Bearer ${accessToken}`,
    "Content-Type": "application/json",
  };

  async function getDoc(docPath) {
    const res = await fetch(`${baseUrl}/${docPath}`, { method: "GET", headers: authHeaders });
    if (res.status === 404) return null;
    if (!res.ok) {
      const txt = await res.text();
      throw new Error(`Firestore REST GET ${docPath} failed (${res.status}): ${txt.slice(0, 300)}`);
    }
    return fromFirestoreDoc(await res.json());
  }

  async function setDoc(docPath, data) {
    const fields = {};
    for (const [k, v] of Object.entries(data)) {
      if (v !== undefined) fields[k] = toFirestoreValue(v);
    }
    const res = await fetch(`${baseUrl}/${docPath}`, {
      method: "PATCH",
      headers: authHeaders,
      body: JSON.stringify({ fields }),
    });
    if (!res.ok) {
      const txt = await res.text();
      throw new Error(`Firestore REST PATCH ${docPath} failed (${res.status}): ${txt.slice(0, 300)}`);
    }
  }

  return {
    getQuotaGuard: () => getDoc("sports_radar_meta/quota_guard"),
    saveQuotaGuard: (data) =>
      setDoc("sports_radar_meta/quota_guard", {
        ...data,
        lastUpdated: new Date(),
        ...(data.lastError ? {} : { lastSuccessAt: new Date() }),
      }),
    getRadarConfig: () => getDoc("meem_control/sports_radar_config"),
    getDayDoc: (dateUtc) => getDoc(`sports_radar/${dateUtc}`),
    saveDayDoc: (dateUtc, doc) =>
      setDoc(`sports_radar/${dateUtc}`, {
        ...doc,
        updated_at: new Date(),
      }),
  };
}

function createDryRunStorage() {
  const docs = new Map();
  return {
    async getQuotaGuard() {
      return docs.get("sports_radar_meta/quota_guard") || null;
    },
    async saveQuotaGuard(data) {
      docs.set("sports_radar_meta/quota_guard", data);
      console.log("[DRY-RUN] Would write sports_radar_meta/quota_guard:", JSON.stringify(data));
    },
    async getRadarConfig() {
      return docs.get("meem_control/sports_radar_config") || null;
    },
    async getDayDoc(dateUtc) {
      return docs.get(`sports_radar/${dateUtc}`) || null;
    },
    async saveDayDoc(dateUtc, doc) {
      docs.set(`sports_radar/${dateUtc}`, doc);
      console.log(
        `[DRY-RUN] Would write sports_radar/${dateUtc}: ${doc.match_count} matches (provider=${doc.provider})`
      );
    },
  };
}

async function resolveStorage(args) {
  if (args.dryRun) return createDryRunStorage();

  // 1. Prefer firebase-admin when GOOGLE_APPLICATION_CREDENTIALS is set
  if (process.env.GOOGLE_APPLICATION_CREDENTIALS) {
    try {
      const admin = require("../functions/node_modules/firebase-admin");
      if (!admin.apps.length) {
        admin.initializeApp({ projectId: args.projectId });
      }
      return createAdminFirestoreStorage(admin.firestore(), admin.firestore.FieldValue);
    } catch (err) {
      console.warn(`firebase-admin unavailable (${err.message}); falling back to Firestore REST`);
    }
  }

  // 2. Explicit OAuth2 token or Firebase CLI cached token for safarestore@gmail.com
  const token = (process.env.FIRESTORE_ACCESS_TOKEN || readFirebaseCliToken(args.accountEmail) || "").trim();
  if (!token) {
    throw new Error(
      `No Firestore credentials found for ${args.projectId}. Provide GOOGLE_APPLICATION_CREDENTIALS, FIRESTORE_ACCESS_TOKEN, or run 'npx.cmd -y firebase-tools@latest login --reauth' for ${args.accountEmail}.`
    );
  }
  return createRestFirestoreStorage(args.projectId, token);
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const apiKey = (process.env.API_FOOTBALL_KEY || "").trim();
  if (!apiKey) {
    console.error("ERROR: API_FOOTBALL_KEY environment variable is required.");
    process.exit(1);
  }

  const storage = await resolveStorage(args);
  const summary = await runApiFootballRadarSync({
    storage,
    apiKey,
    mode: args.mode,
    force: args.force,
    targetDate: args.date,
    enrichBroadcasters: !args.noBroadcasters,
    logger: console,
  });

  console.log("Sync summary:", JSON.stringify(summary, null, 2));
  if (summary.lastError) {
    process.exitCode = 2;
  }
}

main().catch((err) => {
  console.error("Fatal sync error:", err);
  process.exit(1);
});
