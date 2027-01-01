(() => {
  const SESSION_TOKEN_KEY = "meem_cf_admin_token";
  const ACTIVE_BRAND_STORAGE_KEY = "meem_cf_active_brand_id";
  const ACTIVE_PAGE_STORAGE_KEY = "meem_cf_active_page";

  function readInitialUrlParam(key) {
    try {
      return new URLSearchParams(window.location.search).get(key)?.trim() || "";
    } catch {
      return "";
    }
  }

  function safeStorageGet(storage, key) {
    try {
      return storage.getItem(key) || "";
    } catch {
      return "";
    }
  }

  function safeStorageSet(storage, key, value) {
    try {
      storage.setItem(key, value);
    } catch {
      // Ignore storage quota/privacy restrictions
    }
  }

  function syncUrlState(brandId, pageKey) {
    try {
      const url = new URL(window.location.href);
      if (brandId) url.searchParams.set("brand", brandId);
      if (pageKey) url.searchParams.set("page", pageKey);
      window.history.replaceState(null, "", url.pathname + url.search + url.hash);
    } catch {
      // Ignore history API errors
    }
  }

  function applyPanelThemeForBrand(brandId, appName = "") {
    const idLower = String(brandId || "").trim().toLowerCase();
    const nameLower = String(appName || "").trim().toLowerCase();
    const isArena = idLower.includes("arena") || nameLower.includes("arena");
    document.body.dataset.panelTheme = isArena ? "arena" : "default";
  }

  const THEME_PRESETS = {
    meem_classic: {
      background_hex: "#0B0E14",
      surface_hex: "#1A202C",
      primary_hex: "#00D2C4",
      secondary_hex: "#00E5FF",
    },
    midnight_navy: {
      background_hex: "#090E1A",
      surface_hex: "#111A2E",
      primary_hex: "#38BDF8",
      secondary_hex: "#F59E0B",
    },
    velvet_rose: {
      background_hex: "#140B14",
      surface_hex: "#221322",
      primary_hex: "#E879A9",
      secondary_hex: "#E6C29F",
    },
  };

  const QUICK_BUYER_PALETTES = {
    crimson_arena: {
      name: "Crimson Arena",
      background_hex: "#13080B",
      surface_hex: "#221116",
      primary_hex: "#EF4444",
      secondary_hex: "#F59E0B",
    },
    emerald_sport: {
      name: "Emerald Sport",
      background_hex: "#07120E",
      surface_hex: "#10231C",
      primary_hex: "#10B981",
      secondary_hex: "#34D399",
    },
    royal_gold: {
      name: "Royal Gold",
      background_hex: "#0E0C07",
      surface_hex: "#1C1810",
      primary_hex: "#F59E0B",
      secondary_hex: "#FDE68A",
    },
    violet_cinema: {
      name: "Violet Cinema",
      background_hex: "#0E0916",
      surface_hex: "#1B122A",
      primary_hex: "#A855F7",
      secondary_hex: "#EC4899",
    },
    electric_cyan: {
      name: "Electric Cyan",
      background_hex: "#071018",
      surface_hex: "#102130",
      primary_hex: "#06B6D4",
      secondary_hex: "#38BDF8",
    },
    sunset_flame: {
      name: "Sunset Flame",
      background_hex: "#140B08",
      surface_hex: "#24140F",
      primary_hex: "#F97316",
      secondary_hex: "#FACC15",
    },
  };

  const DEFAULT_HOME_ROW_ORDER = [
    "brand_cards",
    "top_matches",
    "trending_now",
    "continue_watching",
    "trending_turkish",
    "arabic_drama",
    "because_you_watched",
    "movies",
  ];

  const HOME_ROW_LABELS = {
    brand_cards: "Explore by Brand",
    top_matches: "Sports Radar — Top Matches",
    trending_now: "Trending This Week",
    continue_watching: "Continue Watching",
    trending_turkish: "Trending Turkish",
    arabic_drama: "Arabic Drama & Khaliji",
    because_you_watched: "Because You Watched / Recently Added",
    movies: "Featured Movies",
    recently_added_series: "Recently Added Series",
    top_rated_movies: "Top Rated Movies",
    top_rated_series: "Top Rated Series",
    favorite_channels: "Favorite Channels",
    favorite_vod: "Favorite Movies & Series",
    sports_radar: "Sports Radar — Top Matches",
  };

  const MANAGEABLE_HOME_ROWS = [
    "brand_cards",
    "top_matches",
    "trending_now",
    "continue_watching",
    "trending_turkish",
    "arabic_drama",
    "because_you_watched",
    "movies",
    "recently_added_series",
    "top_rated_movies",
    "top_rated_series",
    "favorite_channels",
    "favorite_vod",
  ];

  const PAGE_META = {
    cards: {
      title: "Brand Cards",
      subtitle: "Create, organize, and reorder all Main Cards and Sub-Cards for Home, Live TV, Movies, and Series in one place.",
    },
    home: {
      title: "Home Layout",
      subtitle: "Customize the Home hero banner, arrange Home screen sections, and adjust display preferences.",
    },
    commentary: {
      title: "Commentary Studio",
      subtitle: "Manage live Arabic commentary audio channels, studio title, sync settings, and bulk server updates.",
    },
    kids: {
      title: "Kids Profile",
      subtitle: "Assign allowed Live TV channels, Movies, Series categories, and Brand Cards for Kids Profiles.",
    },
    avatars: {
      title: "Profile Avatars",
      subtitle: "Manage household profile portraits, set default Main & Kids avatars, and replace any artwork live.",
    },
    branding: {
      title: "Branding & Theme",
      subtitle: "Set your app name, inside logo, color palette, button style, backdrop framing, and opening splash intro.",
    },
    catalog: {
      title: "Media Server",
      subtitle: "Connect your media server account once to load categories and arrange channels, movies, and series inside cards.",
    },
    hosts: {
      title: "App Settings",
      subtitle: "Manage server addresses, Live TV format, maintenance mode, app updates, announcements, and support contacts.",
    },
  };

  const SURFACE_LABELS = {
    home: "Home",
    live: "Live TV",
    movies: "Movies",
    series: "Series",
  };

  const initialBrandId =
    readInitialUrlParam("brand") ||
    safeStorageGet(localStorage, ACTIVE_BRAND_STORAGE_KEY) ||
    "meem_tv";
  const initialPageKey =
    readInitialUrlParam("page") ||
    safeStorageGet(sessionStorage, ACTIVE_PAGE_STORAGE_KEY) ||
    "cards";

  // Apply panel theme immediately so page reloads never flash the wrong brand theme
  applyPanelThemeForBrand(initialBrandId);

  const state = {
    token: sessionStorage.getItem(SESSION_TOKEN_KEY) || "",
    activePage: PAGE_META[initialPageKey] ? initialPageKey : "cards",
    cardsSurfaceTab: "all",
    brands: [],
    activeBrandId: initialBrandId,
    activeBrand: null,
    catalogConnection: null,
    hosts: [],
    cards: [],
    profileAvatars: [],
    replacingAvatarId: null,
    eventChannelPicker: {
      categories: [],
      channels: [],
      selectedCategoryId: "all",
      loading: false,
      loadedBrandId: "",
      source: "",
    },
    commentaryStudio: {
      enabled: true,
      title: "",
      button_label: "",
      welcome_description: "",
      show_welcome_dialog: true,
      auto_sync_enabled: true,
      periodic_resync_minutes: 5,
      drift_threshold_ms: 400,
      default_delay_step_ms: 500,
      auto_prompt_foreign_channels: false,
    },
    kidsProfile: {
      enabled: true,
      home_live_category_id: "",
      live_category_ids: [],
      vod_category_ids: [],
      series_category_ids: [],
      brand_card_ids: [],
    },
    kidsCategoriesCache: {
      live: [],
      vod: [],
      series: [],
    },
    backups: [],
    commentaryChannels: [],
    commentarySearch: "",
    editingCommentaryId: null,
    homeRowOrder: [...DEFAULT_HOME_ROW_ORDER],
    filters: {
      unified: { query: "", status: "all" },
    },
    draggingCardId: null,
    draggingType: null,
    editingCardId: null,
    selectedCategoryIds: [],
    fetchedCategories: [],
    cardLocalPreviewUrl: null,
    ephemeralCatalog: {
      host: "",
      username: "",
      password: "",
    },
    itemOrder: {
      card: null,
      items: [],
      selectedIds: new Set(),
      lastClickedIndex: null,
      searchQuery: "",
      dirty: false,
      loading: false,
      source: "",
    },
  };

  const $ = (id) => document.getElementById(id);

  let toastTimer = null;
  function showToast(message, isError = false) {
    const el = $("toast");
    el.textContent = message;
    el.classList.toggle("error", isError);
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 3600);
  }

  async function apiFetch(path, options = {}) {
    const headers = new Headers(options.headers || {});
    if (state.token) {
      headers.set("Authorization", `Bearer ${state.token}`);
    }
    if (options.body && !(options.body instanceof FormData) && !headers.has("Content-Type")) {
      headers.set("Content-Type", "application/json");
    }
    const response = await fetch(path, { ...options, headers });
    const text = await response.text();
    let data = null;
    try {
      data = text ? JSON.parse(text) : null;
    } catch {
      data = { error: text || `HTTP ${response.status}` };
    }
    if (!response.ok) {
      if (response.status === 401) {
        signOut("Session expired or invalid token");
      }
      throw new Error(data?.error || `Request failed (HTTP ${response.status})`);
    }
    return data;
  }

  function signOut(errorMessage = "") {
    state.token = "";
    sessionStorage.removeItem(SESSION_TOKEN_KEY);
    $("app-view").classList.add("hidden");
    $("login-view").classList.remove("hidden");
    if (errorMessage) {
      $("login-error").textContent = errorMessage;
      $("login-error").classList.remove("hidden");
    } else {
      $("login-error").classList.add("hidden");
    }
  }

  async function unlockDashboard() {
    $("login-view").classList.add("hidden");
    $("app-view").classList.remove("hidden");
    switchPage(state.activePage);
    await loadBrandsList();
  }

  function setMobileDrawerOpen(open) {
    const sidebar = $("sidebar");
    const backdrop = $("sidebar-backdrop");
    if (!sidebar || !backdrop) return;
    sidebar.classList.toggle("is-open", open);
    backdrop.classList.toggle("hidden", !open);
    document.body.classList.toggle("drawer-open", open);
  }

  function switchPage(pageKey) {
    if (!PAGE_META[pageKey]) pageKey = "cards";
    state.activePage = pageKey;
    safeStorageSet(sessionStorage, ACTIVE_PAGE_STORAGE_KEY, pageKey);
    syncUrlState(state.activeBrandId, pageKey);
    document.querySelectorAll(".nav-item").forEach((btn) => {
      const isActive = btn.dataset.page === pageKey;
      btn.classList.toggle("active", isActive);
      btn.setAttribute("aria-selected", String(isActive));
    });
    document.querySelectorAll(".page-panel").forEach((panel) => {
      panel.classList.toggle("hidden", panel.id !== `page-${pageKey}`);
    });
    $("page-heading").textContent = PAGE_META[pageKey].title;
    $("page-subheading").textContent = PAGE_META[pageKey].subtitle;
    setMobileDrawerOpen(false);
  }

  async function loadBrandsList(preferredBrandId = null) {
    const res = await apiFetch("/api/v1/admin/brands");
    state.brands = res.brands || [];
    const selectors = [$("brand-selector"), $("mobile-brand-selector")].filter(Boolean);
    for (const selector of selectors) {
      selector.innerHTML = "";
      for (const brand of state.brands) {
        const opt = document.createElement("option");
        opt.value = brand.brand_id;
        opt.textContent = selector.id === "mobile-brand-selector"
          ? brand.app_name || brand.brand_id
          : `${brand.app_name} (${brand.brand_id})`;
        selector.appendChild(opt);
      }
    }
    const targetId =
      preferredBrandId ||
      (state.brands.some((b) => b.brand_id === state.activeBrandId)
        ? state.activeBrandId
        : state.brands[0]?.brand_id || "meem_tv");
    state.activeBrandId = targetId;
    for (const selector of selectors) {
      selector.value = targetId;
    }
    await loadBrandDetails(targetId);
  }

  async function loadBrandDetails(brandId) {
    const brand = await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(brandId)}`);
    state.activeBrandId = brand.brand_id;
    state.activeBrand = brand;
    state.hosts = Array.isArray(brand.hosts) ? [...brand.hosts] : [];
    state.linkedBrandIds = Array.isArray(brand.linked_brand_ids) ? [...brand.linked_brand_ids] : [];
    state.cards = Array.isArray(brand.brand_cards) ? [...brand.brand_cards] : [];

    // Persist selected brand across page refreshes & sync browser URL (?brand=...)
    safeStorageSet(localStorage, ACTIVE_BRAND_STORAGE_KEY, brand.brand_id);
    syncUrlState(brand.brand_id, state.activePage);
    applyPanelThemeForBrand(brand.brand_id, brand.app_name);

    // Keep both desktop & mobile brand selectors in sync
    if ($("brand-selector")) $("brand-selector").value = brand.brand_id;
    if ($("mobile-brand-selector")) $("mobile-brand-selector").value = brand.brand_id;

    // Sidebar, mobile topbar, page title & active brand indicator
    const displayName = brand.app_name || brand.brand_id;
    document.title = `${displayName} — App Control Panel`;
    $("sidebar-brand-name").textContent = displayName;
    if ($("mobile-brand-name")) $("mobile-brand-name").textContent = displayName;
    if ($("active-brand-pill-name")) $("active-brand-pill-name").textContent = displayName;
    const pillDot = $("active-brand-pill-dot");
    if (pillDot) {
      const accent = brand.theme?.primary_hex || "#38BDF8";
      pillDot.style.background = accent;
      pillDot.style.boxShadow = `0 0 8px ${accent}`;
    }
    const sidebarLogo = $("sidebar-brand-logo");
    const sidebarDot = $("sidebar-brand-dot");
    const mobileLogo = $("mobile-brand-logo");
    if (brand.inside_logo_url) {
      sidebarLogo.src = brand.inside_logo_url;
      sidebarLogo.classList.remove("hidden");
      sidebarDot.classList.add("hidden");
      if (mobileLogo) {
        mobileLogo.src = brand.inside_logo_url;
        mobileLogo.classList.remove("hidden");
      }
    } else {
      sidebarLogo.classList.add("hidden");
      sidebarDot.classList.remove("hidden");
      if (mobileLogo) mobileLogo.classList.add("hidden");
    }

    const link = $("public-config-link");
    if (link) {
      link.href = `/api/v1/config/${encodeURIComponent(brand.brand_id)}`;
      link.textContent = `/api/v1/config/${brand.brand_id}`;
    }

    const updatedText = brand.updated_at
      ? `Last synced: ${new Date(brand.updated_at).toLocaleString()}`
      : "";
    $("global-updated-at").textContent = updatedText;
    $("hosts-updated-at").textContent = updatedText;

    // Populate Hosts & Updates
    renderHostsList();
    renderLinkedBrandsList();
    $("latest-version-input").value = brand.update?.latest_version_code ?? 1;
    $("min-version-input").value = brand.update?.min_version_code ?? 1;
    $("apk-url-input").value = brand.update?.apk_url || "";
    $("force-update-toggle").checked = Boolean(brand.update?.force_update);
    $("maintenance-mode-toggle").checked = Boolean(brand.maintenance?.enabled);
    $("maintenance-message-input").value = brand.maintenance?.message || "";
    if ($("tmdb-api-key-input")) $("tmdb-api-key-input").value = brand.tmdb_api_key || "";
    if ($("live-stream-format-select")) {
      $("live-stream-format-select").value = ["hls", "m3u8", "ts"].includes(brand.live_stream_format)
        ? brand.live_stream_format
        : "hls";
    }
    if ($("proxy-hosts-input")) {
      $("proxy-hosts-input").value = Array.isArray(brand.proxy_hosts) ? brand.proxy_hosts.join(", ") : "";
    }
    if ($("byedpi-available-toggle")) {
      $("byedpi-available-toggle").checked =
        brand.byedpi_available === undefined ? true : Boolean(brand.byedpi_available);
    }
    if ($("announcement-banner-input")) {
      $("announcement-banner-input").value = brand.announcement_banner || "";
    }
    if ($("support-whatsapp-input")) $("support-whatsapp-input").value = brand.support?.whatsapp || "";
    if ($("support-telegram-input")) $("support-telegram-input").value = brand.support?.telegram || "";
    if ($("support-website-input")) $("support-website-input").value = brand.support?.website || "";
    if ($("support-message-input")) $("support-message-input").value = brand.support?.message || "";

    // Populate Branding & Theme
    $("app-name-input").value = brand.app_name || "";
    $("inside-logo-url-input").value = brand.inside_logo_url || "";
    $("custom-theme-name-input").value = brand.theme?.custom_theme_name || "";
    renderExtractedLogoSwatches([]);
    if ($("logo-extract-status")) {
      $("logo-extract-status").textContent = brand.inside_logo_url
        ? "Click Auto-Match to extract dark theme colors from this logo"
        : "Upload or link a buyer logo to generate a matching dark palette";
    }
    applyColorsToInputs({
      background_hex: brand.theme?.background_hex || "#0B0E14",
      surface_hex: brand.theme?.surface_hex || "#1A202C",
      primary_hex: brand.theme?.primary_hex || "#00D2C4",
      secondary_hex: brand.theme?.secondary_hex || "#00E5FF",
      default_preset: brand.theme?.default_preset || "meem_classic",
    });

    // Populate Opening Intro (max 15s)
    const intro = brand.intro || {};
    $("intro-enabled-toggle").checked = Boolean(intro.raw_enabled ?? intro.enabled);
    $("intro-media-type-select").value = intro.media_type || "none";
    $("intro-media-url-input").value = intro.media_url || "";
    const introSec = Math.max(1, Math.min(15, parseInt(intro.duration_sec ?? 3, 10) || 3));
    $("intro-duration-input").value = String(introSec);
    $("intro-duration-value").textContent = String(introSec);

    const ui = brand.ui || {};
    $("button-shape-select").value = ui.button_shape || "pill";
    const radiusDp = Number.isFinite(Number(ui.card_radius_dp)) ? Number(ui.card_radius_dp) : 12;
    $("card-radius-input").value = String(radiusDp);
    $("card-radius-value").textContent = String(radiusDp);

    const heroLogo = ui.hero_logo_enabled !== false;
    const heroImageFit = ui.hero_image_fit === "full_bleed" ? "full_bleed" : "fit_16_9";
    const heroTopCrop = Number.isFinite(Number(ui.hero_image_top_crop_pct))
      ? Math.max(0, Math.min(55, parseInt(ui.hero_image_top_crop_pct, 10)))
      : 30;
    const heroZoom = Number.isFinite(Number(ui.hero_image_zoom_pct))
      ? Math.max(100, Math.min(160, parseInt(ui.hero_image_zoom_pct, 10)))
      : 100;
    const navLabels = ui.navbar_show_labels !== false;
    const allowTheme = ui.allow_user_theme_switch !== false;
    $("hero-logo-enabled-toggle").checked = heroLogo;
    $("hero-image-fit-select").value = heroImageFit;
    $("hero-image-top-crop-input").value = String(heroTopCrop);
    $("hero-image-top-crop-value").textContent = String(heroTopCrop);
    $("hero-image-zoom-input").value = String(heroZoom);
    $("hero-image-zoom-value").textContent = String(heroZoom);
    $("navbar-show-labels-toggle").checked = navLabels;
    $("allow-theme-switch-toggle").checked = allowTheme;
    $("home-hero-logo-toggle").checked = heroLogo;
    $("home-navbar-labels-toggle").checked = navLabels;
    $("home-allow-theme-switch-toggle").checked = allowTheme;

    const heroBanner = brand.hero_banner || {};
    $("hero-banner-enabled-toggle").checked = Boolean(heroBanner.raw_enabled ?? heroBanner.enabled);
    $("hero-banner-image-url-input").value = heroBanner.image_url || "";
    $("hero-banner-badge-input").value = heroBanner.badge || "";
    $("hero-banner-title-input").value = heroBanner.title || "";
    $("hero-banner-message-input").value = heroBanner.message || "";

    const fe = brand.featured_event || {};
    if ($("featured-event-enabled-toggle")) {
      $("featured-event-enabled-toggle").checked = Boolean(fe.raw_enabled ?? fe.enabled);
      $("featured-event-badge-input").value = fe.badge || "";
      $("featured-event-title-input").value = fe.title || "";
      $("featured-event-subtitle-input").value = fe.subtitle || "";
      $("featured-event-channel-id-input").value = fe.channel_id || "";
      $("featured-event-channel-name-input").value = fe.channel_name || "";
      $("featured-event-image-url-input").value = fe.image_url || "";
      $("featured-event-cta-input").value = fe.cta_label || "";
      if (state.eventChannelPicker.loadedBrandId !== brand.brand_id) {
        state.eventChannelPicker = {
          categories: [],
          channels: [],
          selectedCategoryId: "all",
          loading: false,
          loadedBrandId: "",
          source: "",
        };
        $("event-channel-picker-body")?.classList.add("hidden");
        $("event-refresh-channels-btn")?.classList.add("hidden");
        if ($("event-channel-search-input")) $("event-channel-search-input").value = "";
        if ($("event-channel-results")) $("event-channel-results").innerHTML = "";
        if ($("event-channel-picker-status")) $("event-channel-picker-status").textContent = "";
      }
      updateEventSelectedChannelPill();
      updateFeaturedEventPreview();
    }

    const kp = brand.kids_profile || {};
    state.kidsProfile = {
      enabled: kp.enabled !== false,
      home_live_category_id: String(kp.home_live_category_id || "").trim(),
      live_category_ids: Array.isArray(kp.live_category_ids) ? [...kp.live_category_ids] : [],
      vod_category_ids: Array.isArray(kp.vod_category_ids) ? [...kp.vod_category_ids] : [],
      series_category_ids: Array.isArray(kp.series_category_ids) ? [...kp.series_category_ids] : [],
      brand_card_ids: Array.isArray(kp.brand_card_ids) ? kp.brand_card_ids.map(Number).filter((n) => n > 0) : [],
    };
    state.kidsCategoriesCache = { live: [], vod: [], series: [] };
    renderKidsProfilePanel();
    loadBrandBackups(brand.brand_id);

    state.homeRowOrder =
      Array.isArray(ui.home_row_order) && ui.home_row_order.length > 0
        ? [...ui.home_row_order]
        : [...DEFAULT_HOME_ROW_ORDER];

    updateLogoPreview();
    updateThemePreview();
    updateIntroPreview();
    updateHeroBannerPreview();

    state.catalogConnection = brand.catalog_connection || null;
    renderCatalogConnection();

    const commentaryStudio = brand.commentary_studio || {};
    state.commentaryStudio = {
      enabled: commentaryStudio.enabled !== false,
      title: String(commentaryStudio.title || ""),
      button_label: String(commentaryStudio.button_label || ""),
      welcome_description: String(commentaryStudio.welcome_description || ""),
      show_welcome_dialog: commentaryStudio.show_welcome_dialog !== false,
      auto_sync_enabled: commentaryStudio.auto_sync_enabled !== false,
      periodic_resync_minutes: Number.isFinite(Number(commentaryStudio.periodic_resync_minutes))
        ? Number(commentaryStudio.periodic_resync_minutes)
        : 5,
      drift_threshold_ms: Number.isFinite(Number(commentaryStudio.drift_threshold_ms))
        ? Number(commentaryStudio.drift_threshold_ms)
        : 400,
      default_delay_step_ms: Number.isFinite(Number(commentaryStudio.default_delay_step_ms))
        ? Number(commentaryStudio.default_delay_step_ms)
        : 500,
      auto_prompt_foreign_channels: Boolean(commentaryStudio.auto_prompt_foreign_channels),
    };
    state.commentaryChannels = Array.isArray(commentaryStudio.channels)
      ? [...commentaryStudio.channels]
      : [];
    renderCommentaryStudio();

    state.profileAvatars = Array.isArray(brand.profile_avatars)
      ? [...brand.profile_avatars]
      : [];
    renderProfileAvatars();

    // Render all per-page card grids + Home shelf order
    renderAllCardPages();
    renderHomeRowOrderList();

    if (!state.ephemeralCatalog.host && (state.catalogConnection?.host || state.hosts[0])) {
      $("catalog-host-input").value = state.catalogConnection?.host || state.hosts[0];
    }
  }

  // ---------- Per-Surface Card Helpers ----------
  function resolvedCardSurface(card) {
    const raw = String(card?.surface_scope || "").trim().toLowerCase();
    if (raw === "home" || raw === "live" || raw === "movies" || raw === "series") return raw;
    const ct = String(card?.content_type || "live").trim().toLowerCase();
    if (ct === "vod") return "movies";
    if (ct === "series") return "series";
    return "live";
  }

  function isSubCard(card) {
    return card?.parent_card_id !== null && card?.parent_card_id !== undefined && Number(card.parent_card_id) > 0;
  }

  function subCardsFor(parentCardId) {
    const pid = Number(parentCardId);
    if (!Number.isFinite(pid) || pid <= 0) return [];
    return state.cards
      .filter((c) => Number(c.parent_card_id || 0) === pid)
      .sort((a, b) => Number(a.sort_order ?? 0) - Number(b.sort_order ?? 0) || Number(a.id) - Number(b.id));
  }

  function isCardShownOnHome(card) {
    if (isSubCard(card)) return false;
    return resolvedCardSurface(card) === "home" || Boolean(card?.show_on_home);
  }

  function cardsForGridGroup(groupKey) {
    const mainCards = state.cards.filter((c) => !isSubCard(c));
    if (groupKey === "all") {
      return mainCards;
    }
    if (groupKey === "home") {
      return mainCards.filter((c) => isCardShownOnHome(c));
    }
    if (groupKey === "live") {
      return mainCards.filter(
        (c) => resolvedCardSurface(c) === "live" || String(c.content_type).toLowerCase() === "live"
      );
    }
    if (groupKey === "vod") {
      return mainCards.filter(
        (c) => resolvedCardSurface(c) === "movies" || String(c.content_type).toLowerCase() === "vod"
      );
    }
    if (groupKey === "series") {
      return mainCards.filter(
        (c) => resolvedCardSurface(c) === "series" || String(c.content_type).toLowerCase() === "series"
      );
    }
    return [];
  }

  function updateSectionStats() {
    const allMainCards = cardsForGridGroup("all");
    const homeCards = cardsForGridGroup("home");
    const liveCards = cardsForGridGroup("live");
    const vodCards = cardsForGridGroup("vod");
    const seriesCards = cardsForGridGroup("series");
    const activeCards = cardsForGridGroup(state.cardsSurfaceTab || "all");
    const activeSubCardCount = activeCards.reduce((sum, c) => sum + subCardsFor(c.id).length, 0);

    if ($("nav-count-cards")) $("nav-count-cards").textContent = String(allMainCards.length);
    if ($("nav-count-home-rows")) $("nav-count-home-rows").textContent = String(state.homeRowOrder.length);

    if ($("tab-count-all")) $("tab-count-all").textContent = String(allMainCards.length);
    if ($("tab-count-home")) $("tab-count-home").textContent = String(homeCards.length);
    if ($("tab-count-live")) $("tab-count-live").textContent = String(liveCards.length);
    if ($("tab-count-vod")) $("tab-count-vod").textContent = String(vodCards.length);
    if ($("tab-count-series")) $("tab-count-series").textContent = String(seriesCards.length);

    if ($("stat-cards-total")) $("stat-cards-total").textContent = String(activeCards.length);
    if ($("stat-cards-visible")) {
      $("stat-cards-visible").textContent = String(activeCards.filter((c) => c.enabled).length);
    }
    if ($("stat-cards-hidden")) {
      $("stat-cards-hidden").textContent = String(activeCards.filter((c) => !c.enabled).length);
    }
    if ($("stat-cards-subcards")) $("stat-cards-subcards").textContent = String(activeSubCardCount);
  }

  function setCardsSurfaceTab(tabKey) {
    const valid = ["all", "home", "live", "vod", "series"].includes(tabKey) ? tabKey : "all";
    state.cardsSurfaceTab = valid;
    document.querySelectorAll("[data-cards-surface]").forEach((btn) => {
      const isActive = btn.dataset.cardsSurface === valid;
      btn.classList.toggle("active", isActive);
      btn.setAttribute("aria-selected", String(isActive));
    });
    renderAllCardPages();
  }

  function renderAllCardPages() {
    updateSectionStats();
    renderCardsGridForType(state.cardsSurfaceTab || "all");
  }

  async function persistCardOrder(orderedIds) {
    try {
      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/reorder`,
        {
          method: "PUT",
          body: JSON.stringify({ ordered_ids: orderedIds }),
        }
      );
      const updatedCards = Array.isArray(res.cards)
        ? res.cards
        : Array.isArray(res.brand_cards)
        ? res.brand_cards
        : null;
      if (updatedCards) {
        state.cards = updatedCards;
      }
      renderAllCardPages();
      showToast("Updated card order");
    } catch (err) {
      showToast(err.message, true);
      await loadBrandDetails(state.activeBrandId);
    }
  }

  async function reorderWithinType(groupKey, fromCardId, toCardId) {
    const group = cardsForGridGroup(groupKey);
    const fromIdx = group.findIndex((c) => c.id === fromCardId);
    const toIdx = group.findIndex((c) => c.id === toCardId);
    if (fromIdx < 0 || toIdx < 0 || fromIdx === toIdx) return;

    const reorderedGroup = [...group];
    const [moved] = reorderedGroup.splice(fromIdx, 1);
    reorderedGroup.splice(toIdx, 0, moved);

    // Replace only the positions of items belonging to this group in state.cards
    const groupIdSet = new Set(reorderedGroup.map((c) => c.id));
    let ptr = 0;
    const merged = state.cards.map((c) => (groupIdSet.has(c.id) ? reorderedGroup[ptr++] : c)).map((c, idx) => ({
      ...c,
      sort_order: idx,
    }));

    state.cards = merged;
    renderAllCardPages();
    await persistCardOrder(merged.map((c) => c.id));
  }

  async function moveCardInTypeByOffset(groupKey, cardId, delta) {
    const group = cardsForGridGroup(groupKey);
    const idx = group.findIndex((c) => c.id === cardId);
    const targetIdx = idx + delta;
    if (idx < 0 || targetIdx < 0 || targetIdx >= group.length) return;
    await reorderWithinType(groupKey, cardId, group[targetIdx].id);
  }

  async function moveSubCardByOffset(parentCardId, subCardId, delta) {
    const siblings = subCardsFor(parentCardId);
    const idx = siblings.findIndex((c) => c.id === subCardId);
    const targetIdx = idx + delta;
    if (idx < 0 || targetIdx < 0 || targetIdx >= siblings.length) return;

    const reordered = [...siblings];
    const [moved] = reordered.splice(idx, 1);
    reordered.splice(targetIdx, 0, moved);

    const siblingIdSet = new Set(reordered.map((c) => c.id));
    let ptr = 0;
    const merged = state.cards
      .map((c) => (siblingIdSet.has(c.id) ? reordered[ptr++] : c))
      .map((c, i) => ({ ...c, sort_order: i }));

    state.cards = merged;
    renderAllCardPages();
    await persistCardOrder(merged.map((c) => c.id));
  }

  async function toggleCardEnabled(card, enabled) {
    const hasCategories = Array.isArray(card.category_ids) && card.category_ids.length > 0;
    const hasEnabledSubs = !isSubCard(card) && subCardsFor(card.id).some((sc) => sc.enabled);
    if (enabled && !hasCategories && !hasEnabledSubs) {
      showToast(`Cannot enable "${card.title}" without at least 1 category_id or active sub-card`, true);
      renderAllCardPages();
      return;
    }
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/${card.id}`,
        {
          method: "PUT",
          body: JSON.stringify({ enabled }),
        }
      );
      card.enabled = enabled;
      renderAllCardPages();
      showToast(enabled ? `Enabled "${card.title}"` : `Hidden "${card.title}"`);
    } catch (err) {
      showToast(err.message, true);
      await loadBrandDetails(state.activeBrandId);
    }
  }

  async function toggleCardShowOnHome(card, showOnHome) {
    const currentSurface = resolvedCardSurface(card);
    const nextSurface = !showOnHome && currentSurface === "home"
      ? (card.content_type === "vod" ? "movies" : card.content_type === "series" ? "series" : "live")
      : currentSurface;
    try {
      const updated = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/${card.id}`,
        {
          method: "PUT",
          body: JSON.stringify({ show_on_home: showOnHome, surface_scope: nextSurface }),
        }
      );
      card.show_on_home = Boolean(updated.show_on_home);
      card.surface_scope = updated.surface_scope || nextSurface;
      renderAllCardPages();
      showToast(
        showOnHome
          ? `Pinned "${card.title}" to Home`
          : `Removed "${card.title}" from Home feed`
      );
    } catch (err) {
      showToast(err.message, true);
      await loadBrandDetails(state.activeBrandId);
    }
  }

  async function toggleCardCrossHost(card, crossHostEnabled) {
    try {
      const updated = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/${card.id}`,
        {
          method: "PUT",
          body: JSON.stringify({ cross_host_enabled: crossHostEnabled }),
        }
      );
      card.cross_host_enabled = Boolean(updated.cross_host_enabled);
      renderAllCardPages();
      showToast(
        card.cross_host_enabled
          ? `Enabled "${card.title}" for Cross-Host partner apps`
          : `Disabled "${card.title}" on Cross-Host partner apps`
      );
    } catch (err) {
      showToast(err.message, true);
      await loadBrandDetails(state.activeBrandId);
    }
  }

  function renderCardsGridForType(groupKey) {
    const grid = $("cards-grid-unified") || $(`cards-grid-${groupKey}`);
    if (!grid) return;
    grid.innerHTML = "";

    const allInGroup = cardsForGridGroup(groupKey);
    const { query, status } = state.filters.unified || { query: "", status: "all" };
    const q = query.trim().toLowerCase();

    const visibleCards = allInGroup.filter((card) => {
      if (status === "enabled" && !card.enabled) return false;
      if (status === "disabled" && card.enabled) return false;
      if (!q) return true;
      const inTitle = String(card.title || "").toLowerCase().includes(q);
      const inCats = (card.category_ids || []).some((id) => String(id).toLowerCase().includes(q));
      const inSubs = subCardsFor(card.id).some(
        (sub) =>
          String(sub.title || "").toLowerCase().includes(q) ||
          (sub.category_ids || []).some((id) => String(id).toLowerCase().includes(q))
      );
      return inTitle || inCats || inSubs;
    });

    if (allInGroup.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent =
        groupKey === "all"
          ? 'No Brand Cards yet. Click "+ Add Brand Card" above to create your first card.'
          : groupKey === "home"
          ? 'No cards pinned to Home yet. Toggle "Show on Home" on any card or click "+ Add Brand Card" above.'
          : `No cards in ${SURFACE_LABELS[groupKey === "vod" ? "movies" : groupKey] || groupKey} yet. Click "+ Add Brand Card" above to create one.`;
      grid.appendChild(empty);
      return;
    }

    if (visibleCards.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent = "No cards match your current search or visibility filter.";
      grid.appendChild(empty);
      return;
    }

    const isFiltered = Boolean(q || status !== "all");

    visibleCards.forEach((card) => {
      const sectionIndex = allInGroup.findIndex((c) => c.id === card.id);
      const surface = resolvedCardSurface(card);
      const pinnedHome = isCardShownOnHome(card);

      const tile = document.createElement("div");
      tile.className = `brand-card-tile${card.enabled ? "" : " disabled-card"}`;
      tile.draggable = !isFiltered;
      tile.dataset.cardId = String(card.id);

      if (!isFiltered) {
        tile.addEventListener("dragstart", (e) => {
          state.draggingCardId = card.id;
          state.draggingType = groupKey;
          tile.classList.add("dragging");
          e.dataTransfer.effectAllowed = "move";
          e.dataTransfer.setData("text/plain", String(card.id));
        });
        tile.addEventListener("dragend", () => {
          state.draggingCardId = null;
          state.draggingType = null;
          tile.classList.remove("dragging");
          grid.querySelectorAll(".drag-over").forEach((el) => el.classList.remove("drag-over"));
        });
        tile.addEventListener("dragover", (e) => {
          e.preventDefault();
          if (state.draggingType === groupKey && state.draggingCardId !== null && state.draggingCardId !== card.id) {
            tile.classList.add("drag-over");
          }
        });
        tile.addEventListener("dragleave", () => tile.classList.remove("drag-over"));
        tile.addEventListener("drop", async (e) => {
          e.preventDefault();
          tile.classList.remove("drag-over");
          if (state.draggingType !== groupKey || state.draggingCardId === null || state.draggingCardId === card.id) {
            return;
          }
          await reorderWithinType(groupKey, state.draggingCardId, card.id);
        });
      }

      const thumb = document.createElement("div");
      thumb.className = "brand-card-thumb";

      const orderPill = document.createElement("span");
      orderPill.className = "card-order-pill";
      orderPill.textContent = `#${sectionIndex + 1}`;
      thumb.appendChild(orderPill);

      const statusPill = document.createElement("span");
      statusPill.className = `card-status-pill ${card.enabled ? "is-visible" : "is-hidden"}`;
      statusPill.textContent = card.enabled ? "Visible" : "Hidden";
      thumb.appendChild(statusPill);

      if (card.image_url) {
        const img = document.createElement("img");
        img.src = card.image_url;
        img.alt = card.title;
        img.loading = "lazy";
        thumb.appendChild(img);
      } else {
        const noImg = document.createElement("span");
        noImg.className = "muted small";
        noImg.textContent = "No Image";
        thumb.appendChild(noImg);
      }

      const body = document.createElement("div");
      body.className = "brand-card-body";

      const top = document.createElement("div");
      top.className = "brand-card-top";
      const title = document.createElement("strong");
      title.textContent = card.title;
      const catCount = document.createElement("span");
      catCount.className = "muted small";
      catCount.textContent = `${card.category_ids.length} cat${card.category_ids.length === 1 ? "" : "s"}`;
      top.append(title, catCount);

      const badgesRow = document.createElement("div");
      badgesRow.className = "card-badges-row";
      const surfaceBadge = document.createElement("span");
      surfaceBadge.className = `badge badge-${surface}`;
      surfaceBadge.textContent = SURFACE_LABELS[surface] || surface;
      badgesRow.appendChild(surfaceBadge);

      const childSubCards = subCardsFor(card.id);
      const hasEnabledSubs = childSubCards.some((sc) => sc.enabled);

      if (pinnedHome && surface !== "home") {
        const homePinBadge = document.createElement("span");
        homePinBadge.className = "badge badge-home";
        homePinBadge.textContent = "On Home";
        badgesRow.appendChild(homePinBadge);
      }
      if (childSubCards.length > 0) {
        const subBadge = document.createElement("span");
        subBadge.className = "badge badge-subcards";
        subBadge.textContent = `${childSubCards.length} Sub-Card${childSubCards.length === 1 ? "" : "s"}`;
        badgesRow.appendChild(subBadge);
      }
      if ((card.category_ids || []).length === 0 && !hasEnabledSubs) {
        const warnBadge = document.createElement("span");
        warnBadge.className = "badge badge-warning";
        warnBadge.textContent = "No Categories";
        badgesRow.appendChild(warnBadge);
      }
      if (Array.isArray(card.item_order) && card.item_order.length > 0) {
        const orderBadge = document.createElement("span");
        orderBadge.className = "badge badge-order";
        orderBadge.textContent = `Ordered (${card.item_order.length})`;
        badgesRow.appendChild(orderBadge);
      }
      if (card.cross_host_enabled) {
        const crossBadge = document.createElement("span");
        crossBadge.className = "badge badge-cross-host";
        crossBadge.textContent = card.cross_host_key
          ? `Cross-Host (${card.cross_host_key})`
          : "Cross-Host";
        badgesRow.appendChild(crossBadge);
      }

      const catsWrap = document.createElement("div");
      catsWrap.className = "brand-card-cats";
      const maxShown = 5;
      (card.category_ids || []).slice(0, maxShown).forEach((cid) => {
        const pill = document.createElement("span");
        pill.className = "mini-cat-pill";
        pill.textContent = `#${cid}`;
        catsWrap.appendChild(pill);
      });
      if ((card.category_ids || []).length > maxShown) {
        const more = document.createElement("span");
        more.className = "mini-cat-pill";
        more.textContent = `+${card.category_ids.length - maxShown}`;
        catsWrap.appendChild(more);
      }

      const quickControls = document.createElement("div");
      quickControls.className = "card-quick-controls";

      const moveGroup = document.createElement("div");
      moveGroup.className = "card-move-group";

      const upBtn = document.createElement("button");
      upBtn.type = "button";
      upBtn.className = "btn btn-ghost small-btn";
      upBtn.textContent = "↑";
      upBtn.title = "Move Up";
      upBtn.disabled = sectionIndex === 0;
      upBtn.onclick = () => moveCardInTypeByOffset(groupKey, card.id, -1);

      const downBtn = document.createElement("button");
      downBtn.type = "button";
      downBtn.className = "btn btn-ghost small-btn";
      downBtn.textContent = "↓";
      downBtn.title = "Move Down";
      downBtn.disabled = sectionIndex === allInGroup.length - 1;
      downBtn.onclick = () => moveCardInTypeByOffset(groupKey, card.id, 1);

      moveGroup.append(upBtn, downBtn);

      const toggleLabel = document.createElement("label");
      toggleLabel.className = "mini-toggle";
      const toggleInput = document.createElement("input");
      toggleInput.type = "checkbox";
      toggleInput.checked = Boolean(card.enabled);
      toggleInput.onchange = () => toggleCardEnabled(card, toggleInput.checked);
      const toggleText = document.createElement("span");
      toggleText.textContent = card.enabled ? "Enabled" : "Hidden";
      toggleLabel.append(toggleInput, toggleText);

      quickControls.append(moveGroup, toggleLabel);

      const homeToggleRow = document.createElement("div");
      homeToggleRow.className = "card-toggles-row";
      const homeToggleLabel = document.createElement("label");
      homeToggleLabel.className = "mini-toggle";
      const homeToggleInput = document.createElement("input");
      homeToggleInput.type = "checkbox";
      homeToggleInput.checked = pinnedHome;
      homeToggleInput.onchange = () => toggleCardShowOnHome(card, homeToggleInput.checked);
      const homeToggleText = document.createElement("span");
      homeToggleText.textContent = "Show on Home";
      homeToggleLabel.append(homeToggleInput, homeToggleText);

      const crossHostLabel = document.createElement("label");
      crossHostLabel.className = "mini-toggle";
      crossHostLabel.title =
        "Show this card in both apps when connected to a partner host (matched by title/key)";
      const crossHostInput = document.createElement("input");
      crossHostInput.type = "checkbox";
      crossHostInput.checked = Boolean(card.cross_host_enabled);
      crossHostInput.onchange = () => toggleCardCrossHost(card, crossHostInput.checked);
      const crossHostText = document.createElement("span");
      crossHostText.textContent = "Cross-Host";
      crossHostLabel.append(crossHostInput, crossHostText);

      homeToggleRow.append(homeToggleLabel, crossHostLabel);

      const actions = document.createElement("div");
      actions.className = "brand-card-actions";
      const orderBtn = document.createElement("button");
      orderBtn.type = "button";
      orderBtn.className = "btn btn-primary small-btn flex-1";
      orderBtn.textContent = card.content_type === "live" ? "Order Channels" : "Order Items";
      orderBtn.disabled = (card.category_ids || []).length === 0;
      orderBtn.title =
        (card.category_ids || []).length === 0
          ? "Assign at least 1 category first"
          : "Arrange & bulk-move channels/items inside this Brand Card";
      orderBtn.onclick = () => openItemOrderModal(card);

      const editBtn = document.createElement("button");
      editBtn.type = "button";
      editBtn.className = "btn btn-secondary small-btn";
      editBtn.textContent = "Edit";
      editBtn.onclick = () => openCardEditor(card, surface);

      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn btn-danger small-btn";
      delBtn.textContent = "✕";
      delBtn.title = "Delete Card";
      delBtn.onclick = () => deleteCard(card);

      actions.append(orderBtn, editBtn, delBtn);

      // Nested Sub-Cards Section (e.g. Netflix Kids, Netflix Action inside Netflix)
      const subSection = document.createElement("div");
      subSection.className = "subcards-section";

      const subHeader = document.createElement("div");
      subHeader.className = "subcards-header";
      const subLabel = document.createElement("span");
      subLabel.className = "subcards-header-label";
      subLabel.textContent =
        childSubCards.length > 0 ? `Sub-Cards (${childSubCards.length})` : "Sub-Cards";
      const addSubBtn = document.createElement("button");
      addSubBtn.type = "button";
      addSubBtn.className = "btn btn-ghost small-btn";
      addSubBtn.textContent = "+ Sub-Card";
      addSubBtn.title = `Add a Sub-Card inside "${card.title}"`;
      addSubBtn.onclick = () => openCardEditor(null, surface, card);
      subHeader.append(subLabel, addSubBtn);
      subSection.appendChild(subHeader);

      if (childSubCards.length > 0) {
        const subList = document.createElement("div");
        subList.className = "subcards-list";
        childSubCards.forEach((sub, subIdx) => {
          const row = document.createElement("div");
          row.className = `subcard-row${sub.enabled ? "" : " is-disabled"}`;

          if (sub.image_url) {
            const sImg = document.createElement("img");
            sImg.className = "subcard-thumb";
            sImg.src = sub.image_url;
            sImg.alt = sub.title;
            sImg.loading = "lazy";
            row.appendChild(sImg);
          } else {
            const fallback = document.createElement("span");
            fallback.className = "subcard-thumb-fallback";
            fallback.textContent = String(sub.content_type || "vod").slice(0, 3).toUpperCase();
            row.appendChild(fallback);
          }

          const meta = document.createElement("div");
          meta.className = "subcard-meta";
          const sTitle = document.createElement("span");
          sTitle.className = "subcard-title";
          sTitle.textContent = sub.title;
          const sSub = document.createElement("span");
          sSub.className = "subcard-submeta";
          sSub.textContent = `${String(sub.content_type || "").toUpperCase()} · ${(sub.category_ids || []).length} cat${(sub.category_ids || []).length === 1 ? "" : "s"}${sub.enabled ? "" : " · Hidden"}`;
          meta.append(sTitle, sSub);

          const sActions = document.createElement("div");
          sActions.className = "subcard-actions";

          const sUp = document.createElement("button");
          sUp.type = "button";
          sUp.className = "btn btn-ghost small-btn";
          sUp.textContent = "↑";
          sUp.title = "Move Sub-Card Up";
          sUp.disabled = subIdx === 0;
          sUp.onclick = () => moveSubCardByOffset(card.id, sub.id, -1);

          const sDown = document.createElement("button");
          sDown.type = "button";
          sDown.className = "btn btn-ghost small-btn";
          sDown.textContent = "↓";
          sDown.title = "Move Sub-Card Down";
          sDown.disabled = subIdx === childSubCards.length - 1;
          sDown.onclick = () => moveSubCardByOffset(card.id, sub.id, 1);

          const sOrder = document.createElement("button");
          sOrder.type = "button";
          sOrder.className = "btn btn-ghost small-btn";
          sOrder.textContent = "↕";
          sOrder.title = "Order Items in Sub-Card";
          sOrder.disabled = (sub.category_ids || []).length === 0;
          sOrder.onclick = () => openItemOrderModal(sub);

          const sEdit = document.createElement("button");
          sEdit.type = "button";
          sEdit.className = "btn btn-secondary small-btn";
          sEdit.textContent = "Edit";
          sEdit.onclick = () => openCardEditor(sub, surface, card);

          const sDel = document.createElement("button");
          sDel.type = "button";
          sDel.className = "btn btn-danger small-btn";
          sDel.textContent = "✕";
          sDel.title = "Delete Sub-Card";
          sDel.onclick = () => deleteCard(sub);

          sActions.append(sUp, sDown, sOrder, sEdit, sDel);
          row.append(meta, sActions);
          subList.appendChild(row);
        });
        subSection.appendChild(subList);
      }

      body.append(top, badgesRow, catsWrap, quickControls, homeToggleRow, actions, subSection);
      tile.append(thumb, body);
      grid.appendChild(tile);
    });
  }

  // ---------- Home Row Order & Display Toggles ----------
  function renderHomeRowOrderList() {
    if ($("nav-count-home-rows")) {
      $("nav-count-home-rows").textContent = String(state.homeRowOrder.length);
    }
    const container = $("home-row-order-list");
    if (!container) return;
    container.innerHTML = "";

    state.homeRowOrder.forEach((rowKey, idx) => {
      const row = document.createElement("div");
      row.className = "host-item";

      const rank = document.createElement("span");
      rank.className = "host-rank";
      rank.textContent = `#${idx + 1}`;

      const label = document.createElement("span");
      label.className = "host-url";
      label.textContent = `${HOME_ROW_LABELS[rowKey] || rowKey} (${rowKey})`;

      const topBtn = document.createElement("button");
      topBtn.type = "button";
      topBtn.className = "btn btn-ghost small-btn";
      topBtn.textContent = "Top";
      topBtn.disabled = idx === 0;
      topBtn.onclick = () => {
        const [item] = state.homeRowOrder.splice(idx, 1);
        state.homeRowOrder.unshift(item);
        renderHomeRowOrderList();
      };

      const upBtn = document.createElement("button");
      upBtn.type = "button";
      upBtn.className = "btn btn-ghost small-btn";
      upBtn.textContent = "↑";
      upBtn.disabled = idx === 0;
      upBtn.onclick = () => {
        [state.homeRowOrder[idx - 1], state.homeRowOrder[idx]] = [
          state.homeRowOrder[idx],
          state.homeRowOrder[idx - 1],
        ];
        renderHomeRowOrderList();
      };

      const downBtn = document.createElement("button");
      downBtn.type = "button";
      downBtn.className = "btn btn-ghost small-btn";
      downBtn.textContent = "↓";
      downBtn.disabled = idx === state.homeRowOrder.length - 1;
      downBtn.onclick = () => {
        [state.homeRowOrder[idx + 1], state.homeRowOrder[idx]] = [
          state.homeRowOrder[idx],
          state.homeRowOrder[idx + 1],
        ];
        renderHomeRowOrderList();
      };

      const removeBtn = document.createElement("button");
      removeBtn.type = "button";
      removeBtn.className = "btn btn-ghost small-btn";
      removeBtn.textContent = "✕";
      removeBtn.title = "Remove shelf from ordered list";
      removeBtn.disabled = state.homeRowOrder.length <= 1;
      removeBtn.onclick = () => {
        if (state.homeRowOrder.length <= 1) return;
        state.homeRowOrder.splice(idx, 1);
        renderHomeRowOrderList();
      };

      row.append(rank, label, topBtn, upBtn, downBtn, removeBtn);
      container.appendChild(row);
    });

    const missingRows = MANAGEABLE_HOME_ROWS.filter(
      (key) => !state.homeRowOrder.includes(key)
    );
    if (missingRows.length > 0) {
      const divider = document.createElement("div");
      divider.className = "available-shelves-label";
      divider.textContent = "Available Shelves (click + Add to include in order)";
      container.appendChild(divider);

      const chips = document.createElement("div");
      chips.className = "available-shelves-list";
      missingRows.forEach((rowKey) => {
        const addBtn = document.createElement("button");
        addBtn.type = "button";
        addBtn.className = "btn btn-ghost small-btn available-shelf-chip";
        addBtn.textContent = `+ ${HOME_ROW_LABELS[rowKey] || rowKey}`;
        addBtn.title = `Add ${rowKey} to Home Shelf Order`;
        addBtn.onclick = () => {
          state.homeRowOrder.push(rowKey);
          renderHomeRowOrderList();
        };
        chips.appendChild(addBtn);
      });
      container.appendChild(chips);
    }
  }

  async function saveHomeRowOrder() {
    const btn = $("save-row-order-btn");
    btn.disabled = true;
    try {
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({
          ui: { home_row_order: state.homeRowOrder },
        }),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast("Saved Home shelf order");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function saveHomeDisplayToggles() {
    const btn = $("save-home-toggles-btn");
    btn.disabled = true;
    try {
      const heroLogo = $("home-hero-logo-toggle").checked;
      const navLabels = $("home-navbar-labels-toggle").checked;
      const allowTheme = $("home-allow-theme-switch-toggle").checked;
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({
          ui: {
            hero_logo_enabled: heroLogo,
            navbar_show_labels: navLabels,
            allow_user_theme_switch: allowTheme,
          },
        }),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast("Saved Home display toggles");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- Custom Hero Banner (Image & Message) ----------
  function updateHeroBannerPreview() {
    const enabled = $("hero-banner-enabled-toggle").checked;
    const imageUrl = $("hero-banner-image-url-input").value.trim();
    const badge = $("hero-banner-badge-input").value.trim();
    const title = $("hero-banner-title-input").value.trim();
    const message = $("hero-banner-message-input").value.trim();

    const imgEl = $("hero-banner-preview-img");
    const scrimEl = $("hero-banner-preview-scrim");
    const copyEl = $("hero-banner-preview-copy");
    const badgeEl = $("hero-banner-preview-badge");
    const titleEl = $("hero-banner-preview-title");
    const msgEl = $("hero-banner-preview-message");
    const placeholderEl = $("hero-banner-preview-placeholder");
    const statusPill = $("hero-banner-status-pill");

    const hasImage = /^https:\/\/\S+$/i.test(imageUrl);
    const hasText = Boolean(title || message);
    const hasAnyOverlay = Boolean(badge || title || message);
    const hasAnyContent = hasImage || hasText;

    if (enabled && hasAnyContent) {
      statusPill.textContent = "Live on Home";
      statusPill.className = "badge badge-success";
    } else if (enabled) {
      statusPill.textContent = "Needs Image or Message";
      statusPill.className = "badge badge-warning";
    } else {
      statusPill.textContent = "Disabled (Carousel Active)";
      statusPill.className = "badge badge-muted";
    }

    if (hasImage) {
      imgEl.src = imageUrl;
      imgEl.classList.remove("hidden");
    } else {
      imgEl.removeAttribute("src");
      imgEl.classList.add("hidden");
    }

    // Keep image unobstructed when no title/message is overlaid so users can read graphic text cleanly
    scrimEl.classList.toggle("hidden", !(hasImage && hasText));

    badgeEl.textContent = badge;
    badgeEl.classList.toggle("hidden", !badge);

    titleEl.textContent = title;
    titleEl.classList.toggle("hidden", !title);

    msgEl.textContent = message;
    msgEl.classList.toggle("hidden", !message);

    copyEl.classList.toggle("hidden", !hasAnyOverlay);
    placeholderEl.classList.toggle("hidden", hasAnyContent || hasAnyOverlay);
  }

  async function saveHeroBanner() {
    const btn = $("save-hero-banner-btn");
    btn.disabled = true;
    try {
      const enabled = $("hero-banner-enabled-toggle").checked;
      const imageUrl = $("hero-banner-image-url-input").value.trim();
      const badge = $("hero-banner-badge-input").value.trim();
      const title = $("hero-banner-title-input").value.trim();
      const message = $("hero-banner-message-input").value.trim();

      if (enabled && !imageUrl && !title && !message) {
        showToast("Upload a Hero image or enter a title/message before enabling.", true);
        return;
      }

      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({
          hero_banner: {
            enabled,
            image_url: imageUrl,
            badge,
            title,
            message,
          },
        }),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast(enabled ? "Custom Hero Banner saved & active on Home!" : "Custom Hero Banner saved (disabled)");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- Featured Match / Event Strip ----------
  function updateFeaturedEventPreview() {
    const preview = $("featured-event-preview");
    if (!preview) return;
    const enabled = $("featured-event-enabled-toggle").checked;
    const badge = $("featured-event-badge-input").value.trim() || "LIVE EVENT";
    const title = $("featured-event-title-input").value.trim();
    const subtitle = $("featured-event-subtitle-input").value.trim();
    const channelName = $("featured-event-channel-name-input").value.trim();
    const imageUrl = $("featured-event-image-url-input").value.trim();
    const cta = $("featured-event-cta-input").value.trim() || "Watch Now";

    if (!title) {
      preview.classList.add("hidden");
      preview.innerHTML = "";
      return;
    }
    preview.classList.remove("hidden");
    preview.style.opacity = enabled ? "1" : "0.55";
    const thumbHtml = imageUrl
      ? `<img class="event-strip-thumb" src="${escapeHtml(imageUrl)}" alt="" />`
      : "";
    const subParts = [subtitle, channelName].filter(Boolean).join(" • ");
    preview.innerHTML = `
      <div class="event-strip-preview-left">
        ${thumbHtml}
        <div>
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
            <span class="event-strip-badge">● ${escapeHtml(badge)}</span>
            <strong>${escapeHtml(title)}</strong>
          </div>
          ${subParts ? `<div class="muted small" style="margin-top:3px;">${escapeHtml(subParts)}</div>` : ""}
        </div>
      </div>
      <span class="btn btn-primary small-btn" style="pointer-events:none;">▶ ${escapeHtml(cta)}</span>
    `;
  }

  function updateEventSelectedChannelPill() {
    const pill = $("event-selected-channel-pill");
    if (!pill) return;
    const chId = $("featured-event-channel-id-input")?.value.trim() || "";
    const chName = $("featured-event-channel-name-input")?.value.trim() || "";
    if (!chId && !chName) {
      pill.classList.add("hidden");
      pill.textContent = "";
      return;
    }
    pill.className = "badge badge-success";
    pill.textContent = chName && chId
      ? `Selected: ${chName} (#${chId})`
      : chName
      ? `Selected: ${chName}`
      : `Selected ID: #${chId}`;
  }

  function populateEventCategorySelect() {
    const sel = $("event-channel-category-select");
    if (!sel) return;
    const currentVal = state.eventChannelPicker.selectedCategoryId || "all";
    const cats = state.eventChannelPicker.categories || [];
    let html = `<option value="all">All Live Channels</option>`;
    for (const cat of cats) {
      const id = String(cat.id || "");
      const name = String(cat.name || id);
      html += `<option value="${escapeHtml(id)}">${escapeHtml(name)}</option>`;
    }
    sel.innerHTML = html;
    sel.value = cats.some((c) => String(c.id) === currentVal) ? currentVal : "all";
    state.eventChannelPicker.selectedCategoryId = sel.value;
  }

  function renderEventChannelPickerResults() {
    const container = $("event-channel-results");
    const statusEl = $("event-channel-picker-status");
    if (!container) return;

    const channels = state.eventChannelPicker.channels || [];
    const q = ($("event-channel-search-input")?.value || "").trim().toLowerCase();
    const selectedId = $("featured-event-channel-id-input")?.value.trim() || "";

    const filtered = q
      ? channels.filter((ch) => {
          const name = String(ch.name || "").toLowerCase();
          const id = String(ch.id || "").toLowerCase();
          return name.includes(q) || id.includes(q);
        })
      : channels;

    if (filtered.length === 0) {
      container.innerHTML = `<div class="muted small" style="grid-column:1/-1;padding:10px 4px;">${
        channels.length === 0
          ? "No channels loaded for this selection. Choose a Live Category from the dropdown above or click Refresh."
          : `No live channels match "${escapeHtml(q)}".`
      }</div>`;
      if (statusEl) {
        statusEl.textContent = channels.length === 0
          ? "Tip: Pick a sports or live category from the dropdown to fetch its channels."
          : `0 of ${channels.length} channels match "${q}"`;
      }
      return;
    }

    const displayLimit = 120;
    const shown = filtered.slice(0, displayLimit);
    if (statusEl) {
      const srcTag = state.eventChannelPicker.source === "live" ? "Live Server" : "Cached";
      statusEl.textContent = filtered.length > displayLimit
        ? `Showing first ${displayLimit} of ${filtered.length} matching channels (${srcTag}) — type in search to narrow down.`
        : `${filtered.length} channel${filtered.length === 1 ? "" : "s"} (${srcTag}) — click any channel to select it.`;
    }

    container.innerHTML = "";
    for (const ch of shown) {
      const idStr = String(ch.id || "");
      const nameStr = String(ch.name || `Channel #${idStr}`);
      const isSel = selectedId && selectedId === idStr;
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `event-channel-item${isSel ? " is-selected" : ""}`;
      btn.title = `${nameStr} (ID: ${idStr})`;

      const rawIcon = String(ch.icon || "").trim();
      const hasSafeIcon = /^https?:\/\//i.test(rawIcon);
      const initials = nameStr.replace(/[^a-zA-Z0-9\u0600-\u06FF]/g, "").slice(0, 2).toUpperCase() || "TV";

      const logoHtml = hasSafeIcon
        ? `<img class="event-channel-logo" src="${escapeHtml(rawIcon)}" alt="" loading="lazy" onerror="this.style.display='none'" />`
        : `<div class="event-channel-logo-fallback">${escapeHtml(initials)}</div>`;

      btn.innerHTML = `
        ${logoHtml}
        <div class="event-channel-info">
          <span class="event-channel-name">${escapeHtml(nameStr)}</span>
          <span class="event-channel-id">ID: ${escapeHtml(idStr)}${isSel ? " · ✓ Selected" : ""}</span>
        </div>
      `;
      btn.addEventListener("click", () => selectEventPickerChannel(ch));
      container.appendChild(btn);
    }
  }

  function selectEventPickerChannel(ch) {
    if (!ch) return;
    $("featured-event-channel-id-input").value = String(ch.id || "");
    $("featured-event-channel-name-input").value = String(ch.name || "");
    updateEventSelectedChannelPill();
    updateFeaturedEventPreview();
    renderEventChannelPickerResults();
    showToast(`Selected channel "${ch.name}" (#${ch.id})`);
  }

  async function loadEventPickerChannels({ categoryId, forceRefresh = false } = {}) {
    const fetchBtn = $("event-fetch-channels-btn");
    const refreshBtn = $("event-refresh-channels-btn");
    const bodyEl = $("event-channel-picker-body");
    const statusEl = $("event-channel-picker-status");
    const container = $("event-channel-results");

    if (bodyEl) bodyEl.classList.remove("hidden");
    if (refreshBtn) refreshBtn.classList.remove("hidden");
    if (fetchBtn) fetchBtn.disabled = true;
    if (refreshBtn) refreshBtn.disabled = true;
    state.eventChannelPicker.loading = true;

    const targetCategory = categoryId !== undefined ? String(categoryId) : (state.eventChannelPicker.selectedCategoryId || "all");
    state.eventChannelPicker.selectedCategoryId = targetCategory;

    if (statusEl) statusEl.textContent = "Fetching live channels from server...";
    if (container) {
      container.innerHTML = `<div class="muted small" style="grid-column:1/-1;padding:10px 4px;">Loading channels...</div>`;
    }

    try {
      // Load live categories if not loaded for this brand yet (or if refreshing)
      if (
        state.eventChannelPicker.loadedBrandId !== state.activeBrandId ||
        state.eventChannelPicker.categories.length === 0 ||
        forceRefresh
      ) {
        const catRes = await apiFetch(
          `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/categories`,
          {
            method: "POST",
            body: JSON.stringify({ type: "live", force_refresh: forceRefresh }),
          }
        ).catch(() => ({ categories: [] }));
        state.eventChannelPicker.categories = Array.isArray(catRes.categories) ? catRes.categories : [];
        state.eventChannelPicker.loadedBrandId = state.activeBrandId;
        populateEventCategorySelect();
      }

      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/live-channels`,
        {
          method: "POST",
          body: JSON.stringify({
            category_id: state.eventChannelPicker.selectedCategoryId,
            force_refresh: forceRefresh,
            limit: 1500,
          }),
        }
      );

      state.eventChannelPicker.channels = Array.isArray(res.items) ? res.items : [];
      state.eventChannelPicker.source = res.source || "cache";

      if (res.warning && state.eventChannelPicker.channels.length === 0) {
        showToast(res.warning, true);
      }
      renderEventChannelPickerResults();
    } catch (err) {
      if (statusEl) statusEl.textContent = err.message || "Could not load live channels.";
      if (container) {
        container.innerHTML = `<div class="muted small" style="grid-column:1/-1;padding:10px 4px;">${escapeHtml(err.message || "Failed to load channels.")}</div>`;
      }
      showToast(err.message || "Failed to fetch live channels", true);
    } finally {
      state.eventChannelPicker.loading = false;
      if (fetchBtn) fetchBtn.disabled = false;
      if (refreshBtn) refreshBtn.disabled = false;
    }
  }

  async function saveFeaturedEventStrip() {
    const btn = $("save-featured-event-btn");
    btn.disabled = true;
    try {
      const enabled = $("featured-event-enabled-toggle").checked;
      const title = $("featured-event-title-input").value.trim();
      if (enabled && !title) {
        showToast("Enter a Match / Event Title before enabling the Event Strip.", true);
        return;
      }
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({
          featured_event: {
            enabled,
            badge: $("featured-event-badge-input").value.trim(),
            title,
            subtitle: $("featured-event-subtitle-input").value.trim(),
            channel_id: $("featured-event-channel-id-input").value.trim(),
            channel_name: $("featured-event-channel-name-input").value.trim(),
            image_url: $("featured-event-image-url-input").value.trim(),
            cta_label: $("featured-event-cta-input").value.trim(),
          },
        }),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast(enabled ? "Featured Match / Event Strip saved & active!" : "Event Strip saved (hidden)");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- Kids Profile Catalog Control ----------
  function parseManualIdsCsv(raw) {
    return Array.from(
      new Set(
        String(raw || "")
          .split(/[\n,;]+/)
          .map((s) => s.trim())
          .filter(Boolean)
      )
    );
  }

  function renderKidsCategoryChecklist(typeKey, listElId, searchElId, manualElId, pillElId) {
    const listEl = $(listElId);
    const manualEl = $(manualElId);
    const pillEl = $(pillElId);
    if (!listEl) return;

    const fieldName =
      typeKey === "live"
        ? "live_category_ids"
        : typeKey === "vod"
        ? "vod_category_ids"
        : "series_category_ids";
    const selectedSet = new Set(state.kidsProfile[fieldName] || []);
    if (pillEl) pillEl.textContent = `${selectedSet.size} selected`;
    if (manualEl && document.activeElement !== manualEl) {
      manualEl.value = Array.from(selectedSet).join(", ");
    }

    const cats = state.kidsCategoriesCache[typeKey] || [];
    const query = ($(searchElId)?.value || "").trim().toLowerCase();
    const filtered = query
      ? cats.filter(
          (c) =>
            String(c.category_name || "").toLowerCase().includes(query) ||
            String(c.category_id || "").toLowerCase().includes(query)
        )
      : cats;

    listEl.innerHTML = "";
    if (cats.length === 0) {
      const hint = document.createElement("div");
      hint.className = "muted small";
      hint.style.padding = "8px 4px";
      hint.textContent = "Click 'Load Categories' above to pick from your synced Media Server categories, or enter Category IDs below.";
      listEl.appendChild(hint);
      return;
    }
    if (filtered.length === 0) {
      const empty = document.createElement("div");
      empty.className = "muted small";
      empty.style.padding = "8px 4px";
      empty.textContent = "No categories match your search.";
      listEl.appendChild(empty);
      return;
    }

    filtered.forEach((cat) => {
      const catId = String(cat.category_id || "").trim();
      const label = document.createElement("label");
      label.className = "kids-check-item";
      const cb = document.createElement("input");
      cb.type = "checkbox";
      cb.checked = selectedSet.has(catId);
      cb.addEventListener("change", () => {
        if (cb.checked) selectedSet.add(catId);
        else selectedSet.delete(catId);
        state.kidsProfile[fieldName] = Array.from(selectedSet);
        if (pillEl) pillEl.textContent = `${selectedSet.size} selected`;
        if (manualEl) manualEl.value = Array.from(selectedSet).join(", ");
        updateKidsStats();
      });
      const text = document.createElement("span");
      text.textContent = `${cat.category_name || "Category"} (#${catId})`;
      label.appendChild(cb);
      label.appendChild(text);
      listEl.appendChild(label);
    });
  }

  function renderKidsBrandCardsChecklist() {
    const container = $("kids-brand-cards-list");
    const pillEl = $("kids-cards-selected-pill");
    if (!container) return;
    const selectedSet = new Set((state.kidsProfile.brand_card_ids || []).map(Number));
    if (pillEl) pillEl.textContent = `${selectedSet.size} selected`;
    container.innerHTML = "";
    if (!state.cards || state.cards.length === 0) {
      const empty = document.createElement("div");
      empty.className = "muted small";
      empty.textContent = "No Brand Cards yet. Create cards in the Brand Cards tab first.";
      container.appendChild(empty);
      return;
    }
    state.cards.forEach((card) => {
      const label = document.createElement("label");
      label.className = "kids-check-item";
      const cb = document.createElement("input");
      cb.type = "checkbox";
      cb.checked = selectedSet.has(Number(card.id));
      cb.addEventListener("change", () => {
        if (cb.checked) selectedSet.add(Number(card.id));
        else selectedSet.delete(Number(card.id));
        state.kidsProfile.brand_card_ids = Array.from(selectedSet);
        if (pillEl) pillEl.textContent = `${selectedSet.size} selected`;
        updateKidsStats();
      });
      const prefix = card.parent_card_id ? "↳ " : "";
      const text = document.createElement("span");
      text.textContent = `${prefix}${card.title} (${SURFACE_LABELS[resolvedCardSurface(card)] || card.content_type})`;
      label.appendChild(cb);
      label.appendChild(text);
      container.appendChild(label);
    });
  }

  function updateKidsStats() {
    const liveCount = (state.kidsProfile.live_category_ids || []).length;
    const vodCount = (state.kidsProfile.vod_category_ids || []).length;
    const seriesCount = (state.kidsProfile.series_category_ids || []).length;
    const total = liveCount + vodCount + seriesCount + (state.kidsProfile.brand_card_ids || []).length;
    if ($("nav-count-kids")) $("nav-count-kids").textContent = String(total);
    if ($("stat-kids-live-count")) $("stat-kids-live-count").textContent = String(liveCount);
    if ($("stat-kids-vod-count")) $("stat-kids-vod-count").textContent = String(vodCount);
    if ($("stat-kids-series-count")) $("stat-kids-series-count").textContent = String(seriesCount);
    if ($("stat-kids-status")) {
      const enabled = state.kidsProfile.enabled !== false;
      $("stat-kids-status").textContent = enabled ? "Enabled" : "Disabled";
      $("stat-kids-status").className = enabled ? "stat-value text-success" : "stat-value text-muted";
    }
  }

  function renderKidsHomeLivePackagePicker() {
    const select = $("kids-home-live-package-select");
    const manual = $("kids-home-live-manual-input");
    const pill = $("kids-home-live-selected-pill");
    const searchQuery = String($("kids-home-live-search")?.value || "").trim().toLowerCase();
    const selectedId = String(state.kidsProfile.home_live_category_id || "").trim();

    if (manual && manual.value !== selectedId) {
      manual.value = selectedId;
    }

    const liveCats = Array.isArray(state.kidsCategoriesCache.live) ? state.kidsCategoriesCache.live : [];
    const matchedCat = liveCats.find((c) => String(c.category_id || c.id || "").trim() === selectedId);

    if (pill) {
      if (!selectedId) {
        pill.textContent = "Not set";
      } else if (matchedCat) {
        pill.textContent = `${matchedCat.category_name || matchedCat.name} (#${selectedId})`;
      } else {
        pill.textContent = `Package #${selectedId}`;
      }
    }

    if (!select) return;
    const filtered = liveCats.filter((c) => {
      if (!searchQuery) return true;
      const id = String(c.category_id || c.id || "").toLowerCase();
      const name = String(c.category_name || c.name || "").toLowerCase();
      return id.includes(searchQuery) || name.includes(searchQuery);
    });

    const options = [`<option value="">— None (Hide Live Channels row on Kids Home) —</option>`];
    if (selectedId && !filtered.some((c) => String(c.category_id || c.id || "").trim() === selectedId)) {
      const label = matchedCat
        ? `${matchedCat.category_name || matchedCat.name} (#${selectedId})`
        : `Package #${selectedId}`;
      options.push(`<option value="${escapeHtml(selectedId)}">${escapeHtml(label)}</option>`);
    }
    filtered.forEach((c) => {
      const id = String(c.category_id || c.id || "").trim();
      const name = String(c.category_name || c.name || id).trim();
      if (!id) return;
      options.push(`<option value="${escapeHtml(id)}">${escapeHtml(name)} (#${escapeHtml(id)})</option>`);
    });
    select.innerHTML = options.join("");
    select.value = selectedId;
  }

  function renderKidsProfilePanel() {
    if ($("kids-enabled-toggle")) {
      $("kids-enabled-toggle").checked = state.kidsProfile.enabled !== false;
    }
    renderKidsHomeLivePackagePicker();
    renderKidsCategoryChecklist("live", "kids-live-list", "kids-live-search", "kids-live-manual-input", "kids-live-selected-pill");
    renderKidsCategoryChecklist("vod", "kids-vod-list", "kids-vod-search", "kids-vod-manual-input", "kids-vod-selected-pill");
    renderKidsCategoryChecklist("series", "kids-series-list", "kids-series-search", "kids-series-manual-input", "kids-series-selected-pill");
    renderKidsBrandCardsChecklist();
    updateKidsStats();
  }

  async function loadKidsCategoriesFromServer() {
    const btn = $("kids-load-catalog-btn");
    if (btn) btn.disabled = true;
    try {
      const types = ["live", "vod", "series"];
      const results = await Promise.all(
        types.map((type) =>
          apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/categories`, {
            method: "POST",
            body: JSON.stringify({ type }),
          }).catch(() => ({ categories: [] }))
        )
      );
      state.kidsCategoriesCache.live = Array.isArray(results[0]?.categories) ? results[0].categories : [];
      state.kidsCategoriesCache.vod = Array.isArray(results[1]?.categories) ? results[1].categories : [];
      state.kidsCategoriesCache.series = Array.isArray(results[2]?.categories) ? results[2].categories : [];
      renderKidsProfilePanel();
      const totalLoaded =
        state.kidsCategoriesCache.live.length +
        state.kidsCategoriesCache.vod.length +
        state.kidsCategoriesCache.series.length;
      if (totalLoaded > 0) {
        showToast(`Loaded ${totalLoaded} categories for Kids Profile selection`);
      } else {
        showToast("No categories returned. Connect your Media Server first or enter Category IDs manually.", true);
      }
    } catch (err) {
      showToast(err.message, true);
    } finally {
      if (btn) btn.disabled = false;
    }
  }

  async function saveKidsProfileConfig() {
    const btn = $("save-kids-profile-btn");
    if (btn) btn.disabled = true;
    try {
      const enabled = $("kids-enabled-toggle").checked;
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({
          kids_profile: {
            enabled,
            home_live_category_id: String(state.kidsProfile.home_live_category_id || "").trim(),
            live_category_ids: state.kidsProfile.live_category_ids,
            vod_category_ids: state.kidsProfile.vod_category_ids,
            series_category_ids: state.kidsProfile.series_category_ids,
            brand_card_ids: state.kidsProfile.brand_card_ids,
          },
        }),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast("Kids Profile catalog controls saved!");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      if (btn) btn.disabled = false;
    }
  }

  // ---------- Config Backups & Restore ----------
  async function loadBrandBackups(brandId) {
    const container = $("backups-list");
    if (!container) return;
    try {
      const res = await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(brandId)}/backups`);
      state.backups = Array.isArray(res.backups) ? res.backups : [];
      renderBrandBackups();
    } catch {
      state.backups = [];
      renderBrandBackups();
    }
  }

  function renderBrandBackups() {
    const container = $("backups-list");
    if (!container) return;
    container.innerHTML = "";
    if (!state.backups || state.backups.length === 0) {
      const empty = document.createElement("div");
      empty.className = "muted small";
      empty.textContent = "No backups yet. Click '+ Create Backup' or save any settings to create automatic snapshots.";
      container.appendChild(empty);
      return;
    }
    state.backups.forEach((snap) => {
      const row = document.createElement("div");
      row.className = "backup-row";
      const meta = document.createElement("div");
      meta.className = "backup-row-meta";
      const title = document.createElement("div");
      title.className = "backup-row-title";
      title.textContent = `${snap.label || "Backup"} (#${snap.id})`;
      const sub = document.createElement("div");
      sub.className = "backup-row-sub";
      const dateStr = snap.created_at ? new Date(snap.created_at).toLocaleString() : "";
      sub.textContent = `${dateStr} · ${snap.card_count} cards · ${snap.commentary_count} commentary channels`;
      meta.appendChild(title);
      meta.appendChild(sub);

      const actions = document.createElement("div");
      actions.className = "row-actions-inline";
      const restoreBtn = document.createElement("button");
      restoreBtn.type = "button";
      restoreBtn.className = "btn btn-secondary small-btn";
      restoreBtn.textContent = "↺ Restore";
      restoreBtn.addEventListener("click", () => restoreBrandBackup(snap));

      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn btn-ghost small-btn";
      delBtn.textContent = "Delete";
      delBtn.addEventListener("click", () => deleteBrandBackup(snap));

      actions.appendChild(restoreBtn);
      actions.appendChild(delBtn);
      row.appendChild(meta);
      row.appendChild(actions);
      container.appendChild(row);
    });
  }

  async function createManualBackup() {
    const btn = $("create-backup-btn");
    if (btn) btn.disabled = true;
    try {
      const label = $("manual-backup-label-input")?.value.trim() || "Manual backup";
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/backups`, {
        method: "POST",
        body: JSON.stringify({ label }),
      });
      if ($("manual-backup-label-input")) $("manual-backup-label-input").value = "";
      await loadBrandBackups(state.activeBrandId);
      showToast("Backup snapshot created!");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      if (btn) btn.disabled = false;
    }
  }

  async function restoreBrandBackup(snap) {
    if (!window.confirm(`Restore backup "${snap.label}" (#${snap.id})? Current config will be saved as a safety backup first.`)) {
      return;
    }
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/backups/${encodeURIComponent(snap.id)}/restore`,
        { method: "POST" }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(`Restored snapshot #${snap.id}!`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function deleteBrandBackup(snap) {
    if (!window.confirm(`Delete backup #${snap.id}?`)) return;
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/backups/${encodeURIComponent(snap.id)}`,
        { method: "DELETE" }
      );
      await loadBrandBackups(state.activeBrandId);
      showToast("Backup deleted");
    } catch (err) {
      showToast(err.message, true);
    }
  }

  // ---------- Clone Brand ----------
  function openCloneBrandModal() {
    const modal = $("clone-brand-modal");
    if (!modal) return;
    const sourceLabel = state.activeBrand?.app_name || state.activeBrandId;
    if ($("clone-source-brand-label")) $("clone-source-brand-label").textContent = `${sourceLabel} (${state.activeBrandId})`;
    $("clone-target-id-input").value = "";
    $("clone-target-name-input").value = "";
    modal.classList.remove("hidden");
  }

  function closeCloneBrandModal() {
    $("clone-brand-modal")?.classList.add("hidden");
  }

  async function submitCloneBrand(e) {
    e.preventDefault();
    const btn = $("clone-brand-submit-btn");
    btn.disabled = true;
    try {
      const targetBrandId = $("clone-target-id-input").value.trim().toLowerCase();
      const appName = $("clone-target-name-input").value.trim();
      const created = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/clone`,
        {
          method: "POST",
          body: JSON.stringify({
            target_brand_id: targetBrandId,
            app_name: appName,
            copy_cards: $("clone-copy-cards-toggle").checked,
            copy_theme: $("clone-copy-theme-toggle").checked,
            copy_kids: $("clone-copy-kids-toggle").checked,
            copy_featured_event: $("clone-copy-event-toggle").checked,
            copy_commentary: $("clone-copy-commentary-toggle").checked,
          }),
        }
      );
      closeCloneBrandModal();
      await loadBrandsList(created.brand_id);
      showToast(`Cloned into new brand "${created.app_name}"!`);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- Hosts & Updates ----------
  function renderHostsList() {
    const container = $("hosts-list");
    container.innerHTML = "";
    if (state.hosts.length === 0) {
      const empty = document.createElement("div");
      empty.className = "muted small";
      empty.textContent = "No hosts configured. Add a primary host below.";
      container.appendChild(empty);
      return;
    }

    state.hosts.forEach((hostUrl, idx) => {
      const row = document.createElement("div");
      row.className = "host-item";

      const rank = document.createElement("span");
      rank.className = "host-rank";
      rank.textContent = idx === 0 ? "PRIMARY" : `BACKUP ${idx}`;

      const text = document.createElement("span");
      text.className = "host-url";
      text.textContent = hostUrl;

      const upBtn = document.createElement("button");
      upBtn.type = "button";
      upBtn.className = "btn btn-ghost small-btn";
      upBtn.textContent = "↑";
      upBtn.disabled = idx === 0;
      upBtn.onclick = () => {
        [state.hosts[idx - 1], state.hosts[idx]] = [state.hosts[idx], state.hosts[idx - 1]];
        renderHostsList();
      };

      const downBtn = document.createElement("button");
      downBtn.type = "button";
      downBtn.className = "btn btn-ghost small-btn";
      downBtn.textContent = "↓";
      downBtn.disabled = idx === state.hosts.length - 1;
      downBtn.onclick = () => {
        [state.hosts[idx + 1], state.hosts[idx]] = [state.hosts[idx], state.hosts[idx + 1]];
        renderHostsList();
      };

      const removeBtn = document.createElement("button");
      removeBtn.type = "button";
      removeBtn.className = "btn btn-danger small-btn";
      removeBtn.textContent = "Remove";
      removeBtn.onclick = () => {
        state.hosts.splice(idx, 1);
        renderHostsList();
      };

      row.append(rank, text, upBtn, downBtn, removeBtn);
      container.appendChild(row);
    });
  }

  function renderLinkedBrandsList() {
    const container = $("linked-brands-list");
    if (!container) return;
    container.innerHTML = "";

    const others = (state.brands || []).filter((b) => b.brand_id !== state.activeBrandId);
    if (others.length === 0) {
      const empty = document.createElement("p");
      empty.className = "muted small";
      empty.textContent = "No other brands exist yet. Create or clone a second brand to link hosts.";
      container.appendChild(empty);
      return;
    }

    const selectedSet = new Set(state.linkedBrandIds || []);
    others.forEach((other) => {
      const row = document.createElement("label");
      row.className = "toggle-row linked-brand-item";
      const checkbox = document.createElement("input");
      checkbox.type = "checkbox";
      checkbox.checked = selectedSet.has(other.brand_id);
      checkbox.onchange = () => {
        if (checkbox.checked) {
          selectedSet.add(other.brand_id);
        } else {
          selectedSet.delete(other.brand_id);
        }
        state.linkedBrandIds = Array.from(selectedSet);
      };
      const text = document.createElement("span");
      text.textContent = `${other.app_name || other.brand_id} (${other.brand_id})`;
      row.append(checkbox, text);
      container.appendChild(row);
    });
  }

  async function saveHostsAndUpdates() {
    const proxyHostsRaw = $("proxy-hosts-input") ? $("proxy-hosts-input").value : "";

    const proxyHosts = proxyHostsRaw
      .split(/[\n,;]+/)
      .map((s) => s.trim())
      .filter(Boolean);

    const payload = {
      hosts: state.hosts,
      linked_brand_ids: state.linkedBrandIds || [],
      tmdb_api_key: $("tmdb-api-key-input") ? $("tmdb-api-key-input").value.trim() : "",
      live_stream_format: $("live-stream-format-select") ? $("live-stream-format-select").value : "hls",
      proxy_hosts: proxyHosts,
      byedpi_available: $("byedpi-available-toggle") ? $("byedpi-available-toggle").checked : true,
      announcement_banner: $("announcement-banner-input") ? $("announcement-banner-input").value.trim() : "",
      support: {
        whatsapp: $("support-whatsapp-input") ? $("support-whatsapp-input").value.trim() : "",
        telegram: $("support-telegram-input") ? $("support-telegram-input").value.trim() : "",
        website: $("support-website-input") ? $("support-website-input").value.trim() : "",
        message: $("support-message-input") ? $("support-message-input").value.trim() : "",
      },
      update: {
        latest_version_code: parseInt($("latest-version-input").value, 10) || 1,
        min_version_code: parseInt($("min-version-input").value, 10) || 1,
        apk_url: $("apk-url-input").value.trim(),
        force_update: $("force-update-toggle").checked,
      },
      maintenance: {
        enabled: $("maintenance-mode-toggle").checked,
        message: $("maintenance-message-input").value.trim(),
      },
    };
    const btn = $("save-hosts-btn");
    btn.disabled = true;
    try {
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify(payload),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast("Saved hosts, TMDB key, config & updates");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- Branding & Theme ----------
  function applyColorsToInputs({ background_hex, surface_hex, primary_hex, secondary_hex, default_preset }) {
    $("bg-color-picker").value = background_hex;
    $("bg-color-hex").value = background_hex;
    $("surface-color-picker").value = surface_hex;
    $("surface-color-hex").value = surface_hex;
    $("primary-color-picker").value = primary_hex;
    $("primary-color-hex").value = primary_hex;
    $("secondary-color-picker").value = secondary_hex;
    $("secondary-color-hex").value = secondary_hex;
    if (default_preset) {
      $("default-preset-input").value = default_preset;
      document.querySelectorAll(".preset-card").forEach((el) => {
        el.classList.toggle("selected", el.dataset.preset === default_preset);
      });
    }
  }

  function updateLogoPreview() {
    const url = $("inside-logo-url-input").value.trim();
    const img = $("inside-logo-preview");
    const placeholder = $("inside-logo-placeholder");
    const previewImg = $("preview-logo-img");
    if (url) {
      img.src = url;
      img.classList.remove("hidden");
      placeholder.classList.add("hidden");
      previewImg.src = url;
      previewImg.classList.remove("hidden");
    } else {
      img.classList.add("hidden");
      placeholder.classList.remove("hidden");
      previewImg.classList.add("hidden");
    }
  }

  function buttonShapeToCssRadius(shape) {
    if (shape === "sharp") return "4px";
    if (shape === "rounded") return "10px";
    return "999px";
  }

  function hexToRgb(hex) {
    const clean = String(hex || "").trim().replace(/^#/, "");
    if (!/^[0-9A-Fa-f]{6}$/.test(clean)) return { r: 0, g: 210, b: 196 };
    return {
      r: parseInt(clean.slice(0, 2), 16),
      g: parseInt(clean.slice(2, 4), 16),
      b: parseInt(clean.slice(4, 6), 16),
    };
  }

  function rgbToHex(r, g, b) {
    const clamp = (v) => Math.max(0, Math.min(255, Math.round(v)));
    return (
      "#" +
      [clamp(r), clamp(g), clamp(b)]
        .map((v) => v.toString(16).padStart(2, "0"))
        .join("")
        .toUpperCase()
    );
  }

  function rgbToHsl(r, g, b) {
    const rn = r / 255;
    const gn = g / 255;
    const bn = b / 255;
    const max = Math.max(rn, gn, bn);
    const min = Math.min(rn, gn, bn);
    const l = (max + min) / 2;
    let h = 0;
    let s = 0;
    if (max !== min) {
      const d = max - min;
      s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
      switch (max) {
        case rn:
          h = (gn - bn) / d + (gn < bn ? 6 : 0);
          break;
        case gn:
          h = (bn - rn) / d + 2;
          break;
        default:
          h = (rn - gn) / d + 4;
          break;
      }
      h *= 60;
    }
    return { h, s, l };
  }

  function hslToRgb(h, s, l) {
    const hn = (((h % 360) + 360) % 360) / 360;
    const sn = Math.max(0, Math.min(1, s));
    const ln = Math.max(0, Math.min(1, l));
    if (sn === 0) {
      const v = Math.round(ln * 255);
      return { r: v, g: v, b: v };
    }
    const q = ln < 0.5 ? ln * (1 + sn) : ln + sn - ln * sn;
    const p = 2 * ln - q;
    const hue2rgb = (t) => {
      let tt = t;
      if (tt < 0) tt += 1;
      if (tt > 1) tt -= 1;
      if (tt < 1 / 6) return p + (q - p) * 6 * tt;
      if (tt < 1 / 2) return q;
      if (tt < 2 / 3) return p + (q - p) * (2 / 3 - tt) * 6;
      return p;
    };
    return {
      r: Math.round(hue2rgb(hn + 1 / 3) * 255),
      g: Math.round(hue2rgb(hn) * 255),
      b: Math.round(hue2rgb(hn - 1 / 3) * 255),
    };
  }

  function hslToHex(h, s, l) {
    const { r, g, b } = hslToRgb(h, s, l);
    return rgbToHex(r, g, b);
  }

  function getReadableInkColor(hex) {
    const { r, g, b } = hexToRgb(hex);
    const toLinear = (c) => {
      const srgb = c / 255;
      return srgb <= 0.03928 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
    };
    const lum = 0.2126 * toLinear(r) + 0.7152 * toLinear(g) + 0.0722 * toLinear(b);
    return lum > 0.42 ? "#060B12" : "#FFFFFF";
  }

  function hueDistance(h1, h2) {
    const d = Math.abs(h1 - h2) % 360;
    return d > 180 ? 360 - d : d;
  }

  function deriveDarkThemeFromPrimary(primaryHex, secondaryHex = null) {
    const pRgb = hexToRgb(primaryHex);
    const pHsl = rgbToHsl(pRgb.r, pRgb.g, pRgb.b);
    // Boost dark accents slightly so they pop cleanly on dark TV canvases
    const tunedPrimaryHex =
      pHsl.l < 0.42 || pHsl.l > 0.76
        ? hslToHex(pHsl.h, Math.max(pHsl.s, 0.55), Math.max(0.48, Math.min(0.64, pHsl.l < 0.42 ? 0.54 : 0.62)))
        : primaryHex.toUpperCase();

    let tunedSecondaryHex = secondaryHex ? secondaryHex.toUpperCase() : null;
    if (tunedSecondaryHex) {
      const sRgb = hexToRgb(tunedSecondaryHex);
      const sHsl = rgbToHsl(sRgb.r, sRgb.g, sRgb.b);
      if (sHsl.l < 0.45 || sHsl.l > 0.82) {
        tunedSecondaryHex = hslToHex(sHsl.h, Math.max(sHsl.s, 0.5), 0.62);
      }
    } else {
      tunedSecondaryHex = hslToHex(pHsl.h + 34, Math.min(0.92, Math.max(0.55, pHsl.s)), 0.64);
    }

    const tintSat = pHsl.s < 0.12 ? 0.08 : Math.min(0.42, Math.max(0.24, pHsl.s * 0.5));
    const backgroundHex = hslToHex(pHsl.h, tintSat, 0.055);
    const surfaceHex = hslToHex(pHsl.h, Math.min(0.44, tintSat * 1.05), 0.115);

    return {
      background_hex: backgroundHex,
      surface_hex: surfaceHex,
      primary_hex: tunedPrimaryHex,
      secondary_hex: tunedSecondaryHex,
    };
  }

  function extractLogoColorsFromImageElement(img) {
    const canvas = document.createElement("canvas");
    const size = 96;
    canvas.width = size;
    canvas.height = size;
    const ctx = canvas.getContext("2d", { willReadFrequently: true });
    ctx.clearRect(0, 0, size, size);
    ctx.drawImage(img, 0, 0, size, size);
    const { data } = ctx.getImageData(0, 0, size, size);

    const buckets = new Map();
    const fallbackBuckets = new Map();

    for (let i = 0; i < data.length; i += 4) {
      const a = data[i + 3];
      if (a < 120) continue;
      const r = data[i];
      const g = data[i + 1];
      const b = data[i + 2];
      const { h, s, l } = rgbToHsl(r, g, b);

      const qr = Math.min(255, Math.round(r / 18) * 18);
      const qg = Math.min(255, Math.round(g / 18) * 18);
      const qb = Math.min(255, Math.round(b / 18) * 18);
      const key = `${qr},${qg},${qb}`;

      const updateMap = (map) => {
        let entry = map.get(key);
        if (!entry) {
          entry = { rSum: 0, gSum: 0, bSum: 0, count: 0 };
          map.set(key, entry);
        }
        entry.rSum += r;
        entry.gSum += g;
        entry.bSum += b;
        entry.count += 1;
      };

      if (l > 0.12 && l < 0.90) {
        updateMap(fallbackBuckets);
        if (s > 0.16 && l > 0.16 && l < 0.85) {
          updateMap(buckets);
        }
      }
    }

    const sourceMap = buckets.size > 0 ? buckets : fallbackBuckets;
    if (sourceMap.size === 0) {
      throw new Error("Could not detect usable colors in this logo image");
    }

    const ranked = Array.from(sourceMap.values())
      .map((entry) => {
        const r = Math.round(entry.rSum / entry.count);
        const g = Math.round(entry.gSum / entry.count);
        const b = Math.round(entry.bSum / entry.count);
        const hsl = rgbToHsl(r, g, b);
        const lightnessWeight = 1 - Math.abs(hsl.l - 0.54) * 1.1;
        const score = entry.count * (0.28 + hsl.s * 1.8) * Math.max(0.25, lightnessWeight);
        return { r, g, b, hsl, hex: rgbToHex(r, g, b), count: entry.count, score };
      })
      .sort((a, b) => b.score - a.score);

    // Pick up to 6 distinct swatches
    const swatches = [];
    for (const c of ranked) {
      const tooClose = swatches.some((existing) => {
        const dr = c.r - existing.r;
        const dg = c.g - existing.g;
        const db = c.b - existing.b;
        return Math.sqrt(dr * dr + dg * dg + db * db) < 42;
      });
      if (!tooClose) {
        swatches.push(c);
        if (swatches.length >= 6) break;
      }
    }

    const primaryCandidate = swatches[0] || ranked[0];
    const secondaryCandidate =
      swatches.find(
        (c, idx) =>
          idx > 0 &&
          (hueDistance(c.hsl.h, primaryCandidate.hsl.h) >= 34 ||
            Math.abs(c.hsl.l - primaryCandidate.hsl.l) >= 0.22)
      ) || null;

    const palette = deriveDarkThemeFromPrimary(
      primaryCandidate.hex,
      secondaryCandidate ? secondaryCandidate.hex : null
    );
    return {
      palette,
      swatches: swatches.map((s) => s.hex),
    };
  }

  function loadImageFromUrl(src, withCrossOrigin = true) {
    return new Promise((resolve, reject) => {
      const img = new Image();
      if (withCrossOrigin) img.crossOrigin = "anonymous";
      img.onload = () => resolve(img);
      img.onerror = () => reject(new Error("Image load failed"));
      img.src = src;
    });
  }

  async function extractPaletteFromLogoSource(source) {
    if (source instanceof Blob) {
      const objectUrl = URL.createObjectURL(source);
      try {
        const img = await loadImageFromUrl(objectUrl, false);
        return extractLogoColorsFromImageElement(img);
      } finally {
        URL.revokeObjectURL(objectUrl);
      }
    }

    const cleanUrl = String(source || "").trim();
    if (!cleanUrl) {
      throw new Error("Upload a logo or paste an HTTPS logo URL first");
    }

    try {
      const img = await loadImageFromUrl(cleanUrl, true);
      return extractLogoColorsFromImageElement(img);
    } catch {
      // Fallback through authenticated admin logo proxy to bypass third-party CORS restrictions
      const proxyRes = await fetch(
        `/api/v1/admin/logo-proxy?url=${encodeURIComponent(cleanUrl)}`,
        {
          headers: { Authorization: `Bearer ${state.token}` },
        }
      );
      if (!proxyRes.ok) {
        const errData = await proxyRes.json().catch(() => ({}));
        throw new Error(errData.error || `Could not read logo image (HTTP ${proxyRes.status})`);
      }
      const blob = await proxyRes.blob();
      const objectUrl = URL.createObjectURL(blob);
      try {
        const img = await loadImageFromUrl(objectUrl, false);
        return extractLogoColorsFromImageElement(img);
      } finally {
        URL.revokeObjectURL(objectUrl);
      }
    }
  }

  function renderExtractedLogoSwatches(swatches) {
    const container = $("logo-extracted-swatches");
    if (!container) return;
    container.innerHTML = "";
    if (!Array.isArray(swatches) || swatches.length === 0) {
      container.classList.add("hidden");
      return;
    }
    const hint = document.createElement("span");
    hint.className = "muted small";
    hint.textContent = "Logo colors (click = Primary, Shift+click = Secondary):";
    container.appendChild(hint);

    swatches.forEach((hex) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "logo-swatch-chip";
      btn.title = `Click to set ${hex} as Primary (Shift+Click for Secondary)`;
      btn.innerHTML = `<span class="logo-swatch-dot" style="background:${escapeHtml(hex)}"></span><span>${escapeHtml(hex)}</span>`;
      btn.addEventListener("click", (e) => {
        if (e.shiftKey) {
          $("secondary-color-picker").value = hex;
          $("secondary-color-hex").value = hex;
          markCustomPresetSelected();
          updateThemePreview();
          showToast(`Secondary accent set to ${hex}`);
        } else {
          const currentSec = $("secondary-color-hex").value.trim();
          const derived = deriveDarkThemeFromPrimary(
            hex,
            currentSec && currentSec.toUpperCase() !== hex.toUpperCase() ? currentSec : null
          );
          applyColorsToInputs({ ...derived, default_preset: "custom" });
          updateThemePreview();
          showToast(`Matched dark theme to logo color ${hex}`);
        }
      });
      container.appendChild(btn);
    });
    container.classList.remove("hidden");
  }

  function updateThemePreview() {
    const bg = $("bg-color-hex").value.trim() || "#0B0E14";
    const surface = $("surface-color-hex").value.trim() || "#1A202C";
    const primary = $("primary-color-hex").value.trim() || "#00D2C4";
    const secondary = $("secondary-color-hex").value.trim() || "#00E5FF";
    const inkOnPrimary = getReadableInkColor(primary);
    const buttonShape = $("button-shape-select").value || "pill";
    const btnRadius = buttonShapeToCssRadius(buttonShape);
    const cardRadius = Math.max(0, Math.min(28, parseInt($("card-radius-input").value, 10) || 0));
    $("card-radius-value").textContent = String(cardRadius);

    // Sync custom preset card swatches & title live
    $("custom-swatch-bg").style.background = bg;
    $("custom-swatch-surface").style.background = surface;
    $("custom-swatch-primary").style.background = primary;
    $("custom-swatch-secondary").style.background = secondary;
    const customName = $("custom-theme-name-input").value.trim();
    const appNameVal = $("app-name-input").value.trim();
    $("custom-preset-card-title").textContent = customName || (appNameVal ? `${appNameVal} Theme` : "Custom Brand Theme");

    $("theme-preview-stage").style.background = bg;
    $("preview-surface").style.background = surface;
    $("preview-hero").style.background = bg;
    $("preview-hero").style.borderRadius = `${cardRadius}px`;
    $("preview-app-name").textContent = appNameVal || "Brand App";
    $("preview-badge").style.background = primary;
    $("preview-badge").style.color = inkOnPrimary;
    $("preview-badge").style.borderRadius = btnRadius;
    $("preview-secondary-pill").style.background = `${secondary}26`;
    $("preview-secondary-pill").style.color = secondary;
    $("preview-secondary-pill").style.borderRadius = btnRadius;
    $("preview-primary-btn").style.background = primary;
    $("preview-primary-btn").style.color = inkOnPrimary;
    $("preview-primary-btn").style.borderRadius = btnRadius;
    $("preview-outline-btn").style.border = `1px solid ${secondary}`;
    $("preview-outline-btn").style.color = secondary;
    $("preview-outline-btn").style.borderRadius = btnRadius;

    // Live Hero Image Framing preview (exact 1:1 math with Android MeemDynamicHeroSection)
    const heroFit = $("hero-image-fit-select").value === "full_bleed" ? "full_bleed" : "fit_16_9";
    const heroTopCrop = Math.max(0, Math.min(55, parseInt($("hero-image-top-crop-input").value, 10) || 0));
    const heroZoom = Math.max(100, Math.min(160, parseInt($("hero-image-zoom-input").value, 10) || 100));
    $("hero-image-top-crop-value").textContent = String(heroTopCrop);
    $("hero-image-zoom-value").textContent = String(heroZoom);

    const artWrap = $("preview-hero-art-wrap");
    const artEl = $("preview-hero-art");
    const featherEl = $("preview-hero-art-feather");
    const scrimEl = $("preview-hero-scrim");
    artWrap.classList.toggle("is-full-bleed", heroFit === "full_bleed");
    const topCropFrac = heroTopCrop / 100;
    const effectiveScale = Math.max(heroZoom / 100, 1 / Math.max(0.45, 1 - topCropFrac));
    // CSS right-to-left: scale() first around top-center, then shift up by topCropFrac * scaledHeight
    const shiftPct = -(topCropFrac * 100);
    artEl.style.transform = `scale(${effectiveScale.toFixed(3)}) translateY(${shiftPct.toFixed(1)}%)`;
    featherEl.style.background =
      heroFit === "fit_16_9"
        ? `linear-gradient(90deg, ${bg} 0%, ${bg}B0 24%, transparent 55%)`
        : "none";
    scrimEl.style.background = `linear-gradient(90deg, ${bg}F2 0%, ${bg}AA 42%, transparent 78%), linear-gradient(180deg, ${bg}24 0%, transparent 22%, ${bg}A6 72%, ${bg} 100%)`;
  }

  function updateIntroPreview() {
    const mediaType = $("intro-media-type-select").value || "none";
    const url = $("intro-media-url-input").value.trim();
    const durationSec = Math.max(1, Math.min(15, parseInt($("intro-duration-input").value, 10) || 3));
    $("intro-duration-value").textContent = String(durationSec);

    const imgEl = $("intro-preview-img");
    const vidEl = $("intro-preview-video");
    const placeholder = $("intro-preview-placeholder");
    const badge = $("intro-preview-badge");

    if (!url || mediaType === "none") {
      imgEl.classList.add("hidden");
      vidEl.classList.add("hidden");
      vidEl.pause();
      vidEl.removeAttribute("src");
      badge.classList.add("hidden");
      placeholder.classList.remove("hidden");
      return;
    }

    badge.textContent = `${durationSec}s • MAX 15s`;
    badge.classList.remove("hidden");
    placeholder.classList.add("hidden");

    if (mediaType === "video") {
      imgEl.classList.add("hidden");
      if (vidEl.src !== url) {
        vidEl.src = url;
      }
      vidEl.classList.remove("hidden");
    } else {
      vidEl.pause();
      vidEl.classList.add("hidden");
      imgEl.src = url;
      imgEl.classList.remove("hidden");
    }
  }

  function buildIntroPayload() {
    const enabled = $("intro-enabled-toggle").checked;
    const mediaType = $("intro-media-type-select").value || "none";
    const mediaUrl = $("intro-media-url-input").value.trim();
    const durationSec = Math.max(1, Math.min(15, parseInt($("intro-duration-input").value, 10) || 3));
    return {
      enabled,
      media_type: mediaType,
      media_url: mediaUrl,
      duration_sec: durationSec,
    };
  }

  function probeVideoDurationSec(file) {
    return new Promise((resolve) => {
      const url = URL.createObjectURL(file);
      const video = document.createElement("video");
      video.preload = "metadata";
      video.onloadedmetadata = () => {
        const dur = Number(video.duration);
        URL.revokeObjectURL(url);
        resolve(Number.isFinite(dur) ? dur : null);
      };
      video.onerror = () => {
        URL.revokeObjectURL(url);
        resolve(null);
      };
      video.src = url;
    });
  }

  async function saveIntroSettings() {
    const intro = buildIntroPayload();
    if (intro.enabled && (intro.media_type === "none" || !intro.media_url)) {
      showToast("Select Image or Video and provide/upload media before enabling the intro", true);
      return;
    }
    const btn = $("save-intro-btn");
    btn.disabled = true;
    try {
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({ intro }),
      });
      await loadBrandDetails(state.activeBrandId);
      showToast("Saved opening intro settings (max 15s)");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function saveBrandingAndTheme() {
    const intro = buildIntroPayload();
    if (intro.enabled && (intro.media_type === "none" || !intro.media_url)) {
      showToast("Select Image or Video and provide/upload media before enabling the intro", true);
      return;
    }
    const payload = {
      app_name: $("app-name-input").value.trim(),
      inside_logo_url: $("inside-logo-url-input").value.trim(),
      theme: {
        background_hex: $("bg-color-hex").value.trim(),
        surface_hex: $("surface-color-hex").value.trim(),
        primary_hex: $("primary-color-hex").value.trim(),
        secondary_hex: $("secondary-color-hex").value.trim(),
        default_preset: $("default-preset-input").value,
        custom_theme_name: $("custom-theme-name-input").value.trim(),
      },
      intro,
      ui: {
        button_shape: $("button-shape-select").value,
        card_radius_dp: parseInt($("card-radius-input").value, 10) || 12,
        hero_logo_enabled: $("hero-logo-enabled-toggle").checked,
        hero_image_fit: $("hero-image-fit-select").value || "fit_16_9",
        hero_image_top_crop_pct: Math.max(0, Math.min(55, parseInt($("hero-image-top-crop-input").value, 10) || 0)),
        hero_image_zoom_pct: Math.max(100, Math.min(160, parseInt($("hero-image-zoom-input").value, 10) || 100)),
        navbar_show_labels: $("navbar-show-labels-toggle").checked,
        allow_user_theme_switch: $("allow-theme-switch-toggle").checked,
      },
    };
    const btn = $("save-branding-btn");
    btn.disabled = true;
    try {
      await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify(payload),
      });
      await loadBrandsList(state.activeBrandId);
      showToast("Saved branding, intro & theme colors");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- R2 Upload Helper ----------
  async function compressImageToWebpIfPossible(file) {
    if (
      !file.type.startsWith("image/") ||
      file.type === "image/svg+xml" ||
      file.type === "image/webp" ||
      file.type === "image/gif"
    ) {
      return file;
    }
    try {
      const bitmap = await createImageBitmap(file);
      const maxDim = 1024;
      const scale = Math.min(1, maxDim / Math.max(bitmap.width, bitmap.height));
      const canvas = document.createElement("canvas");
      canvas.width = Math.max(1, Math.round(bitmap.width * scale));
      canvas.height = Math.max(1, Math.round(bitmap.height * scale));
      const ctx = canvas.getContext("2d");
      ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
      const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/webp", 0.86));
      if (!blob) return file;
      const webpName = file.name.replace(/\.[^.]+$/, "") + ".webp";
      return new File([blob], webpName, { type: "image/webp" });
    } catch {
      return file;
    }
  }

  async function uploadToR2(file, folder) {
    const shouldCompress = folder !== "apks" && !file.type.startsWith("video/");
    const prepared = shouldCompress ? await compressImageToWebpIfPossible(file) : file;
    const formData = new FormData();
    formData.append("file", prepared);
    formData.append("brand_id", state.activeBrandId);
    formData.append("folder", folder);
    const result = await apiFetch("/api/v1/admin/upload", {
      method: "POST",
      body: formData,
    });
    return result.url;
  }

  // ---------- Card Editor Modal ----------
  function syncEditorPageBadge(surface) {
    const badge = $("card-editor-page-badge");
    badge.className = `badge badge-${surface}`;
    badge.textContent = (SURFACE_LABELS[surface] || surface).toUpperCase();
  }

  function defaultContentTypeForSurface(surface) {
    if (surface === "movies") return "vod";
    if (surface === "series") return "series";
    return "live";
  }

  function openCardEditor(card = null, defaultSurface = "live", parentCard = null) {
    const resolvedParent =
      parentCard ||
      (card && isSubCard(card) ? state.cards.find((c) => c.id === Number(card.parent_card_id)) || null : null);
    const parentId = resolvedParent ? resolvedParent.id : card && isSubCard(card) ? Number(card.parent_card_id) : null;
    const editingSub = parentId !== null;

    const resolvedSurface = resolvedParent
      ? resolvedCardSurface(resolvedParent)
      : card
      ? resolvedCardSurface(card)
      : defaultSurface;
    const resolvedType = card
      ? card.content_type
      : resolvedParent
      ? resolvedParent.content_type
      : defaultContentTypeForSurface(resolvedSurface);
    const resolvedShowOnHome = editingSub ? false : card ? isCardShownOnHome(card) : resolvedSurface === "home";

    state.editingCardId = card ? card.id : null;
    state.editingParentCardId = parentId;

    $("card-editor-title").textContent = card
      ? editingSub
        ? `Edit Sub-Card: ${card.title}`
        : `Edit Card: ${card.title}`
      : editingSub
      ? `Add Sub-Card to ${resolvedParent?.title || "Main Card"}`
      : `Add ${SURFACE_LABELS[resolvedSurface] || resolvedSurface} Card`;
    syncEditorPageBadge(resolvedSurface);

    const parentBanner = $("card-parent-banner");
    const parentLabel = $("card-parent-name-label");
    if (editingSub) {
      parentBanner.classList.remove("hidden");
      parentLabel.textContent = resolvedParent ? resolvedParent.title : `#${parentId}`;
    } else {
      parentBanner.classList.add("hidden");
      parentLabel.textContent = "";
    }

    const sizeHint = $("card-image-size-hint");
    if (sizeHint) {
      sizeHint.innerHTML = editingSub
        ? "<strong>Best Sub-Card Size:</strong> 520 × 200 px (Wide 2.6:1 · PNG or WebP · Keep left side clear for title text)"
        : "<strong>Best Card Size:</strong> 640 × 360 px (16:9 Landscape · PNG or WebP)";
    }

    $("card-id-input").value = card ? String(card.id) : "";
    $("card-parent-id-input").value = parentId ? String(parentId) : "";
    $("card-title-input").value = card ? card.title : "";
    $("card-surface-select").value = resolvedSurface;
    $("card-surface-select").disabled = editingSub;
    $("card-type-select").value = resolvedType;
    $("card-sort-input").value = card
      ? String(card.sort_order)
      : String(editingSub ? subCardsFor(parentId).length : state.cards.length);
    $("card-image-url-input").value = card ? card.image_url : "";
    $("card-enabled-toggle").checked = card ? Boolean(card.enabled) : true;
    $("card-show-on-home-toggle").checked = resolvedShowOnHome;
    $("card-show-on-home-row").classList.toggle("hidden", editingSub);
    const crossHostToggle = $("card-cross-host-toggle");
    const crossHostKeyInput = $("card-cross-host-key-input");
    const crossHostKeyRow = $("card-cross-host-key-row");
    if (crossHostToggle) {
      crossHostToggle.checked = Boolean(card?.cross_host_enabled);
      if (crossHostKeyInput) crossHostKeyInput.value = card?.cross_host_key || "";
      if (crossHostKeyRow) crossHostKeyRow.classList.toggle("hidden", !crossHostToggle.checked);
    }
    state.selectedCategoryIds = card ? [...card.category_ids] : [];
    state.fetchedCategories = [];

    updateCardImagePreview();
    renderSelectedCategoryChips();
    renderFetchedCategories();

    const conn = state.catalogConnection;
    const hint = $("card-editor-conn-hint");
    if (conn?.configured) {
      hint.innerHTML = `Connected to Media Server: <strong>${escapeHtml(conn.username)}</strong> @ <code>${escapeHtml(conn.host)}</code>.`;
    } else {
      hint.textContent =
        "No Media Server connected yet — set it up once in the Media Server tab or use Advanced below.";
    }
    const openOrderBtn = $("editor-open-item-order-btn");
    if (card && (card.category_ids || []).length > 0) {
      openOrderBtn.classList.remove("hidden");
    } else {
      openOrderBtn.classList.add("hidden");
    }

    $("card-editor-modal").classList.remove("hidden");
  }

  function closeCardEditor() {
    $("card-editor-modal").classList.add("hidden");
  }

  function updateCardImagePreview() {
    const url = $("card-image-url-input").value.trim();
    const img = $("card-image-preview");
    if (url) {
      img.src = url;
      img.classList.remove("hidden");
    } else {
      img.classList.add("hidden");
    }
  }

  function renderSelectedCategoryChips() {
    $("selected-cat-count").textContent = String(state.selectedCategoryIds.length);
    const wrap = $("selected-cat-chips");
    wrap.innerHTML = "";
    const nameMap = new Map(state.fetchedCategories.map((c) => [c.category_id, c.category_name]));

    for (const id of state.selectedCategoryIds) {
      const chip = document.createElement("span");
      chip.className = "cat-chip";
      const label = nameMap.has(id) ? `${id} — ${nameMap.get(id)}` : `#${id}`;
      const text = document.createElement("span");
      text.textContent = label;
      const remove = document.createElement("button");
      remove.type = "button";
      remove.textContent = "×";
      remove.onclick = () => {
        state.selectedCategoryIds = state.selectedCategoryIds.filter((item) => item !== id);
        renderSelectedCategoryChips();
        renderFetchedCategories();
      };
      chip.append(text, remove);
      wrap.appendChild(chip);
    }
    $("manual-cats-json-input").value = JSON.stringify(state.selectedCategoryIds);
  }

  function renderFetchedCategories() {
    const wrap = $("fetched-categories-wrap");
    if (state.fetchedCategories.length === 0) {
      wrap.classList.add("hidden");
      return;
    }
    wrap.classList.remove("hidden");
    const listEl = $("fetched-categories-list");
    listEl.innerHTML = "";
    const query = $("category-search-input").value.trim().toLowerCase();
    const selectedSet = new Set(state.selectedCategoryIds);

    const visible = state.fetchedCategories.filter(
      (c) =>
        !query ||
        c.category_name.toLowerCase().includes(query) ||
        c.category_id.toLowerCase().includes(query)
    );

    for (const cat of visible) {
      const label = document.createElement("label");
      label.className = "cat-option";
      const checkbox = document.createElement("input");
      checkbox.type = "checkbox";
      checkbox.checked = selectedSet.has(cat.category_id);
      checkbox.onchange = () => {
        if (checkbox.checked) {
          if (!state.selectedCategoryIds.includes(cat.category_id)) {
            state.selectedCategoryIds.push(cat.category_id);
          }
        } else {
          state.selectedCategoryIds = state.selectedCategoryIds.filter((id) => id !== cat.category_id);
        }
        renderSelectedCategoryChips();
      };
      const text = document.createElement("span");
      text.textContent = `${cat.category_name} (${cat.category_id})`;
      label.append(checkbox, text);
      listEl.appendChild(label);
    }
  }

  async function fetchCategoriesViaProxy() {
    const overrideHost = $("catalog-host-input").value.trim();
    const overrideUser = $("catalog-user-input").value.trim();
    const overridePass = $("catalog-pass-input").value;
    const type = $("card-type-select").value;

    const payload = { type };
    if (overrideHost) payload.host = overrideHost;
    if (overrideUser) payload.username = overrideUser;
    if (overridePass) payload.password = overridePass;

    const hasSaved = Boolean(state.catalogConnection?.configured);
    const hasCache = Boolean(state.catalogConnection?.cache?.categories?.[type]?.count > 0);
    if (!hasSaved && !hasCache && (!overrideHost || !overrideUser || !overridePass)) {
      showToast("Save your Media Server connection once in the 'Media Server' tab, or enter credentials in Override", true);
      $("catalog-override-details").open = true;
      return;
    }

    const btn = $("fetch-categories-btn");
    btn.disabled = true;
    btn.textContent = "Fetching...";
    try {
      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/categories`,
        {
          method: "POST",
          body: JSON.stringify(payload),
        }
      );
      state.fetchedCategories = res.categories || [];
      renderFetchedCategories();
      renderSelectedCategoryChips();
      const sourceLabel = res.source === "cache" ? "saved catalog" : "Media Server";
      showToast(`Loaded ${state.fetchedCategories.length} categories from ${sourceLabel}`);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
      btn.textContent = "Load Categories";
    }
  }

  // ---------- Brand-Wide Media Server Connection (Xtream) ----------
  function escapeHtml(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");
  }

  function renderCatalogConnection() {
    const conn = state.catalogConnection || {
      host: state.hosts[0] || "",
      username: "",
      has_password: false,
      relay_url: "",
      configured: false,
      cache: { categories: {}, item_buckets: 0, total_cached_items: 0, last_synced_at: null },
    };

    $("brand-catalog-host-input").value = conn.host || state.hosts[0] || "";
    $("brand-catalog-user-input").value = conn.username || "";
    $("brand-catalog-pass-input").value = "";
    $("brand-catalog-pass-input").placeholder = conn.has_password
      ? "•••••••• (saved — leave blank to keep)"
      : "Enter account password";
    $("brand-catalog-relay-input").value = conn.relay_url || "";

    const badge = $("catalog-conn-badge");
    const navBadge = $("nav-catalog-status");
    if (conn.configured) {
      badge.className = "badge badge-home";
      badge.textContent = "Saved & Ready";
      navBadge.textContent = "On";
    } else {
      badge.className = "badge badge-warning";
      badge.textContent = "Not Configured";
      navBadge.textContent = "Off";
    }

    const cache = conn.cache || {};
    const cats = cache.categories || {};
    $("cache-stat-live").textContent = String(cats.live?.count ?? 0);
    $("cache-stat-vod").textContent = String(cats.vod?.count ?? 0);
    $("cache-stat-series").textContent = String(cats.series?.count ?? 0);
    $("cache-stat-buckets").textContent = String(cache.item_buckets ?? 0);
    $("cache-stat-items").textContent = String(cache.total_cached_items ?? 0);
    $("cache-stat-updated").textContent = cache.last_synced_at
      ? new Date(cache.last_synced_at).toLocaleString()
      : "Never";

    const hostArg = conn.host || state.hosts[0] || "http://newbh4k.store";
    const userArg = conn.username || "YOUR_USER";
    $("catalog-sync-cmd").textContent =
      `npm run sync:catalog -- --brand=${state.activeBrandId} --host=${hostArg} --username=${userArg} --password=YOUR_PASSWORD --d1-remote`;
  }

  async function saveCatalogConnection() {
    const host = $("brand-catalog-host-input").value.trim();
    const username = $("brand-catalog-user-input").value.trim();
    const password = $("brand-catalog-pass-input").value;
    const relayUrl = $("brand-catalog-relay-input").value.trim();

    if (!host || !username) {
      showToast("Server Host and Username are required", true);
      return;
    }
    if (!password && !state.catalogConnection?.has_password) {
      showToast("Password is required the first time you save the connection", true);
      return;
    }

    const btn = $("save-catalog-conn-btn");
    btn.disabled = true;
    try {
      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/connection`,
        {
          method: "PUT",
          body: JSON.stringify({
            host,
            username,
            password,
            relay_url: relayUrl,
          }),
        }
      );
      state.catalogConnection = res.catalog_connection;
      renderCatalogConnection();
      showToast("Saved Media Server connection for this brand");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function testCatalogConnection() {
    const host = $("brand-catalog-host-input").value.trim();
    const username = $("brand-catalog-user-input").value.trim();
    const password = $("brand-catalog-pass-input").value;
    const relayUrl = $("brand-catalog-relay-input").value.trim();
    const box = $("catalog-test-result");
    const btn = $("test-catalog-conn-btn");
    btn.disabled = true;
    btn.textContent = "Testing...";
    box.className = "callout-box";
    box.textContent = "Connecting to Media Server & syncing categories...";
    box.classList.remove("hidden");

    try {
      const payload = { sync_categories: true };
      if (host) payload.host = host;
      if (username) payload.username = username;
      if (password) payload.password = password;
      if (relayUrl) payload.relay_url = relayUrl;

      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/test`,
        {
          method: "POST",
          body: JSON.stringify(payload),
        }
      );
      if (res.cache && state.catalogConnection) {
        state.catalogConnection.cache = res.cache;
        renderCatalogConnection();
      }
      const counts = res.category_counts || {};
      box.className = "callout-box is-success";
      box.textContent = `Connected (${res.account?.status || "Active"})! Synced categories — Live: ${counts.live ?? 0}, Movies: ${counts.vod ?? 0}, Series: ${counts.series ?? 0}.`;
      showToast("Media Server connected & categories synced");
    } catch (err) {
      box.className = "callout-box is-error";
      box.textContent = err.message;
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
      btn.textContent = "Test & Sync Categories";
    }
  }

  // ---------- Brand Card Item Arrangement & Bulk Move Modal ----------
  function openItemOrderModal(card, forceRefresh = false) {
    if (!card) return;
    state.itemOrder = {
      card,
      items: [],
      selectedIds: new Set(),
      lastClickedIndex: null,
      searchQuery: "",
      dirty: false,
      loading: true,
      source: "",
    };

    const type = String(card.content_type || "live").toLowerCase();
    const typeLabel = type === "live" ? "LIVE CHANNELS" : type === "vod" ? "MOVIES" : "SERIES";
    $("item-order-title").textContent = `${card.title} — Arrange ${type === "live" ? "Channels" : type === "vod" ? "Movies" : "Series"}`;
    const typeBadge = $("item-order-type-badge");
    typeBadge.className = `badge badge-${type === "vod" ? "movies" : type}`;
    typeBadge.textContent = typeLabel;
    $("item-order-search-input").value = "";
    $("item-order-warning").classList.add("hidden");
    $("item-order-empty-helper").classList.add("hidden");
    $("item-order-modal").classList.remove("hidden");

    updateItemOrderDirtyBadge();
    loadItemOrderItems(forceRefresh);
  }

  function closeItemOrderModal() {
    if (state.itemOrder.dirty && !confirm("You have unsaved order changes. Discard them?")) {
      return;
    }
    $("item-order-modal").classList.add("hidden");
  }

  function updateItemOrderDirtyBadge() {
    const el = $("item-order-dirty-pill");
    if (state.itemOrder.dirty) {
      el.textContent = "● Unsaved order changes";
      el.style.color = "#fcd34d";
    } else {
      el.textContent = "All changes saved";
      el.style.color = "";
    }
  }

  async function loadItemOrderItems(forceRefresh = false) {
    const card = state.itemOrder.card;
    if (!card) return;
    state.itemOrder.loading = true;
    const listEl = $("item-order-list");
    listEl.innerHTML = `<div class="empty-state">Loading ${card.content_type === "live" ? "channels" : "items"} for "${escapeHtml(card.title)}"...</div>`;
    $("item-order-source-badge").textContent = forceRefresh ? "Refreshing..." : "Loading...";
    $("item-order-refresh-btn").disabled = true;

    try {
      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/items`,
        {
          method: "POST",
          body: JSON.stringify({
            card_id: card.id,
            content_type: card.content_type,
            category_ids: card.category_ids,
            force_refresh: forceRefresh,
          }),
        }
      );

      state.itemOrder.items = Array.isArray(res.items) ? res.items : [];
      state.itemOrder.source = res.source || "cache";
      state.itemOrder.selectedIds.clear();
      state.itemOrder.lastClickedIndex = null;
      state.itemOrder.dirty = false;

      const srcBadge = $("item-order-source-badge");
      srcBadge.className = res.source === "live" ? "badge badge-home" : "badge badge-movies";
      srcBadge.textContent =
        res.source === "live"
          ? "Live Server"
          : res.source === "mixed"
          ? "Live + Saved"
          : "Saved Catalog";

      const warnBox = $("item-order-warning");
      if (res.warning) {
        warnBox.className = "callout-box";
        warnBox.textContent = `Showing saved catalog (${res.warning})`;
        warnBox.classList.remove("hidden");
      } else {
        warnBox.classList.add("hidden");
      }

      $("item-order-empty-helper").classList.toggle("hidden", state.itemOrder.items.length > 0);
      renderItemOrderList();
      updateItemOrderDirtyBadge();
    } catch (err) {
      const warnBox = $("item-order-warning");
      warnBox.className = "callout-box is-error";
      warnBox.textContent = err.message;
      warnBox.classList.remove("hidden");
      $("item-order-source-badge").className = "badge badge-warning";
      $("item-order-source-badge").textContent = "Unavailable";
      listEl.innerHTML = `<div class="empty-state">No cached items loaded yet. Run the local sync command from the <strong>Media Server</strong> tab or paste JSON below.</div>`;
      $("item-order-empty-helper").classList.remove("hidden");
      updateBulkToolbarState();
    } finally {
      state.itemOrder.loading = false;
      $("item-order-refresh-btn").disabled = false;
    }
  }

  function getVisibleItemIndices() {
    const q = state.itemOrder.searchQuery.trim().toLowerCase();
    const indices = [];
    state.itemOrder.items.forEach((item, idx) => {
      if (!q) {
        indices.push(idx);
        return;
      }
      const inName = String(item.name || "").toLowerCase().includes(q);
      const inId = String(item.id || "").toLowerCase().includes(q);
      const inCat = String(item.category_id || "").toLowerCase().includes(q);
      if (inName || inId || inCat) indices.push(idx);
    });
    return indices;
  }

  function updateBulkToolbarState() {
    const count = state.itemOrder.selectedIds.size;
    const total = state.itemOrder.items.length;
    $("item-selected-badge").textContent = `${count} selected`;
    $("item-order-count-label").textContent = `${total} item${total === 1 ? "" : "s"}`;
    const disabled = count === 0 || total <= 1;
    for (const id of [
      "bulk-move-top-btn",
      "bulk-move-up5-btn",
      "bulk-move-up-btn",
      "bulk-move-down-btn",
      "bulk-move-down5-btn",
      "bulk-move-bottom-btn",
      "bulk-jump-btn",
    ]) {
      const btn = $(id);
      if (btn) btn.disabled = disabled;
    }
    $("bulk-jump-pos-input").max = String(Math.max(1, total));
  }

  function renderItemOrderList() {
    const listEl = $("item-order-list");
    listEl.innerHTML = "";
    const items = state.itemOrder.items;
    const visibleIndices = getVisibleItemIndices();

    if (items.length === 0) {
      listEl.innerHTML = `<div class="empty-state">No items found for this Brand Card's categories.</div>`;
      updateBulkToolbarState();
      return;
    }
    if (visibleIndices.length === 0) {
      listEl.innerHTML = `<div class="empty-state">No items match "${escapeHtml(state.itemOrder.searchQuery)}".</div>`;
      updateBulkToolbarState();
      return;
    }

    const frag = document.createDocumentFragment();
    visibleIndices.forEach((actualIdx, visiblePos) => {
      const item = items[actualIdx];
      const isSelected = state.itemOrder.selectedIds.has(item.id);

      const row = document.createElement("div");
      row.className = `item-order-row${isSelected ? " is-selected" : ""}`;
      row.dataset.itemId = item.id;

      const checkbox = document.createElement("input");
      checkbox.type = "checkbox";
      checkbox.className = "item-order-check";
      checkbox.checked = isSelected;
      checkbox.addEventListener("click", (e) => {
        if (e.shiftKey && state.itemOrder.lastClickedIndex !== null) {
          const start = Math.min(state.itemOrder.lastClickedIndex, visiblePos);
          const end = Math.max(state.itemOrder.lastClickedIndex, visiblePos);
          for (let v = start; v <= end; v++) {
            const targetItem = items[visibleIndices[v]];
            if (!targetItem) continue;
            if (checkbox.checked) state.itemOrder.selectedIds.add(targetItem.id);
            else state.itemOrder.selectedIds.delete(targetItem.id);
          }
          renderItemOrderList();
        } else {
          if (checkbox.checked) state.itemOrder.selectedIds.add(item.id);
          else state.itemOrder.selectedIds.delete(item.id);
          row.classList.toggle("is-selected", checkbox.checked);
          updateBulkToolbarState();
        }
        state.itemOrder.lastClickedIndex = visiblePos;
      });

      const posBadge = document.createElement("span");
      posBadge.className = "item-order-pos";
      posBadge.textContent = `#${actualIdx + 1}`;

      let thumbEl;
      if (item.icon) {
        thumbEl = document.createElement("img");
        thumbEl.className = "item-order-thumb";
        thumbEl.src = item.icon;
        thumbEl.alt = "";
        thumbEl.loading = "lazy";
        thumbEl.onerror = () => {
          thumbEl.style.display = "none";
        };
      } else {
        thumbEl = document.createElement("div");
        thumbEl.className = "item-order-thumb-fallback";
        thumbEl.textContent = item.content_type === "live" ? "TV" : item.content_type === "series" ? "SER" : "VOD";
      }

      const info = document.createElement("div");
      info.className = "item-order-info";
      const nameEl = document.createElement("div");
      nameEl.className = "item-order-name";
      nameEl.textContent = item.name;
      const metaEl = document.createElement("div");
      metaEl.className = "item-order-meta";
      const metaParts = [`ID: ${item.id}`];
      if (item.category_id) metaParts.push(`Cat #${item.category_id}`);
      if (item.rating) metaParts.push(`★ ${item.rating}`);
      metaEl.textContent = metaParts.join(" • ");
      info.append(nameEl, metaEl);

      const rowActions = document.createElement("div");
      rowActions.className = "item-order-row-actions";

      const mkBtn = (label, title, disabled, handler) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "btn btn-ghost small-btn";
        b.textContent = label;
        b.title = title;
        b.disabled = disabled;
        b.onclick = handler;
        return b;
      };

      rowActions.append(
        mkBtn("⤒", "Move to Top", actualIdx === 0, () => moveSingleItemTo(actualIdx, 0)),
        mkBtn("↑", "Move Up", actualIdx === 0, () => moveSingleItemTo(actualIdx, actualIdx - 1)),
        mkBtn("↓", "Move Down", actualIdx === items.length - 1, () => moveSingleItemTo(actualIdx, actualIdx + 1)),
        mkBtn("⤓", "Move to Bottom", actualIdx === items.length - 1, () => moveSingleItemTo(actualIdx, items.length - 1))
      );

      row.append(checkbox, posBadge, thumbEl, info, rowActions);
      frag.appendChild(row);
    });

    listEl.appendChild(frag);
    updateBulkToolbarState();
  }

  function moveSingleItemTo(fromIdx, toIdx) {
    const items = state.itemOrder.items;
    if (fromIdx < 0 || fromIdx >= items.length) return;
    const clampedTo = Math.max(0, Math.min(items.length - 1, toIdx));
    if (fromIdx === clampedTo) return;
    const [moved] = items.splice(fromIdx, 1);
    items.splice(clampedTo, 0, moved);
    state.itemOrder.dirty = true;
    updateItemOrderDirtyBadge();
    renderItemOrderList();
  }

  function bulkMoveSelectedBy(step) {
    const items = state.itemOrder.items;
    const selected = state.itemOrder.selectedIds;
    if (selected.size === 0 || items.length <= 1) return;

    const times = Math.abs(step);
    let changed = false;
    for (let t = 0; t < times; t++) {
      if (step < 0) {
        for (let i = 1; i < items.length; i++) {
          if (selected.has(items[i].id) && !selected.has(items[i - 1].id)) {
            [items[i - 1], items[i]] = [items[i], items[i - 1]];
            changed = true;
          }
        }
      } else {
        for (let i = items.length - 2; i >= 0; i--) {
          if (selected.has(items[i].id) && !selected.has(items[i + 1].id)) {
            [items[i + 1], items[i]] = [items[i], items[i + 1]];
            changed = true;
          }
        }
      }
    }
    if (changed) {
      state.itemOrder.dirty = true;
      updateItemOrderDirtyBadge();
      renderItemOrderList();
      scrollFirstSelectedIntoView();
    }
  }

  function bulkMoveSelectedToTop() {
    const items = state.itemOrder.items;
    const selected = state.itemOrder.selectedIds;
    if (selected.size === 0) return;
    const picked = items.filter((it) => selected.has(it.id));
    const rest = items.filter((it) => !selected.has(it.id));
    state.itemOrder.items = [...picked, ...rest];
    state.itemOrder.dirty = true;
    updateItemOrderDirtyBadge();
    renderItemOrderList();
    $("item-order-list").scrollTop = 0;
  }

  function bulkMoveSelectedToBottom() {
    const items = state.itemOrder.items;
    const selected = state.itemOrder.selectedIds;
    if (selected.size === 0) return;
    const picked = items.filter((it) => selected.has(it.id));
    const rest = items.filter((it) => !selected.has(it.id));
    state.itemOrder.items = [...rest, ...picked];
    state.itemOrder.dirty = true;
    updateItemOrderDirtyBadge();
    renderItemOrderList();
    const listEl = $("item-order-list");
    listEl.scrollTop = listEl.scrollHeight;
  }

  function bulkMoveSelectedToPosition(pos1Based) {
    const items = state.itemOrder.items;
    const selected = state.itemOrder.selectedIds;
    if (selected.size === 0) return;
    const picked = items.filter((it) => selected.has(it.id));
    const rest = items.filter((it) => !selected.has(it.id));
    const targetIdx = Math.max(0, Math.min(rest.length, (parseInt(pos1Based, 10) || 1) - 1));
    rest.splice(targetIdx, 0, ...picked);
    state.itemOrder.items = rest;
    state.itemOrder.dirty = true;
    updateItemOrderDirtyBadge();
    renderItemOrderList();
    scrollFirstSelectedIntoView();
  }

  function scrollFirstSelectedIntoView() {
    const firstSelected = $("item-order-list").querySelector(".item-order-row.is-selected");
    if (firstSelected && typeof firstSelected.scrollIntoView === "function") {
      firstSelected.scrollIntoView({ block: "nearest" });
    }
  }

  async function importManualItemsJson() {
    const card = state.itemOrder.card;
    if (!card) return;
    const raw = $("item-order-import-json").value.trim();
    if (!raw) {
      showToast("Paste a JSON array of channels/movies/series first", true);
      return;
    }
    let parsed;
    try {
      parsed = JSON.parse(raw);
      if (!Array.isArray(parsed)) throw new Error("JSON must be an array");
    } catch (err) {
      showToast(`Invalid JSON: ${err.message}`, true);
      return;
    }

    const defaultCat = card.category_ids?.[0] || "0";
    const byCat = new Map();
    for (const item of parsed) {
      const cat = String(item?.category_id || defaultCat).trim() || defaultCat;
      if (!byCat.has(cat)) byCat.set(cat, []);
      byCat.get(cat).push(item);
    }
    const entries = Array.from(byCat.entries()).map(([category_id, items]) => ({
      kind: "items",
      content_type: card.content_type,
      category_id,
      items,
    }));

    const btn = $("item-order-import-btn");
    btn.disabled = true;
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/catalog/cache-upload`,
        {
          method: "POST",
          body: JSON.stringify({ entries }),
        }
      );
      $("item-order-import-json").value = "";
      showToast("Imported items successfully");
      await loadItemOrderItems(false);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function resetCardItemOrder() {
    const card = state.itemOrder.card;
    if (!card) return;
    if (!confirm(`Reset "${card.title}" back to default catalog order?`)) return;
    const btn = $("item-order-reset-btn");
    btn.disabled = true;
    try {
      const updated = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/${card.id}/item-order`,
        {
          method: "PUT",
          body: JSON.stringify({ item_order: [] }),
        }
      );
      const local = state.cards.find((c) => c.id === card.id);
      if (local) local.item_order = updated.item_order || [];
      state.itemOrder.card.item_order = updated.item_order || [];
      state.itemOrder.dirty = false;
      renderAllCardPages();
      await loadItemOrderItems(false);
      showToast(`Reset "${card.title}" to default order`);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function saveCardItemOrder() {
    const card = state.itemOrder.card;
    if (!card) return;
    const orderedIds = state.itemOrder.items.map((it) => String(it.id));
    const btn = $("save-item-order-btn");
    btn.disabled = true;
    btn.textContent = "Saving...";
    try {
      const updated = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/${card.id}/item-order`,
        {
          method: "PUT",
          body: JSON.stringify({ item_order: orderedIds }),
        }
      );
      const local = state.cards.find((c) => c.id === card.id);
      if (local) local.item_order = updated.item_order || orderedIds;
      state.itemOrder.card.item_order = updated.item_order || orderedIds;
      state.itemOrder.dirty = false;
      updateItemOrderDirtyBadge();
      renderAllCardPages();
      showToast(`Saved order for "${card.title}" (${orderedIds.length} items) — live instantly in app!`);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
      btn.textContent = "Save Order (Instant)";
    }
  }

  function applyManualJsonCategories() {
    const raw = $("manual-cats-json-input").value.trim();
    if (!raw) {
      state.selectedCategoryIds = [];
      renderSelectedCategoryChips();
      renderFetchedCategories();
      return;
    }
    try {
      const parsed = JSON.parse(raw);
      if (!Array.isArray(parsed)) {
        throw new Error("Paste a JSON array of category IDs or category objects");
      }
      const ids = [];
      for (const item of parsed) {
        const val =
          item && typeof item === "object" && "category_id" in item
            ? String(item.category_id).trim()
            : String(item ?? "").trim();
        if (val && !ids.includes(val)) ids.push(val);
      }
      state.selectedCategoryIds = ids;
      renderSelectedCategoryChips();
      renderFetchedCategories();
      showToast(`Applied ${ids.length} category IDs`);
    } catch (err) {
      showToast(`Invalid JSON: ${err.message}`, true);
    }
  }

  async function saveCard() {
    const rawParentId = $("card-parent-id-input").value.trim();
    const parentCardId = rawParentId ? parseInt(rawParentId, 10) || null : null;
    const editingSub = parentCardId !== null;
    const surfaceScope = $("card-surface-select").value;
    const enabled = $("card-enabled-toggle").checked;
    const showOnHome = editingSub ? false : surfaceScope === "home" || $("card-show-on-home-toggle").checked;
    const crossHostEnabled = $("card-cross-host-toggle")
      ? $("card-cross-host-toggle").checked
      : false;
    const crossHostKey = $("card-cross-host-key-input")
      ? $("card-cross-host-key-input").value.trim()
      : "";
    const payload = {
      parent_card_id: parentCardId,
      title: $("card-title-input").value.trim(),
      content_type: $("card-type-select").value,
      surface_scope: surfaceScope,
      show_on_home: showOnHome,
      sort_order: parseInt($("card-sort-input").value, 10) || 0,
      image_url: $("card-image-url-input").value.trim(),
      enabled,
      cross_host_enabled: crossHostEnabled,
      cross_host_key: crossHostKey,
      category_ids: state.selectedCategoryIds,
    };
    if (!payload.title) {
      showToast("Card title is required", true);
      return;
    }
    const existingHasActiveSubs =
      !editingSub && state.editingCardId && subCardsFor(state.editingCardId).some((sc) => sc.enabled);
    if (enabled && payload.category_ids.length === 0 && !existingHasActiveSubs) {
      showToast(
        "Active cards must have at least 1 category_id assigned (or uncheck Enabled to save as draft)",
        true
      );
      return;
    }

    const btn = $("save-card-btn");
    btn.disabled = true;
    try {
      const base = `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards`;
      if (state.editingCardId) {
        await apiFetch(`${base}/${state.editingCardId}`, {
          method: "PUT",
          body: JSON.stringify(payload),
        });
        showToast(editingSub ? "Sub-card updated" : "Brand card updated");
      } else {
        await apiFetch(base, {
          method: "POST",
          body: JSON.stringify(payload),
        });
        showToast(editingSub ? "Sub-card created" : "Brand card created");
      }
      closeCardEditor();
      await loadBrandDetails(state.activeBrandId);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function deleteCard(card) {
    const childCount = isSubCard(card) ? 0 : subCardsFor(card.id).length;
    const prompt =
      childCount > 0
        ? `Delete main card "${card.title}" and its ${childCount} sub-card${childCount === 1 ? "" : "s"}?`
        : `Delete ${isSubCard(card) ? "sub-card" : "brand card"} "${card.title}"?`;
    if (!confirm(prompt)) return;
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/cards/${card.id}`,
        { method: "DELETE" }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(`Deleted "${card.title}"`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  // ---------- Event Wiring ----------
  function markCustomPresetSelected() {
    $("default-preset-input").value = "custom";
    document.querySelectorAll(".preset-card").forEach((el) => {
      el.classList.toggle("selected", el.dataset.preset === "custom");
    });
  }

  function bindColorPair(pickerId, hexId) {
    $(pickerId).addEventListener("input", () => {
      $(hexId).value = $(pickerId).value.toUpperCase();
      markCustomPresetSelected();
      updateThemePreview();
    });
    $(hexId).addEventListener("input", () => {
      const val = $(hexId).value.trim();
      if (/^#[0-9A-Fa-f]{6}$/.test(val)) {
        $(pickerId).value = val;
        markCustomPresetSelected();
        updateThemePreview();
      }
    });
  }

  function initEvents() {
    // Login form
    $("login-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const token = $("login-token-input").value.trim();
      if (!token) return;
      const btn = $("login-submit-btn");
      btn.disabled = true;
      $("login-error").classList.add("hidden");
      try {
        await apiFetch("/api/v1/admin/login", {
          method: "POST",
          body: JSON.stringify({ token }),
        });
        state.token = token;
        sessionStorage.setItem(SESSION_TOKEN_KEY, token);
        $("login-token-input").value = "";
        await unlockDashboard();
      } catch (err) {
        $("login-error").textContent = err.message;
        $("login-error").classList.remove("hidden");
      } finally {
        btn.disabled = false;
      }
    });

    $("logout-btn").addEventListener("click", () => signOut());

    // Brand switchers (desktop & mobile)
    $("brand-selector").addEventListener("change", (e) => {
      loadBrandDetails(e.target.value).catch((err) => showToast(err.message, true));
    });
    if ($("mobile-brand-selector")) {
      $("mobile-brand-selector").addEventListener("change", (e) => {
        loadBrandDetails(e.target.value).catch((err) => showToast(err.message, true));
      });
    }

    // Mobile drawer controls
    if ($("mobile-menu-btn")) {
      $("mobile-menu-btn").addEventListener("click", () => setMobileDrawerOpen(true));
    }
    if ($("sidebar-close-btn")) {
      $("sidebar-close-btn").addEventListener("click", () => setMobileDrawerOpen(false));
    }
    if ($("sidebar-backdrop")) {
      $("sidebar-backdrop").addEventListener("click", () => setMobileDrawerOpen(false));
    }
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") setMobileDrawerOpen(false);
    });

    // Sidebar page navigation
    document.querySelectorAll(".nav-item").forEach((btn) => {
      btn.addEventListener("click", () => switchPage(btn.dataset.page));
    });

    // Unified Brand Cards surface tabs
    document.querySelectorAll("[data-cards-surface]").forEach((btn) => {
      btn.addEventListener("click", () => setCardsSurfaceTab(btn.dataset.cardsSurface));
    });

    // Unified Add Brand Card button (pre-selects the currently viewed surface tab)
    if ($("add-brand-card-btn")) {
      $("add-brand-card-btn").addEventListener("click", () => {
        const tab = state.cardsSurfaceTab || "all";
        const defaultSurface = tab === "vod" ? "movies" : tab === "all" ? "live" : tab;
        openCardEditor(null, defaultSurface);
      });
    }

    // Unified Brand Cards search & visibility filter
    const unifiedSearch = $("search-cards-unified");
    if (unifiedSearch) {
      unifiedSearch.addEventListener("input", () => {
        state.filters.unified.query = unifiedSearch.value;
        renderCardsGridForType(state.cardsSurfaceTab || "all");
      });
    }
    const unifiedPills = document.querySelector('[data-filter-group="unified"]');
    if (unifiedPills) {
      unifiedPills.querySelectorAll(".filter-pill").forEach((pill) => {
        pill.addEventListener("click", () => {
          unifiedPills.querySelectorAll(".filter-pill").forEach((p) => p.classList.remove("active"));
          pill.classList.add("active");
          state.filters.unified.status = pill.dataset.filterValue;
          renderCardsGridForType(state.cardsSurfaceTab || "all");
        });
      });
    }

    // Add brand modal helpers
    function bindModalColorPair(pickerId, hexId) {
      const picker = $(pickerId);
      const hex = $(hexId);
      if (!picker || !hex) return;
      picker.addEventListener("input", () => {
        hex.value = picker.value.toUpperCase();
        $("new-brand-preset-select").value = "custom";
      });
      hex.addEventListener("input", () => {
        const val = hex.value.trim();
        if (/^#[0-9A-Fa-f]{6}$/.test(val)) {
          picker.value = val;
          $("new-brand-preset-select").value = "custom";
        }
      });
    }

    function applyNewBrandColors({ background_hex, surface_hex, primary_hex, secondary_hex }) {
      if (background_hex) {
        $("new-brand-bg-picker").value = background_hex;
        $("new-brand-bg-hex").value = background_hex.toUpperCase();
      }
      if (surface_hex) {
        $("new-brand-surface-picker").value = surface_hex;
        $("new-brand-surface-hex").value = surface_hex.toUpperCase();
      }
      if (primary_hex) {
        $("new-brand-primary-picker").value = primary_hex;
        $("new-brand-primary-hex").value = primary_hex.toUpperCase();
      }
      if (secondary_hex) {
        $("new-brand-secondary-picker").value = secondary_hex;
        $("new-brand-secondary-hex").value = secondary_hex.toUpperCase();
      }
    }

    bindModalColorPair("new-brand-bg-picker", "new-brand-bg-hex");
    bindModalColorPair("new-brand-surface-picker", "new-brand-surface-hex");
    bindModalColorPair("new-brand-primary-picker", "new-brand-primary-hex");
    bindModalColorPair("new-brand-secondary-picker", "new-brand-secondary-hex");

    $("new-brand-preset-select").addEventListener("change", () => {
      const preset = THEME_PRESETS[$("new-brand-preset-select").value];
      if (preset) applyNewBrandColors(preset);
    });

    $("new-brand-logo-file").addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        showToast("Uploading buyer logo & extracting theme colors...");
        const [url, extracted] = await Promise.all([
          uploadToR2(file, "logos"),
          extractPaletteFromLogoSource(file).catch(() => null),
        ]);
        $("new-brand-logo-url-input").value = url;
        if (extracted?.palette) {
          applyNewBrandColors(extracted.palette);
          $("new-brand-preset-select").value = "custom";
          showToast("Logo uploaded & matching theme colors applied");
        } else {
          showToast("Logo uploaded");
        }
      } catch (err) {
        showToast(err.message, true);
      } finally {
        e.target.value = "";
      }
    });

    $("new-brand-extract-logo-btn").addEventListener("click", async () => {
      const url = $("new-brand-logo-url-input").value.trim();
      if (!url) {
        showToast("Upload or paste a buyer logo URL first", true);
        return;
      }
      const btn = $("new-brand-extract-logo-btn");
      btn.disabled = true;
      try {
        const extracted = await extractPaletteFromLogoSource(url);
        applyNewBrandColors(extracted.palette);
        $("new-brand-preset-select").value = "custom";
        showToast("Extracted dark theme palette from buyer logo!");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        btn.disabled = false;
      }
    });

    // Add brand modal
    $("add-brand-btn").addEventListener("click", () => $("add-brand-modal").classList.remove("hidden"));
    $("close-add-brand-modal").addEventListener("click", () => $("add-brand-modal").classList.add("hidden"));
    $("cancel-add-brand-btn").addEventListener("click", () => $("add-brand-modal").classList.add("hidden"));
    $("add-brand-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const brandId = $("new-brand-id-input").value.trim().toLowerCase();
      const appName = $("new-brand-name-input").value.trim();
      const preset = $("new-brand-preset-select").value;
      const host = $("new-brand-host-input").value.trim();
      const insideLogoUrl = $("new-brand-logo-url-input").value.trim();
      const themePayload = {
        default_preset: preset,
        background_hex: $("new-brand-bg-hex").value.trim(),
        surface_hex: $("new-brand-surface-hex").value.trim(),
        primary_hex: $("new-brand-primary-hex").value.trim(),
        secondary_hex: $("new-brand-secondary-hex").value.trim(),
      };
      try {
        await apiFetch("/api/v1/admin/brands", {
          method: "POST",
          body: JSON.stringify({
            brand_id: brandId,
            app_name: appName,
            inside_logo_url: insideLogoUrl,
            default_preset: preset,
            theme: themePayload,
            hosts: host ? [host] : [],
          }),
        });
        $("add-brand-modal").classList.add("hidden");
        $("new-brand-id-input").value = "";
        $("new-brand-name-input").value = "";
        $("new-brand-logo-url-input").value = "";
        await loadBrandsList(brandId);
        showToast(`Created brand '${appName}' (${brandId})`);
      } catch (err) {
        showToast(err.message, true);
      }
    });

    // Hosts & Updates
    $("add-host-btn").addEventListener("click", () => {
      const val = $("new-host-input").value.trim().replace(/\/+$/, "");
      if (!val) return;
      const withScheme = /^https?:\/\//i.test(val) ? val : `http://${val}`;
      if (!state.hosts.some((h) => h.toLowerCase() === withScheme.toLowerCase())) {
        state.hosts.push(withScheme);
        renderHostsList();
      }
      $("new-host-input").value = "";
    });
    $("save-hosts-btn").addEventListener("click", saveHostsAndUpdates);

    $("apk-upload-file").addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        showToast("Uploading APK...");
        const url = await uploadToR2(file, "apks");
        $("apk-url-input").value = url;
        showToast("APK uploaded");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        e.target.value = "";
      }
    });

    // Branding & Theme + UI Style + Opening Intro
    $("app-name-input").addEventListener("input", updateThemePreview);
    $("custom-theme-name-input").addEventListener("input", updateThemePreview);
    $("inside-logo-url-input").addEventListener("input", updateLogoPreview);
    $("button-shape-select").addEventListener("change", updateThemePreview);
    $("card-radius-input").addEventListener("input", updateThemePreview);
    $("hero-image-fit-select").addEventListener("change", updateThemePreview);
    $("hero-image-top-crop-input").addEventListener("input", updateThemePreview);
    $("hero-image-zoom-input").addEventListener("input", updateThemePreview);
    document.querySelectorAll("[data-hero-crop]").forEach((btn) => {
      btn.addEventListener("click", () => {
        $("hero-image-top-crop-input").value = String(btn.dataset.heroCrop || "30");
        updateThemePreview();
      });
    });
    bindColorPair("bg-color-picker", "bg-color-hex");
    bindColorPair("surface-color-picker", "surface-color-hex");
    bindColorPair("primary-color-picker", "primary-color-hex");
    bindColorPair("secondary-color-picker", "secondary-color-hex");

    document.querySelectorAll(".preset-card").forEach((btn) => {
      btn.addEventListener("click", () => {
        const presetKey = btn.dataset.preset;
        if (presetKey === "custom") {
          markCustomPresetSelected();
          updateThemePreview();
          return;
        }
        const preset = THEME_PRESETS[presetKey];
        if (!preset) return;
        applyColorsToInputs({ ...preset, default_preset: presetKey });
        updateThemePreview();
      });
    });

    document.querySelectorAll("[data-quick-palette]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const key = btn.dataset.quickPalette;
        const palette = QUICK_BUYER_PALETTES[key];
        if (!palette) return;
        applyColorsToInputs({ ...palette, default_preset: "custom" });
        if (!$("custom-theme-name-input").value.trim()) {
          $("custom-theme-name-input").value = palette.name;
        }
        updateThemePreview();
        showToast(`Applied '${palette.name}' palette (click Save to publish)`);
      });
    });

    $("extract-logo-colors-btn").addEventListener("click", async () => {
      const logoUrl = $("inside-logo-url-input").value.trim();
      if (!logoUrl) {
        showToast("Upload a buyer logo or paste an HTTPS logo URL first", true);
        return;
      }
      const btn = $("extract-logo-colors-btn");
      btn.disabled = true;
      $("logo-extract-status").textContent = "Analyzing logo colors...";
      try {
        const { palette, swatches } = await extractPaletteFromLogoSource(logoUrl);
        applyColorsToInputs({ ...palette, default_preset: "custom" });
        renderExtractedLogoSwatches(swatches);
        updateThemePreview();
        $("logo-extract-status").textContent = `Matched theme from logo (${palette.primary_hex} / ${palette.secondary_hex})`;
        showToast("Matched dark theme colors to buyer logo! Click Save to publish.");
      } catch (err) {
        $("logo-extract-status").textContent = err.message;
        showToast(err.message, true);
      } finally {
        btn.disabled = false;
      }
    });

    $("intro-media-type-select").addEventListener("change", updateIntroPreview);
    $("intro-media-url-input").addEventListener("input", updateIntroPreview);
    $("intro-duration-input").addEventListener("input", updateIntroPreview);
    $("save-intro-btn").addEventListener("click", saveIntroSettings);

    $("intro-upload-file").addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        const isVideo = file.type.startsWith("video/") || /\.(mp4|webm)$/i.test(file.name);
        if (isVideo) {
          const duration = await probeVideoDurationSec(file);
          if (duration !== null && duration > 15.2) {
            showToast(
              `Intro video is ${duration.toFixed(1)}s — maximum allowed duration is 15 seconds. Please trim it to 15s or less.`,
              true
            );
            return;
          }
          if (duration !== null) {
            const clamped = Math.max(1, Math.min(15, Math.ceil(duration)));
            $("intro-duration-input").value = String(clamped);
          }
        }
        showToast(isVideo ? "Uploading intro video..." : "Uploading intro image...");
        const url = await uploadToR2(file, "intros");
        $("intro-media-url-input").value = url;
        $("intro-media-type-select").value = isVideo ? "video" : "image";
        $("intro-enabled-toggle").checked = true;
        updateIntroPreview();
        showToast(isVideo ? "Intro video uploaded (click Save to publish)" : "Intro image uploaded (click Save to publish)");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        e.target.value = "";
      }
    });

    $("logo-upload-file").addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        showToast("Uploading logo...");
        const [url, extracted] = await Promise.all([
          uploadToR2(file, "logos"),
          extractPaletteFromLogoSource(file).catch(() => null),
        ]);
        $("inside-logo-url-input").value = url;
        updateLogoPreview();
        if (extracted?.swatches?.length) {
          renderExtractedLogoSwatches(extracted.swatches);
          $("logo-extract-status").textContent = "Logo colors detected — click Match Colors or pick a swatch below";
        }
        showToast("Logo uploaded");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        e.target.value = "";
      }
    });
    $("save-branding-btn").addEventListener("click", saveBrandingAndTheme);

    // Home Row Order, Custom Hero Banner & Display Toggles
    $("hero-banner-enabled-toggle").addEventListener("change", updateHeroBannerPreview);
    $("hero-banner-image-url-input").addEventListener("input", updateHeroBannerPreview);
    $("hero-banner-badge-input").addEventListener("input", updateHeroBannerPreview);
    $("hero-banner-title-input").addEventListener("input", updateHeroBannerPreview);
    $("hero-banner-message-input").addEventListener("input", updateHeroBannerPreview);
    $("hero-banner-upload-file").addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        showToast("Uploading Hero Banner image...");
        const url = await uploadToR2(file, "heroes");
        $("hero-banner-image-url-input").value = url;
        $("hero-banner-enabled-toggle").checked = true;
        updateHeroBannerPreview();
        showToast("Hero Banner uploaded (click Save Hero Banner to publish)");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        e.target.value = "";
      }
    });
    $("clear-hero-banner-btn").addEventListener("click", () => {
      $("hero-banner-enabled-toggle").checked = false;
      $("hero-banner-image-url-input").value = "";
      $("hero-banner-badge-input").value = "";
      $("hero-banner-title-input").value = "";
      $("hero-banner-message-input").value = "";
      updateHeroBannerPreview();
      showToast("Cleared Hero Banner fields (click Save Hero Banner to apply)");
    });
    $("save-hero-banner-btn").addEventListener("click", saveHeroBanner);

      // Featured Match / Event Strip listeners
    [
      "featured-event-enabled-toggle",
      "featured-event-badge-input",
      "featured-event-title-input",
      "featured-event-subtitle-input",
      "featured-event-channel-id-input",
      "featured-event-channel-name-input",
      "featured-event-image-url-input",
      "featured-event-cta-input",
    ].forEach((id) => {
      const el = $(id);
      if (el) {
        el.addEventListener("input", () => {
          updateEventSelectedChannelPill();
          updateFeaturedEventPreview();
        });
        el.addEventListener("change", () => {
          updateEventSelectedChannelPill();
          updateFeaturedEventPreview();
        });
      }
    });
    $("event-fetch-channels-btn")?.addEventListener("click", () => {
      loadEventPickerChannels({ forceRefresh: false });
    });
    $("event-refresh-channels-btn")?.addEventListener("click", () => {
      loadEventPickerChannels({ forceRefresh: true });
    });
    $("event-channel-category-select")?.addEventListener("change", (e) => {
      loadEventPickerChannels({ categoryId: e.target.value, forceRefresh: false });
    });
    $("event-channel-search-input")?.addEventListener("input", () => {
      renderEventChannelPickerResults();
    });
    $("featured-event-image-file")?.addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      try {
        const res = await uploadAsset(file, "heroes");
        $("featured-event-image-url-input").value = res.url;
        updateFeaturedEventPreview();
        showToast("Event artwork uploaded!");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        e.target.value = "";
      }
    });
    $("clear-featured-event-btn")?.addEventListener("click", () => {
      $("featured-event-enabled-toggle").checked = false;
      $("featured-event-badge-input").value = "";
      $("featured-event-title-input").value = "";
      $("featured-event-subtitle-input").value = "";
      $("featured-event-channel-id-input").value = "";
      $("featured-event-channel-name-input").value = "";
      $("featured-event-image-url-input").value = "";
      $("featured-event-cta-input").value = "";
      updateEventSelectedChannelPill();
      updateFeaturedEventPreview();
      renderEventChannelPickerResults();
      showToast("Cleared Event Strip fields (click Save Event Strip to apply)");
    });
    $("save-featured-event-btn")?.addEventListener("click", saveFeaturedEventStrip);

    // Kids Profile Catalog listeners
    $("kids-enabled-toggle")?.addEventListener("change", (e) => {
      state.kidsProfile.enabled = e.target.checked;
      updateKidsStats();
    });
    $("kids-home-live-search")?.addEventListener("input", renderKidsHomeLivePackagePicker);
    $("kids-home-live-package-select")?.addEventListener("change", (e) => {
      state.kidsProfile.home_live_category_id = String(e.target.value || "").trim();
      renderKidsHomeLivePackagePicker();
    });
    $("kids-home-live-manual-input")?.addEventListener("input", (e) => {
      state.kidsProfile.home_live_category_id = String(e.target.value || "").trim();
      renderKidsHomeLivePackagePicker();
    });
    $("kids-load-catalog-btn")?.addEventListener("click", loadKidsCategoriesFromServer);
    $("save-kids-profile-btn")?.addEventListener("click", saveKidsProfileConfig);
    $("kids-live-search")?.addEventListener("input", () =>
      renderKidsCategoryChecklist("live", "kids-live-list", "kids-live-search", "kids-live-manual-input", "kids-live-selected-pill")
    );
    $("kids-vod-search")?.addEventListener("input", () =>
      renderKidsCategoryChecklist("vod", "kids-vod-list", "kids-vod-search", "kids-vod-manual-input", "kids-vod-selected-pill")
    );
    $("kids-series-search")?.addEventListener("input", () =>
      renderKidsCategoryChecklist("series", "kids-series-list", "kids-series-search", "kids-series-manual-input", "kids-series-selected-pill")
    );
    $("kids-live-manual-input")?.addEventListener("input", (e) => {
      state.kidsProfile.live_category_ids = parseManualIdsCsv(e.target.value);
      if ($("kids-live-selected-pill")) $("kids-live-selected-pill").textContent = `${state.kidsProfile.live_category_ids.length} selected`;
      updateKidsStats();
    });
    $("kids-vod-manual-input")?.addEventListener("input", (e) => {
      state.kidsProfile.vod_category_ids = parseManualIdsCsv(e.target.value);
      if ($("kids-vod-selected-pill")) $("kids-vod-selected-pill").textContent = `${state.kidsProfile.vod_category_ids.length} selected`;
      updateKidsStats();
    });
    $("kids-series-manual-input")?.addEventListener("input", (e) => {
      state.kidsProfile.series_category_ids = parseManualIdsCsv(e.target.value);
      if ($("kids-series-selected-pill")) $("kids-series-selected-pill").textContent = `${state.kidsProfile.series_category_ids.length} selected`;
      updateKidsStats();
    });

    // Profile Avatars listeners
    $("avatar-add-btn")?.addEventListener("click", addProfileAvatar);
    $("avatar-replace-file-input")?.addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      const targetId = state.replacingAvatarId;
      e.target.value = "";
      state.replacingAvatarId = null;
      if (!file || !targetId) return;
      await replaceProfileAvatarImage(targetId, file);
    });

    // Config Backups & Clone Brand listeners
    $("create-backup-btn")?.addEventListener("click", createManualBackup);
    $("clone-brand-btn")?.addEventListener("click", openCloneBrandModal);
    $("close-clone-brand-modal")?.addEventListener("click", closeCloneBrandModal);
    $("clone-brand-modal")?.addEventListener("click", (e) => {
      if (e.target === $("clone-brand-modal")) closeCloneBrandModal();
    });
    $("clone-brand-form")?.addEventListener("submit", submitCloneBrand);

    $("reset-row-order-btn").addEventListener("click", () => {
      state.homeRowOrder = [...DEFAULT_HOME_ROW_ORDER];
      renderHomeRowOrderList();
      showToast("Reset row order to default (click Save Order to apply)");
    });
    $("save-row-order-btn").addEventListener("click", saveHomeRowOrder);
    $("save-home-toggles-btn").addEventListener("click", saveHomeDisplayToggles);

    // Card Editor Modal
    $("close-card-editor-btn").addEventListener("click", closeCardEditor);
    $("cancel-card-btn").addEventListener("click", closeCardEditor);
    $("card-cross-host-toggle")?.addEventListener("change", (e) => {
      const keyRow = $("card-cross-host-key-row");
      if (keyRow) keyRow.classList.toggle("hidden", !e.target.checked);
    });
    $("card-editor-modal").addEventListener("click", (e) => {
      if (e.target === $("card-editor-modal")) closeCardEditor();
    });
    $("card-surface-select").addEventListener("change", (e) => {
      const surface = e.target.value;
      syncEditorPageBadge(surface);
      if (surface === "home") {
        $("card-show-on-home-toggle").checked = true;
      } else {
        $("card-type-select").value = defaultContentTypeForSurface(surface);
      }
      state.fetchedCategories = [];
      renderFetchedCategories();
    });
    $("card-type-select").addEventListener("change", () => {
      state.fetchedCategories = [];
      renderFetchedCategories();
    });
    $("card-image-url-input").addEventListener("input", updateCardImagePreview);

    $("card-upload-file").addEventListener("change", async (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      if (state.cardLocalPreviewUrl) {
        URL.revokeObjectURL(state.cardLocalPreviewUrl);
      }
      state.cardLocalPreviewUrl = URL.createObjectURL(file);
      const previewImg = $("card-image-preview");
      previewImg.src = state.cardLocalPreviewUrl;
      previewImg.classList.remove("hidden");
      try {
        showToast("Uploading card image...");
        const url = await uploadToR2(file, "cards");
        $("card-image-url-input").value = url;
        updateCardImagePreview();
        showToast("Card image uploaded");
      } catch (err) {
        showToast(err.message, true);
      } finally {
        if (state.cardLocalPreviewUrl) {
          URL.revokeObjectURL(state.cardLocalPreviewUrl);
          state.cardLocalPreviewUrl = null;
        }
        e.target.value = "";
      }
    });

    $("fetch-categories-btn").addEventListener("click", fetchCategoriesViaProxy);
    $("category-search-input").addEventListener("input", renderFetchedCategories);
    $("select-visible-cats-btn").addEventListener("click", () => {
      const query = $("category-search-input").value.trim().toLowerCase();
      for (const c of state.fetchedCategories) {
        if (
          !query ||
          c.category_name.toLowerCase().includes(query) ||
          c.category_id.toLowerCase().includes(query)
        ) {
          if (!state.selectedCategoryIds.includes(c.category_id)) {
            state.selectedCategoryIds.push(c.category_id);
          }
        }
      }
      renderSelectedCategoryChips();
      renderFetchedCategories();
    });
    $("clear-cats-btn").addEventListener("click", () => {
      state.selectedCategoryIds = [];
      renderSelectedCategoryChips();
      renderFetchedCategories();
    });
    $("apply-manual-json-btn").addEventListener("click", applyManualJsonCategories);
    $("save-card-btn").addEventListener("click", saveCard);
    $("go-to-media-server-btn").addEventListener("click", () => {
      closeCardEditor();
      switchPage("catalog");
    });
    $("editor-open-item-order-btn").addEventListener("click", () => {
      const card = state.cards.find((c) => c.id === state.editingCardId);
      if (!card) return;
      closeCardEditor();
      openItemOrderModal(card);
    });

    // Media Server Connection Page
    $("save-catalog-conn-btn").addEventListener("click", saveCatalogConnection);
    $("test-catalog-conn-btn").addEventListener("click", testCatalogConnection);
    $("copy-sync-cmd-btn").addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText($("catalog-sync-cmd").textContent);
        showToast("Copied sync command to clipboard");
      } catch {
        showToast("Copy failed — select and copy the command manually", true);
      }
    });

    // Brand Card Item Arrangement & Bulk Move Modal
    $("close-item-order-btn").addEventListener("click", closeItemOrderModal);
    $("cancel-item-order-btn").addEventListener("click", closeItemOrderModal);
    $("item-order-modal").addEventListener("click", (e) => {
      if (e.target === $("item-order-modal")) closeItemOrderModal();
    });
    $("item-order-refresh-btn").addEventListener("click", () => loadItemOrderItems(true));
    $("item-order-search-input").addEventListener("input", (e) => {
      state.itemOrder.searchQuery = e.target.value;
      renderItemOrderList();
    });
    $("item-select-visible-btn").addEventListener("click", () => {
      const visible = getVisibleItemIndices();
      visible.forEach((idx) => {
        const it = state.itemOrder.items[idx];
        if (it) state.itemOrder.selectedIds.add(it.id);
      });
      renderItemOrderList();
    });
    $("item-clear-selection-btn").addEventListener("click", () => {
      state.itemOrder.selectedIds.clear();
      state.itemOrder.lastClickedIndex = null;
      renderItemOrderList();
    });
    $("bulk-move-top-btn").addEventListener("click", bulkMoveSelectedToTop);
    $("bulk-move-up5-btn").addEventListener("click", () => bulkMoveSelectedBy(-5));
    $("bulk-move-up-btn").addEventListener("click", () => bulkMoveSelectedBy(-1));
    $("bulk-move-down-btn").addEventListener("click", () => bulkMoveSelectedBy(1));
    $("bulk-move-down5-btn").addEventListener("click", () => bulkMoveSelectedBy(5));
    $("bulk-move-bottom-btn").addEventListener("click", bulkMoveSelectedToBottom);
    $("bulk-jump-btn").addEventListener("click", () => {
      bulkMoveSelectedToPosition($("bulk-jump-pos-input").value);
    });
    $("item-order-import-btn").addEventListener("click", importManualItemsJson);
    $("item-order-reset-btn").addEventListener("click", resetCardItemOrder);
    $("save-item-order-btn").addEventListener("click", saveCardItemOrder);

    // Arabic Commentary Studio Page & Modal
    $("commentary-studio-enabled-toggle").addEventListener("change", saveCommentaryStudioToggle);
    $("commentary-drift-ms-input").addEventListener("input", (e) => {
      $("commentary-drift-ms-value").textContent = `${e.target.value} ms`;
    });
    $("save-commentary-controller-btn").addEventListener("click", saveCommentaryStudioController);
    $("reset-commentary-controller-btn").addEventListener("click", resetCommentaryStudioControllerDefaults);
    $("add-commentary-channel-btn").addEventListener("click", () => openCommentaryModal(null));
    $("search-commentary-channels").addEventListener("input", (e) => {
      state.commentarySearch = e.target.value;
      renderCommentaryStudio();
    });
    $("commentary-bulk-replace-btn").addEventListener("click", applyBulkCommentaryPrefixReplace);
    $("close-commentary-modal-btn").addEventListener("click", closeCommentaryModal);
    $("cancel-commentary-modal-btn").addEventListener("click", closeCommentaryModal);
    $("commentary-editor-modal").addEventListener("click", (e) => {
      if (e.target === $("commentary-editor-modal")) closeCommentaryModal();
    });
    $("commentary-channel-form").addEventListener("submit", saveCommentaryChannel);
  }

  // ---------- Arabic Commentary Studio Manager ----------
  function detectCommonUrlPrefix(channels) {
    const urls = channels.map((c) => String(c.stream_url || "").trim()).filter(Boolean);
    if (urls.length === 0) return "";
    const prefixes = urls.map((u) => {
      const idx = u.lastIndexOf("/");
      return idx > 8 ? u.slice(0, idx + 1) : "";
    }).filter(Boolean);
    if (prefixes.length === 0) return "";
    const counts = new Map();
    for (const p of prefixes) {
      counts.set(p, (counts.get(p) || 0) + 1);
    }
    let best = "";
    let bestCount = 0;
    for (const [p, count] of counts.entries()) {
      if (count > bestCount) {
        best = p;
        bestCount = count;
      }
    }
    return best;
  }

  function renderCommentaryStudio() {
    const cs = state.commentaryStudio || {};
    const total = state.commentaryChannels.length;
    const enabledCount = state.commentaryChannels.filter((c) => c.enabled).length;

    $("nav-count-commentary").textContent = String(enabledCount);
    $("stat-commentary-total").textContent = String(total);
    $("stat-commentary-enabled").textContent = String(enabledCount);
    $("stat-commentary-status").textContent = cs.enabled ? "Enabled" : "Disabled";
    $("stat-commentary-status").className = cs.enabled
      ? "stat-value text-success"
      : "stat-value text-muted";
    $("stat-commentary-title").textContent = cs.title ? cs.title : "Default";

    $("commentary-studio-enabled-toggle").checked = Boolean(cs.enabled);
    $("commentary-studio-title-input").value = cs.title || "";
    $("commentary-studio-button-label-input").value = cs.button_label || "";
    $("commentary-studio-welcome-desc-input").value = cs.welcome_description || "";
    $("commentary-show-welcome-toggle").checked = cs.show_welcome_dialog !== false;
    $("commentary-auto-sync-toggle").checked = cs.auto_sync_enabled !== false;
    $("commentary-auto-prompt-toggle").checked = Boolean(cs.auto_prompt_foreign_channels);

    const stepSelect = $("commentary-step-ms-select");
    const stepVal = String(cs.default_delay_step_ms ?? 500);
    stepSelect.value = [...stepSelect.options].some((o) => o.value === stepVal) ? stepVal : "500";

    const resyncSelect = $("commentary-resync-min-select");
    const resyncVal = String(cs.periodic_resync_minutes ?? 5);
    resyncSelect.value = [...resyncSelect.options].some((o) => o.value === resyncVal) ? resyncVal : "5";

    const driftVal = Math.max(150, Math.min(1500, Number(cs.drift_threshold_ms ?? 400)));
    $("commentary-drift-ms-input").value = String(driftVal);
    $("commentary-drift-ms-value").textContent = `${driftVal} ms`;

    const commonPrefix = detectCommonUrlPrefix(state.commentaryChannels);
    const fromInput = $("commentary-from-prefix");
    if (fromInput && !fromInput.value.trim() && commonPrefix) {
      fromInput.value = commonPrefix;
    }

    const listEl = $("commentary-channels-list");
    listEl.innerHTML = "";

    const query = state.commentarySearch.trim().toLowerCase();
    const filtered = state.commentaryChannels.filter((ch) => {
      if (!query) return true;
      return (
        String(ch.name || "").toLowerCase().includes(query) ||
        String(ch.short_label || "").toLowerCase().includes(query) ||
        String(ch.stream_url || "").toLowerCase().includes(query)
      );
    });

    if (filtered.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-state";
      empty.textContent =
        total === 0
          ? "No commentary channels yet. Click '+ Add Channel' to add your first Arabic commentary stream URL."
          : "No commentary channels match your search.";
      listEl.appendChild(empty);
      return;
    }

    filtered.forEach((ch) => {
      const fullIdx = state.commentaryChannels.findIndex((item) => item.id === ch.id);
      const row = document.createElement("div");
      row.className = `commentary-row${ch.enabled ? "" : " is-disabled"}`;

      const main = document.createElement("div");
      main.className = "commentary-row-main";

      const pos = document.createElement("span");
      pos.className = "item-order-pos";
      pos.textContent = `#${fullIdx + 1}`;
      main.appendChild(pos);

      const info = document.createElement("div");
      info.className = "commentary-row-info";

      const titleLine = document.createElement("div");
      titleLine.className = "commentary-row-title-line";

      const nameEl = document.createElement("span");
      nameEl.className = "commentary-row-name";
      nameEl.textContent = ch.name;
      titleLine.appendChild(nameEl);

      if (ch.short_label) {
        const chip = document.createElement("span");
        chip.className = "badge badge-order";
        chip.textContent = ch.short_label;
        titleLine.appendChild(chip);
      }

      const statusBadge = document.createElement("span");
      statusBadge.className = ch.enabled ? "badge badge-success" : "badge badge-muted";
      statusBadge.textContent = ch.enabled ? "Active" : "Disabled";
      titleLine.appendChild(statusBadge);

      const urlEl = document.createElement("span");
      urlEl.className = "commentary-row-url";
      urlEl.textContent = ch.stream_url;

      info.appendChild(titleLine);
      info.appendChild(urlEl);
      main.appendChild(info);

      const actions = document.createElement("div");
      actions.className = "commentary-row-actions";

      const upBtn = document.createElement("button");
      upBtn.type = "button";
      upBtn.className = "btn btn-ghost small-btn";
      upBtn.textContent = "↑";
      upBtn.title = "Move Up";
      upBtn.disabled = fullIdx <= 0;
      upBtn.addEventListener("click", () => moveCommentaryChannel(fullIdx, -1));

      const downBtn = document.createElement("button");
      downBtn.type = "button";
      downBtn.className = "btn btn-ghost small-btn";
      downBtn.textContent = "↓";
      downBtn.title = "Move Down";
      downBtn.disabled = fullIdx < 0 || fullIdx >= state.commentaryChannels.length - 1;
      downBtn.addEventListener("click", () => moveCommentaryChannel(fullIdx, 1));

      const toggleBtn = document.createElement("button");
      toggleBtn.type = "button";
      toggleBtn.className = "btn btn-ghost small-btn";
      toggleBtn.textContent = ch.enabled ? "Disable" : "Enable";
      toggleBtn.addEventListener("click", () => toggleCommentaryChannelEnabled(ch));

      const editBtn = document.createElement("button");
      editBtn.type = "button";
      editBtn.className = "btn btn-secondary small-btn";
      editBtn.textContent = "Edit";
      editBtn.addEventListener("click", () => openCommentaryModal(ch));

      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn btn-danger small-btn";
      delBtn.textContent = "Delete";
      delBtn.addEventListener("click", () => deleteCommentaryChannel(ch));

      actions.append(upBtn, downBtn, toggleBtn, editBtn, delBtn);
      row.append(main, actions);
      listEl.appendChild(row);
    });
  }

  function openCommentaryModal(channel) {
    state.editingCommentaryId = channel ? channel.id : null;
    $("commentary-modal-title").textContent = channel
      ? "Edit Commentary Channel"
      : "Add Commentary Channel";
    $("commentary-name-input").value = channel ? channel.name : "";
    $("commentary-short-label-input").value = channel ? channel.short_label || "" : "";
    $("commentary-url-input").value = channel ? channel.stream_url : detectCommonUrlPrefix(state.commentaryChannels);
    $("commentary-enabled-input").checked = channel ? Boolean(channel.enabled) : true;
    $("commentary-editor-modal").classList.remove("hidden");
  }

  function closeCommentaryModal() {
    $("commentary-editor-modal").classList.add("hidden");
    state.editingCommentaryId = null;
  }

  async function saveCommentaryStudioToggle() {
    const enabled = $("commentary-studio-enabled-toggle").checked;
    try {
      const updated = await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({ commentary_studio: { enabled } }),
      });
      state.commentaryStudio = {
        ...state.commentaryStudio,
        ...(updated.commentary_studio || { enabled }),
      };
      renderCommentaryStudio();
      showToast(enabled ? "Commentary Studio enabled" : "Commentary Studio disabled");
    } catch (err) {
      $("commentary-studio-enabled-toggle").checked = Boolean(state.commentaryStudio.enabled);
      showToast(err.message, true);
    }
  }

  async function saveCommentaryStudioController() {
    const btn = $("save-commentary-controller-btn");
    btn.disabled = true;
    try {
      const payload = {
        enabled: $("commentary-studio-enabled-toggle").checked,
        title: $("commentary-studio-title-input").value.trim().slice(0, 80),
        button_label: $("commentary-studio-button-label-input").value.trim().slice(0, 24),
        welcome_description: $("commentary-studio-welcome-desc-input").value.trim().slice(0, 300),
        show_welcome_dialog: $("commentary-show-welcome-toggle").checked,
        auto_sync_enabled: $("commentary-auto-sync-toggle").checked,
        auto_prompt_foreign_channels: $("commentary-auto-prompt-toggle").checked,
        default_delay_step_ms: Number($("commentary-step-ms-select").value) || 500,
        periodic_resync_minutes: Number($("commentary-resync-min-select").value) || 0,
        drift_threshold_ms: Number($("commentary-drift-ms-input").value) || 400,
      };
      const updated = await apiFetch(`/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}`, {
        method: "PUT",
        body: JSON.stringify({ commentary_studio: payload }),
      });
      if (updated && updated.commentary_studio) {
        state.commentaryStudio = { ...updated.commentary_studio };
      } else {
        state.commentaryStudio = { ...state.commentaryStudio, ...payload };
      }
      renderCommentaryStudio();
      showToast("Studio controller & tuning saved!");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  function resetCommentaryStudioControllerDefaults() {
    $("commentary-studio-enabled-toggle").checked = true;
    $("commentary-studio-title-input").value = "";
    $("commentary-studio-button-label-input").value = "";
    $("commentary-studio-welcome-desc-input").value = "";
    $("commentary-show-welcome-toggle").checked = true;
    $("commentary-auto-sync-toggle").checked = true;
    $("commentary-auto-prompt-toggle").checked = false;
    $("commentary-step-ms-select").value = "500";
    $("commentary-resync-min-select").value = "5";
    $("commentary-drift-ms-input").value = "400";
    $("commentary-drift-ms-value").textContent = "400 ms";
    showToast("Defaults restored — click Save Studio Controller to publish");
  }

  async function saveCommentaryChannel(e) {
    e.preventDefault();
    const btn = $("save-commentary-channel-btn");
    btn.disabled = true;
    try {
      const payload = {
        name: $("commentary-name-input").value.trim(),
        short_label: $("commentary-short-label-input").value.trim(),
        stream_url: $("commentary-url-input").value.trim(),
        enabled: $("commentary-enabled-input").checked,
      };
      const isEdit = Boolean(state.editingCommentaryId);
      const endpoint = isEdit
        ? `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/commentary-channels/${encodeURIComponent(state.editingCommentaryId)}`
        : `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/commentary-channels`;
      await apiFetch(endpoint, {
        method: isEdit ? "PUT" : "POST",
        body: JSON.stringify(payload),
      });
      closeCommentaryModal();
      await loadBrandDetails(state.activeBrandId);
      showToast(isEdit ? "Updated commentary channel" : "Added commentary channel");
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function toggleCommentaryChannelEnabled(channel) {
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/commentary-channels/${encodeURIComponent(channel.id)}`,
        {
          method: "PUT",
          body: JSON.stringify({ enabled: !channel.enabled }),
        }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(channel.enabled ? `Disabled ${channel.name}` : `Enabled ${channel.name}`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function moveCommentaryChannel(index, delta) {
    const target = index + delta;
    if (target < 0 || target >= state.commentaryChannels.length) return;
    const next = [...state.commentaryChannels];
    const [moved] = next.splice(index, 1);
    next.splice(target, 0, moved);
    const orderedIds = next.map((c) => c.id);
    try {
      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/commentary-channels/reorder`,
        {
          method: "PUT",
          body: JSON.stringify({ ordered_ids: orderedIds }),
        }
      );
      state.commentaryChannels = Array.isArray(res.channels) ? res.channels : next;
      renderCommentaryStudio();
      showToast("Saved commentary channel order");
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function deleteCommentaryChannel(channel) {
    if (!window.confirm(`Delete commentary channel "${channel.name}"?`)) return;
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/commentary-channels/${encodeURIComponent(channel.id)}`,
        { method: "DELETE" }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(`Deleted ${channel.name}`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function applyBulkCommentaryPrefixReplace() {
    const fromPrefix = $("commentary-from-prefix").value.trim();
    const toPrefix = $("commentary-to-prefix").value.trim();
    if (!fromPrefix || !toPrefix) {
      showToast("Enter both Current Base Prefix and New Base Prefix", true);
      return;
    }
    const btn = $("commentary-bulk-replace-btn");
    btn.disabled = true;
    try {
      const res = await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/commentary-channels/bulk-replace-prefix`,
        {
          method: "POST",
          body: JSON.stringify({ from_prefix: fromPrefix, to_prefix: toPrefix }),
        }
      );
      $("commentary-from-prefix").value = toPrefix;
      $("commentary-to-prefix").value = "";
      await loadBrandDetails(state.activeBrandId);
      showToast(`Updated ${res.updated_count} commentary channel URL(s)`);
    } catch (err) {
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  // ---------- Profile Avatars Manager ----------
  async function compressAvatarImageFile(file) {
    if (!file || !file.type || !file.type.startsWith("image/") || file.type === "image/svg+xml" || file.type === "image/gif") {
      return file;
    }
    try {
      const bitmap = await createImageBitmap(file);
      const size = 384;
      const canvas = document.createElement("canvas");
      canvas.width = size;
      canvas.height = size;
      const ctx = canvas.getContext("2d");
      if (!ctx) return file;
      const minSide = Math.min(bitmap.width, bitmap.height);
      const sx = Math.floor((bitmap.width - minSide) / 2);
      const sy = Math.floor((bitmap.height - minSide) / 2);
      ctx.drawImage(bitmap, sx, sy, minSide, minSide, 0, 0, size, size);
      if (typeof bitmap.close === "function") bitmap.close();
      const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/webp", 0.86));
      if (!blob || blob.size === 0) return file;
      const baseName = String(file.name || "avatar").replace(/\.[^.]+$/, "");
      return new File([blob], `${baseName}.webp`, { type: "image/webp" });
    } catch {
      return file;
    }
  }

  function renderProfileAvatars() {
    const avatars = Array.isArray(state.profileAvatars) ? state.profileAvatars : [];
    if ($("nav-count-avatars")) $("nav-count-avatars").textContent = String(avatars.length);
    if ($("stat-avatars-total")) $("stat-avatars-total").textContent = String(avatars.length);

    const mainDef = avatars.find((a) => a.is_default_main);
    const kidsDef = avatars.find((a) => a.is_default_kids);
    if ($("stat-avatars-main-default")) {
      $("stat-avatars-main-default").textContent = mainDef ? mainDef.label || mainDef.avatar_key : "Not set";
    }
    if ($("stat-avatars-kids-default")) {
      $("stat-avatars-kids-default").textContent = kidsDef ? kidsDef.label || kidsDef.avatar_key : "Not set";
    }

    const grid = $("avatars-grid");
    const emptyEl = $("avatars-empty");
    if (!grid) return;
    grid.innerHTML = "";

    if (avatars.length === 0) {
      emptyEl?.classList.remove("hidden");
      return;
    }
    emptyEl?.classList.add("hidden");

    for (const av of avatars) {
      const card = document.createElement("div");
      card.className = "avatar-tile-card";
      if (av.is_default_main) card.classList.add("is-default-main");
      if (av.is_default_kids) card.classList.add("is-default-kids");

      const thumbWrap = document.createElement("div");
      thumbWrap.className = "avatar-thumb-wrap";
      const img = document.createElement("img");
      img.className = "avatar-thumb-img";
      img.src = av.image_url;
      img.alt = av.label || av.avatar_key;
      img.loading = "lazy";
      thumbWrap.appendChild(img);

      const badges = document.createElement("div");
      badges.className = "avatar-badges-overlay";
      if (av.is_default_main) {
        const b = document.createElement("span");
        b.className = "avatar-badge avatar-badge-main";
        b.textContent = "Default Main";
        badges.appendChild(b);
      }
      if (av.is_default_kids) {
        const b = document.createElement("span");
        b.className = "avatar-badge avatar-badge-kids-default";
        b.textContent = "Default Kids";
        badges.appendChild(b);
      } else if (av.is_kids) {
        const b = document.createElement("span");
        b.className = "avatar-badge avatar-badge-kids";
        b.textContent = "Kids";
        badges.appendChild(b);
      }
      thumbWrap.appendChild(badges);
      card.appendChild(thumbWrap);

      const meta = document.createElement("div");
      meta.className = "avatar-meta";
      const title = document.createElement("div");
      title.className = "avatar-title";
      title.textContent = av.label || av.avatar_key;
      const keyCode = document.createElement("div");
      keyCode.className = "avatar-key-code";
      keyCode.textContent = av.avatar_key;
      meta.appendChild(title);
      meta.appendChild(keyCode);
      card.appendChild(meta);

      const actions = document.createElement("div");
      actions.className = "avatar-actions-stack";

      const replaceBtn = document.createElement("button");
      replaceBtn.type = "button";
      replaceBtn.className = "btn btn-primary small-btn";
      replaceBtn.textContent = "↻ Replace Image";
      replaceBtn.addEventListener("click", () => {
        state.replacingAvatarId = av.id;
        $("avatar-replace-file-input")?.click();
      });
      actions.appendChild(replaceBtn);

      const defaultsRow = document.createElement("div");
      defaultsRow.className = "avatar-actions-row";

      if (!av.is_default_main) {
        const setMainBtn = document.createElement("button");
        setMainBtn.type = "button";
        setMainBtn.className = "btn btn-secondary small-btn";
        setMainBtn.textContent = "Set Main Default";
        setMainBtn.addEventListener("click", () =>
          updateProfileAvatarFlags(av, { is_default_main: true, is_kids: false })
        );
        defaultsRow.appendChild(setMainBtn);
      }

      if (!av.is_default_kids) {
        const setKidsBtn = document.createElement("button");
        setKidsBtn.type = "button";
        setKidsBtn.className = "btn btn-secondary small-btn";
        setKidsBtn.textContent = "Set Kids Default";
        setKidsBtn.addEventListener("click", () =>
          updateProfileAvatarFlags(av, { is_default_kids: true, is_kids: true })
        );
        defaultsRow.appendChild(setKidsBtn);
      }
      if (defaultsRow.childElementCount > 0) {
        actions.appendChild(defaultsRow);
      }

      const manageRow = document.createElement("div");
      manageRow.className = "avatar-actions-row";

      const renameBtn = document.createElement("button");
      renameBtn.type = "button";
      renameBtn.className = "btn btn-ghost small-btn";
      renameBtn.textContent = "Rename";
      renameBtn.addEventListener("click", () => {
        const nextLabel = window.prompt("Avatar name:", av.label || av.avatar_key);
        if (nextLabel && nextLabel.trim() && nextLabel.trim() !== av.label) {
          updateProfileAvatarFlags(av, { label: nextLabel.trim() });
        }
      });
      manageRow.appendChild(renameBtn);

      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn btn-ghost small-btn text-danger";
      delBtn.textContent = "Delete";
      delBtn.addEventListener("click", () => deleteProfileAvatar(av));
      manageRow.appendChild(delBtn);

      actions.appendChild(manageRow);
      card.appendChild(actions);
      grid.appendChild(card);
    }
  }

  async function addProfileAvatar() {
    const fileInput = $("avatar-new-file-input");
    const labelInput = $("avatar-new-label-input");
    const kidsToggle = $("avatar-new-kids-toggle");
    const statusEl = $("avatar-add-status");
    const btn = $("avatar-add-btn");
    const file = fileInput?.files?.[0];
    if (!file) {
      showToast("Choose an avatar image file first", true);
      return;
    }

    const label = (labelInput?.value || "").trim() || file.name.replace(/\.[^.]+$/, "");
    const isKids = Boolean(kidsToggle?.checked);
    btn.disabled = true;
    if (statusEl) statusEl.textContent = "Compressing & uploading to Cloudflare R2…";
    try {
      const compressed = await compressAvatarImageFile(file);
      const uploaded = await uploadAsset(compressed, "avatars");
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/avatars`,
        {
          method: "POST",
          body: JSON.stringify({
            label,
            image_url: uploaded.url,
            is_kids: isKids,
          }),
        }
      );
      if (labelInput) labelInput.value = "";
      if (fileInput) fileInput.value = "";
      if (kidsToggle) kidsToggle.checked = false;
      if (statusEl) {
        statusEl.textContent = `Uploaded "${label}" (${Math.round((uploaded.size || 0) / 1024)} KB)`;
      }
      await loadBrandDetails(state.activeBrandId);
      showToast(`Added profile avatar "${label}"`);
    } catch (err) {
      if (statusEl) statusEl.textContent = "";
      showToast(err.message, true);
    } finally {
      btn.disabled = false;
    }
  }

  async function replaceProfileAvatarImage(avatarId, file) {
    try {
      showToast("Compressing & uploading replacement avatar…");
      const compressed = await compressAvatarImageFile(file);
      const uploaded = await uploadAsset(compressed, "avatars");
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/avatars/${encodeURIComponent(avatarId)}`,
        {
          method: "PUT",
          body: JSON.stringify({ image_url: uploaded.url }),
        }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(`Avatar image replaced (${Math.round((uploaded.size || 0) / 1024)} KB)`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function updateProfileAvatarFlags(avatar, patch) {
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/avatars/${encodeURIComponent(avatar.id)}`,
        {
          method: "PUT",
          body: JSON.stringify(patch),
        }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(`Updated "${avatar.label || avatar.avatar_key}"`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  async function deleteProfileAvatar(avatar) {
    if (!window.confirm(`Delete profile avatar "${avatar.label || avatar.avatar_key}"?`)) return;
    try {
      await apiFetch(
        `/api/v1/admin/brands/${encodeURIComponent(state.activeBrandId)}/avatars/${encodeURIComponent(avatar.id)}`,
        { method: "DELETE" }
      );
      await loadBrandDetails(state.activeBrandId);
      showToast(`Deleted "${avatar.label || avatar.avatar_key}"`);
    } catch (err) {
      showToast(err.message, true);
    }
  }

  initEvents();

  if (state.token) {
    unlockDashboard().catch((err) => signOut(err.message));
  }
})();
