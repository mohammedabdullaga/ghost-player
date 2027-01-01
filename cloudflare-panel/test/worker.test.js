import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { DatabaseSync } from "node:sqlite";

import { handleRequest, buildCatalogCategoriesUrl } from "../src/worker.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const MIGRATION_0001_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0001_init.sql"),
  "utf8"
);
const MIGRATION_0002_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0002_ui_controls.sql"),
  "utf8"
);
const MIGRATION_0004_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0004_card_surfaces.sql"),
  "utf8"
);
const MIGRATION_0005_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0005_intro_and_custom_theme.sql"),
  "utf8"
);
const MIGRATION_0006_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0006_brand_xtream_and_item_order.sql"),
  "utf8"
);
const MIGRATION_0007_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0007_hero_banner.sql"),
  "utf8"
);
const MIGRATION_0008_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0008_commentary_channels.sql"),
  "utf8"
);
const MIGRATION_0009_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0009_commentary_studio_tuning.sql"),
  "utf8"
);
const MIGRATION_0010_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0010_hero_image_framing.sql"),
  "utf8"
);
const MIGRATION_0011_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0011_app_config_and_tmdb.sql"),
  "utf8"
);
const MIGRATION_0012_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0012_live_stream_format.sql"),
  "utf8"
);
const MIGRATION_0013_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0013_brand_subcards.sql"),
  "utf8"
);
const MIGRATION_0014_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0014_event_strip_kids_backups.sql"),
  "utf8"
);
const MIGRATION_0015_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0015_kids_home_live_package.sql"),
  "utf8"
);
const MIGRATION_0016_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0016_cross_host_support.sql"),
  "utf8"
);
const MIGRATION_0018_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0018_intro_duration_15s.sql"),
  "utf8"
);
const MIGRATION_0019_SQL = fs.readFileSync(
  path.join(__dirname, "../migrations/0019_profile_avatars.sql"),
  "utf8"
);

/**
 * Real SQLite-backed D1 mock executing all brand/card/intro/catalog/hero/commentary/config migrations.
 */
function createSqliteD1() {
  const db = new DatabaseSync(":memory:");
  db.exec(MIGRATION_0001_SQL);
  db.exec(MIGRATION_0002_SQL);
  db.exec(MIGRATION_0004_SQL);
  db.exec(MIGRATION_0005_SQL);
  db.exec(MIGRATION_0006_SQL);
  db.exec(MIGRATION_0007_SQL);
  db.exec(MIGRATION_0008_SQL);
  db.exec(MIGRATION_0009_SQL);
  db.exec(MIGRATION_0010_SQL);
  db.exec(MIGRATION_0011_SQL);
  db.exec(MIGRATION_0012_SQL);
  db.exec(MIGRATION_0013_SQL);
  db.exec(MIGRATION_0014_SQL);
  db.exec(MIGRATION_0015_SQL);
  db.exec(MIGRATION_0016_SQL);
  db.exec(MIGRATION_0018_SQL);
  db.exec(MIGRATION_0019_SQL);

  return {
    raw: db,
    prepare(sql) {
      let params = [];
      const stmt = {
        bind(...args) {
          params = args;
          return stmt;
        },
        async first() {
          const row = db.prepare(sql).get(...params);
          return row ?? null;
        },
        async all() {
          const results = db.prepare(sql).all(...params);
          return { results };
        },
        async run() {
          const info = db.prepare(sql).run(...params);
          return {
            success: true,
            meta: {
              changes: info.changes,
              last_row_id: Number(info.lastInsertRowid ?? 0),
            },
          };
        },
      };
      return stmt;
    },
  };
}

function createMemoryR2() {
  const store = new Map();
  return {
    store,
    async put(key, value, options = {}) {
      const bytes = value instanceof ArrayBuffer ? new Uint8Array(value) : new Uint8Array(value);
      store.set(key, {
        bytes,
        httpMetadata: options.httpMetadata || {},
        customMetadata: options.customMetadata || {},
        httpEtag: `"etag-${key}"`,
      });
    },
    async get(key, options = {}) {
      const item = store.get(key);
      if (!item) return null;
      const total = item.bytes.byteLength;
      const rangeHeader =
        options?.range instanceof Headers ? options.range.get("Range") : null;
      if (rangeHeader) {
        const match = /^bytes=(\d+)-(\d*)$/.exec(rangeHeader.trim());
        if (match) {
          const start = Number(match[1]);
          const end = match[2] ? Math.min(total - 1, Number(match[2])) : total - 1;
          const sliced = item.bytes.slice(start, end + 1);
          return {
            body: sliced,
            size: total,
            range: { offset: start, length: sliced.byteLength },
            httpMetadata: item.httpMetadata,
            httpEtag: item.httpEtag,
            writeHttpMetadata(headers) {
              if (item.httpMetadata.contentType) {
                headers.set("Content-Type", item.httpMetadata.contentType);
              }
            },
          };
        }
      }
      return {
        body: item.bytes,
        size: total,
        httpMetadata: item.httpMetadata,
        httpEtag: item.httpEtag,
        writeHttpMetadata(headers) {
          if (item.httpMetadata.contentType) {
            headers.set("Content-Type", item.httpMetadata.contentType);
          }
        },
      };
    },
  };
}

function createTestEnv(overrides = {}) {
  return {
    DB: createSqliteD1(),
    ASSETS_BUCKET: createMemoryR2(),
    ADMIN_TOKEN: "test-secret-admin-token-1234",
    R2_PUBLIC_BASE_URL: "",
    ASSETS: {
      async fetch() {
        return new Response("<html>admin ui</html>", {
          status: 200,
          headers: { "Content-Type": "text/html" },
        });
      },
    },
    ...overrides,
  };
}

test("GET /api/v1/config/meem_tv returns seeded Midnight Navy brand with short cache headers", async () => {
  const env = createTestEnv();
  const res = await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv"), env);

  assert.equal(res.status, 200);
  assert.match(res.headers.get("Cache-Control") || "", /max-age=120/);
  const data = await res.json();

  assert.equal(data.brand_id, "meem_tv");
  assert.equal(data.app_name, "MeeM TV");
  assert.equal(data.theme.background_hex, "#0B0E14");
  assert.equal(data.theme.surface_hex, "#1A202C");
  assert.equal(data.theme.primary_hex, "#00D2C4");
  assert.equal(data.theme.secondary_hex, "#00E5FF");
  assert.equal(data.theme.default_preset, "meem_classic");
  assert.deepEqual(data.hosts, ["http://newbh4k.store"]);
  assert.equal(data.maintenance.enabled, false);
  assert.deepEqual(data.brand_cards, []);
  assert.equal(data.ui.button_shape, "pill");
  assert.equal(data.ui.card_radius_dp, 12);
  assert.equal(data.ui.hero_logo_enabled, true);
  assert.equal(data.ui.hero_image_fit, "fit_16_9");
  assert.equal(data.ui.hero_image_top_crop_pct, 30);
  assert.equal(data.ui.hero_image_zoom_pct, 100);
  assert.equal(data.ui.navbar_show_labels, true);
  assert.equal(data.ui.allow_user_theme_switch, true);
  assert.deepEqual(data.ui.home_row_order, [
    "continue_watching",
    "brand_cards",
    "trending_turkish",
    "arabic_drama",
    "because_you_watched",
    "movies",
  ]);
});

