import { initializeApp } from "https://www.gstatic.com/firebasejs/11.6.1/firebase-app.js";
import {
  getAuth,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  sendSignInLinkToEmail,
  isSignInWithEmailLink,
  signInWithEmailLink,
  sendPasswordResetEmail,
  signOut
} from "https://www.gstatic.com/firebasejs/11.6.1/firebase-auth.js";
import {
  getFirestore,
  doc,
  getDoc,
  setDoc,
  serverTimestamp
} from "https://www.gstatic.com/firebasejs/11.6.1/firebase-firestore.js";

import {
  firebaseConfig,
  CONTROL_DOC_COLLECTION,
  CONTROL_DOC_ID,
  PROXY_DOC_ID,
  ADMINS_COLLECTION,
  DEFAULT_CONFIG,
  DEFAULT_PROXY_CONFIG
} from "./firebase-config.js";

const OWNER_ADMIN_EMAIL = "safarestore@gmail.com";
const PENDING_EMAIL_LINK_KEY = "meem_pending_email_link";

const app = initializeApp(firebaseConfig);
const auth = getAuth(app);
const db = getFirestore(app);

// DOM references — Auth
const authView = document.getElementById("auth-view");
const dashboardView = document.getElementById("dashboard-view");
const tabLink = document.getElementById("tab-link");
const tabPassword = document.getElementById("tab-password");
const linkLoginForm = document.getElementById("link-login-form");
const linkEmailInput = document.getElementById("link-email");
const sendLinkBtn = document.getElementById("send-link-btn");
const completeLinkForm = document.getElementById("complete-link-form");
const completeLinkEmailInput = document.getElementById("complete-link-email");
const completeLinkBtn = document.getElementById("complete-link-btn");
const loginForm = document.getElementById("login-form");
const loginEmail = document.getElementById("login-email");
const loginPassword = document.getElementById("login-password");
const loginBtn = document.getElementById("login-btn");
const resetPasswordBtn = document.getElementById("reset-password-btn");
const loginError = document.getElementById("login-error");
const loginSuccess = document.getElementById("login-success");

// DOM references — Dashboard
const adminEmailLabel = document.getElementById("admin-email-label");
const copyUidBtn = document.getElementById("copy-uid-btn");
const adminStatusPill = document.getElementById("admin-status-pill");
const adminSetupBanner = document.getElementById("admin-setup-banner");
const setupUidCode = document.getElementById("setup-uid-code");
const formErrorBanner = document.getElementById("form-error-banner");

const reloadBtn = document.getElementById("reload-btn");
const saveBtn = document.getElementById("save-btn");
const logoutBtn = document.getElementById("logout-btn");
const configForm = document.getElementById("config-form");

const jsonPreview = document.getElementById("json-preview");
const lastUpdatedLabel = document.getElementById("last-updated-label");
const toastEl = document.getElementById("toast");

const brandPreview = document.getElementById("brand-preview");
const previewLogoImg = document.getElementById("preview-logo-img");
const previewName = document.getElementById("preview-name");
const previewAccentPill = document.getElementById("preview-accent-pill");

const primaryAccentPicker = document.getElementById("primaryAccentPicker");
const surfaceColorPicker = document.getElementById("surfaceColorPicker");
const toggleProxyPassBtn = document.getElementById("toggle-proxy-pass-btn");

