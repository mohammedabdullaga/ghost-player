/**
 * Standalone Cloudflare Pages Worker (`tv-quick-login.pages.dev`) for Cross-Network QR Login.
 *
 * Security & Isolation invariants:
 * - Hosted on a dedicated brand-neutral `*.pages.dev` domain with ZERO admin panel UI or admin routes.
 * - Shares D1 (`meem-control-db`) read-only for brand visual themes (`brands`) and read/write
 *   exclusively for ephemeral `qr_pairing_sessions` rows.
 * - `poll_secret` (128-bit hex) is returned ONLY to the TV on session creation and required via
 *   `X-Pairing-Secret` on TV poll/result/delete endpoints.
 * - Submitted credentials (`username`, `password`) are NEVER exposed on public endpoints and are
 *   immediately wiped to NULL in D1 as soon as the TV claims them.
 */

export const QR_PAIRING_TTL_MS = 5 * 60 * 1000;
const TOKEN_REGEX = /^[a-f0-9]{16,64}$/i;
const SECRET_REGEX = /^[a-f0-9]{16,128}$/i;
const BRAND_ID_REGEX = /^[a-z0-9][a-z0-9_-]{1,47}$/;
const HEX_COLOR_REGEX = /^#[0-9A-Fa-f]{6}$/;

const NO_STORE_HEADERS = Object.freeze({
  "Cache-Control": "no-store, no-cache, must-revalidate",
  Pragma: "no-cache",
  "Referrer-Policy": "no-referrer",
  "X-Content-Type-Options": "nosniff",
  "X-Robots-Tag": "noindex, nofollow",
});

const DEFAULT_BRAND_VISUAL = Object.freeze({
  brand_id: "meem_tv",
  app_name: "TV Sign-In",
  background_hex: "#0B0E14",
  surface_hex: "#1A202C",
  primary_hex: "#00D2C4",
  secondary_hex: "#00E5FF",
});

function getCorsHeaders(request) {
  const origin = request.headers.get("Origin");
  if (!origin) return {};
  return {
    "Access-Control-Allow-Origin": origin,
    "Access-Control-Allow-Methods": "GET, POST, DELETE, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, X-Pairing-Secret",
    Vary: "Origin",
  };
}

function generateHexToken(byteCount) {
  const bytes = new Uint8Array(byteCount);
  crypto.getRandomValues(bytes);
  let out = "";
  for (let i = 0; i < bytes.length; i += 1) {
    out += bytes[i].toString(16).padStart(2, "0");
  }
  return out;
}

function constantTimeEquals(a, b) {
  const left = String(a || "");
  const right = String(b || "");
  if (!left || left.length !== right.length) return false;
  let diff = 0;
  for (let i = 0; i < left.length; i += 1) {
    diff |= left.charCodeAt(i) ^ right.charCodeAt(i);
  }
  return diff === 0;
}

function escapeHtml(value) {
  return String(value ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function normalizeBrandId(raw) {
  const cleaned = String(raw || "").trim().toLowerCase();
  return BRAND_ID_REGEX.test(cleaned) ? cleaned : "meem_tv";
}

function normalizeLang(raw) {
  const cleaned = String(raw || "").trim().toLowerCase();
  return cleaned.startsWith("ar") ? "ar" : "en";
}

function sanitizeHex(value, fallback) {
  const cleaned = String(value || "").trim();
  return HEX_COLOR_REGEX.test(cleaned) ? cleaned : fallback;
}

function sanitizeToken(raw) {
  const cleaned = String(raw || "").trim();
  return TOKEN_REGEX.test(cleaned) ? cleaned : "";
}

function sanitizeSecret(raw) {
  const cleaned = String(raw || "").trim();
  return SECRET_REGEX.test(cleaned) ? cleaned : "";
}

function jsonNoStore(data, status = 200, corsHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      ...NO_STORE_HEADERS,
      ...corsHeaders,
    },
  });
}

function htmlNoStore(html, status = 200) {
  return new Response(html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      ...NO_STORE_HEADERS,
    },
  });
}

async function parseRequestPayload(request) {
  const contentType = String(request.headers.get("content-type") || "").toLowerCase();
  if (contentType.includes("application/json")) {
    try {
      const parsed = await request.json();
      return parsed && typeof parsed === "object" ? parsed : {};
    } catch {
      return {};
    }
  }
  if (contentType.includes("application/x-www-form-urlencoded")) {
    try {
      const raw = await request.text();
      return Object.fromEntries(new URLSearchParams(raw).entries());
    } catch {
      return {};
    }
  }
  if (contentType.includes("multipart/form-data")) {
    try {
      const formData = await request.formData();
      const out = {};
      for (const [k, v] of formData.entries()) {
        if (typeof v === "string") out[k] = v;
      }
      return out;
    } catch {
      return {};
    }
  }
  try {
    const raw = await request.text();
    if (!raw.trim()) return {};
    if (raw.trim().startsWith("{")) {
      return JSON.parse(raw);
    }
    return Object.fromEntries(new URLSearchParams(raw).entries());
  } catch {
    return {};
  }
}

