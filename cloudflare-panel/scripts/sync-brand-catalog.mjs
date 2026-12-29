#!/usr/bin/env node
/**
 * Syncs categories & Brand Card items (Live TV, Movies, Series) from your Media Server (Xtream)
 * into the Cloudflare Control Panel D1 cache (`brand_catalog_cache`).
 *
 * Useful whenever a Media Server provider blocks Cloudflare datacenter IPs (HTTP 403):
 * run this script once from your residential connection and every Brand Card in the live
 * Control Panel can immediately view and bulk-reorder all channels, movies, and series.
 *
 * Usage:
 *   node scripts/sync-brand-catalog.mjs \
 *     --brand=meem_tv \
 *     --host=http://newbh4k.store \
 *     --username=YOUR_USER \
 *     --password=YOUR_PASS \
 *     --panel=https://meem-control-panel.hamodchk.workers.dev \
 *     --token=YOUR_ADMIN_TOKEN
 *
 * Or pass `--d1-remote` (uses `wrangler d1 execute meem-control-db --remote`) instead of `--token`.
 */

import { execFileSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";

function parseArgs(argv) {
  const args = {};
  for (const raw of argv) {
    if (!raw.startsWith("--")) continue;
    const eq = raw.indexOf("=");
    if (eq === -1) {
      args[raw.slice(2)] = true;
    } else {
      args[raw.slice(2, eq)] = raw.slice(eq + 1);
    }
  }
  return args;
}

function sqlString(value) {
  return `'${String(value ?? "").replace(/'/g, "''")}'`;
}

async function fetchJson(url) {
  const res = await fetch(url, {
    headers: {
      Accept: "*/*",
      "User-Agent": "okhttp/4.12.0",
    },
    redirect: "follow",
  });
  if (!res.ok) {
    throw new Error(`HTTP ${res.status} for ${url}`);
  }
  return res.json();
}

function normalizeCategories(raw) {
  if (!Array.isArray(raw)) return [];
  const seen = new Set();
  const out = [];
  for (const item of raw) {
    if (!item || typeof item !== "object") continue;
    const id = String(item.category_id ?? "").trim();
    if (!id || seen.has(id)) continue;
    seen.add(id);
    out.push({
      category_id: id,
      category_name: String(item.category_name ?? "").trim(),
    });
  }
  return out;
}

function normalizeItems(raw, contentType) {
  if (!Array.isArray(raw)) return [];
  const seen = new Set();
  const out = [];
  for (const item of raw) {
    if (!item || typeof item !== "object") continue;
    const rawId =
      contentType === "series"
        ? item.series_id ?? item.id ?? item.stream_id
        : item.stream_id ?? item.id ?? item.series_id;
    const id = String(rawId ?? "").trim();
    if (!id || seen.has(id)) continue;
    seen.add(id);
    out.push({
      id,
      name: String(item.name ?? item.title ?? "").trim() || `#${id}`,
      icon: String(
        contentType === "series"
          ? item.cover ?? item.icon ?? ""
          : item.stream_icon ?? item.icon ?? ""
      ).trim(),
      category_id: String(item.category_id ?? "").trim(),
      rating: item.rating !== undefined && item.rating !== null ? String(item.rating).trim() : "",
      num: Number.isFinite(Number(item.num)) ? Number(item.num) : out.length + 1,
      content_type: contentType,
    });
  }
  return out;
}

function execWrangler(args) {
  const localWrangler = path.resolve("node_modules/wrangler/bin/wrangler.js");
  if (fs.existsSync(localWrangler)) {
    return execFileSync(process.execPath, [localWrangler, ...args], {
      encoding: "utf8",
      stdio: ["ignore", "pipe", "pipe"],
      maxBuffer: 50 * 1024 * 1024,
    });
  }
  const bin = process.platform === "win32" ? "npx.cmd" : "npx";
  return execFileSync(bin, ["wrangler", ...args], {
    encoding: "utf8",
    shell: process.platform === "win32",
    stdio: ["ignore", "pipe", "pipe"],
    maxBuffer: 50 * 1024 * 1024,
  });
}

function runWranglerD1(sqlFile, isRemote = true) {
  return execWrangler([
    "d1",
    "execute",
    "meem-control-db",
    isRemote ? "--remote" : "--local",
    "--yes",
    `--file=${sqlFile}`,
    "--json",
  ]);
}

function queryWranglerD1(sql, isRemote = true) {
  const tmpFile = path.join(os.tmpdir(), `meem-catalog-query-${Date.now()}.sql`);
  fs.writeFileSync(tmpFile, sql, "utf8");
  try {
    const out = runWranglerD1(tmpFile, isRemote);
    const parsed = JSON.parse(out);
    return parsed?.[0]?.results || [];
  } finally {
    try {
      fs.unlinkSync(tmpFile);
    } catch {}
  }
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const brandId = String(args.brand || "meem_tv").trim().toLowerCase();
  const host = String(args.host || "http://newbh4k.store").trim().replace(/\/+$/, "");
  const username = String(args.username || "").trim();
  const password = String(args.password || "");
  const panelUrl = String(args.panel || "https://meem-control-panel.hamodchk.workers.dev").replace(/\/+$/, "");
  const token = String(args.token || process.env.ADMIN_TOKEN || "").trim();
  const useD1Remote = Boolean(args["d1-remote"]);

  if (!username || !password) {
    console.error("Error: --username and --password are required.");
    process.exit(1);
  }
  if (!token && !useD1Remote) {
    console.error("Error: provide --token=<ADMIN_TOKEN> (or set ADMIN_TOKEN env) OR pass --d1-remote.");
    process.exit(1);
  }

  const base = `${/^https?:\/\//i.test(host) ? host : `http://${host}`}/player_api.php`;
  const authUrl = `${base}?username=${encodeURIComponent(username)}&password=${encodeURIComponent(password)}`;
  console.log(`[1/4] Verifying Media Server account on ${host}...`);
  const auth = await fetchJson(authUrl);
  if (Number(auth?.user_info?.auth) !== 1) {
    throw new Error("Media Server rejected credentials (auth != 1)");
  }
  console.log(`      Authenticated! Status=${auth.user_info.status}`);

  // Fetch categories for live, vod, series
  console.log("[2/4] Fetching live, vod, and series categories...");
  const categoryEntries = [];
  for (const type of ["live", "vod", "series"]) {
    const raw = await fetchJson(`${authUrl}&action=get_${type}_categories`);
    const cats = normalizeCategories(raw);
    categoryEntries.push({ kind: "categories", content_type: type, items: cats });
    console.log(`      ${type}: ${cats.length} categories`);
  }

  // Fetch brand cards to know which categories are attached to Brand Cards
  console.log(`[3/4] Reading Brand Cards for '${brandId}'...`);
  let cards = [];
  if (useD1Remote) {
    const pubCfg = await fetchJson(`${panelUrl}/api/v1/config/${encodeURIComponent(brandId)}?fresh=1`);
    cards = Array.isArray(pubCfg?.brand_cards) ? pubCfg.brand_cards : [];
    console.log(`      Found ${cards.length} enabled Brand Cards on ${brandId}`);
  } else {
    // Save credentials on the brand first
    const connRes = await fetch(`${panelUrl}/api/v1/admin/brands/${encodeURIComponent(brandId)}/catalog/connection`, {
      method: "PUT",
      headers: {
        Authorization: `Bearer ${token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({ host, username, password }),
    });
    if (!connRes.ok) {
      throw new Error(`Failed saving catalog connection: HTTP ${connRes.status}`);
    }
    const cardsRes = await fetch(`${panelUrl}/api/v1/admin/brands/${encodeURIComponent(brandId)}/cards`, {
      headers: { Authorization: `Bearer ${token}` },
    });
    if (!cardsRes.ok) {
      throw new Error(`Failed loading brand cards: HTTP ${cardsRes.status}`);
    }
    const cardsJson = await cardsRes.json();
    cards = cardsJson.cards || [];
  }

  const neededByType = { live: new Set(), vod: new Set(), series: new Set() };
  for (const card of cards) {
    const t = String(card.content_type || "live").toLowerCase();
    if (!neededByType[t]) continue;
    for (const cid of card.category_ids || []) {
      const clean = String(cid).trim();
      if (clean) neededByType[t].add(clean);
    }
  }

  const onlyTypes = args.only
    ? new Set(String(args.only).split(",").map((s) => s.trim().toLowerCase()).filter(Boolean))
    : new Set(["live", "vod", "series"]);

  const itemEntries = [];
  const actionMap = { live: "get_live_streams", vod: "get_vod_streams", series: "get_series" };
  for (const type of ["live", "vod", "series"]) {
    if (!onlyTypes.has(type)) continue;
    const catIds = Array.from(neededByType[type]);
    if (catIds.length === 0) continue;
    console.log(`      Fetching ${catIds.length} ${type} category buckets used by Brand Cards...`);
    for (const catId of catIds) {
      try {
        const raw = await fetchJson(
          `${authUrl}&action=${actionMap[type]}&category_id=${encodeURIComponent(catId)}`
        );
        const items = normalizeItems(raw, type);
        itemEntries.push({ kind: "items", content_type: type, category_id: catId, items });
      } catch (err) {
        console.warn(`      Skipping ${type}:${catId} (${err.message})`);
      }
    }
  }

  const filteredCategoryEntries = categoryEntries.filter((e) => onlyTypes.has(e.content_type));
  const allEntries = [...filteredCategoryEntries, ...itemEntries];
  console.log(`[4/4] Uploading ${allEntries.length} catalog buckets to D1...`);

  if (useD1Remote) {
    const nowIso = new Date().toISOString();
    const statements = [
      `UPDATE brands SET catalog_host = ${sqlString(host)}, catalog_username = ${sqlString(username)}, catalog_password = ${sqlString(password)} WHERE brand_id = ${sqlString(brandId)};`,
    ];
    // Cloudflare D1 remote SQL statement limit is 100 KB per SQL statement (after escaping)
    const MAX_STATEMENT_BYTES = 75 * 1024;
    const buildInsert = (key, payloadJson, count) =>
      `INSERT INTO brand_catalog_cache (brand_id, cache_key, payload_json, item_count, updated_at) VALUES (${sqlString(brandId)}, ${sqlString(key)}, ${sqlString(payloadJson)}, ${count}, ${sqlString(nowIso)}) ON CONFLICT(brand_id, cache_key) DO UPDATE SET payload_json = excluded.payload_json, item_count = excluded.item_count, updated_at = excluded.updated_at;`;

    for (const entry of allEntries) {
      const key =
        entry.kind === "categories"
          ? `categories:${entry.content_type}`
          : `items:${entry.content_type}:${entry.category_id}`;
      let itemsToStore = entry.items;
      let payloadJson = JSON.stringify(itemsToStore);
      let stmt = buildInsert(key, payloadJson, itemsToStore.length);
      if (Buffer.byteLength(stmt, "utf8") > MAX_STATEMENT_BYTES) {
        const compact = itemsToStore.map(({ id, name, category_id, rating, content_type }) => ({
          id,
          name: String(name || "").replace(/\u0000/g, ""),
          category_id,
          rating,
          content_type,
        }));
        payloadJson = JSON.stringify(compact);
        stmt = buildInsert(key, payloadJson, compact.length);
        while (Buffer.byteLength(stmt, "utf8") > MAX_STATEMENT_BYTES && compact.length > 20) {
          compact.length = Math.floor(compact.length * 0.75);
          payloadJson = JSON.stringify(compact);
          stmt = buildInsert(key, payloadJson, compact.length);
        }
        itemsToStore = compact;
      }
      statements.push(stmt);
    }

    const MAX_BATCH_BYTES = 200 * 1024;
    let done = 0;
    let failed = 0;
    let batch = [];
    let batchBytes = 0;

    const executeSqlChunk = (sqlText, label) => {
      const tmpFile = path.join(os.tmpdir(), `meem-catalog-sync-${Date.now()}-${label}.sql`);
      fs.writeFileSync(tmpFile, sqlText, "utf8");
      try {
        runWranglerD1(tmpFile, true);
      } finally {
        try {
          fs.unlinkSync(tmpFile);
        } catch {}
      }
    };

    const flushBatch = (batchIndex) => {
      if (batch.length === 0) return;
      try {
        executeSqlChunk(batch.join("\n"), batchIndex);
      } catch {
        // Fallback: execute statements individually so one oversized/bad row never blocks the rest
        for (let s = 0; s < batch.length; s++) {
          try {
            executeSqlChunk(batch[s], `${batchIndex}-single-${s}`);
          } catch (singleErr) {
            failed += 1;
            console.warn(`\n      Warning: skipped statement ${batchIndex}/${s}: ${String(singleErr.message || "").slice(0, 120)}`);
          }
        }
      }
      done += batch.length;
      process.stdout.write(`      Synced ${done}/${statements.length} statements\r`);
      batch = [];
      batchBytes = 0;
    };

    for (let i = 0; i < statements.length; i++) {
      const stmt = statements[i];
      const stmtBytes = Buffer.byteLength(stmt, "utf8");
      if (batch.length > 0 && (batchBytes + stmtBytes > MAX_BATCH_BYTES || batch.length >= 20)) {
        flushBatch(i);
      }
      batch.push(stmt);
      batchBytes += stmtBytes;
    }
    flushBatch(statements.length);
    console.log(`\nDone! Synced ${statements.length - failed}/${statements.length} statements to remote D1.`);
  } else {
    const batchSize = 10;
    let totalSaved = 0;
    for (let i = 0; i < allEntries.length; i += batchSize) {
      const batch = allEntries.slice(i, i + batchSize);
      const res = await fetch(
        `${panelUrl}/api/v1/admin/brands/${encodeURIComponent(brandId)}/catalog/cache-upload`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${token}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ entries: batch }),
        }
      );
      if (!res.ok) {
        const text = await res.text();
        throw new Error(`Cache upload failed (HTTP ${res.status}): ${text}`);
      }
      const data = await res.json();
      totalSaved += data.saved_items || 0;
    }
    console.log(`Done! Synced ${allEntries.length} buckets (${totalSaved} items) to ${panelUrl}.`);
  }
}

main().catch((err) => {
  console.error("Sync failed:", err.message || err);
  process.exit(1);
});