const fields = {
  xtreamHost: document.getElementById("xtreamHost"),
  xtreamPort: document.getElementById("xtreamPort"),
  streamBaseUrl: document.getElementById("streamBaseUrl"),
  backupHosts: document.getElementById("backupHosts"),
  appDisplayName: document.getElementById("appDisplayName"),
  inAppLogoUrl: document.getElementById("inAppLogoUrl"),
  splashLogoUrl: document.getElementById("splashLogoUrl"),
  loginBannerUrl: document.getElementById("loginBannerUrl"),
  primaryAccentHex: document.getElementById("primaryAccentHex"),
  surfaceColorHex: document.getElementById("surfaceColorHex"),
  maintenanceMode: document.getElementById("maintenanceMode"),
  maintenanceMessage: document.getElementById("maintenanceMessage"),
  announcementBanner: document.getElementById("announcementBanner"),
  minSupportedVersionCode: document.getElementById("minSupportedVersionCode"),
  latestVersionCode: document.getElementById("latestVersionCode"),
  forceUpdate: document.getElementById("forceUpdate"),
  releaseNotes: document.getElementById("releaseNotes"),
  apkDownloadUrl: document.getElementById("apkDownloadUrl"),
  proxyEnabled: document.getElementById("proxyEnabled"),
  proxyMode: document.getElementById("proxyMode"),
  proxyBypassDomains: document.getElementById("proxyBypassDomains"),
  proxyLeaseEndpoint: document.getElementById("proxyLeaseEndpoint"),
  trendingEnabled: document.getElementById("trendingEnabled"),
  sportsRadarEnabled: document.getElementById("sportsRadarEnabled"),
  downloadsEnabled: document.getElementById("downloadsEnabled"),
  qrPairingEnabled: document.getElementById("qrPairingEnabled"),
  commentaryStudioEnabled: document.getElementById("commentaryStudioEnabled"),
  vpnGuardEnabled: document.getElementById("vpnGuardEnabled"),
  cloudUserSyncEnabled: document.getElementById("cloudUserSyncEnabled"),
  defaultUserAgent: document.getElementById("defaultUserAgent"),
  defaultPlayerEngine: document.getElementById("defaultPlayerEngine"),
  defaultDecoderMode: document.getElementById("defaultDecoderMode"),
  liveBufferPreset: document.getElementById("liveBufferPreset"),
  connectTimeoutSec: document.getElementById("connectTimeoutSec"),
  readTimeoutSec: document.getElementById("readTimeoutSec"),
  controlConfigTtlMinutes: document.getElementById("controlConfigTtlMinutes"),
  supportWhatsappNumber: document.getElementById("supportWhatsappNumber"),
  supportTelegramUrl: document.getElementById("supportTelegramUrl"),
  supportWebsiteUrl: document.getElementById("supportWebsiteUrl"),
  supportMessage: document.getElementById("supportMessage")
};

// Protected SOCKS5 fields (saved ONLY to meem_control/proxy_config — never public_config)
const proxyFields = {
  host: document.getElementById("proxyHost"),
  port: document.getElementById("proxyPort"),
  username: document.getElementById("proxyUsername"),
  password: document.getElementById("proxyPassword")
};

let currentUser = null;
let isAuthorizedAdmin = false;
let toastTimer = null;

const HEX_REGEX = /^#[0-9A-Fa-f]{6}$/;
const HTTPS_URL_REGEX = /^https:\/\/[^\s@]+$/;
const HTTP_URL_REGEX = /^https?:\/\/[^\s@]+$/;

function showToast(message, type = "success") {
  clearTimeout(toastTimer);
  toastEl.textContent = message;
  toastEl.className = `toast ${type === "error" ? "toast-error" : "toast-success"}`;
  toastTimer = setTimeout(() => {
    toastEl.classList.add("hidden");
  }, 4200);
}

function showFormError(message) {
  if (!message) {
    formErrorBanner.textContent = "";
    formErrorBanner.classList.add("hidden");
    return;
  }
  formErrorBanner.textContent = message;
  formErrorBanner.classList.remove("hidden");
}

function normalizeHex(raw, fallback) {
  const trimmed = (raw || "").trim().toUpperCase();
  if (HEX_REGEX.test(trimmed)) return trimmed;
  if (/^[0-9A-F]{6}$/.test(trimmed)) return `#${trimmed}`;
  return fallback;
}

