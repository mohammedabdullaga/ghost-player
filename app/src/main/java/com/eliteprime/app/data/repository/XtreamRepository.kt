package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.radar.SportsChannelMatcher
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.XtreamApi
import com.eliteprime.app.data.remote.XtreamSeasonResponse
import com.eliteprime.app.data.remote.XtreamStreamParser
import com.eliteprime.app.data.remote.XtreamUrlFactory
import com.eliteprime.app.domain.model.LiveStreamFormatMode
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import io.objectbox.BoxStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.perf.FirebasePerformance
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class XtreamRepository @Inject constructor(
    private val xtreamApi: XtreamApi,
    private val boxStore: BoxStore,
    private val okHttpClient: OkHttpClient,
    private val configRepository: ConfigRepository,
    private val parser: XtreamStreamParser,
    private val tmdbApi: TmdbApiService,
    private val preferenceRepository: PreferenceRepository,
    private val sportsChannelMatcher: SportsChannelMatcher,
    private val sportsRadarRepository: SportsRadarRepository,
    private val trendingMediaRepository: TrendingMediaRepository,
    private val userCloudSyncRepository: UserCloudSyncRepository
) {
    private val TAG = "XtreamRepository"
    private val livePruneMutex = Mutex()
    private val accountBox = boxStore.boxFor(XtreamAccount::class.java)
    private val categoryBox = boxStore.boxFor(Category::class.java)
    private val liveBox = boxStore.boxFor(LiveStream::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val epgBox = boxStore.boxFor(EPGProgram::class.java)
    private val checkedArtworkMovieIds = ConcurrentHashMap.newKeySet<Long>()
    private val checkedArtworkSeriesIds = ConcurrentHashMap.newKeySet<Long>()
    private val urlProbeCache = UrlProbeCache()

    private suspend fun resolveTmdbApiKey(): String? {
        return configRepository.ensureTmdbApiKey()
    }

    private fun buildCleanTmdbQuery(rawTitle: String): Pair<String, Int?> {
        val (cleaned, year) = TheIntroDbRepository.cleanTitleForTmdbSearch(rawTitle)
        val stripped = cleanStreamName(cleaned).ifBlank { cleaned }
        return stripped to year
    }

    suspend fun login(user: String, pass: String): Boolean = withContext(Dispatchers.IO) {
        // ALWAYS fetch fresh config for login to ensure latest own + linked partner hosts
        Log.d(TAG, "Forcing fresh config fetch for login...")
        configRepository.fetchConfig(forceRefresh = true)

        val loginHosts = configRepository.getLoginHosts()
        Log.d(TAG, "Attempting login across ${loginHosts.size} hosts (own + linked partner brands)")

        for (candidate in loginHosts) {
            try {
                val baseUrl = if (candidate.url.endsWith("/")) candidate.url else "${candidate.url}/"
                val fullUrl = "${baseUrl}player_api.php"
                Log.d(TAG, "Authenticating against: $fullUrl (brand=${candidate.brandId})")

                val response = xtreamApi.authenticate(fullUrl, user, pass)
                Log.d(TAG, "Response status: ${response.userInfo?.status} (brand=${candidate.brandId})")

                if (response.userInfo?.status == "Active") {
                    val previousAccount = runCatching {
                        accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
                    }.getOrNull()
                    val isAccountSwitch = previousAccount != null && (
                        !previousAccount.serverUrl.trimEnd('/').equals(baseUrl.trimEnd('/'), ignoreCase = true) ||
                            previousAccount.username != user ||
                            !previousAccount.catalogBrandId.equals(candidate.brandId, ignoreCase = true)
                    )
                    if (isAccountSwitch) {
                        Log.i(TAG, "Account/server/brand changed during login; clearing stale catalog rows")
                        clearCatalogForAccountSwitch()
                    }
                    boxStore.runInTx {
                        accountBox.removeAll()
                        accountBox.put(XtreamAccount(
                            name = configRepository.currentAppName(),
                            serverUrl = baseUrl,
                            username = user,
                            password = pass,
                            isActive = true,
                            expiryDate = response.userInfo.exp_date?.toLongOrNull()?.let { it * 1000 },
                            maxConnections = response.userInfo.max_connections?.toIntOrNull() ?: 0,
                            status = response.userInfo.status,
                            catalogBrandId = candidate.brandId
                        ))
                    }
                    // Activate the matched host's catalog/package config while keeping installed app identity/theme
                    configRepository.activateCatalogBrand(
                        catalogBrandId = candidate.brandId,
                        forceRefresh = true
                    )
                    return@withContext true
                } else if (response.userInfo?.status != null) {
                    Log.w(TAG, "Account status not active: ${response.userInfo.status}")
                    FirebaseCrashlytics.getInstance().log("Login: Account status is ${response.userInfo.status} for host ${candidate.url}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Login failed for host ${candidate.url} (brand=${candidate.brandId}): ${e.message}")
                FirebaseCrashlytics.getInstance().setCustomKey("last_failed_host", candidate.url)
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
        false
    }

    suspend fun getAccount(): XtreamAccount? {
        val account = runCatching {
            accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
        }.getOrNull() ?: return null

        // Ensure config is loaded; resolveWorkingAccount() handles failover.
        val activeHosts = configRepository.getActiveHosts()
        if (activeHosts.isEmpty()) {
            Log.d(TAG, "No session hosts available, forcing fresh config fetch...")
            configRepository.fetchConfig()
        }

        val resolvedCatalogBrand = account.catalogBrandId.trim().lowercase().ifBlank {
            configRepository.resolveCatalogBrandIdForHost(account.serverUrl)
        }
        if (account.catalogBrandId.isBlank() && resolvedCatalogBrand.isNotBlank()) {
            account.catalogBrandId = resolvedCatalogBrand
            runCatching { accountBox.put(account) }
        }
        if (resolvedCatalogBrand.isNotBlank() &&
            !resolvedCatalogBrand.equals(configRepository.currentCatalogBrandId(), ignoreCase = true)
        ) {
            configRepository.activateCatalogBrand(
                catalogBrandId = resolvedCatalogBrand,
                forceRefresh = false
            )
        }

        return account
    }

    private suspend fun getActiveAccountOrRefresh(): XtreamAccount? = getAccount()

    /**
     * Tries the stored account first. If the primary host fails, iterates through
     * all active hosts from remote config to find a working one, and updates
     * the stored account's serverUrl on success.
     */
    private suspend fun resolveWorkingAccount(): XtreamAccount? {
        val account = getAccount() ?: return null
        val activeHosts = configRepository.getActiveHosts()
            .map { if (it.url.endsWith("/")) it.url else "${it.url}/" }

        // If the saved serverUrl is still in active config AND working, use it
        if (activeHosts.contains(account.serverUrl) && isUrlWorking("${account.serverUrl}player_api.php", useCache = false)) {
            return account
        }

        Log.w(TAG, "Saved host ${account.serverUrl} is not in active config or is unreachable. Attempting failover across ${activeHosts.size} hosts...")
        for (baseUrl in activeHosts) {
            if (baseUrl == account.serverUrl) continue // already tried above

            val probeUrl = "${baseUrl}player_api.php?username=${account.username}&password=${account.password}&action=get_live_categories"
            if (isUrlWorking(probeUrl, useCache = false)) {
                Log.i(TAG, "Failover successful! Switching from ${account.serverUrl} to $baseUrl")
                account.serverUrl = baseUrl
                accountBox.put(account)
                return account
            }
        }

        Log.e(TAG, "All hosts exhausted. No working server found.")
        return account
    }

    /**
     * Non-blocking startup host check:
     * 1. Ensures active host config is loaded (reusing session cache when fresh).
     * 2. Only updates `account.serverUrl` and triggers a background VOD refresh if the host
     *    ACTUALLY changed to a different URL (never re-downloads 100k+ items when the host is unchanged!).
     */
    suspend fun enforceLatestConfigHostAndSync(): Boolean = withContext(Dispatchers.IO) {
        try {
            Log.i(TAG, "[StartupGate] Checking active host config...")
            configRepository.fetchConfig()

            val account = getAccount() ?: return@withContext false
            val activeHosts = configRepository.getActiveHosts()
                .map { if (it.url.endsWith("/")) it.url else "${it.url}/" }

            if (activeHosts.isEmpty()) {
                Log.w(TAG, "[StartupGate] No active hosts returned by config repository")
                return@withContext false
            }

            val currentHost = if (account.serverUrl.endsWith("/")) account.serverUrl else "${account.serverUrl}/"
            val primaryHost = activeHosts.first()

            // Fast-path: if there is only one active host and account already points to it,
            // nothing changed — skip redundant HEAD probes and 33s full VOD re-downloads on boot!
            if (activeHosts.size == 1 && currentHost.equals(primaryHost, ignoreCase = true)) {
                Log.i(TAG, "[StartupGate] Host already matches active primary ($currentHost)")
                return@withContext false
            }

            suspend fun probeHost(hostUrl: String): Boolean {
                if (hostUrl.isBlank()) return false
                val probeUrl = "${hostUrl}player_api.php?username=${account.username}&password=${account.password}&action=get_live_categories"
                return isUrlWorking(probeUrl, useCache = false)
            }

            val isCurrentWorking = currentHost.isNotBlank() &&
                activeHosts.any { it.equals(currentHost, ignoreCase = true) } &&
                probeHost(currentHost)

            val hostChanged = !currentHost.equals(primaryHost, ignoreCase = true) || !isCurrentWorking

            if (hostChanged) {
                Log.i(TAG, "[StartupGate] Host update required. Current=$currentHost, PrimaryConfig=$primaryHost")

                val workingHost = activeHosts.firstOrNull { hostUrl ->
                    probeHost(hostUrl)
                } ?: primaryHost

                if (!currentHost.equals(workingHost, ignoreCase = true)) {
                    Log.i(TAG, "[StartupGate] Updating account.serverUrl from ${account.serverUrl} to $workingHost")
                    account.serverUrl = workingHost
                    accountBox.put(account)

                    Log.i(TAG, "[StartupGate] Host switched. Triggering background VOD sync...")
                    runCatching {
                        syncVodOnly()
                    }.onFailure { e ->
                        Log.e(TAG, "[StartupGate] Playlist sync after host switch failed: ${e.message}")
                        FirebaseCrashlytics.getInstance().recordException(e)
                    }
                    return@withContext true
                }
            } else {
                Log.i(TAG, "[StartupGate] Host is up-to-date and operational ($currentHost)")
            }
            return@withContext false
        } catch (e: Exception) {
            Log.e(TAG, "[StartupGate] Strict host enforcement failed: ${e.message}", e)
            FirebaseCrashlytics.getInstance().recordException(e)
            return@withContext false
        }
    }

    /**
     * Returns ALL possible playback URLs for a stream across every active host
     * in the remote config, with the current account's host listed first.
     * The caller should iterate through these on playback failure.
     */
    /** Returns all active host URLs from remote config (not suspend, cached). */
    fun getActiveHostUrls(): List<String> {
        return configRepository.getActiveHosts().map { h ->
            if (h.url.endsWith("/")) h.url else "${h.url}/"
        }
    }

    /**
     * Resolves the effective Live TV stream format:
     * user override from Settings if explicitly set (HLS, M3U8, MPEG_TS),
     * otherwise the Cloudflare Control Panel brand default (defaults to HLS).
     */
    fun resolveEffectiveLiveStreamFormat(): LiveStreamFormatMode {
        val userPref = LiveStreamFormatMode.fromPreference(preferenceRepository.liveStreamFormatMode.value)
        return if (userPref == LiveStreamFormatMode.AUTO) {
            configRepository.getDefaultLiveStreamFormat()
        } else {
            userPref
        }
    }

    /**
     * Builds the ordered primary URL, [com.eliteprime.app.domain.model.StreamType], format mode,
     * and cross-host + cross-format fallbacks for a Live TV channel.
     */
    suspend fun buildLivePlaybackPlan(streamId: Long): XtreamUrlFactory.LivePlaybackPlan? {
        val account = getAccount() ?: return null
        val effectiveFormat = resolveEffectiveLiveStreamFormat()
        return XtreamUrlFactory.buildLivePlaybackPlan(
            serverUrl = account.serverUrl,
            username = account.username,
            password = account.password,
            streamId = streamId,
            formatMode = effectiveFormat,
            alternateHostUrls = getActiveHostUrls()
        )
    }

    suspend fun getPlaybackUrlCandidates(
        kind: String,
        streamId: Long,
        extension: String? = null
    ): List<String> {
        if (kind == "live" && extension.isNullOrBlank()) {
            val plan = buildLivePlaybackPlan(streamId) ?: return emptyList()
            val urls = listOf(plan.primaryUrl) + plan.fallbackUrls
            Log.i(TAG, "Live playback candidates (${plan.formatMode.wireValue}) for live/$streamId: ${urls.size} URLs")
            return urls
        }
        val account = getAccount() ?: return emptyList()
        val allHosts = configRepository.getActiveHosts()
        val urls = mutableListOf<String>()

        // Current host first
        urls.add(
            XtreamUrlFactory.buildPlaybackUrl(account.serverUrl, account.username, account.password, kind, streamId, extension)
        )

        // Then all other active hosts
        for (host in allHosts) {
            val baseUrl = if (host.url.endsWith("/")) host.url else "${host.url}/"
            if (baseUrl == account.serverUrl) continue
            urls.add(
                XtreamUrlFactory.buildPlaybackUrl(baseUrl, account.username, account.password, kind, streamId, extension)
            )
        }

        Log.i(TAG, "Playback URL candidates for $kind/$streamId: ${urls.size} URLs from ${allHosts.size} other hosts. Account host=${account.serverUrl}. Hosts=${allHosts.map { it.url }}")
        return urls
    }

    private suspend fun isUrlWorking(url: String?, useCache: Boolean = true): Boolean {
        val trimmed = url?.trim()
        if (trimmed.isNullOrBlank()) return false
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return false
        }
        if (trimmed.contains("image.tmdb.org", ignoreCase = true)) {
            return true
        }
        return if (useCache) {
            urlProbeCache.getOrProbe(trimmed) { executeUrlProbe(trimmed) }
        } else {
            executeUrlProbe(trimmed)
        }
    }

    private suspend fun executeUrlProbe(trimmed: String): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                // Fast lightweight HEAD probe first to avoid downloading full poster bytes
                val headReq = Request.Builder()
                    .url(trimmed)
                    .head()
                    .header("User-Agent", "ElitPrime")
                    .header("Accept", "image/*,*/*;q=0.8")
                    .build()
                val headResp = okHttpClient.newCall(headReq).execute()
                val headCode = headResp.code
                val headContentType = headResp.header("Content-Type").orEmpty()
                val headLength = headResp.header("Content-Length")?.toLongOrNull() ?: -1L
                headResp.close()

                if (headCode in 200..399) {
                    val isHtmlError = headContentType.startsWith("text/html", ignoreCase = true)
                    val isEmptyBody = headLength == 0L
                    return@withContext !isHtmlError && !isEmptyBody
                }

                // Many IPTV proxies reject HEAD with 403/405/500/501/502 while GET succeeds — fall back to a lightweight GET
                if (headCode == 403 || headCode == 405 || headCode == 500 || headCode == 501 || headCode == 502) {
                    val getReq = Request.Builder()
                        .url(trimmed)
                        .get()
                        .header("User-Agent", "ElitPrime")
                        .header("Accept", "image/*,application/json,*/*;q=0.8")
                        .header("Range", "bytes=0-0")
                        .build()
                    val getResp = okHttpClient.newCall(getReq).execute()
                    val getCode = getResp.code
                    val getContentType = getResp.header("Content-Type").orEmpty()
                    getResp.close()
                    return@withContext (getCode in 200..399) && !getContentType.startsWith("text/html", ignoreCase = true)
                }

                false
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "isUrlWorking probe $trimmed -> EXCEPTION: ${e.message}")
                false
            }
        }
    }

    suspend fun syncCategories() = withContext(Dispatchers.IO) {
        val account = resolveWorkingAccount() ?: return@withContext
        val fullUrl = "${account.serverUrl}player_api.php"
        val trace = FirebasePerformance.getInstance().newTrace("sync_categories")
        trace.start()
        try {
            coroutineScope {
                val liveCatsDeferred = async { xtreamApi.getCategories(fullUrl, account.username, account.password, "get_live_categories") }
                val movieCatsDeferred = async { xtreamApi.getCategories(fullUrl, account.username, account.password, "get_vod_categories") }
                val seriesCatsDeferred = async { xtreamApi.getCategories(fullUrl, account.username, account.password, "get_series_categories") }

                val liveCats = liveCatsDeferred.await()
                val movieCats = movieCatsDeferred.await()
                val seriesCats = seriesCatsDeferred.await()

                boxStore.runInTx {
                    val existingAll = categoryBox.all
                    val existingByKey = existingAll.associateBy { "${it.type.lowercase()}_${it.categoryId}" }
                    val maxOrderByType = existingAll.groupBy { it.type.lowercase() }
                        .mapValues { (_, list) -> list.maxOfOrNull { it.order } ?: -1 }

                    fun mapPreservingPrefs(
                        remoteList: List<com.eliteprime.app.data.remote.XtreamCategoryResponse>,
                        type: String
                    ): List<Category> {
                        val baseNewOrder = (maxOrderByType[type] ?: -1) + 1
                        var newCounter = 0
                        return remoteList.map { remote ->
                            val prev = existingByKey["${type}_${remote.categoryId}"]
                            val resolvedOrder = prev?.order ?: (baseNewOrder + newCounter++)
                            Category(
                                categoryId = remote.categoryId,
                                categoryName = remote.categoryName,
                                parentId = remote.parentId,
                                type = type,
                                isPinned = prev?.isPinned ?: false,
                                isHidden = prev?.isHidden ?: false,
                                isLocked = prev?.isLocked ?: false,
                                order = resolvedOrder
                            )
                        }
                    }

                    categoryBox.removeAll()
                    categoryBox.put(mapPreservingPrefs(liveCats, "live"))
                    categoryBox.put(mapPreservingPrefs(movieCats, "movie"))
                    categoryBox.put(mapPreservingPrefs(seriesCats, "series"))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncCategories failed: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        } finally {
            trace.stop()
        }
    }

    suspend fun syncAllStreams(
        onLiveProgress: (Int) -> Unit,
        onMovieProgress: (Int) -> Unit,
        onSeriesProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val syncTrace = FirebasePerformance.getInstance().newTrace("full_catalog_sync")
        syncTrace.start()
        userCloudSyncRepository.setCatalogSyncInProgress(true)
        try {
            val account = resolveWorkingAccount() ?: return@withContext
            
            Log.i(TAG, "Starting full catalog sync. Initial counts: Live=${liveBox.count()}, Movie=${movieBox.count()}, Series=${seriesBox.count()}")
            
            // Proactively clear stale proxy connections before starting a massive sync
            okHttpClient.connectionPool.evictAll()
            
            val liveSynced = syncStreamType(account, "get_live_streams") { inputStream -> 
                parser.parseLiveStreams(inputStream, null, onLiveProgress) 
            }
            if (liveSynced) {
                preferenceRepository.setLiveCatalogPrunedV1(true)
                sportsChannelMatcher.invalidateCache()
                sportsRadarRepository.clearMatchedChannelGroupsMemoryCache()
            }
            Log.i(TAG, "Live streams sync complete. New Live count: ${liveBox.count()}")
            
            syncStreamType(account, "get_vod_streams") { inputStream -> 
                parser.parseMovies(inputStream, null, onMovieProgress) 
            }
            Log.i(TAG, "VOD sync complete. New Movie count: ${movieBox.count()}")
            
            syncStreamType(account, "get_series") { inputStream -> 
                parser.parseSeries(inputStream, null, onSeriesProgress) 
            }
            Log.i(TAG, "Series sync complete. New Series count: ${seriesBox.count()}")

            // Cleanup: Remove orphaned data for channels that no longer exist
            cleanupOrphanedData()
            trendingMediaRepository.invalidateMemoryCache()
            userCloudSyncRepository.setCatalogSyncInProgress(false)
            runCatching { userCloudSyncRepository.syncNow() }
            Log.i(TAG, "Catalog sync finished. Final Live count: ${liveBox.count()}")
        } finally {
            userCloudSyncRepository.setCatalogSyncInProgress(false)
            syncTrace.stop()
        }
    }

    /**
     * Clears cached provider catalog entities when logging out or switching accounts/servers
     * so stale numeric stream_ids from a previous provider cannot linger in ObjectBox.
     */
    fun clearCatalogForAccountSwitch() {
        runCatching {
            boxStore.runInTx {
                categoryBox.removeAll()
                liveBox.removeAll()
                movieBox.removeAll()
                seriesBox.removeAll()
                epgBox.removeAll()
                boxStore.boxFor(Season::class.java).removeAll()
                boxStore.boxFor(Episode::class.java).removeAll()
                boxStore.boxFor(PlaybackHistory::class.java).removeAll()
            }
        }.onFailure { Log.e(TAG, "Failed clearing catalog on account switch: ${it.message}") }
        preferenceRepository.setLiveCatalogPrunedV1(false)
        sportsChannelMatcher.invalidateCache()
        sportsRadarRepository.clearInMemoryCaches()
        trendingMediaRepository.invalidateMemoryCache(clearPersistedSnapshot = true)
        checkedArtworkMovieIds.clear()
        checkedArtworkSeriesIds.clear()
        urlProbeCache.clear()
        userCloudSyncRepository.onAccountClearedOrSwitched()
    }

    fun logout() {
        runCatching { accountBox.removeAll() }
        clearCatalogForAccountSwitch()
        configRepository.resetCatalogBrandToAppDefault()
    }

    /**
     * Fast live-only sync + stale-ID pruning (does not touch VOD/Series).
     */
    suspend fun syncLiveStreamsOnly(onProgress: (Int) -> Unit = {}): Boolean = withContext(Dispatchers.IO) {
        val account = resolveWorkingAccount() ?: return@withContext false
        userCloudSyncRepository.setCatalogSyncInProgress(true)
        val synced = try {
            syncStreamType(account, "get_live_streams") { inputStream ->
                parser.parseLiveStreams(inputStream, null, onProgress)
            }
        } finally {
            userCloudSyncRepository.setCatalogSyncInProgress(false)
        }
        if (synced) {
            preferenceRepository.setLiveCatalogPrunedV1(true)
            sportsChannelMatcher.invalidateCache()
            sportsRadarRepository.clearMatchedChannelGroupsMemoryCache()
            runCatching { userCloudSyncRepository.syncNow() }
            Log.i(TAG, "Live-only sync + prune complete. Active live count: ${liveBox.count()}")
        }
        synced
    }

    fun isLiveCatalogPruned(): Boolean = preferenceRepository.isLiveCatalogPrunedV1()

    /**
     * One-time migration for existing installs that accumulated stale/deleted LiveStream rows
     * before parser pruning was added. Coalesced via [livePruneMutex] so concurrent callers
     * share a single fast live-list refresh.
     */
    suspend fun ensureLiveCatalogPrunedOnce(): Boolean {
        if (preferenceRepository.isLiveCatalogPrunedV1()) return false
        return livePruneMutex.withLock {
            if (preferenceRepository.isLiveCatalogPrunedV1()) return@withLock false
            val account = getAccount() ?: return@withLock false
            if (account.username.isBlank() || account.serverUrl.isBlank()) return@withLock false
            Log.i(TAG, "Running one-time live catalog prune for existing install...")
            syncCategories()
            syncLiveStreamsOnly()
        }
    }

    /**
     * Lightweight VOD-only sync — movies + series, no Live channels.
     * Designed for silent background refresh on TV devices.
     */
    suspend fun syncVodOnly(
        onMovieProgress: (Int) -> Unit = {},
        onSeriesProgress: (Int) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        val syncTrace = FirebasePerformance.getInstance().newTrace("vod_silent_sync")
        syncTrace.start()
        userCloudSyncRepository.setCatalogSyncInProgress(true)
        try {
            val account = resolveWorkingAccount() ?: return@withContext

            Log.i(TAG, "Starting silent VOD sync. Current counts: Movie=${movieBox.count()}, Series=${seriesBox.count()}")

            // Evict stale connections before sync
            okHttpClient.connectionPool.evictAll()

            // Only sync Movies + Series (skip Live channels for speed)
            syncStreamType(account, "get_vod_streams") { inputStream ->
                parser.parseMovies(inputStream, null, onMovieProgress)
            }
            Log.i(TAG, "Silent VOD sync: movies done. New count: ${movieBox.count()}")

            syncStreamType(account, "get_series") { inputStream ->
                parser.parseSeries(inputStream, null, onSeriesProgress)
            }
            Log.i(TAG, "Silent VOD sync: series done. New count: ${seriesBox.count()}")

            // Lightweight cleanup — only series-related orphans (skip EPG since we skip Live)
            cleanupVodOrphans()
            trendingMediaRepository.invalidateMemoryCache()
            userCloudSyncRepository.setCatalogSyncInProgress(false)
            runCatching { userCloudSyncRepository.syncNow() }
            Log.i(TAG, "Silent VOD sync completed")
        } finally {
            userCloudSyncRepository.setCatalogSyncInProgress(false)
            syncTrace.stop()
        }
    }

    /** Lightweight cleanup for VOD-only orphaned data (seasons/episodes with no matching series). */
    private fun cleanupVodOrphans() {
        try {
            val seriesIds = seriesBox.query().build().use { it.property(Series_.id).findLongs().toSet() }
            boxStore.runInTx {
                val episodeBox = boxStore.boxFor(Episode::class.java)
                val seasonBox = boxStore.boxFor(Season::class.java)
                val pageSize = 500L

                var epOffset = 0L
                while (true) {
                    val batch = episodeBox.query().build().use { q -> q.find(epOffset, pageSize) }
                    if (batch.isEmpty()) break
                    val toRemove = batch.filter { it.seriesId !in seriesIds }
                    if (toRemove.isNotEmpty()) {
                        episodeBox.remove(toRemove)
                        epOffset += (batch.size - toRemove.size)
                    } else {
                        epOffset += batch.size
                    }
                }

                var seasonOffset = 0L
                while (true) {
                    val batch = seasonBox.query().build().use { q -> q.find(seasonOffset, pageSize) }
                    if (batch.isEmpty()) break
                    val toRemove = batch.filter { it.seriesId !in seriesIds }
                    if (toRemove.isNotEmpty()) {
                        seasonBox.remove(toRemove)
                        seasonOffset += (batch.size - toRemove.size)
                    } else {
                        seasonOffset += batch.size
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "VOD cleanup failed: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    private fun cleanupOrphanedData() {
        try {
            // Optimized Cleanup: Only fetch IDs
            val liveIds = liveBox.query().build().use { it.property(LiveStream_.id).findLongs().toSet() }
            val seriesIds = seriesBox.query().build().use { it.property(Series_.id).findLongs().toSet() }
            
            boxStore.runInTx {
                val episodeBox = boxStore.boxFor(Episode::class.java)
                val seasonBox = boxStore.boxFor(Season::class.java)
                val pageSize = 500L
                
                // Chunked removal to avoid high heap memory spikes on low-RAM TV devices
                var epOffset = 0L
                while (true) {
                    val batch = episodeBox.query().build().use { q -> q.find(epOffset, pageSize) }
                    if (batch.isEmpty()) break
                    val toRemove = batch.filter { it.seriesId !in seriesIds }
                    if (toRemove.isNotEmpty()) {
                        episodeBox.remove(toRemove)
                        epOffset += (batch.size - toRemove.size)
                    } else {
                        epOffset += batch.size
                    }
                }

                var seasonOffset = 0L
                while (true) {
                    val batch = seasonBox.query().build().use { q -> q.find(seasonOffset, pageSize) }
                    if (batch.isEmpty()) break
                    val toRemove = batch.filter { it.seriesId !in seriesIds }
                    if (toRemove.isNotEmpty()) {
                        seasonBox.remove(toRemove)
                        seasonOffset += (batch.size - toRemove.size)
                    } else {
                        seasonOffset += batch.size
                    }
                }
                
                if (!epgBox.isEmpty) {
                    var epgOffset = 0L
                    while (true) {
                        val batch = epgBox.query().build().use { q -> q.find(epgOffset, pageSize) }
                        if (batch.isEmpty()) break
                        val toRemove = batch.filter { it.channelId !in liveIds }
                        if (toRemove.isNotEmpty()) {
                            epgBox.remove(toRemove)
                            epgOffset += (batch.size - toRemove.size)
                        } else {
                            epgOffset += batch.size
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Cleanup orphaned data failed: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    private suspend fun syncStreamType(account: XtreamAccount, action: String, parseAction: suspend (InputStream) -> Unit): Boolean {
        // Build an ordered list of host URLs: current account host first, then all other active hosts.
        val accountBase = account.serverUrl.trimEnd('/') + "/"
        val allHosts = configRepository.getActiveHosts()
            .map { h -> if (h.url.endsWith("/")) h.url else "${h.url}/" }
            .distinct()
        val orderedHosts = buildList {
            add(accountBase)
            addAll(allHosts.filter { it != accountBase })
        }

        var lastError: Exception? = null
        for (host in orderedHosts) {
            val url = "${host}player_api.php?username=${account.username}&password=${account.password}&action=$action"
            val request = Request.Builder()
                .url(url)
                .cacheControl(CacheControl.Builder().noCache().noStore().build())
                .build()

            var attempts = 0
            val maxAttempts = 2
            var succeeded = false
            while (attempts < maxAttempts) {
                try {
                    val parsedOk = withContext(Dispatchers.IO) {
                        okHttpClient.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) {
                                Log.w(TAG, "syncStreamType ($action) returned HTTP ${response.code} from $host")
                                return@use false
                            }
                            val contentLength = response.header("Content-Length")
                            Log.i(TAG, "Syncing $action from $host: Content-Length=$contentLength")
                            val stream = response.body?.byteStream() ?: return@use false
                            parseAction(stream)
                            true
                        }
                    }
                    if (parsedOk) {
                        succeeded = true
                        break
                    }
                    attempts++
                    if (attempts < maxAttempts) delay(1000L * attempts)
                } catch (e: Exception) {
                    lastError = e
                    attempts++
                    Log.w(TAG, "syncStreamType ($action) attempt $attempts on $host failed: ${e.message}")
                    if (attempts < maxAttempts) delay(1000L * attempts)
                }
            }
            if (succeeded) {
                // Update account host to the working one so subsequent syncs start here.
                if (account.serverUrl != host) {
                    Log.i(TAG, "syncStreamType: updating account host from ${account.serverUrl} to $host")
                    account.serverUrl = host
                    accountBox.put(account)
                }
                return true
            }
            Log.w(TAG, "syncStreamType ($action) host $host exhausted. Trying next host...")
        }

        Log.e(TAG, "syncStreamType ($action) failed on all ${orderedHosts.size} hosts")
        lastError?.let { FirebaseCrashlytics.getInstance().recordException(it) }
        return false
    }

    suspend fun fetchEpgForChannel(channel: LiveStream) = withContext(Dispatchers.IO) {
        // EPG fetching disabled as per user request
        return@withContext

        val account = resolveWorkingAccount() ?: return@withContext
        val fullUrl = "${account.serverUrl}player_api.php"
        try {
            // 1. First, cleanup OLD EPG data for ALL channels to keep DB size small
            // We remove anything that stopped more than 2 hours ago
            val cleanupThreshold = System.currentTimeMillis() - (2 * 60 * 60 * 1000L)
            boxStore.runInTx {
                epgBox.query()
                    .less(EPGProgram_.stopTimestamp, cleanupThreshold)
                    .build()
                    .remove()
            }

            // 2. Fetch fresh EPG for this specific channel
            val response = xtreamApi.getShortEpg(fullUrl, account.username, account.password, streamId = channel.id)
            response.listings?.let { listings ->
                val epgPrograms = listings.map {
                    EPGProgram(
                        title = it.title ?: "",
                        description = it.description,
                        startTimestamp = it.startTimestamp * 1000,
                        stopTimestamp = it.stopTimestamp * 1000,
                        channelId = channel.id
                    )
                }
                val epgBox = boxStore.boxFor(EPGProgram::class.java)
                boxStore.runInTx {
                    epgBox.query().equal(EPGProgram_.channelId, channel.id).build().use { it.remove() }
                    epgBox.put(epgPrograms)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    /**
     * Fetches the full EPG / Catch-Up table (`get_simple_data_table`) for a channel
     * and decodes base64-encoded titles/descriptions just like the original StreamVault logic.
     */
    suspend fun fetchCatchUpProgramsForChannel(channel: LiveStream): List<com.eliteprime.app.data.model.CatchUpProgram> = withContext(Dispatchers.IO) {
        val account = resolveWorkingAccount() ?: return@withContext emptyList()
        val fullUrl = "${account.serverUrl}player_api.php"
        val nowMs = System.currentTimeMillis()
        val archiveDays = channel.tvArchiveDuration.takeIf { it > 0 } ?: 7
        val windowStartMs = nowMs - (archiveDays.toLong() * 86_400_000L)

        try {
            val response = runCatching {
                xtreamApi.getFullEpg(fullUrl, account.username, account.password, streamId = channel.id)
            }.getOrNull() ?: runCatching {
                xtreamApi.getShortEpg(fullUrl, account.username, account.password, streamId = channel.id)
            }.getOrNull()

            val listings = response?.listings.orEmpty()
            listings.mapNotNull { item ->
                val startMs = if (item.startTimestamp > 0L) item.startTimestamp * 1000L else parseEpgTextTimestamp(item.start)
                val endMs = if (item.stopTimestamp > 0L) item.stopTimestamp * 1000L else parseEpgTextTimestamp(item.end)
                if (startMs <= 0L || endMs <= startMs) return@mapNotNull null

                val hasArchiveFlag = item.hasArchive == 1 || (channel.tvArchive == 1 && endMs <= nowMs && startMs >= windowStartMs)
                val isNow = nowMs in startMs until endMs || item.nowPlaying == 1
                // Keep archived past programs and current program within the archive window
                if (startMs < windowStartMs || startMs > nowMs) return@mapNotNull null

                val decodedTitle = decodeXtreamBase64Text(item.title.orEmpty()).ifBlank { "Program" }
                val decodedDesc = decodeXtreamBase64Text(item.description.orEmpty())

                com.eliteprime.app.data.model.CatchUpProgram(
                    id = item.id?.takeIf { it.isNotBlank() } ?: "${channel.id}_$startMs",
                    channelId = channel.id,
                    title = decodedTitle,
                    description = decodedDesc,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    hasArchive = hasArchiveFlag,
                    isNowPlaying = isNow,
                    rawServerStart = item.start
                )
            }.sortedByDescending { it.startTimeMs }
        } catch (e: Exception) {
            Log.e(TAG, "fetchCatchUpProgramsForChannel failed for ${channel.name}: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
            emptyList()
        }
    }

    /**
     * Builds all Catch-Up playback candidate URLs across active hosts for the given stream and time range.
     */
    suspend fun getCatchUpUrlCandidates(
        streamId: Long,
        startEpochSec: Long,
        endEpochSec: Long,
        rawServerStart: String? = null
    ): List<String> = withContext(Dispatchers.IO) {
        val account = getAccount() ?: return@withContext emptyList()
        val accountBase = account.serverUrl.trimEnd('/') + "/"
        val allHosts = getActiveHostUrls().distinct()
        val orderedHosts = buildList {
            add(accountBase)
            addAll(allHosts.filter { it != accountBase })
        }

        orderedHosts.flatMap { hostUrl ->
            XtreamUrlFactory.buildCatchUpUrls(
                serverUrl = hostUrl,
                username = account.username,
                password = account.password,
                streamId = streamId,
                startEpochSec = startEpochSec,
                endEpochSec = endEpochSec,
                rawServerStart = rawServerStart
            )
        }.distinct()
    }

    private fun decodeXtreamBase64Text(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        return try {
            val decodedBytes = android.util.Base64.decode(trimmed, android.util.Base64.DEFAULT)
            val decoded = String(decodedBytes, Charsets.UTF_8).trim()
            if (decoded.isNotBlank() && decoded.none { it.isISOControl() && !it.isWhitespace() }) {
                decoded
            } else {
                trimmed
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun parseEpgTextTimestamp(raw: String?): Long {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return 0L
        trimmed.toLongOrNull()?.takeIf { it > 0L }?.let { return it * 1000L }
        val formats = listOf("yyyy-MM-dd HH:mm:ss", "yyyy/MM/dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss")
        for (pattern in formats) {
            runCatching {
                val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.ROOT).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                sdf.parse(trimmed)?.time
            }.getOrNull()?.let { if (it > 0L) return it }
        }
        return 0L
    }

    suspend fun fetchSeriesDetails(series: Series) = withContext(Dispatchers.IO) {
        val account = resolveWorkingAccount() ?: return@withContext
        val fullUrl = "${account.serverUrl}player_api.php"
        val trace = FirebasePerformance.getInstance().newTrace("fetch_series_details")
        trace.start()
        try {
            val response = xtreamApi.getSeriesInfo(fullUrl, account.username, account.password, seriesId = series.id)
            
            val seasonBox = boxStore.boxFor(Season::class.java)
            val episodeBox = boxStore.boxFor(Episode::class.java)

            // Update Series Metadata
            response.info?.let { info ->
                series.plot = info.plot ?: info.description
                series.cast = info.cast
                series.director = info.director
                series.genre = info.genre
                series.releaseDate = info.releaseDate
                val providerTmdbId = (info.tmdbId ?: info.tmdb)?.trim()?.toLongOrNull() ?: 0L
                if (providerTmdbId > 0L) {
                    series.tmdbId = providerTmdbId
                }
                
                // --- SMART Poster Enrichment logic ---
                val providerIcon = info.cover?.takeIf { it.isNotBlank() }
                    ?: info.movieImage?.takeIf { it.isNotBlank() }
                    ?: series.cover?.takeIf { it.isNotBlank() }
                if (!isUrlWorking(providerIcon)) {
                    try {
                        val apiKey = resolveTmdbApiKey()
                        val (cleanQuery, year) = buildCleanTmdbQuery(series.name)
                        val result = if (!apiKey.isNullOrBlank() && cleanQuery.length >= 2) {
                            tmdbApi.searchTv(apiKey, cleanQuery, firstAirDateYear = year).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                                ?: tmdbApi.searchTv(apiKey, cleanQuery, firstAirDateYear = null).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                        } else null
                        result?.let {
                            if (series.tmdbId == 0L && it.id > 0) {
                                series.tmdbId = it.id.toLong()
                            }
                            it.poster_path?.let { path -> series.cover = "https://image.tmdb.org/t/p/w500$path" }
                            it.backdrop_path?.let { path -> series.backdropUrl = "https://image.tmdb.org/t/p/w1280$path" }
                            if (series.plot.isNullOrBlank() && !it.overview.isNullOrBlank()) {
                                series.plot = it.overview
                            }
                            if (series.rating <= 0.0 && it.vote_average > 0.0) {
                                series.rating = it.vote_average
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "TMDB search failed for series ${series.name}: ${e.message}")
                    }
                } else if (series.cover.isNullOrBlank() || series.cover != providerIcon) {
                    series.cover = providerIcon
                }

                info.rating?.toDoubleOrNull()?.let { if (it > 0) series.rating = it }
                val providerBackdrop = info.backdropPath?.firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: info.movieImage?.takeIf { it.isNotBlank() }
                    ?: info.cover?.takeIf { it.isNotBlank() }
                if (!providerBackdrop.isNullOrBlank() && series.backdropUrl.isNullOrBlank()) {
                    series.backdropUrl = providerBackdrop
                }
                
                // Re-read existing series from ObjectBox to preserve user flags (e.g. isFavorite)
                seriesBox.get(series.id)?.let { existing ->
                    series.isFavorite = existing.isFavorite
                    series.lastWatchedAt = existing.lastWatchedAt
                    if (series.tmdbId == 0L && existing.tmdbId > 0L) {
                        series.tmdbId = existing.tmdbId
                    }
                }
                seriesBox.put(series)
            }
            
            boxStore.runInTx {
                // 1. Snapshot existing progress for all episodes of this series + cloud-synced PlaybackHistory
                val existingEpisodes = episodeBox.query().equal(Episode_.seriesId, series.id).build().use { it.find() }
                val progressByEpId = HashMap<Long, Triple<Long, Long, Long>>()
                val progressBySeasonEp = HashMap<Pair<Int, Int>, Triple<Long, Long, Long>>()

                existingEpisodes.forEach { ep ->
                    progressByEpId[ep.id] = Triple(ep.watchProgress, ep.totalDuration, ep.lastWatchedAt)
                    if (ep.seasonNumber > 0 && ep.episodeNumber > 0) {
                        progressBySeasonEp[ep.seasonNumber to ep.episodeNumber] =
                            Triple(ep.watchProgress, ep.totalDuration, ep.lastWatchedAt)
                    }
                }

                // Overlay cloud-synced PlaybackHistory progress (covers newly switched devices with 0 cached episodes)
                val historyBox = boxStore.boxFor(PlaybackHistory::class.java)
                val syncedHistory = historyBox.query()
                    .equal(PlaybackHistory_.seriesId, series.id)
                    .build().use { it.find() }
                syncedHistory.forEach { h ->
                    val candidate = Triple(h.lastPositionMs, h.durationMs, h.lastPlayedAt)
                    val prevById = progressByEpId[h.streamId]
                    if (prevById == null || candidate.third > prevById.third ||
                        (candidate.third == prevById.third && candidate.first > prevById.first)
                    ) {
                        progressByEpId[h.streamId] = candidate
                    }
                    val sn = h.seasonNumber ?: 0
                    val en = h.episodeNumber ?: 0
                    if (sn > 0 && en > 0) {
                        val key = sn to en
                        val prevBySE = progressBySeasonEp[key]
                        if (prevBySE == null || candidate.third > prevBySE.third ||
                            (candidate.third == prevBySE.third && candidate.first > prevBySE.first)
                        ) {
                            progressBySeasonEp[key] = candidate
                        }
                    }
                }

                // 2. Clear old seasons/episodes for this series
                val oldSeasons = seasonBox.query().equal(Season_.seriesId, series.id).build().use { it.find() }
                seasonBox.remove(oldSeasons)
                episodeBox.remove(existingEpisodes)

                // Always derive seasons from episode map keys first (authoritative), then overlay metadata
                val seasonNumbersFromEpisodes = response.episodes?.keys?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
                val seasonMetadataMap = response.seasons?.associateBy { it.seasonNumber } ?: emptyMap()

                val seasonsToProcess = seasonNumbersFromEpisodes.sorted().map { seasonNum ->
                    seasonMetadataMap[seasonNum] ?: XtreamSeasonResponse(seasonNum, "Season $seasonNum")
                }

                // 3. Add new seasons and episodes, restoring progress
                seasonsToProcess.forEach { s ->
                    val season = Season(
                        name = s.name ?: "Season ${s.seasonNumber}",
                        seasonNumber = s.seasonNumber,
                        seriesId = series.id
                    )
                    val seasonId = seasonBox.put(season)
                    
                    response.episodes?.get(s.seasonNumber.toString())?.forEach { eDto ->
                        val epId = eDto.id?.toLongOrNull() ?: 0L
                        val resolvedSeasonNum = if (eDto.season > 0) eDto.season else s.seasonNumber
                        val progress = progressByEpId[epId] ?: progressBySeasonEp[resolvedSeasonNum to eDto.episodeNum]

                        val episode = Episode(
                            id = epId,
                            title = eDto.title ?: eDto.infoMetadata?.name ?: "Episode ${eDto.episodeNum}",
                            containerExtension = eDto.containerExtension,
                            seasonNumber = resolvedSeasonNum,
                            episodeNumber = eDto.episodeNum,
                            duration = eDto.infoMetadata?.duration,
                            plot = eDto.infoMetadata?.plot,
                            coverUrl = eDto.infoMetadata?.movieImage,
                            seriesId = series.id,
                            watchProgress = progress?.first ?: 0L,
                            totalDuration = progress?.second ?: 0L,
                            lastWatchedAt = progress?.third ?: 0L
                        )
                        episode.season.targetId = seasonId
                        episodeBox.put(episode)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "fetchSeriesDetails failed: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        } finally {
            trace.stop()
        }
    }

    suspend fun fetchMovieDetails(movie: Movie) = withContext(Dispatchers.IO) {
        val account = resolveWorkingAccount() ?: return@withContext
        val fullUrl = "${account.serverUrl}player_api.php"
        val trace = FirebasePerformance.getInstance().newTrace("fetch_movie_details")
        trace.start()
        try {
            val response = xtreamApi.getMovieInfo(fullUrl, account.username, account.password, streamId = movie.id)
            response.info?.let { info ->
                movie.plot = info.plot ?: info.description
                movie.cast = info.cast
                movie.director = info.director
                movie.genre = info.genre
                movie.duration = info.duration
                movie.backdropUrl = info.backdropUrl?.firstOrNull() ?: info.movieImage
                val providerTmdbId = (info.tmdbId ?: info.tmdb)?.trim()?.toLongOrNull() ?: 0L
                if (providerTmdbId > 0L) {
                    movie.tmdbId = providerTmdbId
                }

                // --- Poster Enrichment logic ---
                // Prefer working provider movieImage, else fallback to TMDB when provider icon is missing or 404
                val providerIcon = info.movieImage?.takeIf { it.isNotBlank() }
                    ?: movie.streamIcon?.takeIf { it.isNotBlank() }
                if (!isUrlWorking(providerIcon)) {
                    try {
                        val apiKey = resolveTmdbApiKey()
                        val (cleanQuery, year) = buildCleanTmdbQuery(movie.name)
                        val result = if (!apiKey.isNullOrBlank() && cleanQuery.length >= 2) {
                            tmdbApi.searchMovie(apiKey, cleanQuery, year = year).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                                ?: tmdbApi.searchMovie(apiKey, cleanQuery, year = null).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                        } else null
                        result?.let {
                            if (movie.tmdbId == 0L && it.id > 0) {
                                movie.tmdbId = it.id.toLong()
                            }
                            it.poster_path?.let { path -> movie.streamIcon = "https://image.tmdb.org/t/p/w500$path" }
                            if (movie.backdropUrl.isNullOrBlank() || !isUrlWorking(movie.backdropUrl)) {
                                it.backdrop_path?.let { path -> movie.backdropUrl = "https://image.tmdb.org/t/p/w1280$path" }
                            }
                            if (movie.plot.isNullOrBlank() && !it.overview.isNullOrBlank()) {
                                movie.plot = it.overview
                            }
                            if (movie.rating <= 0.0 && it.vote_average > 0.0) {
                                movie.rating = it.vote_average
                            }
                            if (movie.releaseDate.isNullOrBlank() && !it.release_date.isNullOrBlank()) {
                                movie.releaseDate = it.release_date
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "TMDB search failed for movie ${movie.name}: ${e.message}")
                    }
                } else if (movie.streamIcon.isNullOrBlank() || movie.streamIcon != providerIcon) {
                    movie.streamIcon = providerIcon
                }

                info.rating?.toDoubleOrNull()?.let { if (it > 0) movie.rating = it }

                response.movieData?.get("container_extension")?.toString()?.takeIf { it.isNotBlank() }?.let { ext ->
                    if (movie.containerExtension.isNullOrBlank()) {
                        movie.containerExtension = ext
                    }
                }
                response.movieData?.get("direct_source")?.toString()?.takeIf { it.isNotBlank() }?.let { ds ->
                    if (movie.directSource.isNullOrBlank()) {
                        movie.directSource = ds
                    }
                }
                
                // Re-read existing movie from ObjectBox to preserve user flags (e.g. isFavorite, progress)
                movieBox.get(movie.id)?.let { existing ->
                    movie.isFavorite = existing.isFavorite
                    movie.lastWatchedAt = existing.lastWatchedAt
                    movie.watchProgress = existing.watchProgress
                    movie.totalDuration = existing.totalDuration
                    if (movie.tmdbId == 0L && existing.tmdbId > 0L) {
                        movie.tmdbId = existing.tmdbId
                    }
                    if (movie.containerExtension.isNullOrBlank() && !existing.containerExtension.isNullOrBlank()) {
                        movie.containerExtension = existing.containerExtension
                    }
                    if (movie.directSource.isNullOrBlank() && !existing.directSource.isNullOrBlank()) {
                        movie.directSource = existing.directSource
                    }
                }
                movieBox.put(movie)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "fetchMovieDetails failed: ${e.message}")
            FirebaseCrashlytics.getInstance().recordException(e)
        } finally {
            trace.stop()
        }
    }

    /**
     * Verifies poster artwork for Recently Added movies and repairs any missing or 404 provider icons
     * via provider VOD info (`get_vod_info`) or TMDB poster fallback — persisting repairs to ObjectBox
     * so cards show posters immediately without requiring the user to open Movie Details first.
     */
    suspend fun enrichRecentMoviesArtwork(
        movies: List<Movie>,
        onMovieUpdated: (Movie) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        if (movies.isEmpty()) return@withContext
        val semaphore = Semaphore(4)
        coroutineScope {
            movies.take(25).map { original ->
                async {
                    semaphore.withPermit {
                        val current = movieBox.get(original.id) ?: original
                        val currentIcon = current.streamIcon?.takeIf { it.isNotBlank() }
                        val alreadyChecked = checkedArtworkMovieIds.contains(current.id)
                        if (alreadyChecked && currentIcon != null) {
                            if (currentIcon != original.streamIcon || current.backdropUrl != original.backdropUrl) {
                                onMovieUpdated(current.copy())
                            }
                            return@withPermit
                        }

                        if (currentIcon != null && isUrlWorking(currentIcon)) {
                            checkedArtworkMovieIds.add(current.id)
                            if (currentIcon != original.streamIcon || current.backdropUrl != original.backdropUrl) {
                                onMovieUpdated(current.copy())
                            }
                            return@withPermit
                        }

                        // Poster is missing or broken (404/HTML): pull provider details + TMDB fallback
                        fetchMovieDetails(current.copy())
                        var refreshed = movieBox.get(current.id) ?: current

                        // If provider get_vod_info failed or had no working image, try direct TMDB poster lookup
                        if (!isUrlWorking(refreshed.streamIcon)) {
                            try {
                                val apiKey = resolveTmdbApiKey()
                                val (cleanQuery, year) = buildCleanTmdbQuery(refreshed.name)
                                val result = if (!apiKey.isNullOrBlank() && cleanQuery.length >= 2) {
                                    tmdbApi.searchMovie(apiKey, cleanQuery, year = year).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                                        ?: tmdbApi.searchMovie(apiKey, cleanQuery, year = null).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                                } else null

                                if (result != null) {
                                    val updated = refreshed.copy(
                                        tmdbId = if (refreshed.tmdbId > 0L) refreshed.tmdbId else result.id.toLong(),
                                        streamIcon = result.poster_path?.let { "https://image.tmdb.org/t/p/w500$it" } ?: refreshed.streamIcon,
                                        backdropUrl = refreshed.backdropUrl?.takeIf { it.isNotBlank() }
                                            ?: result.backdrop_path?.let { "https://image.tmdb.org/t/p/w1280$it" },
                                        plot = refreshed.plot?.takeIf { it.isNotBlank() } ?: result.overview,
                                        rating = if (refreshed.rating > 0.0) refreshed.rating else result.vote_average,
                                        releaseDate = refreshed.releaseDate?.takeIf { it.isNotBlank() } ?: result.release_date
                                    )
                                    movieBox.put(updated)
                                    refreshed = updated
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Direct TMDB artwork fallback failed for movie ${refreshed.name}: ${e.message}")
                            }
                        }

                        checkedArtworkMovieIds.add(current.id)
                        if (refreshed.streamIcon != original.streamIcon || refreshed.backdropUrl != original.backdropUrl) {
                            onMovieUpdated(refreshed.copy())
                        }
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Verifies cover artwork for Recently Added series and repairs any missing or 404 provider covers
     * via provider series info (`get_series_info`) or TMDB poster fallback.
     */
    suspend fun enrichRecentSeriesArtwork(
        seriesList: List<Series>,
        onSeriesUpdated: (Series) -> Unit = {}
    ) = withContext(Dispatchers.IO) {
        if (seriesList.isEmpty()) return@withContext
        val semaphore = Semaphore(4)
        coroutineScope {
            seriesList.take(25).map { original ->
                async {
                    semaphore.withPermit {
                        val current = seriesBox.get(original.id) ?: original
                        val currentCover = current.cover?.takeIf { it.isNotBlank() }
                        val alreadyChecked = checkedArtworkSeriesIds.contains(current.id)
                        if (alreadyChecked && currentCover != null) {
                            if (currentCover != original.cover || current.backdropUrl != original.backdropUrl) {
                                onSeriesUpdated(current.copy())
                            }
                            return@withPermit
                        }

                        if (currentCover != null && isUrlWorking(currentCover)) {
                            checkedArtworkSeriesIds.add(current.id)
                            if (currentCover != original.cover || current.backdropUrl != original.backdropUrl) {
                                onSeriesUpdated(current.copy())
                            }
                            return@withPermit
                        }

                        // Cover is missing or broken: try provider series info + TMDB fallback
                        fetchSeriesDetails(current.copy())
                        var refreshed = seriesBox.get(current.id) ?: current

                        if (!isUrlWorking(refreshed.cover)) {
                            try {
                                val apiKey = resolveTmdbApiKey()
                                val (cleanQuery, year) = buildCleanTmdbQuery(refreshed.name)
                                val result = if (!apiKey.isNullOrBlank() && cleanQuery.length >= 2) {
                                    tmdbApi.searchTv(apiKey, cleanQuery, firstAirDateYear = year).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                                        ?: tmdbApi.searchTv(apiKey, cleanQuery, firstAirDateYear = null).results.firstOrNull { !it.poster_path.isNullOrBlank() }
                                } else null

                                if (result != null) {
                                    val updated = refreshed.copy(
                                        tmdbId = if (refreshed.tmdbId > 0L) refreshed.tmdbId else result.id.toLong(),
                                        cover = result.poster_path?.let { "https://image.tmdb.org/t/p/w500$it" } ?: refreshed.cover,
                                        backdropUrl = refreshed.backdropUrl?.takeIf { it.isNotBlank() }
                                            ?: result.backdrop_path?.let { "https://image.tmdb.org/t/p/w1280$it" },
                                        plot = refreshed.plot?.takeIf { it.isNotBlank() } ?: result.overview,
                                        rating = if (refreshed.rating > 0.0) refreshed.rating else result.vote_average
                                    )
                                    seriesBox.put(updated)
                                    refreshed = updated
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Direct TMDB artwork fallback failed for series ${refreshed.name}: ${e.message}")
                            }
                        }

                        checkedArtworkSeriesIds.add(current.id)
                        if (refreshed.cover != original.cover || refreshed.backdropUrl != original.backdropUrl) {
                            onSeriesUpdated(refreshed.copy())
                        }
                    }
                }
            }.awaitAll()
        }
    }
}