test("New brands default home_row_order includes top_matches (Sports Radar) and trending_now (Trending This Week)", async () => {
  const env = createTestEnv();
  const createRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands", {
      method: "POST",
      headers: {
        Authorization: "Bearer test-secret-admin-token-1234",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        brand_id: "sports_brand",
        app_name: "Sports Brand",
      }),
    }),
    env
  );
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  assert.deepEqual(created.ui.home_row_order, [
    "brand_cards",
    "top_matches",
    "trending_now",
    "continue_watching",
    "trending_turkish",
    "arabic_drama",
    "because_you_watched",
    "movies",
  ]);
});

test("Seeded arena_live placeholder row uses Phase 2 Velvet Rose & Champagne defaults", async () => {
  const env = createTestEnv();
  const res = await handleRequest(new Request("https://panel.example.com/api/v1/config/arena_live"), env);
  assert.equal(res.status, 200);
  const data = await res.json();
  assert.equal(data.brand_id, "arena_live");
  assert.equal(data.app_name, "Arena Live");
  assert.equal(data.theme.default_preset, "velvet_rose");
  assert.equal(data.theme.background_hex, "#140B14");
  assert.equal(data.theme.surface_hex, "#221322");
  assert.equal(data.theme.primary_hex, "#E879A9");
  assert.equal(data.theme.secondary_hex, "#E6C29F");
});

test("Admin auth blocks missing/invalid tokens and accepts ADMIN_TOKEN secret", async () => {
  const env = createTestEnv();

  const unauth = await handleRequest(new Request("https://panel.example.com/api/v1/admin/brands"), env);
  assert.equal(unauth.status, 401);

  const badLogin = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ token: "wrong" }),
    }),
    env
  );
  assert.equal(badLogin.status, 401);

  const goodLogin = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/login", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ token: env.ADMIN_TOKEN }),
    }),
    env
  );
  assert.equal(goodLogin.status, 200);
  assert.equal((await goodLogin.json()).ok, true);
});