async function loadBrandVisual(db, brandId) {
  const normalized = normalizeBrandId(brandId);
  const fallbackName =
    normalized === "arena_live"
      ? "Arena Live"
      : normalized === "meem_tv"
        ? "MeeM TV"
        : DEFAULT_BRAND_VISUAL.app_name;

  if (!db) {
    return { ...DEFAULT_BRAND_VISUAL, brand_id: normalized, app_name: fallbackName };
  }
  try {
    const row = await db
      .prepare(
        "SELECT brand_id, app_name, background_hex, surface_hex, primary_hex, secondary_hex FROM brands WHERE brand_id = ?"
      )
      .bind(normalized)
      .first();
    if (!row) {
      return { ...DEFAULT_BRAND_VISUAL, brand_id: normalized, app_name: fallbackName };
    }
    return {
      brand_id: row.brand_id || normalized,
      app_name: String(row.app_name || "").trim() || fallbackName,
      background_hex: sanitizeHex(row.background_hex, DEFAULT_BRAND_VISUAL.background_hex),
      surface_hex: sanitizeHex(row.surface_hex, DEFAULT_BRAND_VISUAL.surface_hex),
      primary_hex: sanitizeHex(row.primary_hex, DEFAULT_BRAND_VISUAL.primary_hex),
      secondary_hex: sanitizeHex(row.secondary_hex, DEFAULT_BRAND_VISUAL.secondary_hex),
    };
  } catch {
    return { ...DEFAULT_BRAND_VISUAL, brand_id: normalized, app_name: fallbackName };
  }
}

function brandMonogram(appName) {
  const trimmed = String(appName || "T").trim();
  return trimmed ? trimmed.charAt(0).toUpperCase() : "T";
}

function brandWordmarkHtml(appName) {
  const parts = String(appName || "TV Sign-In").trim().split(/\s+/);
  const first = escapeHtml(parts[0] || "TV");
  const rest = escapeHtml(parts.slice(1).join(" "));
  return rest ? `${first} <span>${rest}</span>` : first;
}

function hexToRgbTuple(hex) {
  const clean = hex.replace("#", "");
  if (clean.length !== 6) return "0, 210, 196";
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `${r}, ${g}, ${b}`;
}

function renderLandingPage(lang) {
  const isAr = lang === "ar";
  const title = isAr ? "تسجيل الدخول السريع للتلفزيون" : "TV Quick Sign-In";
  const desc = isAr
    ? "امسح رمز QR الظاهر على شاشة التلفزيون بكاميرا هاتفك لفتح صفحة تسجيل الدخول الآمنة."
    : "Scan the QR code displayed on your TV screen with your phone camera to open your secure sign-in link.";
  return `<!doctype html>
<html lang="${isAr ? "ar" : "en"}" dir="${isAr ? "rtl" : "ltr"}">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
  <meta name="robots" content="noindex, nofollow">
  <title>${escapeHtml(title)}</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      background: #0B0E14;
      color: #F4F7FB;
      min-height: 100dvh;
      display: grid;
      place-items: center;
      padding: 24px;
    }
    .box {
      max-width: 380px;
      width: 100%;
      background: #141A26;
      border: 1px solid rgba(255,255,255,0.09);
      border-radius: 22px;
      padding: 32px 24px;
      text-align: center;
    }
    .icon {
      width: 56px;
      height: 56px;
      margin: 0 auto 16px;
      border-radius: 16px;
      background: rgba(0, 210, 196, 0.14);
      border: 1px solid rgba(0, 210, 196, 0.35);
      color: #00D2C4;
      display: grid;
      place-items: center;
      font-size: 24px;
      font-weight: 800;
    }
    h1 { font-size: 20px; font-weight: 800; margin-bottom: 10px; }
    p { font-size: 13.5px; color: #9AA7BC; line-height: 1.6; }
  </style>
</head>
<body>
  <div class="box">
    <div class="icon">TV</div>
    <h1>${escapeHtml(title)}</h1>
    <p>${escapeHtml(desc)}</p>
  </div>
</body>
</html>`;
}