function populateForm(cfg, proxyCfg = DEFAULT_PROXY_CONFIG) {
  const merged = { ...DEFAULT_CONFIG, ...cfg };
  const mergedProxy = { ...DEFAULT_PROXY_CONFIG, ...proxyCfg };

  fields.xtreamHost.value = merged.xtreamHost ?? "";
  fields.xtreamPort.value = Number.isInteger(merged.xtreamPort) ? merged.xtreamPort : 80;
  fields.streamBaseUrl.value = merged.streamBaseUrl ?? "";
  fields.backupHosts.value = merged.backupHosts ?? "";

  fields.appDisplayName.value = merged.appDisplayName ?? "MeeM TV";
  fields.inAppLogoUrl.value = merged.inAppLogoUrl ?? "";
  fields.splashLogoUrl.value = merged.splashLogoUrl ?? "";
  fields.loginBannerUrl.value = merged.loginBannerUrl ?? "";
  fields.primaryAccentHex.value = normalizeHex(merged.primaryAccentHex, DEFAULT_CONFIG.primaryAccentHex);
  fields.surfaceColorHex.value = normalizeHex(merged.surfaceColorHex, DEFAULT_CONFIG.surfaceColorHex);

  fields.maintenanceMode.checked = Boolean(merged.maintenanceMode);
  fields.maintenanceMessage.value = merged.maintenanceMessage ?? "";
  fields.announcementBanner.value = merged.announcementBanner ?? "";

  fields.minSupportedVersionCode.value = Number.isInteger(merged.minSupportedVersionCode) ? merged.minSupportedVersionCode : 1;
  fields.latestVersionCode.value = Number.isInteger(merged.latestVersionCode) ? merged.latestVersionCode : 1;
  fields.forceUpdate.checked = Boolean(merged.forceUpdate);
  fields.releaseNotes.value = merged.releaseNotes ?? "";
  fields.apkDownloadUrl.value = merged.apkDownloadUrl ?? "";

  fields.proxyEnabled.checked = Boolean(merged.proxyEnabled);
  fields.proxyMode.value = ["off", "optional", "force"].includes(merged.proxyMode) ? merged.proxyMode : "optional";
  fields.proxyBypassDomains.value = merged.proxyBypassDomains ?? DEFAULT_CONFIG.proxyBypassDomains;
  fields.proxyLeaseEndpoint.value = merged.proxyLeaseEndpoint ?? "";

  fields.trendingEnabled.checked = merged.trendingEnabled !== false;
  fields.sportsRadarEnabled.checked = merged.sportsRadarEnabled !== false;
  fields.downloadsEnabled.checked = merged.downloadsEnabled !== false;
  fields.qrPairingEnabled.checked = merged.qrPairingEnabled !== false;
  fields.commentaryStudioEnabled.checked = merged.commentaryStudioEnabled !== false;
  fields.vpnGuardEnabled.checked = merged.vpnGuardEnabled !== false;
  fields.cloudUserSyncEnabled.checked = merged.cloudUserSyncEnabled !== false;

  fields.defaultUserAgent.value = merged.defaultUserAgent ?? DEFAULT_CONFIG.defaultUserAgent;
  fields.defaultPlayerEngine.value = ["EXO", "VLC"].includes(merged.defaultPlayerEngine) ? merged.defaultPlayerEngine : "EXO";
  fields.defaultDecoderMode.value = ["AUTO", "HW", "SW"].includes(merged.defaultDecoderMode) ? merged.defaultDecoderMode : "AUTO";
  fields.liveBufferPreset.value = ["AUTO", "LOW", "BALANCED", "HIGH"].includes(merged.liveBufferPreset) ? merged.liveBufferPreset : "AUTO";
  fields.connectTimeoutSec.value = Number.isInteger(merged.connectTimeoutSec) ? merged.connectTimeoutSec : 60;
  fields.readTimeoutSec.value = Number.isInteger(merged.readTimeoutSec) ? merged.readTimeoutSec : 600;
  fields.controlConfigTtlMinutes.value = Number.isInteger(merged.controlConfigTtlMinutes) ? merged.controlConfigTtlMinutes : 15;

  fields.supportWhatsappNumber.value = merged.supportWhatsappNumber ?? DEFAULT_CONFIG.supportWhatsappNumber;
  fields.supportTelegramUrl.value = merged.supportTelegramUrl ?? "";
  fields.supportWebsiteUrl.value = merged.supportWebsiteUrl ?? "";
  fields.supportMessage.value = merged.supportMessage ?? DEFAULT_CONFIG.supportMessage;

  // Protected SOCKS5 proxy fields
  proxyFields.host.value = mergedProxy.host ?? "";
  proxyFields.port.value = Number.isInteger(mergedProxy.port) ? mergedProxy.port : 1080;
  proxyFields.username.value = mergedProxy.username ?? "";
  proxyFields.password.value = mergedProxy.password ?? "";

  syncPickersAndPreview();
}