test("Admin can create a new brand, update hosts/theme/maintenance, and CRUD brand cards", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // Create new buyer brand
  const createBrandRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        brand_id: "buyer_one",
        app_name: "Buyer One TV",
        default_preset: "velvet_rose",
        hosts: ["http://primary.buyer.tv", "http://backup.buyer.tv"],
      }),
    }),
    env
  );
  assert.equal(createBrandRes.status, 201);

  // Update hosts, force update, and maintenance mode
  const updateRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/buyer_one", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        hosts: ["http://primary2.buyer.tv", "http://user:pass@evil.host", "http://fallback.buyer.tv"],
        update: {
          latest_version_code: 40,
          min_version_code: 36,
          apk_url: "https://cdn.buyer.tv/app-40.apk",
          force_update: true,
        },
        maintenance: {
          enabled: true,
          message: "Upgrading servers",
        },
      }),
    }),
    env
  );
  assert.equal(updateRes.status, 200);
  const updatedBrand = await updateRes.json();
  // Credential-bearing URL stripped automatically
  assert.deepEqual(updatedBrand.hosts, ["http://primary2.buyer.tv", "http://fallback.buyer.tv"]);
  assert.equal(updatedBrand.update.latest_version_code, 40);
  assert.equal(updatedBrand.update.force_update, true);
  assert.equal(updatedBrand.maintenance.enabled, true);

  // Create 2 brand cards (1 enabled, 1 disabled)
  const card1Res = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/buyer_one/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "beIN Sports",
        image_url: "https://panel.example.com/assets/buyer_one/cards/bein.webp",
        content_type: "live",
        category_ids: ["10", "11"],
        sort_order: 1,
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(card1Res.status, 201);
  const card1 = await card1Res.json();

  const card2Res = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/buyer_one/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "Hidden Draft",
        content_type: "vod",
        category_ids: ["99"],
        sort_order: 2,
        enabled: false,
      }),
    }),
    env
  );
  assert.equal(card2Res.status, 201);
  const card2 = await card2Res.json();

  // Public config returns ONLY enabled cards
  const publicRes = await handleRequest(new Request("https://panel.example.com/api/v1/config/buyer_one"), env);
  const publicData = await publicRes.json();
  assert.equal(publicData.brand_cards.length, 1);
  assert.equal(publicData.brand_cards[0].title, "beIN Sports");
  assert.deepEqual(publicData.brand_cards[0].category_ids, ["10", "11"]);

  // Update card1 & delete card2
  const editCardRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/buyer_one/cards/${card1.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ title: "beIN Sports 4K", category_ids: ["10", "11", "12"] }),
    }),
    env
  );
  assert.equal(editCardRes.status, 200);
  assert.equal((await editCardRes.json()).title, "beIN Sports 4K");

  const delCardRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/buyer_one/cards/${card2.id}`, {
      method: "DELETE",
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
    }),
    env
  );
  assert.equal(delCardRes.status, 200);
  assert.equal((await delCardRes.json()).deleted, true);
});

test("POST /api/v1/admin/upload stores image in R2 and GET /assets/:key serves it publicly", async () => {
  const env = createTestEnv();
  const form = new FormData();
  const fakePng = new Uint8Array([137, 80, 78, 71, 13, 10, 26, 10]);
  form.append("file", new File([fakePng], "bein-logo.png", { type: "image/png" }));
  form.append("brand_id", "meem_tv");
  form.append("folder", "logos");

  const uploadRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
      body: form,
    }),
    env
  );
  assert.equal(uploadRes.status, 201);
  const uploaded = await uploadRes.json();
  assert.match(uploaded.url, /^https:\/\/panel\.example\.com\/assets\/meem_tv\/logos\/\d+-bein-logo\.png$/);

  const assetRes = await handleRequest(new Request(uploaded.url), env);
  assert.equal(assetRes.status, 200);
  assert.equal(assetRes.headers.get("Content-Type"), "image/png");
  assert.match(assetRes.headers.get("Cache-Control") || "", /immutable/);
});

test("POST /api/v1/admin/catalog-categories proxies plain http:// catalog API and never persists credentials", async () => {
  const env = createTestEnv();
  let fetchedUrl = "";
  const mockFetch = async (url) => {
    fetchedUrl = url;
    return new Response(
      JSON.stringify([
        { category_id: "12", category_name: "beIN Sports AR", parent_id: 0 },
        { category_id: "45", category_name: "OSN Movies", parent_id: 0 },
      ]),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );
  };

  const res = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/catalog-categories", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${env.ADMIN_TOKEN}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        host: "http://newbh4k.store",
        username: "secret_user",
        password: "secret_password",
        type: "live",
      }),
    }),
    env,
    null,
    mockFetch
  );

  assert.equal(res.status, 200);
  assert.equal(
    fetchedUrl,
    "http://newbh4k.store/player_api.php?username=secret_user&password=secret_password&action=get_live_categories"
  );
  const data = await res.json();
  assert.deepEqual(data.categories, [
    { category_id: "12", category_name: "beIN Sports AR" },
    { category_id: "45", category_name: "OSN Movies" },
  ]);

  // Verify credentials are nowhere in D1
  const tables = env.DB.raw.prepare("SELECT name FROM sqlite_master WHERE type='table'").all();
  for (const t of tables) {
    const rows = env.DB.raw.prepare(`SELECT * FROM ${t.name}`).all();
    const dump = JSON.stringify(rows);
    assert.ok(!dump.includes("secret_user"), `Found username leaked in table ${t.name}`);
    assert.ok(!dump.includes("secret_password"), `Found password leaked in table ${t.name}`);
  }

  // Verify SSRF protection blocks loopback/private hosts
  assert.throws(
    () =>
      buildCatalogCategoriesUrl({
        host: "http://127.0.0.1:8080",
        username: "u",
        password: "p",
        type: "live",
      }),
    /Private or loopback/
  );
});

test("Phase 2 UI controls and campaign card reordering persist cleanly and sort public config strictly", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // Update UI style controls & float brand_cards to top of Home Row Order
  const uiUpdateRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        ui: {
          button_shape: "rounded",
          card_radius_dp: 18,
          hero_logo_enabled: false,
          hero_image_fit: "full_bleed",
          hero_image_top_crop_pct: 22,
          hero_image_zoom_pct: 125,
          navbar_show_labels: false,
          allow_user_theme_switch: false,
          home_row_order: ["brand_cards", "continue_watching", "arabic_drama", "movies"],
        },
      }),
    }),
    env
  );
  assert.equal(uiUpdateRes.status, 200);

  // Add three campaign cards
  const mkCard = async (title, sortOrder, enabled = true) => {
    const res = await handleRequest(
      new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
        method: "POST",
        headers: authHeader,
        body: JSON.stringify({
          title,
          content_type: "series",
          category_ids: ["101"],
          sort_order: sortOrder,
          enabled,
        }),
      }),
      env
    );
    assert.equal(res.status, 201);
    return res.json();
  };

  const c1 = await mkCard("Shahid VIP", 0, true);
  const c2 = await mkCard("Netflix", 1, true);
  const c3 = await mkCard("Ramadan 2026", 2, true);
  await mkCard("Draft Campaign", 3, false);

  // Float Ramadan 2026 to #1 via reorder endpoint
  const reorderRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards/reorder", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ ordered_ids: [c3.id, c1.id, c2.id] }),
    }),
    env
  );
  assert.equal(reorderRes.status, 200);

  // Public config reflects UI controls and exact enabled sort_order ASC
  const pubRes = await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv"), env);
  assert.equal(pubRes.status, 200);
  const pub = await pubRes.json();

  assert.equal(pub.ui.button_shape, "rounded");
  assert.equal(pub.ui.card_radius_dp, 18);
  assert.equal(pub.ui.hero_logo_enabled, false);
  assert.equal(pub.ui.hero_image_fit, "full_bleed");
  assert.equal(pub.ui.hero_image_top_crop_pct, 22);
  assert.equal(pub.ui.hero_image_zoom_pct, 125);
  assert.equal(pub.ui.navbar_show_labels, false);
  assert.equal(pub.ui.allow_user_theme_switch, false);
  assert.deepEqual(pub.ui.home_row_order, ["brand_cards", "continue_watching", "arabic_drama", "movies"]);
  assert.deepEqual(
    pub.brand_cards.map((c) => c.title),
    ["Ramadan 2026", "Shahid VIP", "Netflix"]
  );
});

test("Card surface separation (0004_card_surfaces.sql) & empty category_ids guardrail", async () => {
  // 1) Verify 0004 migration backfills existing live/vod/series cards off Home and auto-pins Ramadan
  const rawDb = new DatabaseSync(":memory:");
  rawDb.exec(MIGRATION_0001_SQL);
  rawDb.exec(MIGRATION_0002_SQL);
  rawDb.exec(`
    INSERT INTO brand_cards (brand_id, title, image_url, content_type, category_ids_json, sort_order, enabled) VALUES
      ('meem_tv', 'beIN Sports', '', 'live', '["10"]', 0, 1),
      ('meem_tv', 'Netflix Movies', '', 'vod', '["20"]', 1, 1),
      ('meem_tv', 'Shahid Series', '', 'series', '["30"]', 2, 1),
      ('meem_tv', 'Ramadan 2026', '', 'series', '["40"]', 3, 1);
  `);
  rawDb.exec(MIGRATION_0004_SQL);
  const migratedRows = rawDb
    .prepare("SELECT title, surface_scope, show_on_home FROM brand_cards ORDER BY sort_order ASC")
    .all()
    .map((r) => ({ ...r }));
  assert.deepEqual(migratedRows, [
    { title: "beIN Sports", surface_scope: "live", show_on_home: 1 },
    { title: "Netflix Movies", surface_scope: "movies", show_on_home: 0 },
    { title: "Shahid Series", surface_scope: "series", show_on_home: 0 },
    { title: "Ramadan 2026", surface_scope: "home", show_on_home: 1 },
  ]);

  // 2) Verify Worker API blocks active cards with empty category_ids while allowing disabled drafts
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  const blockedCreate = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "Broken Active Card",
        content_type: "live",
        surface_scope: "live",
        category_ids: [],
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(blockedCreate.status, 400);

  const draftCreate = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "Draft Card",
        content_type: "vod",
        surface_scope: "movies",
        category_ids: [],
        enabled: false,
      }),
    }),
    env
  );
  assert.equal(draftCreate.status, 201);
  const draftCard = await draftCreate.json();
  assert.equal(draftCard.surface_scope, "movies");
  assert.equal(draftCard.show_on_home, false);

  // Attempting to enable the draft without categories must fail with 400
  const blockedEnable = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/cards/${draftCard.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ enabled: true }),
    }),
    env
  );
  assert.equal(blockedEnable.status, 400);

  // Assigning categories and pinning to Home succeeds cleanly
  const fixedUpdate = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/cards/${draftCard.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        category_ids: ["201", "202"],
        enabled: true,
        show_on_home: true,
      }),
    }),
    env
  );
  assert.equal(fixedUpdate.status, 200);
  const fixedCard = await fixedUpdate.json();
  assert.equal(fixedCard.surface_scope, "movies");
  assert.equal(fixedCard.show_on_home, true);
  assert.deepEqual(fixedCard.category_ids, ["201", "202"]);
});

test("Custom buyer theme colors & 5-second-capped opening intro (image/video + Range streaming)", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // 1. Upload an MP4 opening intro to R2 under folder 'intros'
  const mp4Bytes = new Uint8Array([0, 0, 0, 24, 102, 116, 121, 112, 109, 112, 52, 50, 1, 2, 3, 4]);
  const form = new FormData();
  form.append("brand_id", "meem_tv");
  form.append("folder", "intros");
  form.append("file", new File([mp4Bytes], "brand-intro.mp4", { type: "video/mp4" }));

  const uploadRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
      body: form,
    }),
    env
  );
  assert.equal(uploadRes.status, 201);
  const uploaded = await uploadRes.json();
  assert.equal(uploaded.media_type, "video");
  assert.match(uploaded.url, /^https:\/\/panel\.example\.com\/assets\/meem_tv\/intros\/\d+-brand-intro\.mp4$/);

  // Verify Range streaming returns 206 Partial Content for ExoPlayer/HTML5 video
  const rangeRes = await handleRequest(
    new Request(uploaded.url, { headers: { Range: "bytes=0-7" } }),
    env
  );
  assert.equal(rangeRes.status, 206);
  assert.equal(rangeRes.headers.get("Accept-Ranges"), "bytes");
  assert.equal(rangeRes.headers.get("Content-Range"), "bytes 0-7/16");

  // 2. Reject opening intro duration > 15 seconds
  const tooLongRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        intro: {
          enabled: true,
          media_type: "video",
          media_url: uploaded.url,
          duration_sec: 16,
        },
      }),
    }),
    env
  );
  assert.equal(tooLongRes.status, 400);

  // 3. Reject enabling intro without media_url
  const missingMediaRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        intro: {
          enabled: true,
          media_type: "image",
          media_url: "",
          duration_sec: 3,
        },
      }),
    }),
    env
  );
  assert.equal(missingMediaRes.status, 400);

  // 4. Save valid Custom Buyer Theme + 15s Video Opening Intro
  const saveRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        theme: {
          default_preset: "custom",
          custom_theme_name: "Emerald Gold Buyer",
          background_hex: "#071310",
          surface_hex: "#102520",
          primary_hex: "#10B981",
          secondary_hex: "#FBBF24",
        },
        intro: {
          enabled: true,
          media_type: "video",
          media_url: uploaded.url,
          duration_sec: 15,
        },
      }),
    }),
    env
  );
  assert.equal(saveRes.status, 200);

  // Verify public config exposes both custom buyer theme and 15s intro cleanly
  const publicRes = await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv"), env);
  assert.equal(publicRes.status, 200);
  const cfg = await publicRes.json();
  assert.equal(cfg.theme.default_preset, "custom");
  assert.equal(cfg.theme.custom_theme_name, "Emerald Gold Buyer");
  assert.equal(cfg.theme.background_hex, "#071310");
  assert.equal(cfg.theme.surface_hex, "#102520");
  assert.equal(cfg.theme.primary_hex, "#10B981");
  assert.equal(cfg.theme.secondary_hex, "#FBBF24");
  assert.equal(cfg.intro.enabled, true);
  assert.equal(cfg.intro.media_type, "video");
  assert.equal(cfg.intro.media_url, uploaded.url);
  assert.equal(cfg.intro.duration_sec, 15);
});

test("Brand-wide Media Server connection is admin-only, reused across Live/VOD/Series items, falls back to cache on 403, and persists Brand Card item_order", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // 1. Save brand-wide Xtream connection
  const saveConnRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/connection", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        host: "http://newbh4k.store",
        username: "5e437adb7b31",
        password: "secret_password_xyz",
      }),
    }),
    env
  );
  assert.equal(saveConnRes.status, 200);
  const connPayload = await saveConnRes.json();
  assert.equal(connPayload.catalog_connection.host, "http://newbh4k.store");
  assert.equal(connPayload.catalog_connection.username, "5e437adb7b31");
  assert.equal(connPayload.catalog_connection.has_password, true);
  assert.equal(connPayload.catalog_connection.configured, true);
  assert.equal("password" in connPayload.catalog_connection, false);

  // Security check: public config MUST NOT expose credentials or catalog_connection
  const pubBefore = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/meem_tv"),
    env
  );
  const pubJsonBefore = await pubBefore.json();
  assert.equal("catalog_connection" in pubJsonBefore, false);
  assert.equal("catalog_password" in pubJsonBefore, false);
  assert.equal(JSON.stringify(pubJsonBefore).includes("secret_password_xyz"), false);
  assert.equal(JSON.stringify(pubJsonBefore).includes("5e437adb7b31"), false);

  // 2. Create Live and Series Brand Cards
  const liveCardRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "beIN Sports",
        content_type: "live",
        surface_scope: "live",
        category_ids: ["427"],
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(liveCardRes.status, 201);
  const liveCard = await liveCardRes.json();
  assert.deepEqual(liveCard.item_order, []);

  // 3. Mock upstream fetch: returns channels for Live category 427 using saved brand creds
  let seenUrl = "";
  const mockLiveFetch = async (url) => {
    seenUrl = String(url);
    return new Response(
      JSON.stringify([
        { stream_id: 101, name: "beIN 1 HD", stream_icon: "http://img/1.png", category_id: "427", num: 1 },
        { stream_id: 102, name: "beIN 2 HD", stream_icon: "http://img/2.png", category_id: "427", num: 2 },
        { stream_id: 103, name: "beIN 3 HD", stream_icon: "http://img/3.png", category_id: "427", num: 3 },
        { stream_id: 104, name: "beIN 4 HD", stream_icon: "http://img/4.png", category_id: "427", num: 4 },
      ]),
      { status: 200, headers: { "Content-Type": "application/json" } }
    );
  };

  const itemsRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/items", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({ card_id: liveCard.id, force_refresh: true }),
    }),
    env,
    undefined,
    mockLiveFetch
  );
  assert.equal(itemsRes.status, 200);
  assert.match(seenUrl, /username=5e437adb7b31/);
  assert.match(seenUrl, /password=secret_password_xyz/);
  assert.match(seenUrl, /action=get_live_streams/);
  assert.match(seenUrl, /category_id=427/);
  const itemsPayload = await itemsRes.json();
  assert.equal(itemsPayload.source, "live");
  assert.deepEqual(itemsPayload.items.map((x) => x.id), ["101", "102", "103", "104"]);

  // 4. Save bulk-reordered item_order (moved 103 & 104 to top!)
  const saveOrderRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/cards/${liveCard.id}/item-order`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ item_order: ["103", "104", "101", "102"] }),
    }),
    env
  );
  assert.equal(saveOrderRes.status, 200);
  const savedCard = await saveOrderRes.json();
  assert.deepEqual(savedCard.item_order, ["103", "104", "101", "102"]);

  // 5. Public fresh config returns item_order immediately with Cache-Control: no-store
  const pubFresh = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"),
    env
  );
  assert.equal(pubFresh.status, 200);
  assert.match(pubFresh.headers.get("Cache-Control") || "", /no-store/);
  const pubFreshJson = await pubFresh.json();
  const pubLiveCard = pubFreshJson.brand_cards.find((c) => c.id === liveCard.id);
  assert.deepEqual(pubLiveCard.item_order, ["103", "104", "101", "102"]);

  // 6. If upstream returns HTTP 403 later, items endpoint automatically falls back to D1 cache AND preserves item_order!
  const mock403Fetch = async () => new Response("Forbidden", { status: 403 });
  const fallbackRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/items", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({ card_id: liveCard.id, force_refresh: true }),
    }),
    env,
    undefined,
    mock403Fetch
  );
  assert.equal(fallbackRes.status, 200);
  const fallbackPayload = await fallbackRes.json();
  assert.equal(fallbackPayload.source, "cache");
  assert.deepEqual(fallbackPayload.items.map((x) => x.id), ["103", "104", "101", "102"]);

  // 7. Cache upload works for Series (series_id mapping)
  const uploadCacheRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/cache-upload", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        kind: "items",
        content_type: "series",
        category_id: "7",
        items: [
          { series_id: 9001, name: "Series A", cover: "http://img/a.jpg", category_id: "7" },
          { series_id: 9002, name: "Series B", cover: "http://img/b.jpg", category_id: "7" },
        ],
      }),
    }),
    env
  );
  assert.equal(uploadCacheRes.status, 200);
  const seriesItemsRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/items", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({ content_type: "series", category_ids: ["7"] }),
    }),
    env
  );
  assert.equal(seriesItemsRes.status, 200);
  const seriesItems = await seriesItemsRes.json();
  assert.deepEqual(seriesItems.items.map((x) => x.id), ["9001", "9002"]);
});