export function renderQrPairingPage({ brand, lang, token, state = "form", errorMessage = "" }) {
  const isAr = lang === "ar";
  const htmlLang = isAr ? "ar" : "en";
  const htmlDir = isAr ? "rtl" : "ltr";
  const appName = brand.app_name || DEFAULT_BRAND_VISUAL.app_name;
  const monogramHtml = escapeHtml(brandMonogram(appName));
  const wordmarkHtml = brandWordmarkHtml(appName);
  const bgHex = sanitizeHex(brand.background_hex, DEFAULT_BRAND_VISUAL.background_hex);
  const surfaceHex = sanitizeHex(brand.surface_hex, DEFAULT_BRAND_VISUAL.surface_hex);
  const primaryHex = sanitizeHex(brand.primary_hex, DEFAULT_BRAND_VISUAL.primary_hex);
  const secondaryHex = sanitizeHex(brand.secondary_hex, DEFAULT_BRAND_VISUAL.secondary_hex);
  const primaryRgb = hexToRgbTuple(primaryHex);
  const secondaryRgb = hexToRgbTuple(secondaryHex);

  const t = isAr
    ? {
        pageTitle: `${appName} — تسجيل الدخول على التلفزيون`,
        statusPill: "التلفزيون جاهز · اتصال سحابي",
        heading: "تسجيل الدخول على التلفزيون",
        subtitle: "أدخل بيانات اشتراكك لإرسالها بأمان إلى شاشة التلفزيون من أي شبكة.",
        usernameLabel: "اسم المستخدم",
        usernameHint: "أدخل اسم المستخدم",
        passwordLabel: "كلمة المرور",
        passwordHint: "أدخل كلمة المرور",
        submitText: "إرسال إلى التلفزيون",
        submittingText: "جارٍ الإرسال إلى التلفزيون…",
        verifyingText: "تم الإرسال — جارٍ تسجيل الدخول على التلفزيون…",
        securityHint: "اتصال HTTPS مشفر — يعمل من أي شبكة Wi-Fi أو بيانات جوال وتُحذف بياناتك فوراً بعد تسجيل الدخول.",
        noSubTitle: "ليس لديك اشتراك بعد؟",
        noSubDesc: "تواصل مع الموزع الخاص بك لتفعيل حسابك",
        togglePassLabel: "إظهار أو إخفاء كلمة المرور",
        successTitle: "تم تسجيل الدخول بنجاح!",
        successSubtitle: `تم التحقق من حسابك على شاشة التلفزيون. يمكنك الآن إغلاق هذه الصفحة والاستمتاع بـ ${appName}.`,
        successPill: "تم الإقران بنجاح",
        sentTitle: "تم الإرسال إلى التلفزيون",
        sentSubtitle: "تحقق من شاشة التلفزيون — جارٍ إتمام تسجيل الدخول الآن.",
        expiredTitle: "انتهت صلاحية الرمز",
        expiredSubtitle: "انتهت صلاحية رمز QR أو تم استخدامه بالفعل. امسح الرمز الجديد الظاهر على شاشة التلفزيون.",
        missingFieldsError: "يرجى إدخال اسم المستخدم وكلمة المرور.",
        defaultFailError: "فشل تسجيل الدخول على التلفزيون. تأكد من اسم المستخدم وكلمة المرور وحاول مرة أخرى.",
        networkError: "تعذر الاتصال بالخادم. تحقق من اتصال الإنترنت وحاول مجدداً.",
        switchLangLabel: "English",
        switchLangCode: "en",
      }
    : {
        pageTitle: `${appName} — TV Sign-In`,
        statusPill: "TV Ready · Cloud Relay",
        heading: "Sign in on your TV",
        subtitle: "Enter your subscription credentials to sign in on your TV from any network.",
        usernameLabel: "Username",
        usernameHint: "Enter username",
        passwordLabel: "Password",
        passwordHint: "Enter password",
        submitText: "Continue on TV",
        submittingText: "Sending to TV…",
        verifyingText: "Sent — signing in on your TV…",
        securityHint: "Encrypted HTTPS relay — works on any Wi-Fi or mobile data and wipes credentials immediately after sign-in.",
        noSubTitle: "Don't have a subscription yet?",
        noSubDesc: "Contact your provider to activate your account",
        togglePassLabel: "Toggle password visibility",
        successTitle: "You're signed in!",
        successSubtitle: `Your account is now active on your TV. You can close this page and enjoy ${appName}.`,
        successPill: "Signed in on TV",
        sentTitle: "Sent to your TV",
        sentSubtitle: "Check your TV screen — sign-in is completing now.",
        expiredTitle: "QR Code Expired",
        expiredSubtitle: "This QR code has expired or was already used. Please scan the fresh QR code on your TV.",
        missingFieldsError: "Please enter both username and password.",
        defaultFailError: "TV sign-in failed. Please check your username and password and try again.",
        networkError: "Connection error. Please check your internet connection and try again.",
        switchLangLabel: "العربية",
        switchLangCode: "ar",
      };

  const langToggleHref = token
    ? `/pair?t=${encodeURIComponent(token)}&lang=${t.switchLangCode}`
    : `/pair?lang=${t.switchLangCode}`;

  const clientConfigJson = JSON.stringify({
    token: token || "",
    submittingText: t.submittingText,
    verifyingText: t.verifyingText,
    submitText: t.submitText,
    missingFieldsError: t.missingFieldsError,
    defaultFailError: t.defaultFailError,
    networkError: t.networkError,
    expiredTitle: t.expiredTitle,
    expiredSubtitle: t.expiredSubtitle,
    sentTitle: t.sentTitle,
    sentSubtitle: t.sentSubtitle,
    successTitle: t.successTitle,
    successSubtitle: t.successSubtitle,
  }).replace(/</g, "\\u003c");

  const initialErrorHtml = errorMessage
    ? `<div class="error-banner visible" id="errorBanner" role="alert">${escapeHtml(errorMessage)}</div>`
    : `<div class="error-banner" id="errorBanner" role="alert"></div>`;

  let bodySection = "";
  if (state === "expired") {
    bodySection = `
      <div class="card center-card">
        <div class="state-icon warn-icon" aria-hidden="true">!</div>
        <h1>${escapeHtml(t.expiredTitle)}</h1>
        <p class="subtitle">${escapeHtml(t.expiredSubtitle)}</p>
      </div>
    `;
  } else if (state === "success") {
    bodySection = `
      <div class="card center-card">
        <div class="state-icon ok-icon" aria-hidden="true">✓</div>
        <h1>${escapeHtml(t.successTitle)}</h1>
        <p class="subtitle">${escapeHtml(t.successSubtitle)}</p>
        <div class="done-badge"><span class="dot"></span>${escapeHtml(t.successPill)}</div>
      </div>
    `;
  } else if (state === "sent") {
    bodySection = `
      <div class="card center-card">
        <div class="state-icon ok-icon" aria-hidden="true">✓</div>
        <h1>${escapeHtml(t.sentTitle)}</h1>
        <p class="subtitle">${escapeHtml(t.sentSubtitle)}</p>
      </div>
    `;
  } else {
    bodySection = `
      <div class="card" id="formCard">
        <h1>${escapeHtml(t.heading)}</h1>
        <p class="subtitle">${escapeHtml(t.subtitle)}</p>

        ${initialErrorHtml}

        <form id="pairForm" method="post" action="/pair/submit" autocomplete="on">
          <input type="hidden" name="token" value="${escapeHtml(token)}">
          <input type="hidden" name="lang" value="${escapeHtml(lang)}">

          <div class="field">
            <label for="username">${escapeHtml(t.usernameLabel)}</label>
            <div class="input-wrap">
              <input
                id="username"
                name="username"
                type="text"
                inputmode="text"
                autocomplete="username"
                autocapitalize="none"
                autocorrect="off"
                spellcheck="false"
                placeholder="${escapeHtml(t.usernameHint)}"
                required
              >
            </div>
          </div>

          <div class="field">
            <label for="password">${escapeHtml(t.passwordLabel)}</label>
            <div class="input-wrap">
              <input
                id="password"
                name="password"
                type="password"
                autocomplete="current-password"
                autocapitalize="none"
                autocorrect="off"
                spellcheck="false"
                placeholder="${escapeHtml(t.passwordHint)}"
                required
              >
              <button type="button" class="toggle-btn" id="togglePass" aria-label="${escapeHtml(t.togglePassLabel)}">
                <svg viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7Z"/>
                  <circle cx="12" cy="12" r="3"/>
                </svg>
              </button>
            </div>
          </div>

          <button type="submit" class="submit-btn" id="submitBtn">
            <span class="spinner" id="btnSpinner" aria-hidden="true"></span>
            <span id="btnLabel">${escapeHtml(t.submitText)}</span>
          </button>
        </form>

        <div class="security-note">
          <svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <rect width="18" height="11" x="3" y="11" rx="2" ry="2"/>
            <path d="M7 11V7a5 5 0 0 1 10 0v4"/>
          </svg>
          <span>${escapeHtml(t.securityHint)}</span>
        </div>
      </div>

      <div class="card center-card hidden" id="resultCard">
        <div class="state-icon ok-icon" id="resultIcon" aria-hidden="true">✓</div>
        <h1 id="resultTitle">${escapeHtml(t.successTitle)}</h1>
        <p class="subtitle" id="resultSubtitle">${escapeHtml(t.successSubtitle)}</p>
        <div class="done-badge" id="resultBadge"><span class="dot"></span>${escapeHtml(t.successPill)}</div>
      </div>

      <div class="footer-note">
        <strong>${escapeHtml(t.noSubTitle)}</strong>
        <span>${escapeHtml(t.noSubDesc)}</span>
      </div>
    `;
  }

  return `<!doctype html>
<html lang="${htmlLang}" dir="${htmlDir}">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
  <meta name="theme-color" content="${bgHex}">
  <meta name="robots" content="noindex, nofollow">
  <title>${escapeHtml(t.pageTitle)}</title>
  <style>
    :root {
      --bg: ${bgHex};
      --surface: ${surfaceHex};
      --border: rgba(255, 255, 255, 0.10);
      --accent: ${primaryHex};
      --accent-bright: ${secondaryHex};
      --accent-rgb: ${primaryRgb};
      --secondary-rgb: ${secondaryRgb};
      --ink-on-accent: #041314;
      --text-1: #F4F7FB;
      --text-2: #9AA7BC;
      --text-3: #6D7B92;
      --success: #34D399;
      --danger: #F87171;
    }
    * { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }
    html, body { min-height: 100%; }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "SF Pro Display", "Cairo", Roboto, sans-serif;
      background:
        radial-gradient(ellipse 80% 45% at 50% -10%, rgba(var(--accent-rgb), 0.18), transparent 65%),
        radial-gradient(circle at 85% 95%, rgba(var(--secondary-rgb), 0.09), transparent 45%),
        var(--bg);
      color: var(--text-1);
      min-height: 100dvh;
      display: flex;
      flex-direction: column;
      justify-content: center;
      align-items: center;
      padding: 24px 18px;
    }
    .shell { width: 100%; max-width: 420px; display: flex; flex-direction: column; gap: 16px; }
    .brand-bar { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 0 4px; }
    .brand { display: flex; align-items: center; gap: 9px; font-size: 20px; font-weight: 800; letter-spacing: -0.3px; }
    .brand-mark {
      width: 30px; height: 30px; border-radius: 9px;
      background: linear-gradient(135deg, var(--accent) 0%, var(--accent-bright) 100%);
      color: var(--ink-on-accent); display: grid; place-items: center;
      font-size: 14px; font-weight: 900;
      box-shadow: 0 4px 14px rgba(var(--accent-rgb), 0.30);
    }
    .brand span { color: var(--accent); }
    .top-actions { display: flex; align-items: center; gap: 8px; }
    .lang-btn {
      padding: 5px 10px; border-radius: 999px;
      background: rgba(255, 255, 255, 0.06); border: 1px solid var(--border);
      color: var(--text-2); font-size: 11px; font-weight: 700; text-decoration: none;
    }
    .status-pill {
      display: inline-flex; align-items: center; gap: 7px; padding: 5px 11px; border-radius: 999px;
      background: rgba(52, 211, 153, 0.11); border: 1px solid rgba(52, 211, 153, 0.25);
      color: var(--success); font-size: 11px; font-weight: 700;
    }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--success); box-shadow: 0 0 8px var(--success); }
    .card {
      background: linear-gradient(180deg, rgba(255,255,255,0.03), rgba(255,255,255,0.01)), var(--surface);
      border: 1px solid var(--border); border-radius: 24px; padding: 26px 22px;
      box-shadow: 0 22px 48px rgba(0, 0, 0, 0.42);
    }
    .center-card { text-align: center; display: flex; flex-direction: column; align-items: center; gap: 12px; padding: 34px 24px; }
    .hidden { display: none !important; }
    h1 { font-size: 22px; font-weight: 800; letter-spacing: -0.3px; margin-bottom: 6px; }
    .subtitle { color: var(--text-2); font-size: 13.5px; line-height: 1.55; margin-bottom: 20px; }
    .center-card .subtitle { margin-bottom: 6px; max-width: 310px; }
    .error-banner {
      display: none; margin-bottom: 16px; padding: 12px 14px; border-radius: 13px;
      background: rgba(248, 113, 113, 0.13); border: 1px solid rgba(248, 113, 113, 0.35);
      color: #FECACA; font-size: 13px; line-height: 1.45;
    }
    .error-banner.visible { display: block; }
    .field { margin-bottom: 15px; }
    label { display: block; font-size: 12.5px; font-weight: 700; color: var(--text-2); margin-bottom: 7px; }
    .input-wrap { position: relative; display: flex; align-items: center; }
    input[type="text"], input[type="password"] {
      width: 100%; height: 50px; border-radius: 14px; border: 1px solid var(--border);
      background: rgba(0, 0, 0, 0.28); color: var(--text-1); font-size: 15px; padding: 0 15px;
      outline: none; transition: border-color 0.16s ease, box-shadow 0.16s ease;
    }
    input[type="password"] { padding-inline-end: 46px; }
    input:focus { border-color: var(--accent); box-shadow: 0 0 0 3px rgba(var(--accent-rgb), 0.18); }
    .toggle-btn {
      position: absolute; inset-inline-end: 8px; width: 36px; height: 36px;
      border: none; border-radius: 10px; background: transparent; color: var(--text-2);
      display: grid; place-items: center; cursor: pointer;
    }
    .submit-btn {
      width: 100%; height: 52px; margin-top: 8px; border: none; border-radius: 15px;
      background: linear-gradient(135deg, var(--accent) 0%, var(--accent-bright) 100%);
      color: var(--ink-on-accent); font-size: 15.5px; font-weight: 800; cursor: pointer;
      display: inline-flex; align-items: center; justify-content: center; gap: 10px;
      box-shadow: 0 10px 26px rgba(var(--accent-rgb), 0.28);
      transition: opacity 0.15s ease, transform 0.1s ease;
    }
    .submit-btn:active { transform: scale(0.99); }
    .submit-btn:disabled { opacity: 0.72; cursor: wait; }
    .spinner {
      display: none; width: 17px; height: 17px; border-radius: 50%;
      border: 2.5px solid rgba(4, 19, 20, 0.25); border-top-color: var(--ink-on-accent);
      animation: spin 0.75s linear infinite;
    }
    .submit-btn.loading .spinner { display: inline-block; }
    @keyframes spin { to { transform: rotate(360deg); } }
    .security-note {
      margin-top: 18px; padding-top: 16px; border-top: 1px solid var(--border);
      display: flex; align-items: flex-start; gap: 9px; color: var(--text-3); font-size: 12px; line-height: 1.5;
    }
    .security-note svg { flex-shrink: 0; margin-top: 2px; color: var(--accent); }
    .state-icon {
      width: 62px; height: 62px; border-radius: 50%; display: grid; place-items: center;
      font-size: 28px; font-weight: 900; margin-bottom: 4px;
    }
    .ok-icon { background: rgba(52, 211, 153, 0.14); border: 1px solid rgba(52, 211, 153, 0.35); color: var(--success); }
    .warn-icon { background: rgba(248, 113, 113, 0.14); border: 1px solid rgba(248, 113, 113, 0.35); color: var(--danger); }
    .done-badge {
      margin-top: 6px; display: inline-flex; align-items: center; gap: 8px; padding: 7px 14px;
      border-radius: 999px; background: rgba(52, 211, 153, 0.11); border: 1px solid rgba(52, 211, 153, 0.25);
      color: var(--success); font-size: 12px; font-weight: 700;
    }
    .footer-note { text-align: center; color: var(--text-3); font-size: 12px; display: flex; flex-direction: column; gap: 3px; padding: 2px 8px; }
    .footer-note strong { color: var(--text-2); font-weight: 700; }
  </style>
</head>
<body>
  <main class="shell">
    <div class="brand-bar">
      <div class="brand">
        <div class="brand-mark">${monogramHtml}</div>
        <div>${wordmarkHtml}</div>
      </div>
      <div class="top-actions">
        <a class="lang-btn" href="${escapeHtml(langToggleHref)}">${escapeHtml(t.switchLangLabel)}</a>
        ${state === "form" ? `<div class="status-pill"><span class="dot"></span>${escapeHtml(t.statusPill)}</div>` : ""}
      </div>
    </div>
    ${bodySection}
  </main>
  ${
    state === "form"
      ? `<script>
    (function() {
      const cfg = ${clientConfigJson};
      const form = document.getElementById("pairForm");
      const formCard = document.getElementById("formCard");
      const resultCard = document.getElementById("resultCard");
      const resultIcon = document.getElementById("resultIcon");
      const resultTitle = document.getElementById("resultTitle");
      const resultSubtitle = document.getElementById("resultSubtitle");
      const resultBadge = document.getElementById("resultBadge");
      const usernameEl = document.getElementById("username");
      const passwordEl = document.getElementById("password");
      const submitBtn = document.getElementById("submitBtn");
      const btnLabel = document.getElementById("btnLabel");
      const errorBanner = document.getElementById("errorBanner");
      const togglePass = document.getElementById("togglePass");

      if (togglePass && passwordEl) {
        togglePass.addEventListener("click", function() {
          passwordEl.type = passwordEl.type === "password" ? "text" : "password";
        });
      }

      function showError(msg) {
        errorBanner.textContent = msg;
        errorBanner.classList.add("visible");
      }

      function clearError() {
        errorBanner.textContent = "";
        errorBanner.classList.remove("visible");
      }

      function setBusy(busy, label) {
        submitBtn.disabled = busy;
        usernameEl.readOnly = busy;
        passwordEl.readOnly = busy;
        submitBtn.classList.toggle("loading", busy);
        btnLabel.textContent = label || cfg.submitText;
      }

      function showFinalState(kind, title, subtitle) {
        formCard.classList.add("hidden");
        resultCard.classList.remove("hidden");
        resultTitle.textContent = title;
        resultSubtitle.textContent = subtitle;
        if (kind === "expired") {
          resultIcon.textContent = "!";
          resultIcon.className = "state-icon warn-icon";
          resultBadge.classList.add("hidden");
        } else {
          resultIcon.textContent = "✓";
          resultIcon.className = "state-icon ok-icon";
          resultBadge.classList.toggle("hidden", kind !== "success");
        }
      }

      async function pollTvResult() {
        const deadline = Date.now() + 25000;
        while (Date.now() < deadline) {
          await new Promise(function(r) { setTimeout(r, 1000); });
          try {
            const res = await fetch("/api/v1/qr-pairing/status?t=" + encodeURIComponent(cfg.token), {
              cache: "no-store",
            });
            const data = await res.json();
            if (data.status === "completed") {
              showFinalState("success", cfg.successTitle, cfg.successSubtitle);
              return;
            }
            if (data.status === "failed") {
              setBusy(false, cfg.submitText);
              showError(data.error_message || cfg.defaultFailError);
              passwordEl.focus();
              passwordEl.select();
              return;
            }
            if (data.status === "expired") {
              showFinalState("expired", cfg.expiredTitle, cfg.expiredSubtitle);
              return;
            }
          } catch (_) {
            // Keep polling on transient network blips.
          }
        }
        showFinalState("sent", cfg.sentTitle, cfg.sentSubtitle);
      }

      if (form) {
        form.addEventListener("submit", async function(e) {
          e.preventDefault();
          clearError();
          const username = (usernameEl.value || "").trim();
          const password = passwordEl.value || "";
          if (!username || !password) {
            showError(cfg.missingFieldsError);
            return;
          }
          setBusy(true, cfg.submittingText);
          try {
            const res = await fetch("/api/v1/qr-pairing/submit", {
              method: "POST",
              headers: { "Content-Type": "application/json" },
              body: JSON.stringify({ token: cfg.token, username: username, password: password }),
            });
            const data = await res.json().catch(function() { return {}; });
            if (!res.ok) {
              if (res.status === 404 || res.status === 410) {
                showFinalState("expired", cfg.expiredTitle, cfg.expiredSubtitle);
                return;
              }
              setBusy(false, cfg.submitText);
              showError(data.error || cfg.defaultFailError);
              return;
            }
            if (data.status === "completed") {
              showFinalState("success", cfg.successTitle, cfg.successSubtitle);
              return;
            }
            setBusy(true, cfg.verifyingText);
            await pollTvResult();
          } catch (_) {
            setBusy(false, cfg.submitText);
            showError(cfg.networkError);
          }
        });
      }
    })();
  </script>`
      : ""
  }
</body>
</html>`;
}

