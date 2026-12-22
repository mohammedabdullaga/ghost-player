// Firebase Web App configuration for MeeM TV Control Panel (project: meem-tv-control)
// Dedicated control-plane project on safarestore@gmail.com; Trending & Radar stay on elitprime-a6b59.
// Public client identifiers only — access control is enforced by Firebase Auth & Firestore Rules.
export const firebaseConfig = {
  projectId: "meem-tv-control",
  appId: "1:409339608246:web:d1d7ca765b69213747fa17",
  storageBucket: "meem-tv-control.firebasestorage.app",
  apiKey: "AIzaSyBrtgh-PKtCRxyi1uY8f4GM5G8KzUf-jVA",
  authDomain: "meem-tv-control.firebaseapp.com",
  messagingSenderId: "409339608246",
  measurementId: "G-7MR5T0LWQJ"
};

export const CONTROL_DOC_COLLECTION = "meem_control";
export const CONTROL_DOC_ID = "public_config";
export const PROXY_DOC_ID = "proxy_config";
export const ADMINS_COLLECTION = "meem_control_admins";

export const DEFAULT_CONFIG = {
  // 1. Host & Stream Routing
  xtreamHost: "newbh4k.store",
  xtreamPort: 80,
  streamBaseUrl: "http://newbh4k.store",
  backupHosts: "",

  // 2. Branding & Logo
  appDisplayName: "MeeM TV",
  inAppLogoUrl: "",
  splashLogoUrl: "",
  loginBannerUrl: "",
  primaryAccentHex: "#00D2C4",
  surfaceColorHex: "#0A1628",

  // 3. Maintenance & Banners
  maintenanceMode: false,
  maintenanceMessage: "",
  announcementBanner: "",

  // 4. App Updates
  minSupportedVersionCode: 1,
  latestVersionCode: 1,
  forceUpdate: false,
  releaseNotes: "",
  apkDownloadUrl: "",

  // 5. SOCKS5 Proxy Routing Metadata (safe values only — credentials live in proxy_config)
  proxyEnabled: false,
  proxyMode: "optional",
  proxyBypassDomains: "googleapis.com,firebaseio.com,tmdb.org,themoviedb.org,theintrodb.org,thesportsdb.com,espn.com,espncdn.com",
  proxyLeaseEndpoint: "",

  // 6. Feature Kill-Switches
  trendingEnabled: true,
  sportsRadarEnabled: true,
  downloadsEnabled: true,
  qrPairingEnabled: true,
  commentaryStudioEnabled: true,
  vpnGuardEnabled: true,
  cloudUserSyncEnabled: true,

  // 7. Advanced Playback & Network
  defaultUserAgent: "ElitPrime",
  defaultPlayerEngine: "EXO",
  defaultDecoderMode: "AUTO",
  liveBufferPreset: "AUTO",
  connectTimeoutSec: 60,
  readTimeoutSec: 600,
  controlConfigTtlMinutes: 15,

  // 8. Support & Contact Links
  supportWhatsappNumber: "+97336144009",
  supportTelegramUrl: "",
  supportWebsiteUrl: "",
  supportMessage: "Need help? Contact MeeM TV Support on WhatsApp."
};

export const DEFAULT_PROXY_CONFIG = {
  enabled: false,
  protocol: "SOCKS5",
  host: "",
  port: 1080,
  username: "",
  password: ""
};