test("Custom Hero Banner image, badge, title & message upload to R2 and publish to public config", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // 1. Upload hero image to R2 folder 'heroes'
  const pngBytes = new Uint8Array([137, 80, 78, 71, 13, 10, 26, 10]);
  const form = new FormData();
  form.append("brand_id", "meem_tv");
  form.append("folder", "heroes");
  form.append("file", new File([pngBytes], "hero-promo.png", { type: "image/png" }));

  const uploadRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
      body: form,
    }),
    env
  );
  assert.equal(uploadRes.status, 201);
  const uploaded = await uploadRes.json();
  assert.match(uploaded.url, /^https:\/\/panel\.example\.com\/assets\/meem_tv\/heroes\/\d+-hero-promo\.png$/);

  // 2. Reject enabling empty hero banner
  const emptyRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        hero_banner: { enabled: true, image_url: "", title: "", message: "" },
      }),
    }),
    env
  );
  assert.equal(emptyRes.status, 400);

  // 3. Save custom hero banner with image, badge, title, and message
  const saveRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        hero_banner: {
          enabled: true,
          image_url: uploaded.url,
          badge: "ANNOUNCEMENT",
          title: "Welcome to MeeM TV 2026",
          message: "Enjoy 4K Live Sports, Turkish & Khaliji Originals — updated live!",
        },
      }),
    }),
    env
  );
  assert.equal(saveRes.status, 200);

  const pubRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"),
    env
  );
  assert.equal(pubRes.status, 200);
  const cfg = await pubRes.json();
  assert.equal(cfg.hero_banner.enabled, true);
  assert.equal(cfg.hero_banner.image_url, uploaded.url);
  assert.equal(cfg.hero_banner.badge, "ANNOUNCEMENT");
  assert.equal(cfg.hero_banner.title, "Welcome to MeeM TV 2026");
  assert.equal(
    cfg.hero_banner.message,
    "Enjoy 4K Live Sports, Turkish & Khaliji Originals — updated live!"
  );
});