async function handleCreateSession(request, url, env, corsHeaders, nowMs) {
  const body = await parseRequestPayload(request);
  const brandId = normalizeBrandId(body.brandId || body.brand_id);
  const lang = normalizeLang(body.lang);
  const token = generateHexToken(12);
  const pollSecret = generateHexToken(16);
  const expiresAt = nowMs + QR_PAIRING_TTL_MS;

  await env.DB.prepare("DELETE FROM qr_pairing_sessions WHERE expires_at < ?")
    .bind(nowMs)
    .run();

  await env.DB.prepare(
    `INSERT INTO qr_pairing_sessions (
       token, poll_secret, brand_id, lang, status, username, password, error_message, created_at, expires_at
     ) VALUES (?, ?, ?, ?, 'pending', NULL, NULL, NULL, ?, ?)`
  )
    .bind(token, pollSecret, brandId, lang, nowMs, expiresAt)
    .run();

  const pairUrl = `${url.origin}/pair?t=${token}`;
  return jsonNoStore(
    {
      token,
      poll_secret: pollSecret,
      pair_url: pairUrl,
      expires_at_ms: expiresAt,
      ttl_ms: QR_PAIRING_TTL_MS,
    },
    201,
    corsHeaders
  );
}

async function handleRenderPairPage(request, url, env, nowMs) {
  const token = sanitizeToken(url.searchParams.get("t"));
  const langOverride = url.searchParams.get("lang");
  const acceptLang = request.headers.get("accept-language") || "";

  if (!token) {
    const fallbackBrand = await loadBrandVisual(env.DB, url.searchParams.get("b"));
    const lang = normalizeLang(langOverride || acceptLang);
    return htmlNoStore(renderQrPairingPage({ brand: fallbackBrand, lang, token: "", state: "expired" }), 404);
  }

  const row = await env.DB.prepare(
    "SELECT token, brand_id, lang, status, error_message, expires_at FROM qr_pairing_sessions WHERE token = ?"
  )
    .bind(token)
    .first();

  const brand = await loadBrandVisual(env.DB, row?.brand_id || url.searchParams.get("b"));
  const lang = normalizeLang(langOverride || row?.lang || acceptLang);

  if (!row || Number(row.expires_at) <= nowMs || row.status === "expired") {
    return htmlNoStore(renderQrPairingPage({ brand, lang, token, state: "expired" }), 410);
  }

  if (row.status === "completed") {
    return htmlNoStore(renderQrPairingPage({ brand, lang, token, state: "success" }), 200);
  }

  const errorMessage = row.status === "failed" ? String(row.error_message || "") : "";
  return htmlNoStore(renderQrPairingPage({ brand, lang, token, state: "form", errorMessage }), 200);
}

