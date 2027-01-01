import test from "node:test";
import assert from "node:assert/strict";
import { handleRequest } from "../dist/_worker.js";

function createFakeD1() {
  const sessions = new Map();
  const brands = new Map([
    [
      "arena_live",
      {
        brand_id: "arena_live",
        app_name: "Arena Live",
        background_hex: "#0A0C10",
        surface_hex: "#161B24",
        primary_hex: "#FF4D4D",
        secondary_hex: "#FFB020",
      },
    ],
  ]);

  return {
    sessions,
    prepare(sql) {
      const normalized = sql.replace(/\s+/g, " ").trim();
      return {
        args: [],
        bind(...args) {
          this.args = args;
          return this;
        },
        async first() {
          if (normalized.includes("FROM brands WHERE brand_id = ?")) {
            return brands.get(this.args[0]) || null;
          }
          if (normalized.includes("FROM qr_pairing_sessions WHERE token = ?")) {
            const row = sessions.get(this.args[0]);
            return row ? { ...row } : null;
          }
          return null;
        },
        async run() {
          if (normalized.startsWith("DELETE FROM qr_pairing_sessions WHERE expires_at < ?")) {
            const cutoff = Number(this.args[0]);
            for (const [token, row] of sessions.entries()) {
              if (Number(row.expires_at) < cutoff) sessions.delete(token);
            }
            return { success: true };
          }
          if (normalized.startsWith("DELETE FROM qr_pairing_sessions WHERE token = ? AND poll_secret = ?")) {
            const [token, secret] = this.args;
            const row = sessions.get(token);
            if (row && row.poll_secret === secret) sessions.delete(token);
            return { success: true };
          }
          if (normalized.startsWith("INSERT INTO qr_pairing_sessions")) {
            const [token, poll_secret, brand_id, lang, created_at, expires_at] = this.args;
            sessions.set(token, {
              token,
              poll_secret,
              brand_id,
              lang,
              status: "pending",
              username: null,
              password: null,
              error_message: null,
              created_at,
              expires_at,
            });
            return { success: true };
          }
          if (normalized.includes("SET status = 'submitted'")) {
            const [username, password, token, nowMs] = this.args;
            const row = sessions.get(token);
            if (row && Number(row.expires_at) > Number(nowMs)) {
              row.status = "submitted";
              row.username = username;
              row.password = password;
              row.error_message = null;
            }
            return { success: true };
          }
          if (normalized.includes("SET status = 'authenticating'")) {
            const [token, secret] = this.args;
            const row = sessions.get(token);
            if (row && row.poll_secret === secret && row.status === "submitted") {
              row.status = "authenticating";
              row.username = null;
              row.password = null;
            }
            return { success: true };
          }
          if (normalized.includes("SET status = ?")) {
            const [status, error_message, token, secret] = this.args;
            const row = sessions.get(token);
            if (row && row.poll_secret === secret) {
              row.status = status;
              row.username = null;
              row.password = null;
              row.error_message = error_message;
            }
            return { success: true };
          }
          return { success: true };
        },
      };
    },
  };
}

test("Dedicated Pages worker exposes NO admin routes and serves clean landing page on /", async () => {
  const env = { DB: createFakeD1() };
  const origin = "https://tv-quick-login.pages.dev";

  const rootRes = await handleRequest(new Request(`${origin}/`), env);
  assert.equal(rootRes.status, 200);
  const rootHtml = await rootRes.text();
  assert.match(rootHtml, /TV Quick Sign-In/);
  assert.doesNotMatch(rootHtml, /admin|control panel|hamodchk/i);

  const adminRes = await handleRequest(new Request(`${origin}/api/v1/admin/brands`), env);
  assert.equal(adminRes.status, 404);
});

test("Dedicated Pages worker completes full QR pairing lifecycle and wipes credentials immediately", async () => {
  const db = createFakeD1();
  const env = { DB: db };
  const origin = "https://tv-quick-login.pages.dev";

  const created = await (
    await handleRequest(
      new Request(`${origin}/api/v1/qr-pairing/session`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ brandId: "arena_live", lang: "ar" }),
      }),
      env
    )
  ).json();

  assert.equal(created.pair_url, `${origin}/pair?t=${created.token}`);
  assert.doesNotMatch(created.pair_url, /hamodchk|control-panel/i);

  const pageHtml = await (await handleRequest(new Request(created.pair_url), env)).text();
  assert.match(pageHtml, /Arena <span>Live<\/span>/);
  assert.match(pageHtml, /dir="rtl"/);

  await handleRequest(
    new Request(`${origin}/api/v1/qr-pairing/submit`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ token: created.token, username: "u1", password: "p1" }),
    }),
    env
  );

  const poll = await (
    await handleRequest(
      new Request(`${origin}/api/v1/qr-pairing/poll?t=${created.token}`, {
        headers: { "X-Pairing-Secret": created.poll_secret },
      }),
      env
    )
  ).json();
  assert.equal(poll.username, "u1");
  assert.equal(poll.password, "p1");
  assert.equal(db.sessions.get(created.token).password, null);
});