test("Arabic Commentary Studio channels CRUD, reorder, bulk URL prefix replace, and public config filtering", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // 1. Seeded meem_tv comes with all 7 existing Arabic commentary channels enabled
  const initialPub = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"),
    env
  );
  assert.equal(initialPub.status, 200);
  const initialCfg = await initialPub.json();
  assert.equal(initialCfg.commentary_studio.enabled, true);
  assert.equal(initialCfg.commentary_studio.channels.length, 7);
  assert.equal(initialCfg.commentary_studio.channels[0].name, "beIN SD 1 (Arabic)");
  assert.equal(initialCfg.commentary_studio.channels[0].short_label, "beIN 1");
  assert.equal(
    initialCfg.commentary_studio.channels[0].stream_url,
    "http://v-77.life/timeshiftaccount/timeshiftghost/208189"
  );

  // 2. Create a new commentary channel (e.g. SSC 1 Arabic)
  const createRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/commentary-channels", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        name: "SSC 1 HD (Arabic)",
        short_label: "SSC 1",
        stream_url: "http://v-77.life/timeshiftaccount/timeshiftghost/999001",
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  assert.equal(created.name, "SSC 1 HD (Arabic)");
  assert.equal(created.short_label, "SSC 1");

  // 3. Reorder: move the newly created SSC 1 channel to the top
  const allIds = [...initialCfg.commentary_studio.channels.map((c) => c.id), created.id];
  const reorderedIds = [created.id, ...initialCfg.commentary_studio.channels.map((c) => c.id)];
  const reorderRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/commentary-channels/reorder", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ ordered_ids: reorderedIds }),
    }),
    env
  );
  assert.equal(reorderRes.status, 200);
  const reordered = await reorderRes.json();
  assert.equal(reordered.channels[0].id, created.id);
  assert.equal(reordered.channels.length, allIds.length);

  // 4. Bulk replace base URL prefix across all 8 channels
  const bulkRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/commentary-channels/bulk-replace-prefix", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        from_prefix: "http://v-77.life/timeshiftaccount/timeshiftghost/",
        to_prefix: "http://new-audio.host/newuser/newpass/",
      }),
    }),
    env
  );
  assert.equal(bulkRes.status, 200);
  const bulkData = await bulkRes.json();
  assert.equal(bulkData.updated_count, 8);
  assert.equal(bulkData.channels[0].stream_url, "http://new-audio.host/newuser/newpass/999001");

  // 5. Disable one channel & verify public config excludes disabled channels while admin sees all
  const disableId = initialCfg.commentary_studio.channels[6].id;
  const disableRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/commentary-channels/${disableId}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ enabled: false }),
    }),
    env
  );
  assert.equal(disableRes.status, 200);

  const pubAfter = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubAfter.commentary_studio.channels.length, 7);
  assert.equal(pubAfter.commentary_studio.channels[0].short_label, "SSC 1");
  assert.equal(pubAfter.commentary_studio.channels.some((c) => c.id === disableId), false);

  const adminAfter = await (
    await handleRequest(
      new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", { headers: authHeader }),
      env
    )
  ).json();
  assert.equal(adminAfter.commentary_studio.channels.length, 8);

  // 6. Delete the created channel & toggle studio off
  const delRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/commentary-channels/${created.id}`, {
      method: "DELETE",
      headers: authHeader,
    }),
    env
  );
  assert.equal(delRes.status, 200);

  const toggleOff = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ commentary_studio: { enabled: false } }),
    }),
    env
  );
  assert.equal(toggleOff.status, 200);
  const pubDisabled = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubDisabled.commentary_studio.enabled, false);

  // 7. Rename Studio, customize welcome message, and tune sync parameters (with clamping)
  const tuneRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        commentary_studio: {
          enabled: true,
          title: "استوديو التعليق العربي",
          button_label: "التعليق",
          welcome_description: "اختر المعلق المفضل لديك واضبط التزامن بدقة.",
          show_welcome_dialog: false,
          auto_sync_enabled: false,
          periodic_resync_minutes: 99,
          drift_threshold_ms: 50,
          default_delay_step_ms: 250,
          auto_prompt_foreign_channels: true,
        },
      }),
    }),
    env
  );
  assert.equal(tuneRes.status, 200);
  const pubTuned = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubTuned.commentary_studio.enabled, true);
  assert.equal(pubTuned.commentary_studio.title, "استوديو التعليق العربي");
  assert.equal(pubTuned.commentary_studio.button_label, "التعليق");
  assert.equal(
    pubTuned.commentary_studio.welcome_description,
    "اختر المعلق المفضل لديك واضبط التزامن بدقة."
  );
  assert.equal(pubTuned.commentary_studio.show_welcome_dialog, false);
  assert.equal(pubTuned.commentary_studio.auto_sync_enabled, false);
  assert.equal(pubTuned.commentary_studio.periodic_resync_minutes, 30);
  assert.equal(pubTuned.commentary_studio.drift_threshold_ms, 150);
  assert.equal(pubTuned.commentary_studio.default_delay_step_ms, 250);
  assert.equal(pubTuned.commentary_studio.auto_prompt_foreign_channels, true);

  // 8. Partial toggle preserves rename & tuning fields
  const partialToggle = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ commentary_studio: { enabled: false } }),
    }),
    env
  );
  assert.equal(partialToggle.status, 200);
  const pubPreserved = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubPreserved.commentary_studio.enabled, false);
  assert.equal(pubPreserved.commentary_studio.title, "استوديو التعليق العربي");
  assert.equal(pubPreserved.commentary_studio.button_label, "التعليق");
  assert.equal(pubPreserved.commentary_studio.default_delay_step_ms, 250);
});

test("White-label reseller creation with custom logo/colors and admin logo-proxy validation", async () => {
  const env = createTestEnv();
  const authHeader = { Authorization: `Bearer ${env.ADMIN_TOKEN}`, "Content-Type": "application/json" };

  // 1. Create a reseller brand with custom theme colors & logo in a single POST
  const createRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        brand_id: "royal_vision",
        app_name: "Royal Vision TV",
        inside_logo_url: "https://cdn.example.com/royal-logo.png",
        theme: {
          default_preset: "custom",
          custom_theme_name: "Royal Gold",
          background_hex: "#0E0C07",
          surface_hex: "#1C1810",
          primary_hex: "#F59E0B",
          secondary_hex: "#FDE68A",
        },
        hosts: ["http://royal.example.com"],
      }),
    }),
    env
  );
  assert.equal(createRes.status, 201);

  const pubRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/royal_vision?fresh=1"),
    env
  );
  assert.equal(pubRes.status, 200);
  const cfg = await pubRes.json();
  assert.equal(cfg.brand_id, "royal_vision");
  assert.equal(cfg.app_name, "Royal Vision TV");
  assert.equal(cfg.inside_logo_url, "https://cdn.example.com/royal-logo.png");
  assert.equal(cfg.theme.default_preset, "custom");
  assert.equal(cfg.theme.custom_theme_name, "Royal Gold");
  assert.equal(cfg.theme.background_hex, "#0E0C07");
  assert.equal(cfg.theme.surface_hex, "#1C1810");
  assert.equal(cfg.theme.primary_hex, "#F59E0B");
  assert.equal(cfg.theme.secondary_hex, "#FDE68A");

  // 2. Admin logo-proxy rejects unauthenticated requests, HTTP URLs, and private IPs
  const unauthProxy = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/logo-proxy?url=https://cdn.example.com/logo.png"),
    env
  );
  assert.equal(unauthProxy.status, 401);

  const privateIpProxy = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/logo-proxy?url=https://192.168.1.5/logo.png", {
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
    }),
    env
  );
  assert.equal(privateIpProxy.status, 400);

  const httpProxy = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/logo-proxy?url=http://cdn.example.com/logo.png", {
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
    }),
    env
  );
  assert.equal(httpProxy.status, 400);

  // 3. Admin logo-proxy returns valid HTTPS image bytes
  const mockFetch = async () =>
    new Response(new Uint8Array([137, 80, 78, 71]), {
      status: 200,
      headers: { "Content-Type": "image/png" },
    });
  const okProxy = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/logo-proxy?url=https://cdn.example.com/logo.png", {
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
    }),
    env,
    null,
    mockFetch
  );
  assert.equal(okProxy.status, 200);
  assert.equal(okProxy.headers.get("Content-Type"), "image/png");
  const bytes = new Uint8Array(await okProxy.arrayBuffer());
  assert.deepEqual(Array.from(bytes), [137, 80, 78, 71]);
});

test("TMDB API key, proxy hosts, ByeDPI flag, announcement banner & support config persist via admin PUT and return on public config", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  const putRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/arena_live", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        tmdb_api_key: "77db3c693088e47469e0df1feebb4a4c",
        proxy_hosts: ["https://cdn.sharkbh.online:443/path", "backup.sharkbh.online", "cdn.sharkbh.online"],
        byedpi_available: false,
        announcement_banner: "Live Derby Tonight at 21:00",
        support: {
          whatsapp: "+97333001122",
          telegram: "https://t.me/arenalive",
          website: "https://arenalive.example.com",
          message: "Contact Arena Live Support",
        },
      }),
    }),
    env
  );
  assert.equal(putRes.status, 200);

  const pubRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/arena_live?fresh=1"),
    env
  );
  assert.equal(pubRes.status, 200);
  const pub = await pubRes.json();
  assert.equal(pub.tmdb_api_key, "77db3c693088e47469e0df1feebb4a4c");
  assert.deepEqual(pub.proxy_hosts, ["cdn.sharkbh.online", "backup.sharkbh.online"]);
  assert.equal(pub.byedpi_available, false);
  assert.equal(pub.announcement_banner, "Live Derby Tonight at 21:00");
  assert.deepEqual(pub.support, {
    whatsapp: "+97333001122",
    telegram: "https://t.me/arenalive",
    website: "https://arenalive.example.com",
    message: "Contact Arena Live Support",
  });

  // Clearing tmdb_api_key explicitly blanks it rather than retaining old value
  const clearRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/arena_live", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ tmdb_api_key: "" }),
    }),
    env
  );
  assert.equal(clearRes.status, 200);
  const afterClear = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/arena_live?fresh=1"), env)
  ).json();
  assert.equal(afterClear.tmdb_api_key, "");
  assert.equal(afterClear.byedpi_available, false);
  assert.equal(afterClear.live_stream_format, "hls");
});

test("live_stream_format defaults to hls and supports m3u8 and ts updates via admin PUT", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  const initial = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/arena_live?fresh=1"), env)
  ).json();
  assert.equal(initial.live_stream_format, "hls");

  // Switch to m3u8
  const m3u8Res = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/arena_live", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ live_stream_format: "m3u8" }),
    }),
    env
  );
  assert.equal(m3u8Res.status, 200);
  const afterM3u8 = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/arena_live?fresh=1"), env)
  ).json();
  assert.equal(afterM3u8.live_stream_format, "m3u8");

  // Switch to ts (via alias mpeg_ts)
  const tsRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/arena_live", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ live_stream_format: "mpeg_ts" }),
    }),
    env
  );
  assert.equal(tsRes.status, 200);
  const afterTs = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/arena_live?fresh=1"), env)
  ).json();
  assert.equal(afterTs.live_stream_format, "ts");

  // Invalid value preserves existing
  const invalidRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/arena_live", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ live_stream_format: "rtmp" }),
    }),
    env
  );
  assert.equal(invalidRes.status, 200);
  const afterInvalid = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/arena_live?fresh=1"), env)
  ).json();
  assert.equal(afterInvalid.live_stream_format, "ts");
});

test("Hierarchical Brand Sub-Cards: CRUD, 1-level nesting guard, parent hide, container activation, and cascade delete", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  // 1) Create a Main Card as a draft container (0 categories initially)
  const mainRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "Netflix",
        content_type: "vod",
        surface_scope: "movies",
        show_on_home: true,
        category_ids: [],
        enabled: false,
      }),
    }),
    env
  );
  assert.equal(mainRes.status, 201);
  const netflixMain = await mainRes.json();
  assert.equal(netflixMain.parent_card_id, null);

  // 2) Add two Sub-Cards under Netflix (even with different content_types: vod + series)
  const kidsRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        parent_card_id: netflixMain.id,
        title: "Netflix Kids",
        content_type: "vod",
        show_on_home: true, // should be forced false for sub-cards
        category_ids: ["101"],
        sort_order: 0,
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(kidsRes.status, 201);
  const kidsCard = await kidsRes.json();
  assert.equal(kidsCard.parent_card_id, netflixMain.id);
  assert.equal(kidsCard.surface_scope, "movies");
  assert.equal(kidsCard.show_on_home, false);

  const actionRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        parent_card_id: netflixMain.id,
        title: "Netflix Series",
        content_type: "series",
        category_ids: ["202"],
        sort_order: 1,
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(actionRes.status, 201);
  const seriesSub = await actionRes.json();
  assert.equal(seriesSub.parent_card_id, netflixMain.id);
  assert.equal(seriesSub.surface_scope, "movies");
  assert.equal(seriesSub.content_type, "series");

  // 3) Reject 2nd-level nesting (Sub-Card under a Sub-Card)
  const deepRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        parent_card_id: kidsCard.id,
        title: "Too Deep",
        content_type: "vod",
        category_ids: ["303"],
        enabled: true,
      }),
    }),
    env
  );
  assert.equal(deepRes.status, 400);

  // 4) While Main Card is disabled, public config MUST hide its Sub-Cards too
  const pubHidden = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubHidden.brand_cards.length, 0);

  // 5) Enable the Main Card with 0 direct categories — succeeds because it has enabled Sub-Cards!
  const enableMainRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/cards/${netflixMain.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ enabled: true }),
    }),
    env
  );
  assert.equal(enableMainRes.status, 200);

  const pubVisible = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubVisible.brand_cards.length, 3);
  const subCardsInPub = pubVisible.brand_cards.filter((c) => c.parent_card_id === netflixMain.id);
  assert.deepEqual(
    subCardsInPub.map((c) => c.title),
    ["Netflix Kids", "Netflix Series"]
  );

  // 6) Deleting Main Card cascades and removes its Sub-Cards
  const delRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/cards/${netflixMain.id}`, {
      method: "DELETE",
      headers: authHeader,
    }),
    env
  );
  assert.equal(delRes.status, 200);
  const delPayload = await delRes.json();
  assert.equal(delPayload.deleted_subcards, 2);

  const listAfter = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      headers: authHeader,
    }), env)
  ).json();
  assert.equal(listAfter.cards.length, 0);
});