async function handleSubmitCredentials(request, env, corsHeaders, isHtmlForm, nowMs) {
  const payload = await parseRequestPayload(request);
  const token = sanitizeToken(payload.token);
  const username = String(payload.username || "").trim();
  const password = String(payload.password || "");
  const fallbackLang = normalizeLang(payload.lang || request.headers.get("accept-language") || "en");

  const respondError = async (status, message, brandId = "meem_tv", lang = fallbackLang, pageState = "form") => {
    if (!isHtmlForm) {
      return jsonNoStore({ ok: false, error: message }, status, corsHeaders);
    }
    const brand = await loadBrandVisual(env.DB, brandId);
    return htmlNoStore(
      renderQrPairingPage({ brand, lang, token, state: pageState, errorMessage: message }),
      status
    );
  };

  if (!token) {
    return respondError(400, "Invalid or expired pairing token.", "meem_tv", fallbackLang, "expired");
  }

  const row = await env.DB.prepare(
    "SELECT token, brand_id, lang, status, expires_at FROM qr_pairing_sessions WHERE token = ?"
  )
    .bind(token)
    .first();

  const effectiveLang = normalizeLang(payload.lang || row?.lang || fallbackLang);
  const effectiveBrandId = row?.brand_id || "meem_tv";

  if (!row || Number(row.expires_at) <= nowMs || row.status === "expired") {
    return respondError(
      410,
      "This QR code has expired. Please scan the new QR code on your TV.",
      effectiveBrandId,
      effectiveLang,
      "expired"
    );
  }

  if (row.status === "completed") {
    if (!isHtmlForm) {
      return jsonNoStore({ ok: true, status: "completed" }, 200, corsHeaders);
    }
    const brand = await loadBrandVisual(env.DB, effectiveBrandId);
    return htmlNoStore(renderQrPairingPage({ brand, lang: effectiveLang, token, state: "success" }), 200);
  }

  if (!username || !password) {
    const msg =
      effectiveLang === "ar"
        ? "يرجى إدخال اسم المستخدم وكلمة المرور."
        : "Please enter both username and password.";
    return respondError(400, msg, effectiveBrandId, effectiveLang, "form");
  }

  if (username.length > 256 || password.length > 256) {
    return respondError(400, "Credentials exceed maximum length.", effectiveBrandId, effectiveLang, "form");
  }

  if (row.status === "submitted" || row.status === "authenticating") {
    const msg =
      effectiveLang === "ar"
        ? "جارٍ معالجة تسجيل الدخول على التلفزيون بالفعل…"
        : "Your TV is already verifying a login attempt…";
    return respondError(409, msg, effectiveBrandId, effectiveLang, "form");
  }

  await env.DB.prepare(
    `UPDATE qr_pairing_sessions
        SET status = 'submitted',
            username = ?,
            password = ?,
            error_message = NULL
      WHERE token = ? AND expires_at > ?`
  )
    .bind(username, password, token, nowMs)
    .run();

  if (!isHtmlForm) {
    return jsonNoStore({ ok: true, status: "submitted" }, 200, corsHeaders);
  }

  const brand = await loadBrandVisual(env.DB, effectiveBrandId);
  return htmlNoStore(renderQrPairingPage({ brand, lang: effectiveLang, token, state: "sent" }), 200);
}