function readPublicPayload() {
  return {
    xtreamHost: fields.xtreamHost.value.trim(),
    xtreamPort: parseInt(fields.xtreamPort.value, 10) || 0,
    streamBaseUrl: fields.streamBaseUrl.value.trim(),
    backupHosts: fields.backupHosts.value.trim(),
    appDisplayName: fields.appDisplayName.value.trim(),
    inAppLogoUrl: fields.inAppLogoUrl.value.trim(),
    splashLogoUrl: fields.splashLogoUrl.value.trim(),
    loginBannerUrl: fields.loginBannerUrl.value.trim(),
    primaryAccentHex: fields.primaryAccentHex.value.trim().toUpperCase(),
    surfaceColorHex: fields.surfaceColorHex.value.trim().toUpperCase(),
    maintenanceMode: Boolean(fields.maintenanceMode.checked),
    maintenanceMessage: fields.maintenanceMessage.value.trim(),
    announcementBanner: fields.announcementBanner.value.trim(),
    minSupportedVersionCode: parseInt(fields.minSupportedVersionCode.value, 10) || 1,
    latestVersionCode: parseInt(fields.latestVersionCode.value, 10) || 1,
    forceUpdate: Boolean(fields.forceUpdate.checked),
    releaseNotes: fields.releaseNotes.value.trim(),
    apkDownloadUrl: fields.apkDownloadUrl.value.trim(),
    proxyEnabled: Boolean(fields.proxyEnabled.checked),
    proxyMode: fields.proxyMode.value,
    proxyBypassDomains: fields.proxyBypassDomains.value.trim(),
    proxyLeaseEndpoint: fields.proxyLeaseEndpoint.value.trim(),
    trendingEnabled: Boolean(fields.trendingEnabled.checked),
    sportsRadarEnabled: Boolean(fields.sportsRadarEnabled.checked),
    downloadsEnabled: Boolean(fields.downloadsEnabled.checked),
    qrPairingEnabled: Boolean(fields.qrPairingEnabled.checked),
    commentaryStudioEnabled: Boolean(fields.commentaryStudioEnabled.checked),
    vpnGuardEnabled: Boolean(fields.vpnGuardEnabled.checked),
    cloudUserSyncEnabled: Boolean(fields.cloudUserSyncEnabled.checked),
    defaultUserAgent: fields.defaultUserAgent.value.trim(),
    defaultPlayerEngine: fields.defaultPlayerEngine.value,
    defaultDecoderMode: fields.defaultDecoderMode.value,
    liveBufferPreset: fields.liveBufferPreset.value,
    connectTimeoutSec: parseInt(fields.connectTimeoutSec.value, 10) || 60,
    readTimeoutSec: parseInt(fields.readTimeoutSec.value, 10) || 600,
    controlConfigTtlMinutes: parseInt(fields.controlConfigTtlMinutes.value, 10) || 15,
    supportWhatsappNumber: fields.supportWhatsappNumber.value.trim(),
    supportTelegramUrl: fields.supportTelegramUrl.value.trim(),
    supportWebsiteUrl: fields.supportWebsiteUrl.value.trim(),
    supportMessage: fields.supportMessage.value.trim()
  };
}

function readProxyPayload() {
  return {
    enabled: Boolean(fields.proxyEnabled.checked),
    protocol: "SOCKS5",
    host: proxyFields.host.value.trim(),
    port: parseInt(proxyFields.port.value, 10) || 0,
    username: proxyFields.username.value.trim(),
    password: proxyFields.password.value
  };
}