test("Featured Match Event Strip, Kids Profile Catalog Controls, Config Backups & Restore, and Clone Brand", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  // 1) Create Main Card + Sub-Card so Kids Profile & Clone can reference them
  const mainCard = await (
    await handleRequest(
      new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
        method: "POST",
        headers: authHeader,
        body: JSON.stringify({
          title: "Netflix",
          content_type: "vod",
          surface_scope: "movies",
          show_on_home: true,
          category_ids: ["10"],
          enabled: true,
        }),
      }),
      env
    )
  ).json();

  const kidsSub = await (
    await handleRequest(
      new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
        method: "POST",
        headers: authHeader,
        body: JSON.stringify({
          parent_card_id: mainCard.id,
          title: "Netflix Kids",
          content_type: "vod",
          category_ids: ["101"],
          enabled: true,
        }),
      }),
      env
    )
  ).json();

  // 2) Save Featured Match / Event Strip + Kids Profile Controls
  const putRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        featured_event: {
          enabled: true,
          badge: "LIVE NOW",
          title: "Real Madrid vs Barcelona",
          subtitle: "El Clasico · 21:00",
          channel_id: "180321",
          channel_name: "beIN Sports 1 4K",
          cta_label: "Watch Live",
        },
        kids_profile: {
          enabled: true,
          home_live_category_id: "420",
          live_category_ids: ["420", "421"],
          vod_category_ids: ["101"],
          series_category_ids: ["204"],
          brand_card_ids: [kidsSub.id],
        },
      }),
    }),
    env
  );
  assert.equal(putRes.status, 200);

  const pubCfg = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubCfg.featured_event.enabled, true);
  assert.equal(pubCfg.featured_event.title, "Real Madrid vs Barcelona");
  assert.equal(pubCfg.featured_event.channel_id, "180321");
  assert.equal(pubCfg.kids_profile.enabled, true);
  assert.equal(pubCfg.kids_profile.home_live_category_id, "420");
  assert.deepEqual(pubCfg.kids_profile.live_category_ids, ["420", "421"]);
  assert.deepEqual(pubCfg.kids_profile.vod_category_ids, ["101"]);
  assert.deepEqual(pubCfg.kids_profile.series_category_ids, ["204"]);
  assert.deepEqual(pubCfg.kids_profile.brand_card_ids, [kidsSub.id]);

  // 3) Create a manual backup snapshot, mutate title, then restore snapshot
  const snapRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/backups", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({ label: "Before Derby Change" }),
    }),
    env
  );
  assert.equal(snapRes.status, 201);
  const snap = await snapRes.json();
  assert.equal(snap.label, "Before Derby Change");
  assert.equal(snap.card_count, 2);

  // Mutate title and disable event strip
  await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        featured_event: { enabled: false, title: "Changed Title" },
      }),
    }),
    env
  );
  const afterMutate = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(afterMutate.featured_event.enabled, false);

  // Restore snapshot
  const restoreRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/backups/${snap.id}/restore`, {
      method: "POST",
      headers: authHeader,
    }),
    env
  );
  assert.equal(restoreRes.status, 200);
  const afterRestore = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(afterRestore.featured_event.enabled, true);
  assert.equal(afterRestore.featured_event.title, "Real Madrid vs Barcelona");
  assert.equal(afterRestore.brand_cards.length, 2);
  // Kids brand_card_id remapped to the restored sub-card ID
  const restoredSub = afterRestore.brand_cards.find((c) => c.title === "Netflix Kids");
  assert.ok(restoredSub);
  assert.deepEqual(afterRestore.kids_profile.brand_card_ids, [restoredSub.id]);

  // 4) Clone Brand Setup into a brand-new brand with sub-cards & kids card remapping
  const cloneRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/clone", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        target_brand_id: "sports_plus",
        app_name: "Sports Plus TV",
        copy_cards: true,
        copy_theme: true,
        copy_kids: true,
        copy_featured_event: true,
        copy_commentary: true,
      }),
    }),
    env
  );
  assert.equal(cloneRes.status, 201);
  const cloned = await cloneRes.json();
  assert.equal(cloned.brand_id, "sports_plus");
  assert.equal(cloned.app_name, "Sports Plus TV");
  assert.equal(cloned.featured_event.title, "Real Madrid vs Barcelona");
  assert.equal(cloned.kids_profile.home_live_category_id, "420");
  assert.deepEqual(cloned.kids_profile.live_category_ids, ["420", "421"]);
  assert.equal(cloned.brand_cards.length, 2);
  const clonedMain = cloned.brand_cards.find((c) => c.title === "Netflix");
  const clonedSub = cloned.brand_cards.find((c) => c.title === "Netflix Kids");
  assert.ok(clonedMain && clonedSub);
  assert.equal(clonedSub.parent_card_id, clonedMain.id);
  assert.deepEqual(cloned.kids_profile.brand_card_ids, [clonedSub.id]);
});

test("Event Strip Live Channel Picker fetches from upstream, caches by category, and filters by search query", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Configure media server credentials for meem_tv
  await env.DB.prepare(
    "UPDATE brands SET catalog_host = ?, catalog_username = ?, catalog_password = ? WHERE brand_id = ?"
  )
    .bind("https://iptv.example.com", "demo", "secret", "meem_tv")
    .run();

  const fakeFetch = async (url) => {
    const u = String(url);
    if (u.includes("action=get_live_streams") && u.includes("category_id=55")) {
      return new Response(
        JSON.stringify([
          { stream_id: 180321, name: "beIN Sports 1 4K", stream_icon: "https://cdn.example.com/bein1.png", category_id: "55" },
          { stream_id: 180322, name: "beIN Sports 2 HD", stream_icon: "https://cdn.example.com/bein2.png", category_id: "55" },
        ]),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
    if (u.includes("action=get_live_streams")) {
      return new Response(
        JSON.stringify([
          { stream_id: 180321, name: "beIN Sports 1 4K", stream_icon: "https://cdn.example.com/bein1.png", category_id: "55" },
          { stream_id: 290100, name: "SSC 1 HD", stream_icon: "https://cdn.example.com/ssc1.png", category_id: "66" },
        ]),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
    return new Response("[]", { status: 200 });
  };

  // 1) Fetch specific category -> hits upstream and caches
  const catRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/live-channels", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({ category_id: "55" }),
    }),
    env,
    null,
    fakeFetch
  );
  assert.equal(catRes.status, 200);
  const catData = await catRes.json();
  assert.equal(catData.source, "live");
  assert.equal(catData.items.length, 2);
  assert.equal(catData.items[0].id, "180321");
  assert.equal(catData.items[0].name, "beIN Sports 1 4K");

  // 2) Fetch "all" with query -> reads from D1 cache and filters
  const cachedRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/catalog/live-channels", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({ category_id: "all", query: "4k" }),
    }),
    env,
    null,
    fakeFetch
  );
  assert.equal(cachedRes.status, 200);
  const cachedData = await cachedRes.json();
  assert.equal(cachedData.source, "cache");
  assert.equal(cachedData.items.length, 1);
  assert.equal(cachedData.items[0].id, "180321");
});

test("Cross-host partner brand linking and cross_host_enabled card flags round-trip in public & admin APIs", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  // Migration 0016 auto-links seeded meem_tv <-> arena_live
  const initialMeemRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"),
    env
  );
  assert.equal(initialMeemRes.status, 200);
  const initialMeem = await initialMeemRes.json();
  assert.deepEqual(initialMeem.linked_brand_ids, ["arena_live"]);

  // Update arena_live with custom IPTV hosts
  const updateArenaRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/arena_live", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        hosts: ["http://arena-iptv.example.com", "http://arena-backup.example.com"],
      }),
    }),
    env
  );
  assert.equal(updateArenaRes.status, 200);

  // Update meem_tv linked_brand_ids (self brand_id & duplicates stripped automatically)
  const updateMeemRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv", {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        linked_brand_ids: ["arena_live", "meem_tv", "arena_live"],
      }),
    }),
    env
  );
  assert.equal(updateMeemRes.status, 200);
  const updatedMeem = await updateMeemRes.json();
  assert.deepEqual(updatedMeem.linked_brand_ids, ["arena_live"]);
  assert.equal(updatedMeem.partner_brands.length, 1);
  assert.equal(updatedMeem.partner_brands[0].brand_id, "arena_live");
  assert.deepEqual(updatedMeem.partner_brands[0].hosts, [
    "http://arena-iptv.example.com",
    "http://arena-backup.example.com",
  ]);

  // Create a cross-host shared card on meem_tv
  const createCardRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/cards", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        title: "beIN Sports",
        content_type: "live",
        surface_scope: "live",
        category_ids: ["10", "11"],
        enabled: true,
        cross_host_enabled: true,
        cross_host_key: "BeIN Sports!!",
      }),
    }),
    env
  );
  assert.equal(createCardRes.status, 201);
  const createdCard = await createCardRes.json();
  assert.equal(createdCard.cross_host_enabled, true);
  assert.equal(createdCard.cross_host_key, "bein-sports");

  // Verify public config exposes partner_brands + card cross_host fields
  const pubRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"),
    env
  );
  assert.equal(pubRes.status, 200);
  const pub = await pubRes.json();
  assert.deepEqual(pub.linked_brand_ids, ["arena_live"]);
  assert.equal(pub.partner_brands.length, 1);
  assert.equal(pub.partner_brands[0].brand_id, "arena_live");
  const beinCard = pub.brand_cards.find((c) => c.id === createdCard.id);
  assert.ok(beinCard);
  assert.equal(beinCard.cross_host_enabled, true);
  assert.equal(beinCard.cross_host_key, "bein-sports");

  // Toggle cross_host_enabled off via PUT card
  const toggleRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/cards/${createdCard.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ cross_host_enabled: false }),
    }),
    env
  );
  assert.equal(toggleRes.status, 200);
  const toggled = await toggleRes.json();
  assert.equal(toggled.cross_host_enabled, false);
  assert.equal(toggled.cross_host_key, "bein-sports");
});

test("Profile Avatars: R2 avatars upload, CRUD, replacing artwork, default Main/Kids uniqueness, and public config", async () => {
  const env = createTestEnv();
  const authHeader = {
    Authorization: `Bearer ${env.ADMIN_TOKEN}`,
    "Content-Type": "application/json",
  };

  // 1) Upload a WebP avatar to the 'avatars' R2 folder
  const form = new FormData();
  form.append("brand_id", "meem_tv");
  form.append("folder", "avatars");
  form.append("file", new File([new Uint8Array([82, 73, 70, 70, 1, 2, 3, 4])], "man-main.webp", { type: "image/webp" }));
  const uploadRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/upload", {
      method: "POST",
      headers: { Authorization: `Bearer ${env.ADMIN_TOKEN}` },
      body: form,
    }),
    env
  );
  assert.equal(uploadRes.status, 201);
  const uploaded = await uploadRes.json();
  assert.ok(uploaded.key.startsWith("meem_tv/avatars/"));
  assert.ok(uploaded.url.includes("/assets/meem_tv/avatars/"));

  // 2) Create Main default, Kids default, and an extra avatar
  const mainRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/avatars", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        avatar_key: "man_main",
        label: "Classic Man",
        image_url: uploaded.url,
        is_kids: false,
        is_default_main: true,
        sort_order: 0,
      }),
    }),
    env
  );
  assert.equal(mainRes.status, 201);
  const mainAv = await mainRes.json();
  assert.equal(mainAv.avatar_key, "man_main");
  assert.equal(mainAv.is_default_main, true);

  const kidsRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/avatars", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        avatar_key: "kid_main",
        label: "Kids Boy",
        image_url: "https://panel.example.com/assets/meem_tv/avatars/kid_main.webp",
        is_kids: true,
        is_default_kids: true,
        sort_order: 1,
      }),
    }),
    env
  );
  assert.equal(kidsRes.status, 201);
  const kidsAv = await kidsRes.json();
  assert.equal(kidsAv.is_default_kids, true);

  const girlRes = await handleRequest(
    new Request("https://panel.example.com/api/v1/admin/brands/meem_tv/avatars", {
      method: "POST",
      headers: authHeader,
      body: JSON.stringify({
        avatar_key: "girl_1",
        label: "Girl 1",
        image_url: "https://panel.example.com/assets/meem_tv/avatars/girl_1.webp",
        is_kids: false,
        sort_order: 2,
      }),
    }),
    env
  );
  assert.equal(girlRes.status, 201);
  const girlAv = await girlRes.json();

  // 3) Replace main avatar artwork live & switch default main to girl_1 to verify uniqueness
  const replaceRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/avatars/${mainAv.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({
        image_url: "https://panel.example.com/assets/meem_tv/avatars/man_main_v2.webp",
      }),
    }),
    env
  );
  assert.equal(replaceRes.status, 200);
  const replaced = await replaceRes.json();
  assert.equal(replaced.image_url, "https://panel.example.com/assets/meem_tv/avatars/man_main_v2.webp");
  assert.equal(replaced.is_default_main, true);

  const promoteRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/avatars/${girlAv.id}`, {
      method: "PUT",
      headers: authHeader,
      body: JSON.stringify({ is_default_main: true }),
    }),
    env
  );
  assert.equal(promoteRes.status, 200);

  // 4) Public config returns all 3 avatars with single default main (girl_1) & single default kids (kid_main)
  const pubCfg = await (
    await handleRequest(new Request("https://panel.example.com/api/v1/config/meem_tv?fresh=1"), env)
  ).json();
  assert.equal(pubCfg.profile_avatars.length, 3);
  assert.equal(pubCfg.profile_avatars.filter((a) => a.is_default_main).length, 1);
  assert.equal(pubCfg.profile_avatars.find((a) => a.is_default_main).avatar_key, "girl_1");
  assert.equal(pubCfg.profile_avatars.find((a) => a.is_default_kids).avatar_key, "kid_main");
  assert.equal(pubCfg.profile_avatars.find((a) => a.avatar_key === "man_main").image_url, "https://panel.example.com/assets/meem_tv/avatars/man_main_v2.webp");

  // 5) Delete avatar removes it cleanly
  const delRes = await handleRequest(
    new Request(`https://panel.example.com/api/v1/admin/brands/meem_tv/avatars/${kidsAv.id}`, {
      method: "DELETE",
      headers: authHeader,
    }),
    env
  );
  assert.equal(delRes.status, 200);
  const delPayload = await delRes.json();
  assert.equal(delPayload.avatars.length, 2);
});