async function handlePublicStatus(url, env, corsHeaders, nowMs) {
  const token = sanitizeToken(url.searchParams.get("t"));
  if (!token) {
    return jsonNoStore({ status: "expired" }, 200, corsHeaders);
  }

  const row = await env.DB.prepare(
    "SELECT status, error_message, expires_at FROM qr_pairing_sessions WHERE token = ?"
  )
    .bind(token)
    .first();

  if (!row || Number(row.expires_at) <= nowMs) {
    return jsonNoStore({ status: "expired" }, 200, corsHeaders);
  }

  return jsonNoStore(
    {
      status: row.status,
      error_message: row.error_message || "",
      expires_at_ms: Number(row.expires_at),
    },
    200,
    corsHeaders
  );
}

async function handleTvPoll(request, url, env, corsHeaders, nowMs) {
  const token = sanitizeToken(url.searchParams.get("t"));
  const secret = sanitizeSecret(request.headers.get("x-pairing-secret"));
  if (!token || !secret) {
    return jsonNoStore({ error: "Missing pairing token or secret" }, 401, corsHeaders);
  }

  const row = await env.DB.prepare(
    "SELECT token, poll_secret, status, username, password, error_message, expires_at FROM qr_pairing_sessions WHERE token = ?"
  )
    .bind(token)
    .first();

  if (!row) {
    return jsonNoStore({ status: "expired" }, 200, corsHeaders);
  }

  if (!constantTimeEquals(row.poll_secret, secret)) {
    return jsonNoStore({ error: "Forbidden" }, 403, corsHeaders);
  }

  if (Number(row.expires_at) <= nowMs || row.status === "expired") {
    return jsonNoStore({ status: "expired" }, 200, corsHeaders);
  }

  if (row.status === "submitted" && row.username && row.password) {
    const claimedUsername = row.username;
    const claimedPassword = row.password;
    await env.DB.prepare(
      `UPDATE qr_pairing_sessions
          SET status = 'authenticating',
              username = NULL,
              password = NULL
        WHERE token = ? AND poll_secret = ? AND status = 'submitted'`
    )
      .bind(token, row.poll_secret)
      .run();

    return jsonNoStore(
      {
        status: "submitted",
        username: claimedUsername,
        password: claimedPassword,
        expires_at_ms: Number(row.expires_at),
      },
      200,
      corsHeaders
    );
  }

  return jsonNoStore(
    {
      status: row.status,
      expires_at_ms: Number(row.expires_at),
    },
    200,
    corsHeaders
  );
}