function validatePayloads(data, proxy) {
  if (data.xtreamHost.length > 255 || data.xtreamHost.includes("@")) {
    return "Xtream Host must be <= 255 characters and cannot include '@' credentials.";
  }
  if (!Number.isInteger(data.xtreamPort) || data.xtreamPort < 0 || data.xtreamPort > 65535) {
    return "Xtream Port must be an integer between 0 and 65535.";
  }
  if (data.streamBaseUrl !== "" && (!HTTP_URL_REGEX.test(data.streamBaseUrl) || data.streamBaseUrl.includes("@"))) {
    return "Stream Base URL must be empty or a valid http(s):// URL without embedded credentials.";
  }
  if (data.backupHosts.length > 1000 || data.backupHosts.includes("@")) {
    return "Backup Hosts must be <= 1,000 characters and cannot contain '@' credentials.";
  }
  if (!data.appDisplayName || data.appDisplayName.length > 60) {
    return "App Display Name is required (1–60 characters).";
  }
  const httpsFields = [
    ["In-App Logo URL", data.inAppLogoUrl],
    ["Splash Logo URL", data.splashLogoUrl],
    ["Login Banner URL", data.loginBannerUrl],
    ["APK Download URL", data.apkDownloadUrl],
    ["Proxy Lease Endpoint", data.proxyLeaseEndpoint],
    ["Telegram URL", data.supportTelegramUrl],
    ["Website URL", data.supportWebsiteUrl]
  ];
  for (const [label, value] of httpsFields) {
    if (value !== "" && (!HTTPS_URL_REGEX.test(value) || value.includes("@") || value.length > 500)) {
      return `${label} must be empty or a valid https:// URL (<= 500 chars, no '@' credentials).`;
    }
  }
  if (!HEX_REGEX.test(data.primaryAccentHex)) {
    return "Primary Accent Hex must be a 6-digit hex color like #00D2C4.";
  }
  if (!HEX_REGEX.test(data.surfaceColorHex)) {
    return "Surface Color Hex must be a 6-digit hex color like #0A1628.";
  }
  if (data.maintenanceMessage.length > 500) {
    return "Maintenance Message must be <= 500 characters.";
  }
  if (data.announcementBanner.length > 300) {
    return "Announcement Banner must be <= 300 characters.";
  }
  if (data.minSupportedVersionCode < 1 || data.minSupportedVersionCode > 1000000) {
    return "Min Supported Version Code must be between 1 and 1,000,000.";
  }
  if (data.latestVersionCode < data.minSupportedVersionCode || data.latestVersionCode > 1000000) {
    return "Latest Version Code must be >= Min Supported Version Code (and <= 1,000,000).";
  }
  if (data.releaseNotes.length > 1500) {
    return "Release Notes must be <= 1,500 characters.";
  }
  if (data.proxyBypassDomains.length > 1000) {
    return "Proxy Bypass Domains must be <= 1,000 characters.";
  }
  if (data.defaultUserAgent.length > 120) {
    return "Default User-Agent must be <= 120 characters.";
  }
  if (data.connectTimeoutSec < 5 || data.connectTimeoutSec > 120) {
    return "Connect Timeout must be between 5 and 120 seconds.";
  }
  if (data.readTimeoutSec < 15 || data.readTimeoutSec > 600) {
    return "Read Timeout must be between 15 and 600 seconds.";
  }
  if (data.controlConfigTtlMinutes < 1 || data.controlConfigTtlMinutes > 1440) {
    return "Config Refresh TTL must be between 1 and 1,440 minutes.";
  }
  if (data.supportWhatsappNumber.length > 32) {
    return "WhatsApp Number must be <= 32 characters.";
  }
  if (data.supportMessage.length > 300) {
    return "Support Message must be <= 300 characters.";
  }

  // Protected SOCKS5 validation
  if (proxy.host.length > 255 || /\s/.test(proxy.host) || proxy.host.includes("@")) {
    return "SOCKS5 Host must be a valid hostname/IP without spaces or '@'.";
  }
  if (!Number.isInteger(proxy.port) || proxy.port < 0 || proxy.port > 65535) {
    return "SOCKS5 Port must be between 0 and 65535.";
  }
  if (data.proxyEnabled && data.proxyMode !== "off" && !proxy.host && !data.proxyLeaseEndpoint) {
    return "SOCKS5 Proxy is enabled — enter a SOCKS5 Host & Port (or a Proxy Lease Endpoint).";
  }
  if (proxy.host && (proxy.port < 1 || proxy.port > 65535)) {
    return "When SOCKS5 Host is set, SOCKS5 Port must be between 1 and 65535.";
  }
  if (proxy.username.length > 128) {
    return "SOCKS5 Username must be <= 128 characters.";
  }
  if (proxy.password.length > 256) {
    return "SOCKS5 Password must be <= 256 characters.";
  }
  return null;
}

