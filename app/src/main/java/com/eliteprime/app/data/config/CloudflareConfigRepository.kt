package com.eliteprime.app.data.config

import android.content.Context
import android.util.Log
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.BrandConfig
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
                commentaryStudio = parsed.commentaryStudio.sanitized(),
                ui = parsed.ui.sanitized(),
                hosts = cleanedHosts,
                brandCards = cleanedCards
            )
        }
    }

    private val activeBrandId: String = BuildConfig.BRAND_ID.trim().ifBlank { BrandConfig.DEFAULT_BRAND_ID }
    private val configBaseUrl: String = BuildConfig.CONFIG_BASE_URL.trim()
    private val cacheJsonKey = "brand_config_json_$activeBrandId"
    private val cacheTimestampKey = "brand_config_cached_at_ms_$activeBrandId"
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

    private val initialLoaded: Pair<BrandConfig, Boolean> = loadPersistedConfig()

    private val _brandConfig = MutableStateFlow(initialLoaded.first)
    val brandConfig: StateFlow<BrandConfig> = _brandConfig.asStateFlow()

    private val _themeConfig = MutableStateFlow(initialLoaded.first.theme)
    val themeConfig: StateFlow<BrandThemeConfig> = _themeConfig.asStateFlow()

    private val _brandCards = MutableStateFlow(initialLoaded.first.enabledBrandCards())
    val brandCards: StateFlow<List<BrandCardConfig>> = _brandCards.asStateFlow()

    private val _isLoadedFromRemote = MutableStateFlow(initialLoaded.second)
    val isLoadedFromRemote: StateFlow<Boolean> = _isLoadedFromRemote.asStateFlow()

    init {
        BrandConfig.currentAppName = initialLoaded.first.resolvedAppName()
    }

    @Volatile
    private var lastFetchedAtMs: Long = loadPersistedTimestamp()

    fun currentConfig(): BrandConfig = _brandConfig.value

    fun currentAppName(): String = _brandConfig.value.resolvedAppName()

    fun currentTheme(): BrandThemeConfig = _themeConfig.value

    fun currentBrandCards(contentType: String? = null): List<BrandCardConfig> =
        _brandConfig.value.enabledBrandCards(contentType)

    fun hasRemoteConfig(): Boolean = _isLoadedFromRemote.value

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
     * Fetches `/api/v1/config/{BRAND_ID}` if local cache is older than 6 hours or [forceRefresh] is true.
     * Falls back silently to the cached config or offline hardcoded defaults if the Worker is unreachable.
     */
    suspend fun refresh(
        forceRefresh: Boolean = false,
        ttlMs: Long = DEFAULT_CACHE_TTL_MS
    ): BrandConfig = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        if (!forceRefresh && isCacheFresh(lastFetchedAtMs, nowMs, ttlMs)) {
            return@withContext _brandConfig.value
        }

        refreshMutex.withLock {
            val lockedNow = System.currentTimeMillis()
            if (!forceRefresh && isCacheFresh(lastFetchedAtMs, lockedNow, ttlMs)) {
                return@withLock _brandConfig.value
            }

            val endpoint = buildConfigUrl(
                baseUrl = configBaseUrl,
                brandId = activeBrandId,
                fresh = forceRefresh,
                timestampMs = if (forceRefresh) lockedNow else 0L
            )
            if (endpoint == null) {
                Log.d(TAG, "CONFIG_BASE_URL not configured; using offline defaults for brand=$activeBrandId")
                return@withLock _brandConfig.value
            }

            try {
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
                        val parsed = parseBrandConfigJson(body, activeBrandId, json)
                        if (parsed != null) {
                            val fetchedAt = System.currentTimeMillis()
                            publishConfig(parsed, fetchedAt)
                            persistConfig(parsed, fetchedAt)
                            Log.i(
                                TAG,
                                "Loaded Cloudflare config for brand='${parsed.brandId}': hosts=${parsed.hosts.size}, cards=${parsed.brandCards.size}, rows=${parsed.ui.homeRowOrder}, maintenance=${parsed.maintenance.enabled}, latestV=${parsed.update.latestVersionCode}"
                            )
                        } else {
                            Log.w(TAG, "Cloudflare config JSON invalid for brand=$activeBrandId; keeping cached/default config")
                        }
                    } else {
                        Log.w(TAG, "Cloudflare config HTTP ${response.code} for $endpoint; keeping cached/default config")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Cloudflare config fetch failed (${e.message}); keeping cached/default config")
            }

            _brandConfig.value
        }
    }

    private fun publishConfig(config: BrandConfig, fetchedAtMs: Long) {
        lastFetchedAtMs = fetchedAtMs
        BrandConfig.currentAppName = config.resolvedAppName()
        _brandConfig.value = config
        _themeConfig.value = config.theme
        _brandCards.value = config.enabledBrandCards()
        _isLoadedFromRemote.value = true
    }

    private fun loadPersistedConfig(): Pair<BrandConfig, Boolean> {
        val raw = runCatching { prefs.getString(cacheJsonKey, null) }.getOrNull()
        if (!raw.isNullOrBlank()) {
            val parsed = parseBrandConfigJson(raw, activeBrandId, json)
            if (parsed != null) {
                return parsed to true
            }
        }
        return BrandConfig.defaultFor(activeBrandId) to false
    }

    private fun loadPersistedTimestamp(): Long =
        runCatching { prefs.getLong(cacheTimestampKey, 0L) }.getOrDefault(0L)

    private fun persistConfig(config: BrandConfig, cachedAtMs: Long) {
        runCatching {
            val encoded = persistJson.encodeToString(config)
            prefs.edit()
                .putString(cacheJsonKey, encoded)
                .putLong(cacheTimestampKey, cachedAtMs)
                .apply()
        }.onFailure { e ->
            Log.w(TAG, "Failed to persist Cloudflare config cache: ${e.message}")
        }
    }
}