async function handleTvResult(request, env, corsHeaders, nowMs) {
  const secret = sanitizeSecret(request.headers.get("x-pairing-secret"));
  const body = await parseRequestPayload(request);
  const token = sanitizeToken(body.token);

  if (!token || !secret) {
    return jsonNoStore({ error: "Missing pairing token or secret" }, 401, corsHeaders);
  }

  const row = await env.DB.prepare(
    "SELECT token, poll_secret, expires_at FROM qr_pairing_sessions WHERE token = ?"
  )
    .bind(token)
    .first();

  if (!row) {
    return jsonNoStore({ ok: false, status: "expired" }, 404, corsHeaders);
  }

  if (!constantTimeEquals(row.poll_secret, secret)) {
    return jsonNoStore({ error: "Forbidden" }, 403, corsHeaders);
  }

  const success = Boolean(body.success);
  const nextStatus = success ? "completed" : "failed";
  const errorMessage = success
    ? null
    : String(body.errorMessage || body.error_message || "Login failed. Please check your credentials.")
        .trim()
        .slice(0, 240);

  await env.DB.prepare(
    `UPDATE qr_pairing_sessions
        SET status = ?,
            username = NULL,
            password = NULL,
            error_message = ?
      WHERE token = ? AND poll_secret = ?`
  )
    .bind(nextStatus, errorMessage, token, row.poll_secret)
    .run();

  return jsonNoStore(
    {
      ok: true,
      status: nextStatus,
      expires_at_ms: Number(row.expires_at) > nowMs ? Number(row.expires_at) : nowMs,
    },
    200,
    corsHeaders
  );
}

