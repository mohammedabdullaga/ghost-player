package com.eliteprime.app.data.config

import android.content.Context
import android.util.Log
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.BrandProfileAvatar
import com.eliteprime.app.domain.model.BrandThemeConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Proxy
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-tenant Cloudflare Worker config client & state holder.
 *
 * - Fetches `GET {CONFIG_BASE_URL}/api/v1/config/{BRAND_ID}` off the main thread.
 * - Caches the last valid config in local SharedPreferences with a 6-hour TTL so Cloudflare D1
 *   remains comfortably inside free-tier read limits while still supporting immediate `forceRefresh`.
 * - Uses a direct [Proxy.NO_PROXY] OkHttpClient so config loading never deadlocks on SOCKS5 settings.
 * - Exposes reactive [brandConfig], [themeConfig], and [brandCards] StateFlows for Phase 2 UI.
 */
@Singleton
class CloudflareConfigRepository @Inject constructor(
    private val okHttpClient: dagger.Lazy<OkHttpClient>,
    @param:ApplicationContext private val context: Context,
    private val json: Json
) {
    companion object {
        private const val TAG = "CloudflareConfigRepo"
        private const val PREFS_NAME = "meem_cloudflare_brand_config_v2"
        private const val FETCH_TIMEOUT_SECONDS = 8L

        /** 6-hour local TTL to keep D1 reads well within Cloudflare free-tier limits. */
        const val DEFAULT_CACHE_TTL_MS = 6L * 60L * 60L * 1000L

        /** Short foreground-resume TTL so Cloudflare panel edits appear quickly without spamming D1. */
        const val FOREGROUND_REFRESH_TTL_MS = 60L * 1000L

        internal fun buildConfigUrl(
            baseUrl: String,
            brandId: String,
            fresh: Boolean = false,
            timestampMs: Long = 0L
        ): String? {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val cleanBrand = brandId.trim()
            if (cleanBase.isBlank() || cleanBrand.isBlank()) return null
            if (!cleanBase.startsWith("https://", ignoreCase = true) &&
                !cleanBase.startsWith("http://", ignoreCase = true)
            ) {
                return null
            }
            val baseEndpoint = "$cleanBase/api/v1/config/$cleanBrand"
            return if (fresh) {
                if (timestampMs > 0L) "$baseEndpoint?fresh=1&_ts=$timestampMs"
                else "$baseEndpoint?fresh=1"
            } else {
                baseEndpoint
            }
        }

        internal fun isCacheFresh(
            cachedAtMs: Long,
            nowMs: Long,
            ttlMs: Long = DEFAULT_CACHE_TTL_MS
        ): Boolean {
            if (cachedAtMs <= 0L || ttlMs <= 0L) return false
            val age = nowMs - cachedAtMs
            return age in 0L until ttlMs
        }

        internal fun parseBrandConfigJson(
            rawJson: String,
            fallbackBrandId: String = BrandConfig.DEFAULT_BRAND_ID,
            jsonParser: Json = Json {
                ignoreUnknownKeys = true
                isLenient = true
                coerceInputValues = true
            }
        ): BrandConfig? {
            if (rawJson.isBlank()) return null
            val parsed = runCatching { jsonParser.decodeFromString<BrandConfig>(rawJson) }.getOrNull()
                ?: return null
            val fallback = BrandConfig.defaultFor(fallbackBrandId)
            val cleanedHosts = parsed.resolvedHosts().ifEmpty { fallback.hosts }
            val cleanedCards = parsed.brandCards
                .filter { it.title.isNotBlank() }
                .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
            val cleanedAvatars = parsed.profileAvatars
                .filter { it.enabled && it.normalizedKey().isNotBlank() && it.resolvedImageUrl() != null }
                .sortedWith(compareBy<BrandProfileAvatar> { it.sortOrder }.thenBy { it.id })
            return parsed.copy(
                brandId = parsed.brandId.trim().ifBlank { fallback.brandId },
                appName = parsed.appName.trim().ifBlank { fallback.appName },
                tmdbApiKey = parsed.resolvedTmdbApiKey().orEmpty(),
                liveStreamFormat = parsed.resolvedLiveStreamFormat().wireValue,
                proxyHosts = parsed.resolvedProxyHosts(),
                announcementBanner = parsed.announcementBanner.trim(),
                support = parsed.support.sanitized(),
                theme = parsed.theme.sanitized(fallback.theme),
                intro = parsed.intro.sanitized(),
                heroBanner = parsed.heroBanner.sanitized(),
                featuredEvent = parsed.featuredEvent.sanitized(),
                kidsProfile = parsed.kidsProfile.sanitized(),
                commentaryStudio = parsed.commentaryStudio.sanitized(),
                ui = parsed.ui.sanitized(),
                hosts = cleanedHosts,
                linkedBrandIds = parsed.linkedBrandIds
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() && !it.equals(parsed.brandId.trim(), ignoreCase = true) }
                    .distinct(),
                partnerBrands = parsed.resolvedPartnerBrands(),
                brandCards = cleanedCards,
                profileAvatars = cleanedAvatars
            )
        }
    }

    private val activeBrandId: String = BuildConfig.BRAND_ID.trim().lowercase().ifBlank { BrandConfig.DEFAULT_BRAND_ID }
    private val configBaseUrl: String = BuildConfig.CONFIG_BASE_URL.trim()
    private val activeCatalogBrandPrefKey = "active_catalog_brand_id_$activeBrandId"
    private val persistJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val directHttpClient: OkHttpClient by lazy {
        okHttpClient.get().newBuilder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(FETCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refreshMutex = Mutex()

    private fun cacheJsonKeyFor(brandId: String): String =
        "brand_config_json_${brandId.trim().lowercase()}"

    private fun cacheTimestampKeyFor(brandId: String): String =
        "brand_config_cached_at_ms_${brandId.trim().lowercase()}"

    private val initialAppLoaded: Pair<BrandConfig, Boolean> = loadPersistedConfigFor(activeBrandId)

    @Volatile
    private var appBrandConfig: BrandConfig = initialAppLoaded.first

    @Volatile
    private var activeCatalogBrandId: String = loadPersistedCatalogBrandId()

    @Volatile
    private var partnerBrandConfig: BrandConfig? =
        if (activeCatalogBrandId != activeBrandId) {
            loadPersistedConfigFor(activeCatalogBrandId).takeIf { it.second }?.first
        } else {
            null
        }

    private val initialEffective: BrandConfig = computeEffectiveConfig()

    private val _brandConfig = MutableStateFlow(initialEffective)
    val brandConfig: StateFlow<BrandConfig> = _brandConfig.asStateFlow()

    private val _themeConfig = MutableStateFlow(initialEffective.theme)
    val themeConfig: StateFlow<BrandThemeConfig> = _themeConfig.asStateFlow()

    private val _brandCards = MutableStateFlow(initialEffective.enabledBrandCards())
    val brandCards: StateFlow<List<BrandCardConfig>> = _brandCards.asStateFlow()

    private val _isLoadedFromRemote = MutableStateFlow(initialAppLoaded.second)
    val isLoadedFromRemote: StateFlow<Boolean> = _isLoadedFromRemote.asStateFlow()

    init {
        BrandConfig.currentAppName = initialEffective.resolvedAppName()
    }

    @Volatile
    private var lastFetchedAtMs: Long = loadPersistedTimestampFor(activeBrandId)

    @Volatile
    private var lastPartnerFetchedAtMs: Long =
        if (activeCatalogBrandId != activeBrandId) loadPersistedTimestampFor(activeCatalogBrandId) else 0L

    fun getAppBrandId(): String = activeBrandId

    fun getActiveCatalogBrandId(): String = activeCatalogBrandId

    /** Returns the unmerged config for the installed APK brand (contains own hosts + linked partner_brands). */
    fun currentAppConfig(): BrandConfig = appBrandConfig

    fun currentConfig(): BrandConfig = _brandConfig.value

    fun currentAppName(): String = _brandConfig.value.resolvedAppName()

    fun currentTheme(): BrandThemeConfig = _themeConfig.value

    fun currentBrandCards(contentType: String? = null): List<BrandCardConfig> =
        _brandConfig.value.enabledBrandCards(contentType)

    fun hasRemoteConfig(): Boolean = _isLoadedFromRemote.value

    /**
     * Switches the active IPTV catalog/package brand (e.g., when an Arena subscriber logs into
     * the MeeM TV app). App identity (name, theme, logo, hero, support, updates) always stays
     * on [activeBrandId], while hosts, Kids packages, Featured Event, and cross-host Brand Card
     * category mappings come from [catalogBrandId].
     */
    suspend fun setActiveCatalogBrandId(
        catalogBrandId: String?,
        forceRefresh: Boolean = true
    ): BrandConfig = withContext(Dispatchers.IO) {
        val normalized = catalogBrandId?.trim()?.lowercase()?.ifBlank { activeBrandId } ?: activeBrandId
        refreshMutex.withLock {
            activeCatalogBrandId = normalized
            persistCatalogBrandId(normalized)

            if (normalized == activeBrandId) {
                partnerBrandConfig = null
                lastPartnerFetchedAtMs = 0L
                val effective = computeEffectiveConfig()
                publishEffectiveConfig(effective, markLoaded = _isLoadedFromRemote.value)
                return@withLock effective
            }

            // Load persisted partner cache immediately if available
            val cachedPartner = loadPersistedConfigFor(normalized)
            if (cachedPartner.second) {
                partnerBrandConfig = cachedPartner.first
                lastPartnerFetchedAtMs = loadPersistedTimestampFor(normalized)
                publishEffectiveConfig(computeEffectiveConfig(), markLoaded = _isLoadedFromRemote.value)
            }

            val nowMs = System.currentTimeMillis()
            val needsPartnerFetch = forceRefresh ||
                partnerBrandConfig == null ||
                !isCacheFresh(lastPartnerFetchedAtMs, nowMs, FOREGROUND_REFRESH_TTL_MS)

            if (needsPartnerFetch) {
                val fetchedPartner = fetchSingleBrandFromWorker(
                    targetBrandId = normalized,
                    forceRefresh = forceRefresh,
                    nowMs = nowMs
                )
                if (fetchedPartner != null) {
                    val fetchedAt = System.currentTimeMillis()
                    partnerBrandConfig = fetchedPartner
                    lastPartnerFetchedAtMs = fetchedAt
                    persistConfigFor(normalized, fetchedPartner, fetchedAt)
                    Log.i(
                        TAG,
                        "Loaded partner catalog config for '$normalized' inside app '$activeBrandId': hosts=${fetchedPartner.hosts.size}, cards=${fetchedPartner.brandCards.size}"
                    )
                }
            }

            val merged = computeEffectiveConfig()
            publishEffectiveConfig(merged, markLoaded = _isLoadedFromRemote.value)
            merged
        }
    }

    /**
     * Synchronously resets the active catalog brand back to the installed app's own brand.
     * Call on logout so the app immediately reverts to its native hosts and Brand Cards.
     */
    fun resetCatalogBrandToAppDefault() {
        activeCatalogBrandId = activeBrandId
        partnerBrandConfig = null
        lastPartnerFetchedAtMs = 0L
        persistCatalogBrandId(activeBrandId)
        publishEffectiveConfig(computeEffectiveConfig(), markLoaded = _isLoadedFromRemote.value)
    }

    /**
     * Non-blocking fire-and-forget refresh suitable for cold start (`Application.onCreate`)
     * and foreground resume.
     */
    fun triggerBackgroundRefresh(
        forceRefresh: Boolean = false,
        ttlMs: Long = DEFAULT_CACHE_TTL_MS,
        onUpdated: ((BrandConfig) -> Unit)? = null
    ) {
        repoScope.launch {
            val updated = refresh(forceRefresh = forceRefresh, ttlMs = ttlMs)
            onUpdated?.invoke(updated)
        }
    }

    /**
     * Fetches `/api/v1/config/{BRAND_ID}` (plus the active partner catalog brand when logged into
     * a partner host) if local cache is older than [ttlMs] or [forceRefresh] is true.
     * Falls back silently to cached config or offline hardcoded defaults if unreachable.
     */
    suspend fun refresh(
        forceRefresh: Boolean = false,
        ttlMs: Long = DEFAULT_CACHE_TTL_MS
    ): BrandConfig = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val partnerBrand = activeCatalogBrandId.takeIf { it != activeBrandId }
        val appFresh = !forceRefresh && isCacheFresh(lastFetchedAtMs, nowMs, ttlMs)
        val partnerFresh = partnerBrand == null || (
            !forceRefresh && partnerBrandConfig != null && isCacheFresh(lastPartnerFetchedAtMs, nowMs, ttlMs)
        )
        if (appFresh && partnerFresh) {
            return@withContext _brandConfig.value
        }

        refreshMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            val lockedPartnerBrand = activeCatalogBrandId.takeIf { it != activeBrandId }
            val needApp = forceRefresh || !isCacheFresh(lastFetchedAtMs, lockedNow, ttlMs)
            val needPartner = lockedPartnerBrand != null && (
                forceRefresh || partnerBrandConfig == null || !isCacheFresh(lastPartnerFetchedAtMs, lockedNow, ttlMs)
            )

            if (!needApp && !needPartner) {
                return@withLock _brandConfig.value
            }

            if (configBaseUrl.isBlank()) {
                Log.d(TAG, "CONFIG_BASE_URL not configured; using offline defaults for brand=$activeBrandId")
                return@withLock _brandConfig.value
            }

            var updatedAny = false

            if (needApp) {
                val parsedApp = fetchSingleBrandFromWorker(
                    targetBrandId = activeBrandId,
                    forceRefresh = forceRefresh,
                    nowMs = lockedNow
                )
                if (parsedApp != null) {
                    val fetchedAt = System.currentTimeMillis()
                    appBrandConfig = parsedApp
                    lastFetchedAtMs = fetchedAt
                    persistConfigFor(activeBrandId, parsedApp, fetchedAt)
                    updatedAny = true
                    Log.i(
                        TAG,
                        "Loaded Cloudflare config for brand='${parsedApp.brandId}': hosts=${parsedApp.hosts.size}, partners=${parsedApp.partnerBrands.size}, cards=${parsedApp.brandCards.size}"
                    )
                }
            }

            if (needPartner && lockedPartnerBrand != null) {
                val parsedPartner = fetchSingleBrandFromWorker(
                    targetBrandId = lockedPartnerBrand,
                    forceRefresh = forceRefresh,
                    nowMs = lockedNow
                )
                if (parsedPartner != null) {
                    val fetchedAt = System.currentTimeMillis()
                    partnerBrandConfig = parsedPartner
                    lastPartnerFetchedAtMs = fetchedAt
                    persistConfigFor(lockedPartnerBrand, parsedPartner, fetchedAt)
                    updatedAny = true
                    Log.i(
                        TAG,
                        "Refreshed partner catalog config '$lockedPartnerBrand' for app '$activeBrandId': hosts=${parsedPartner.hosts.size}, cards=${parsedPartner.brandCards.size}"
                    )
                }
            }

            if (updatedAny) {
                publishEffectiveConfig(computeEffectiveConfig(), markLoaded = true)
            }

            _brandConfig.value
        }
    }

    private fun fetchSingleBrandFromWorker(
        targetBrandId: String,
        forceRefresh: Boolean,
        nowMs: Long
    ): BrandConfig? {
        val endpoint = buildConfigUrl(
            baseUrl = configBaseUrl,
            brandId = targetBrandId,
            fresh = forceRefresh,
            timestampMs = if (forceRefresh) nowMs else 0L
        ) ?: return null

        return try {
            val requestBuilder = Request.Builder()
                .url(endpoint)
                .get()
                .header("Accept", "application/json")
            if (forceRefresh) {
                requestBuilder
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("Cache-Control", "no-cache")
            }
            val request = requestBuilder.build()

            directHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val parsed = parseBrandConfigJson(body, targetBrandId, json)
                    if (parsed == null) {
                        Log.w(TAG, "Cloudflare config JSON invalid for brand=$targetBrandId")
                    }
                    parsed
                } else {
                    Log.w(TAG, "Cloudflare config HTTP ${response.code} for $endpoint")
                    null
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Cloudflare config fetch failed for brand=$targetBrandId (${e.message})")
            null
        }
    }

    private fun computeEffectiveConfig(): BrandConfig {
        val partner = partnerBrandConfig
        return if (activeCatalogBrandId != activeBrandId && partner != null) {
            BrandConfig.mergeWithPartnerCatalog(appBrandConfig, partner)
        } else {
            appBrandConfig.copy(activeCatalogBrandId = activeBrandId)
        }
    }

    private fun publishEffectiveConfig(config: BrandConfig, markLoaded: Boolean) {
        BrandConfig.currentAppName = config.resolvedAppName()
        _brandConfig.value = config
        _themeConfig.value = config.theme
        _brandCards.value = config.enabledBrandCards()
        if (markLoaded) {
            _isLoadedFromRemote.value = true
        }
    }

    private fun loadPersistedCatalogBrandId(): String {
        val saved = runCatching { prefs.getString(activeCatalogBrandPrefKey, null) }
            .getOrNull()
            ?.trim()
            ?.lowercase()
        return saved?.takeIf { it.isNotBlank() } ?: activeBrandId
    }

    private fun persistCatalogBrandId(brandId: String) {
        runCatching {
            val editor = prefs.edit()
            if (brandId == activeBrandId) {
                editor.remove(activeCatalogBrandPrefKey)
            } else {
                editor.putString(activeCatalogBrandPrefKey, brandId)
            }
            editor.apply()
        }.onFailure { e ->
            Log.w(TAG, "Failed to persist active catalog brand id: ${e.message}")
        }
    }

    private fun loadPersistedConfigFor(brandId: String): Pair<BrandConfig, Boolean> {
        val raw = runCatching { prefs.getString(cacheJsonKeyFor(brandId), null) }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val parsed = parseBrandConfigJson(raw, brandId, json)
            if (parsed != null) {
                return parsed to true
            }
        }
        return BrandConfig.defaultFor(brandId) to false
    }

    private fun loadPersistedTimestampFor(brandId: String): Long =
        runCatching { prefs.getLong(cacheTimestampKeyFor(brandId), 0L) }.getOrDefault(0L)

    private fun persistConfigFor(brandId: String, config: BrandConfig, cachedAtMs: Long) {
        runCatching {
            val encoded = persistJson.encodeToString(config)
            prefs.edit()
                .putString(cacheJsonKeyFor(brandId), encoded)
                .putLong(cacheTimestampKeyFor(brandId), cachedAtMs)
                .apply()
        }.onFailure { e ->
            Log.w(TAG, "Failed to persist Cloudflare config cache for $brandId: ${e.message}")
        }
    }
}