function syncPickersAndPreview() {
  const payload = readPublicPayload();
  if (HEX_REGEX.test(payload.primaryAccentHex)) {
    primaryAccentPicker.value = payload.primaryAccentHex;
  }
  if (HEX_REGEX.test(payload.surfaceColorHex)) {
    surfaceColorPicker.value = payload.surfaceColorHex;
  }

  const accent = HEX_REGEX.test(payload.primaryAccentHex) ? payload.primaryAccentHex : DEFAULT_CONFIG.primaryAccentHex;
  const surface = HEX_REGEX.test(payload.surfaceColorHex) ? payload.surfaceColorHex : DEFAULT_CONFIG.surfaceColorHex;

  brandPreview.style.background = `linear-gradient(135deg, ${surface}, #122645)`;
  brandPreview.style.borderColor = `${accent}66`;
  previewName.textContent = payload.appDisplayName || "MeeM TV";
  previewAccentPill.style.background = accent;
  previewAccentPill.textContent = accent;

  if (HTTPS_URL_REGEX.test(payload.inAppLogoUrl)) {
    previewLogoImg.src = payload.inAppLogoUrl;
    previewLogoImg.classList.remove("hidden");
  } else {
    previewLogoImg.classList.add("hidden");
  }

  jsonPreview.textContent = JSON.stringify(payload, null, 2);
}

async function verifyAdminAccess(user) {
  const isVerifiedOwner =
    Boolean(user.emailVerified) &&
    (user.email || "").trim().toLowerCase() === OWNER_ADMIN_EMAIL;

  if (isVerifiedOwner) {
    isAuthorizedAdmin = true;
  } else {
    try {
      const adminSnap = await getDoc(doc(db, ADMINS_COLLECTION, user.uid));
      isAuthorizedAdmin = adminSnap.exists();
    } catch (err) {
      console.warn("Admin check failed:", err);
      isAuthorizedAdmin = false;
    }
  }

  if (isAuthorizedAdmin) {
    adminStatusPill.textContent = "Authorized Admin";
    adminStatusPill.className = "pill pill-success";
    adminSetupBanner.classList.add("hidden");
  } else {
    adminStatusPill.textContent = "Read-Only (Add UID)";
    adminStatusPill.className = "pill pill-warning";
    setupUidCode.textContent = user.uid;
    adminSetupBanner.classList.remove("hidden");
  }
}

async function loadConfigs() {
  showFormError(null);
  reloadBtn.disabled = true;
  try {
    const [publicSnap, proxySnap] = await Promise.all([
      getDoc(doc(db, CONTROL_DOC_COLLECTION, CONTROL_DOC_ID)),
      getDoc(doc(db, CONTROL_DOC_COLLECTION, PROXY_DOC_ID)).catch(() => null)
    ]);

    const publicData = publicSnap.exists() ? publicSnap.data() : DEFAULT_CONFIG;
    const proxyData = proxySnap && proxySnap.exists() ? proxySnap.data() : DEFAULT_PROXY_CONFIG;
    populateForm(publicData, proxyData);

    if (publicSnap.exists()) {
      const updatedDate = publicData.updatedAt?.toDate ? publicData.updatedAt.toDate().toLocaleString() : "Unknown";
      const updatedBy = publicData.updatedBy ? ` by ${publicData.updatedBy}` : "";
      lastUpdatedLabel.textContent = `Last published: ${updatedDate}${updatedBy}`;
    } else {
      lastUpdatedLabel.textContent = "Last published: Document not initialized yet (showing safe defaults)";
    }
  } catch (err) {
    console.error("Failed loading configs:", err);
    showFormError(`Failed to read meem_control documents: ${err.message}`);
  } finally {
    reloadBtn.disabled = false;
  }
}

async function saveConfigs() {
  if (!currentUser) return;
  showFormError(null);

  const publicPayload = readPublicPayload();
  const proxyPayload = readProxyPayload();
  const validationError = validatePayloads(publicPayload, proxyPayload);
  if (validationError) {
    showFormError(validationError);
    showToast(validationError, "error");
    return;
  }

  saveBtn.disabled = true;
  saveBtn.textContent = "Publishing…";
  try {
    await Promise.all([
      setDoc(doc(db, CONTROL_DOC_COLLECTION, CONTROL_DOC_ID), {
        ...publicPayload,
        updatedAt: serverTimestamp(),
        updatedBy: currentUser.uid
      }),
      setDoc(doc(db, CONTROL_DOC_COLLECTION, PROXY_DOC_ID), {
        ...proxyPayload,
        updatedAt: serverTimestamp(),
        updatedBy: currentUser.uid
      })
    ]);
    showToast("Published public_config & protected proxy_config to Firestore!");
    await loadConfigs();
  } catch (err) {
    console.error("Failed saving configs:", err);
    const msg = err?.code === "permission-denied"
      ? `Permission denied. Ensure you are signed in as verified admin (${currentUser.email || currentUser.uid}).`
      : `Failed to publish config: ${err.message}`;
    showFormError(msg);
    showToast(msg, "error");
  } finally {
    saveBtn.disabled = false;
    saveBtn.textContent = "Publish Config";
  }
}