async function handleDeleteSession(request, url, env, corsHeaders) {
  const token = sanitizeToken(url.searchParams.get("t"));
  const secret = sanitizeSecret(request.headers.get("x-pairing-secret"));
  if (!token || !secret) {
    return jsonNoStore({ error: "Missing pairing token or secret" }, 401, corsHeaders);
  }

  const row = await env.DB.prepare(
    "SELECT token, poll_secret FROM qr_pairing_sessions WHERE token = ?"
  )
    .bind(token)
    .first();

  if (!row) {
    return jsonNoStore({ ok: true }, 200, corsHeaders);
  }

  if (!constantTimeEquals(row.poll_secret, secret)) {
    return jsonNoStore({ error: "Forbidden" }, 403, corsHeaders);
  }

  await env.DB.prepare("DELETE FROM qr_pairing_sessions WHERE token = ? AND poll_secret = ?")
    .bind(token, row.poll_secret)
    .run();

  return jsonNoStore({ ok: true }, 200, corsHeaders);
}

export async function handleRequest(request, env, nowMs = Date.now()) {
  const url = new URL(request.url);
  const path = url.pathname;
  const method = request.method.toUpperCase();
  const corsHeaders = getCorsHeaders(request);

  if (method === "OPTIONS") {
    return new Response(null, { status: 204, headers: corsHeaders });
  }

  if (path === "/" && method === "GET") {
    const lang = normalizeLang(url.searchParams.get("lang") || request.headers.get("accept-language") || "en");
    return htmlNoStore(renderLandingPage(lang), 200);
  }

  if ((path === "/pair" || path === "/pair/") && method === "GET") {
    return handleRenderPairPage(request, url, env, nowMs);
  }

  if (path === "/pair/submit" && method === "POST") {
    return handleSubmitCredentials(request, env, corsHeaders, true, nowMs);
  }

  if ((path === "/api/v1/qr-pairing/session" || path === "/api/qr-pairing/session") && method === "POST") {
    return handleCreateSession(request, url, env, corsHeaders, nowMs);
  }

  if ((path === "/api/v1/qr-pairing/session" || path === "/api/qr-pairing/session") && method === "DELETE") {
    return handleDeleteSession(request, url, env, corsHeaders);
  }

  if ((path === "/api/v1/qr-pairing/submit" || path === "/api/qr-pairing/submit") && method === "POST") {
    return handleSubmitCredentials(request, env, corsHeaders, false, nowMs);
  }

  if ((path === "/api/v1/qr-pairing/status" || path === "/api/qr-pairing/status") && method === "GET") {
    return handlePublicStatus(url, env, corsHeaders, nowMs);
  }

  if ((path === "/api/v1/qr-pairing/poll" || path === "/api/qr-pairing/poll") && method === "GET") {
    return handleTvPoll(request, url, env, corsHeaders, nowMs);
  }

  if ((path === "/api/v1/qr-pairing/result" || path === "/api/qr-pairing/result") && method === "POST") {
    return handleTvResult(request, env, corsHeaders, nowMs);
  }

  if (path.startsWith("/api/")) {
    return jsonNoStore({ error: "Not found" }, 404, corsHeaders);
  }

  return htmlNoStore(renderLandingPage("en"), 404);
}

export default {
  async fetch(request, env) {
    return handleRequest(request, env);
  },
};