function clearAuthMessages() {
  loginError.textContent = "";
  loginError.classList.add("hidden");
  loginSuccess.textContent = "";
  loginSuccess.classList.add("hidden");
}

function showAuthError(message) {
  loginSuccess.classList.add("hidden");
  loginError.textContent = message;
  loginError.classList.remove("hidden");
}

function showAuthSuccess(message) {
  loginError.classList.add("hidden");
  loginSuccess.textContent = message;
  loginSuccess.classList.remove("hidden");
}

function formatAuthError(err) {
  const code = err?.code || "auth-error";
  if (code === "auth/operation-not-allowed") {
    return "Email Link sign-in is not enabled yet in Firebase Console. Open Firebase Console -> Authentication -> Sign-in method -> Email/Password -> turn ON 'Email link (passwordless sign-in)' and save.";
  }
  if (code === "auth/invalid-credential" || code === "auth/user-not-found" || code === "auth/wrong-password") {
    return "Invalid email or password (or this user does not exist in meem-tv-control yet). Try the Email Link tab or create the user in Firebase Console -> Authentication -> Users.";
  }
  if (code === "auth/invalid-action-code" || code === "auth/expired-action-code") {
    return "This sign-in link has expired or was already used. Request a fresh Email Link below.";
  }
  if (code === "auth/unauthorized-continue-uri" || code === "auth/invalid-continue-uri") {
    return "This domain is not authorized in Firebase Auth. Ensure meem-tv-control.web.app is listed under Authentication -> Settings -> Authorized domains.";
  }
  return `Sign-in failed (${code}): ${err?.message || "Unknown error"}`;
}

function setAuthTab(mode) {
  clearAuthMessages();
  completeLinkForm.classList.add("hidden");
  if (mode === "password") {
    tabPassword.classList.add("active");
    tabPassword.setAttribute("aria-selected", "true");
    tabLink.classList.remove("active");
    tabLink.setAttribute("aria-selected", "false");
    linkLoginForm.classList.add("hidden");
    loginForm.classList.remove("hidden");
  } else {
    tabLink.classList.add("active");
    tabLink.setAttribute("aria-selected", "true");
    tabPassword.classList.remove("active");
    tabPassword.setAttribute("aria-selected", "false");
    loginForm.classList.add("hidden");
    linkLoginForm.classList.remove("hidden");
  }
}

tabLink.addEventListener("click", () => setAuthTab("link"));
tabPassword.addEventListener("click", () => setAuthTab("password"));

linkLoginForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  clearAuthMessages();
  const email = linkEmailInput.value.trim();
  if (!email) {
    showAuthError("Please enter your admin email address.");
    return;
  }
  sendLinkBtn.disabled = true;
  sendLinkBtn.textContent = "Sending link…";
  try {
    const actionCodeSettings = {
      url: `${window.location.origin}${window.location.pathname}`,
      handleCodeInApp: true
    };
    await sendSignInLinkToEmail(auth, email, actionCodeSettings);
    window.localStorage.setItem(PENDING_EMAIL_LINK_KEY, email);
    showAuthSuccess(`Sign-in link sent to ${email}. Open your inbox (check Spam too) and click the link to enter the Control Panel.`);
  } catch (err) {
    showAuthError(formatAuthError(err));
  } finally {
    sendLinkBtn.disabled = false;
    sendLinkBtn.textContent = "Send Sign-In Link";
  }
});

async function finalizeEmailLinkSignIn(email) {
  clearAuthMessages();
  completeLinkBtn.disabled = true;
  completeLinkBtn.textContent = "Signing in…";
  try {
    await signInWithEmailLink(auth, email, window.location.href);
    window.localStorage.removeItem(PENDING_EMAIL_LINK_KEY);
    window.history.replaceState({}, document.title, window.location.pathname);
    completeLinkForm.classList.add("hidden");
  } catch (err) {
    showAuthError(formatAuthError(err));
  } finally {
    completeLinkBtn.disabled = false;
    completeLinkBtn.textContent = "Complete Sign-In";
  }
}

completeLinkForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  const email = completeLinkEmailInput.value.trim();
  if (!email) {
    showAuthError("Please enter the email address you requested the link for.");
    return;
  }
  await finalizeEmailLinkSignIn(email);
});

if (isSignInWithEmailLink(auth, window.location.href)) {
  const savedEmail = window.localStorage.getItem(PENDING_EMAIL_LINK_KEY);
  if (savedEmail) {
    showAuthSuccess(`Completing sign-in for ${savedEmail}…`);
    finalizeEmailLinkSignIn(savedEmail);
  } else {
    linkLoginForm.classList.add("hidden");
    loginForm.classList.add("hidden");
    completeLinkForm.classList.remove("hidden");
    showAuthSuccess("Sign-in link detected! Enter your email below to complete sign-in.");
  }
}

loginForm.addEventListener("submit", async (e) => {
  e.preventDefault();
  clearAuthMessages();
  loginBtn.disabled = true;
  loginBtn.textContent = "Signing in…";
  try {
    await signInWithEmailAndPassword(auth, loginEmail.value.trim(), loginPassword.value);
    loginPassword.value = "";
  } catch (err) {
    showAuthError(formatAuthError(err));
  } finally {
    loginBtn.disabled = false;
    loginBtn.textContent = "Sign In";
  }
});

resetPasswordBtn.addEventListener("click", async () => {
  clearAuthMessages();
  const email = loginEmail.value.trim();
  if (!email) {
    showAuthError("Enter your admin email first, then click Forgot password.");
    return;
  }
  resetPasswordBtn.disabled = true;
  try {
    await sendPasswordResetEmail(auth, email);
    showAuthSuccess(`Password reset email sent to ${email}.`);
  } catch (err) {
    showAuthError(formatAuthError(err));
  } finally {
    resetPasswordBtn.disabled = false;
  }
});

toggleProxyPassBtn.addEventListener("click", () => {
  const isPassword = proxyFields.password.type === "password";
  proxyFields.password.type = isPassword ? "text" : "password";
  toggleProxyPassBtn.textContent = isPassword ? "Hide" : "Show";
});

logoutBtn.addEventListener("click", async () => {
  await signOut(auth);
});

reloadBtn.addEventListener("click", async () => {
  if (!currentUser) return;
  await verifyAdminAccess(currentUser);
  await loadConfigs();
  showToast("Reloaded public & proxy configs from Firestore");
});

saveBtn.addEventListener("click", () => saveConfigs());

copyUidBtn.addEventListener("click", async () => {
  if (!currentUser) return;
  try {
    await navigator.clipboard.writeText(currentUser.uid);
    showToast("Copied Admin UID to clipboard");
  } catch {
    showToast(`UID: ${currentUser.uid}`);
  }
});

primaryAccentPicker.addEventListener("input", () => {
  fields.primaryAccentHex.value = primaryAccentPicker.value.toUpperCase();
  syncPickersAndPreview();
});

surfaceColorPicker.addEventListener("input", () => {
  fields.surfaceColorHex.value = surfaceColorPicker.value.toUpperCase();
  syncPickersAndPreview();
});

configForm.addEventListener("input", syncPickersAndPreview);
configForm.addEventListener("change", syncPickersAndPreview);

onAuthStateChanged(auth, async (user) => {
  currentUser = user;
  if (user && !user.isAnonymous) {
    authView.classList.add("hidden");
    dashboardView.classList.remove("hidden");
    adminEmailLabel.textContent = user.email || "Admin";
    copyUidBtn.textContent = `UID: ${user.uid.slice(0, 10)}…`;
    copyUidBtn.title = `Click to copy full UID: ${user.uid}`;
    await verifyAdminAccess(user);
    await loadConfigs();
  } else {
    if (user?.isAnonymous) {
      await signOut(auth);
    }
    dashboardView.classList.add("hidden");
    authView.classList.remove("hidden");
  }
});
