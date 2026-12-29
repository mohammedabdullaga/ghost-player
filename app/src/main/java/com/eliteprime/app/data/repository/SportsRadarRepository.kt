package com.eliteprime.app.data.repository

import android.content.Context
import android.util.Log
import com.eliteprime.app.BuildConfig
import com.eliteprime.app.data.local.entity.SportsRadarCacheEntity
import com.eliteprime.app.data.local.entity.SportsRadarCacheEntity_
import com.eliteprime.app.data.model.CachedMatchedChannelGroup
import com.eliteprime.app.data.model.MatchGoalEvent
import com.eliteprime.app.data.model.MatchTvBroadcaster
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.SportsRadarResult
import com.eliteprime.app.data.model.SportsRadarSource
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.data.remote.EspnCompetitionDto
import com.eliteprime.app.data.remote.EspnEventDto
import com.eliteprime.app.data.remote.EspnScoreboardApiService
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Centralized Sports Radar repository backed by Cloud Firestore (`sports_radar/{YYYY-MM-DD}`)
 * on the primary `[DEFAULT]` Firebase project (`meem-tv-control`).
 *
 * - All API-Football v3 requests run server-side in Firebase Functions / scheduled poller;
 *   Android clients NEVER call API-Football or TheSportsDB directly and NEVER embed sports API keys.
 * - Coalesces concurrent `getTodayMatches` calls (e.g. Home + Radar tab) into a single in-flight fetch.
 * - Never pins an empty match list for 15 minutes on cold start.
 * - Falls back cleanly to stale local cache or ESPN public scoreboard only when Firestore has no
 *   seeded documents yet.
 */
@Singleton
class SportsRadarRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val espnApi: EspnScoreboardApiService,
    private val boxStore: BoxStore,
    private val okHttpClient: OkHttpClient,
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "SportsRadarRepo"
        private const val COLLECTION_SPORTS_RADAR = "sports_radar"
        private const val PROVIDER_API_FOOTBALL = "api_football_v3"
        private const val PREFS_NAME = "sports_radar_fallback_cache"
        private const val KEY_DATE_RANGE = "cached_date_range_utc"
        private const val KEY_UPDATED_AT = "cached_updated_at_ms"
        private const val KEY_MATCHES_JSON = "cached_matches_json_v3"
        private const val KEY_PROVIDER = "cached_provider"
        private const val ESPN_EVENT_ID_PREFIX = "espn_"

        // Active match window: 13:00 GMT -> 04:00 GMT (aligned with 15-min API-Football poller)
        // Quiet hours:         04:00 GMT -> 13:00 GMT (60-min refresh)
        const val LIVE_WINDOW_START_UTC_HOUR = 13
        const val LIVE_WINDOW_END_UTC_HOUR = 4
        const val LIVE_WINDOW_REFRESH_MS = 15L * 60L * 1000L      // 15 minutes (13:00-04:00 GMT)
        const val OFF_PEAK_REFRESH_MS = 60L * 60L * 1000L         // 60 minutes (04:00-13:00 GMT)
        const val TRENDING_MEMORY_CACHE_TTL_MS = 15L * 60L * 1000L

        private const val FIRESTORE_READ_TIMEOUT_MS = 3_500L
        private const val FIRESTORE_AUTH_TIMEOUT_MS = 3_000L
        private const val FIRESTORE_QUOTA_BACKOFF_MS = 10L * 60L * 1000L
        private const val MAX_LOCAL_CHANNEL_GROUPS = 25
        private val ESPN_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

        // ESPN's public scoreboard API returns HTTP 400 for ksa.kings_cup (still supported via API-Football/Firestore)
        private val UNSUPPORTED_ESPN_SLUGS = setOf("ksa.kings_cup")

        internal fun espnSupportedLeagues(): List<WhitelistedLeague> =
            WhitelistedLeague.entries.filter { it.espnSlug !in UNSUPPORTED_ESPN_SLUGS }

        internal fun isWithinUpcomingWindow(
            dateEvent: String,
            todayDate: LocalDate,
            maxDaysAhead: Long = 7L
        ): Boolean {
            val parsed = runCatching { LocalDate.parse(dateEvent.trim().take(10)) }.getOrNull() ?: return false
            return !parsed.isBefore(todayDate) && !parsed.isAfter(todayDate.plusDays(maxDaysAhead))
        }

        /**
         * Returns true when [utcHour] (0..23) is inside the active match score window:
         * 13:00 GMT through 03:59 GMT (ending at 04:00 GMT).
         */
        fun isInLiveScoreWindowUtc(utcHour: Int): Boolean {
            return utcHour >= LIVE_WINDOW_START_UTC_HOUR || utcHour < LIVE_WINDOW_END_UTC_HOUR
        }

        /**
         * Returns the active cache refresh interval in milliseconds for [nowMs]:
         * - 15 minutes during 13:00-04:00 GMT (matches Firebase API-Football poller cadence)
         * - 60 minutes during 04:00-13:00 GMT
         */
        fun activeScoreRefreshIntervalMs(nowMs: Long = System.currentTimeMillis()): Long {
            val utcHour = Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC).hour
            return if (isInLiveScoreWindowUtc(utcHour)) LIVE_WINDOW_REFRESH_MS else OFF_PEAK_REFRESH_MS
        }

        internal fun statusProgressionRank(rawStatus: String?): Int {
            return when (RadarMatchStatus.fromRaw(rawStatus)) {
                RadarMatchStatus.FINISHED -> 4
                RadarMatchStatus.LIVE, RadarMatchStatus.HALFTIME -> 3
                RadarMatchStatus.POSTPONED -> 2
                RadarMatchStatus.NOT_STARTED -> 1
            }
        }

        /**
         * Parses a Cloudflare Worker `GET /api/v1/sports-radar` JSON payload into normalized
         * [RadarMatch] entries plus the server `updated_at` epoch timestamp.
         */
        @Suppress("UNCHECKED_CAST")
        internal fun parseCloudflareRadarPayload(rawJson: String): Pair<List<RadarMatch>, Long> {
            if (rawJson.isBlank()) return emptyList<RadarMatch>() to 0L
            val rootType = object : TypeToken<Map<String, Any?>>() {}.type
            val root: Map<String, Any?> = Gson().fromJson(rawJson, rootType) ?: return emptyList<RadarMatch>() to 0L
            val rawMatches = root["matches"] as? List<Map<String, Any?>> ?: emptyList()
            val matches = rawMatches.mapNotNull { parseFirestoreMatch(it) }
            val updatedAtIso = root["updated_at"]?.toString()?.trim().orEmpty()
            val updatedAtMs = runCatching {
                if (updatedAtIso.isNotBlank()) Instant.parse(updatedAtIso).toEpochMilli() else 0L
            }.getOrDefault(0L)
            return matches to updatedAtMs
        }

        /**
         * Parses a Firestore match document map (API-Football v3 schema v2 or legacy v1) into [RadarMatch].
         * Supports league resolution via either canonical `idLeague` or `apiFootballLeagueId`.
         */
        internal fun parseFirestoreMatch(map: Map<String, Any?>): RadarMatch? {
            val homeTeam = map["strHomeTeam"]?.toString()?.trim().orEmpty()
            val awayTeam = map["strAwayTeam"]?.toString()?.trim().orEmpty()
            if (homeTeam.isBlank() || awayTeam.isBlank()) return null

            val apiFixtureId = (map["apiFootballFixtureId"] as? Number)?.toInt() ?: 0
            val apiLeagueId = (map["apiFootballLeagueId"] as? Number)?.toInt() ?: 0
            val rawLeagueId = map["idLeague"]?.toString()?.trim().orEmpty()
            val resolvedLeague = WhitelistedLeague.fromAnyLeagueId(rawLeagueId, apiLeagueId)
            val idLeague = resolvedLeague?.id
                ?: rawLeagueId.ifBlank { if (apiLeagueId > 0) "af_league_$apiLeagueId" else "" }
            if (idLeague.isBlank()) return null

            val idEvent = map["idEvent"]?.toString()?.trim().orEmpty().ifBlank {
                if (apiFixtureId > 0) "af_$apiFixtureId" else "${map["dateEvent"]}_${homeTeam}_${awayTeam}"
            }

            val statusShort = map["statusShort"]?.toString()?.trim().orEmpty()
            val elapsedMinute = (map["elapsedMinute"] as? Number)?.toInt()
            val extraMinute = (map["extraMinute"] as? Number)?.toInt()
            val rawStatusFromDoc = map["strStatus"]?.toString()?.trim().orEmpty()
            val resolvedRawStatus = rawStatusFromDoc.ifBlank {
                when {
                    elapsedMinute != null && elapsedMinute > 0 &&
                        statusShort.uppercase(Locale.US) in setOf("1H", "2H", "ET", "LIVE") -> {
                        if (extraMinute != null && extraMinute > 0) "${elapsedMinute}+${extraMinute}'"
                        else "${elapsedMinute}'"
                    }
                    statusShort.isNotEmpty() -> statusShort
                    else -> "NS"
                }
            }

            @Suppress("UNCHECKED_CAST")
            val rawTv = map["tvChannels"] as? List<Map<String, Any?>> ?: emptyList()
            val tvChannels = rawTv.mapNotNull { item ->
                val chName = (item["strChannel"] ?: item["channelName"])?.toString()?.trim().orEmpty()
                if (chName.isEmpty()) null else MatchTvBroadcaster(
                    channelName = chName,
                    country = (item["strCountry"] ?: item["country"])?.toString()?.trim().orEmpty(),
                    logoUrl = (item["strLogo"] ?: item["logoUrl"])?.toString()?.trim().orEmpty()
                )
            }

            @Suppress("UNCHECKED_CAST")
            val rawGoals = map["goals"] as? List<Map<String, Any?>> ?: emptyList()
            val goals = rawGoals.mapNotNull { item ->
                val player = item["playerName"]?.toString()?.trim().orEmpty()
                if (player.isEmpty()) null else MatchGoalEvent(
                    playerName = player,
                    assistName = item["assistName"]?.toString()?.trim().orEmpty(),
                    minute = item["minute"]?.toString()?.trim().orEmpty(),
                    detail = item["detail"]?.toString()?.trim().orEmpty(),
                    isHome = item["isHome"] as? Boolean ?: true,
                    playerCutoutUrl = item["playerCutoutUrl"]?.toString()?.trim().orEmpty()
                )
            }.sortedWith(
                compareBy<MatchGoalEvent> { it.minuteSortValue }
                    .thenBy { it.extraMinuteSortValue }
            )

            val leagueNameEn = map["strLeague"]?.toString()?.trim().orEmpty()
                .ifBlank { resolvedLeague?.displayNameEn.orEmpty() }
            val leagueNameAr = map["leagueNameAr"]?.toString()?.trim().orEmpty()
                .ifBlank { resolvedLeague?.displayNameAr.orEmpty() }
                .ifBlank { leagueNameEn }
            val defaultPriority = resolvedLeague?.let { 20 + it.ordinal } ?: 90
            val leaguePriority = (map["leaguePriority"] as? Number)?.toInt() ?: defaultPriority
            val isCup = (map["isCup"] as? Boolean) ?: (resolvedLeague?.isCup == true)

            return RadarMatch(
                idEvent = idEvent,
                idLeague = idLeague,
                leagueName = leagueNameEn,
                leagueBadgeUrl = map["strLeagueBadge"]?.toString()?.trim().orEmpty(),
                homeTeam = homeTeam,
                awayTeam = awayTeam,
                homeBadgeUrl = map["strHomeTeamBadge"]?.toString()?.trim().orEmpty(),
                awayBadgeUrl = map["strAwayTeamBadge"]?.toString()?.trim().orEmpty(),
                timestampUtc = map["strTimestamp"]?.toString()?.trim().orEmpty(),
                dateEvent = map["dateEvent"]?.toString()?.trim().orEmpty(),
                timeUtc = map["strTime"]?.toString()?.trim().orEmpty(),
                rawStatus = resolvedRawStatus,
                homeScore = map["intHomeScore"]?.toString()?.trim().orEmpty(),
                awayScore = map["intAwayScore"]?.toString()?.trim().orEmpty(),
                venue = map["strVenue"]?.toString()?.trim().orEmpty(),
                tvChannels = tvChannels,
                apiFootballFixtureId = apiFixtureId,
                apiFootballLeagueId = apiLeagueId,
                statusShort = statusShort,
                elapsedMinute = elapsedMinute,
                extraMinute = extraMinute,
                leagueRound = map["leagueRound"]?.toString()?.trim().orEmpty(),
                goals = goals,
                leagueNameAr = leagueNameAr,
                leaguePriority = leaguePriority,
                isCup = isCup
            )
        }
    }

    /**
     * Reusable single-flight coalescer so concurrent callers (e.g. Home `DashboardViewModel`
     * and `RadarViewModel`) share one in-flight fetch instead of duplicating Firestore/network calls.
     */
    internal class SingleFlightCoalescer<T>(
        private val scope: CoroutineScope
    ) {
        private val mutex = Mutex()
        private var inFlight: Deferred<T>? = null

        suspend fun run(block: suspend () -> T): T {
            val deferred = mutex.withLock {
                val existing = inFlight
                if (existing != null && existing.isActive) {
                    existing
                } else {
                    val created = scope.async {
                        try {
                            block()
                        } finally {
                            mutex.withLock {
                                if (inFlight === this@async) {
                                    inFlight = null
                                }
                            }
                        }
                    }
                    inFlight = created
                    created
                }
            }
            return deferred.await()
        }
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val matchesFetchCoalescer = SingleFlightCoalescer<SportsRadarResult>(repoScope)

    private val radarCacheBox by lazy { boxStore.boxFor(SportsRadarCacheEntity::class.java) }

    private val directCloudflareClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val cacheGson = Gson()

    // ---- Singleton In-Memory Caches (0ms instant render when returning to Radar) ----
    private val _matchesMemoryCache = MutableStateFlow<SportsRadarResult?>(null)
    val matchesMemoryCache: StateFlow<SportsRadarResult?> = _matchesMemoryCache.asStateFlow()

    private val _trendingMemoryCache = MutableStateFlow<List<ResolvedTrendingMedia>?>(null)
    val trendingMemoryCache: StateFlow<List<ResolvedTrendingMedia>?> = _trendingMemoryCache.asStateFlow()
    @Volatile
    private var trendingCachedAtMs: Long = 0L

    @Volatile
    private var firestoreQuotaBackoffUntilMs: Long = 0L

    private fun isFirestoreInQuotaBackoff(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs < firestoreQuotaBackoffUntilMs

    private fun noteFirestoreError(error: Throwable) {
        val msg = error.message.orEmpty()
        if (msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
            msg.contains("Quota exceeded", ignoreCase = true)
        ) {
            val until = System.currentTimeMillis() + FIRESTORE_QUOTA_BACKOFF_MS
            if (until > firestoreQuotaBackoffUntilMs) {
                firestoreQuotaBackoffUntilMs = until
                Log.w(TAG, "Firestore quota exhausted (429 RESOURCE_EXHAUSTED); backing off for 10m")
            }
        }
    }

    // Per-event broadcaster cache (populated from Firestore `sports_radar/{date}` docs)
    private val tvChannelsMemoryMap = ConcurrentHashMap<String, List<MatchTvBroadcaster>>()

    // Per-event local matched IPTV stream IDs cache (RAM-only; stream IDs are Xtream-server specific)
    private val matchedChannelGroupsMemoryMap = ConcurrentHashMap<String, List<CachedMatchedChannelGroup>>()

    // Per-event goal timeline cache (populated from Firestore `sports_radar/{date}` docs)
    private val goalTimelineMemoryMap = ConcurrentHashMap<String, List<MatchGoalEvent>>()

    fun todayAndTomorrowRangeKey(): String {
        val today = LocalDate.now(ZoneOffset.UTC)
        val tomorrow = today.plusDays(1)
        return "${today.format(DateTimeFormatter.ISO_LOCAL_DATE)}..${tomorrow.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
    }

    /**
     * Synchronous 0ms check for fresh non-empty in-memory 2-day matches.
     * Strictly NEVER returns an empty list as a fresh cached hit so cold starts never get pinned empty.
     */
    fun getCachedMatchesIfFresh(nowMs: Long = System.currentTimeMillis()): SportsRadarResult? {
        val cached = _matchesMemoryCache.value ?: return null
        if (cached.matches.isEmpty()) return null
        if (cached.dateUtc != todayAndTomorrowRangeKey()) return null
        if (isStale(cached.updatedAtEpochMs, nowMs, activeScoreRefreshIntervalMs(nowMs))) return null
        return cached
    }

    /**
     * Synchronous 0ms check for fresh in-memory trending list (15-min TTL).
     */
    fun getCachedTrendingIfFresh(nowMs: Long = System.currentTimeMillis()): List<ResolvedTrendingMedia>? {
        val cached = _trendingMemoryCache.value ?: return null
        if (cached.isEmpty()) return null
        if (isStale(trendingCachedAtMs, nowMs, TRENDING_MEMORY_CACHE_TTL_MS)) return null
        return cached
    }

    fun getCachedBroadcastersOrNull(eventId: String): List<MatchTvBroadcaster>? {
        if (eventId.isBlank()) return null
        return tvChannelsMemoryMap[eventId]
    }

    fun getCachedMatchedChannelGroupsOrNull(eventId: String): List<CachedMatchedChannelGroup>? {
        if (eventId.isBlank()) return null
        return matchedChannelGroupsMemoryMap[eventId]
    }

    /**
     * Returns locally cached matched IPTV channel IDs for [eventId] (RAM-only; zero Firestore reads).
     */
    suspend fun fetchMatchedChannelGroups(eventId: String): List<CachedMatchedChannelGroup>? {
        val cleanId = eventId.trim()
        if (cleanId.isBlank() || cleanId.startsWith(ESPN_EVENT_ID_PREFIX)) return null
        return matchedChannelGroupsMemoryMap[cleanId]
    }

    /**
     * Saves matched IPTV channel IDs for [eventId] in local RAM cache only (zero Firestore writes).
     */
    fun saveMatchedChannelGroupsToFirestoreAsync(
        eventId: String,
        groups: List<CachedMatchedChannelGroup>
    ) {
        val cleanId = eventId.trim()
        if (cleanId.isBlank() || groups.isEmpty()) return
        matchedChannelGroupsMemoryMap[cleanId] = groups.take(MAX_LOCAL_CHANNEL_GROUPS)
    }

    fun saveTrendingInMemory(items: List<ResolvedTrendingMedia>, nowMs: Long = System.currentTimeMillis()) {
        if (items.isEmpty()) return
        _trendingMemoryCache.value = items
        trendingCachedAtMs = nowMs
    }

    fun clearInMemoryCaches() {
        _matchesMemoryCache.value = null
        _trendingMemoryCache.value = null
        trendingCachedAtMs = 0L
        tvChannelsMemoryMap.clear()
        matchedChannelGroupsMemoryMap.clear()
        goalTimelineMemoryMap.clear()
    }

    fun clearMatchedChannelGroupsMemoryCache() {
        matchedChannelGroupsMemoryMap.clear()
    }

    /**
     * Returns cached goal events for a match (populated from Firestore `sports_radar/{date}`).
     * Zero direct external API calls from the Android client.
     */
    suspend fun getMatchGoalTimeline(eventId: String): List<MatchGoalEvent> {
        val cleanId = eventId.trim()
        if (cleanId.isBlank()) return emptyList()
        goalTimelineMemoryMap[cleanId]?.let { return it }
        val fromMemoryMatch = _matchesMemoryCache.value?.matches
            ?.firstOrNull { it.idEvent == cleanId }
            ?.goals
            .orEmpty()
        if (fromMemoryMatch.isNotEmpty()) {
            goalTimelineMemoryMap[cleanId] = fromMemoryMatch
        }
        return fromMemoryMatch
    }

    /**
     * Fetches Today + Tomorrow matches across all 15 whitelisted competitions.
     *
     * Read priority (cache-first, zero client-side API-Football or TheSportsDB calls):
     *  0. Fresh non-empty Singleton in-memory cache (0ms, when `forceRefresh == false`)
     *  1. Coalesced single-flight fetch:
     *     a. Primary: Centralized Cloud Firestore `sports_radar/{today}` + `sports_radar/{tomorrow}`
     *        on `meem-tv-control` (synced server-side from API-Football v3)
     *     b. Fresh local disk cache (when `forceRefresh == false` and Firestore had no fresh data)
     *     c. Read-only ESPN public scoreboard fallback (only if Firestore docs are missing/empty)
     *     d. Graceful degradation: stale Firestore or stale local disk cache if offline
     *
     * Empty results are NEVER pinned in memory or disk cache for 15 minutes.
     */
    suspend fun getTodayMatches(forceRefresh: Boolean = false): SportsRadarResult = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()

        // 0. Instant Singleton In-Memory Cache (0ms) unless explicit Refresh
        if (!forceRefresh) {
            getCachedMatchesIfFresh(nowMs)?.let { memCached ->
                Log.d(TAG, "Serving ${memCached.matches.size} matches from in-memory cache (0ms)")
                return@withContext memCached
            }
        }

        // Coalesce concurrent callers (e.g. Home DashboardViewModel + RadarViewModel)
        matchesFetchCoalescer.run {
            loadTodayMatchesInternal(forceRefresh = forceRefresh)
        }
    }

    private suspend fun loadTodayMatchesInternal(forceRefresh: Boolean): SportsRadarResult {
        val todayDate = LocalDate.now(ZoneOffset.UTC)
        val tomorrowDate = todayDate.plusDays(1)
        val todayUtc = todayDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val tomorrowUtc = tomorrowDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val rangeKey = "$todayUtc..$tomorrowUtc"
        val nowMs = System.currentTimeMillis()
        val activeTtlMs = activeScoreRefreshIntervalMs(nowMs)

        // 0. Re-check fresh memory cache inside coalescer
        if (!forceRefresh) {
            getCachedMatchesIfFresh(nowMs)?.let { return it }

            // 1. Fresh local ObjectBox cache (0ms, prevents re-fetch loops on tab re-entry)
            val localFresh = readLocalFallbackCache(rangeKey, nowMs, ttlMs = activeTtlMs)
            if (localFresh != null && localFresh.matches.isNotEmpty()) {
                Log.d(TAG, "Serving ${localFresh.matches.size} matches from ObjectBox cache ($rangeKey)")
                cacheMatchesInMemory(localFresh)
                return localFresh
            }
        }

        // 2. Primary Remote Source: Cloudflare Worker `GET /api/v1/sports-radar` (D1-cached API-Football v3 Cron)
        val cloudflareResult = fetchFromCloudflareWorker(
            todayDateKey = todayUtc,
            rangeKey = rangeKey,
            nowMs = nowMs
        )
        if (cloudflareResult != null && cloudflareResult.matches.isNotEmpty()) {
            Log.d(
                TAG,
                "Serving ${cloudflareResult.matches.size} matches from Cloudflare Sports Radar ($rangeKey)"
            )
            cacheMatchesInMemory(cloudflareResult)
            saveLocalFallbackCache(
                rangeKey = rangeKey,
                updatedAtMs = cloudflareResult.updatedAtEpochMs.takeIf { it > 0L } ?: nowMs,
                matches = cloudflareResult.matches,
                provider = PROVIDER_API_FOOTBALL
            )
            return cloudflareResult
        }

        // 3. Read-only fallback: ESPN public scoreboard (Firestore sports_radar is retired)
        val espnResult = fetchTwoDaysFromEspnFallback(todayDate, tomorrowDate, rangeKey, nowMs)
        if (espnResult != null && espnResult.matches.isNotEmpty()) {
            cacheMatchesInMemory(espnResult)
            saveLocalFallbackCache(rangeKey, espnResult.updatedAtEpochMs, espnResult.matches, "espn_2day")
            return espnResult
        }

        // 5. Graceful offline degradation: serve stale local ObjectBox cache if available
        val staleLocal = readLocalFallbackCache(rangeKey, nowMs, ignoreTtl = true)
        if (staleLocal != null && staleLocal.matches.isNotEmpty()) {
            cacheMatchesInMemory(staleLocal)
            return staleLocal
        }

        // Never pin an empty result into memory or ObjectBox cache
        return SportsRadarResult(
            dateUtc = rangeKey,
            matches = emptyList(),
            source = SportsRadarSource.CLOUDFLARE_API_FOOTBALL,
            updatedAtEpochMs = nowMs
        )
    }

    private fun fetchFromCloudflareWorker(
        todayDateKey: String,
        rangeKey: String,
        nowMs: Long
    ): SportsRadarResult? {
        val baseUrl = BuildConfig.CONFIG_BASE_URL.trim().trimEnd('/')
        if (baseUrl.isBlank()) return null

        val url = "$baseUrl/api/v1/sports-radar?date=$todayDateKey&days=2"
        return try {
            val request = Request.Builder()
                .url(url)
                .get()
                .header("Accept", "application/json")
                .build()
            directCloudflareClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Cloudflare sports-radar HTTP ${response.code}")
                    return null
                }
                val body = response.body?.string().orEmpty()
                val (parsed, updatedAtMs) = parseCloudflareRadarPayload(body)
                if (parsed.isEmpty()) return null
                val sorted = parsed.distinctBy { it.idEvent }.sortedWith(matchComparator())
                SportsRadarResult(
                    dateUtc = rangeKey,
                    matches = sorted,
                    source = SportsRadarSource.CLOUDFLARE_API_FOOTBALL,
                    updatedAtEpochMs = updatedAtMs.takeIf { it > 0L } ?: nowMs
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Cloudflare sports-radar fetch failed: ${e.message}")
            null
        }
    }

    /**
     * Hydrates match broadcasters from memory cache if available.
     * Zero client-side TheSportsDB or external broadcaster calls.
     */
    suspend fun ensureBroadcastersLoaded(match: RadarMatch): RadarMatch {
        if (match.tvChannels.isNotEmpty()) {
            if (match.idEvent.isNotBlank()) tvChannelsMemoryMap[match.idEvent] = match.tvChannels
            return match
        }
        val eventId = match.idEvent.trim()
        if (eventId.isBlank()) return match
        val cachedTv = tvChannelsMemoryMap[eventId]
        return if (cachedTv.isNullOrEmpty()) match else match.copy(tvChannels = cachedTv)
    }

    /**
     * Warms local RAM maps from already-fetched match objects (zero external network calls).
     */
    suspend fun preWarmBroadcasters(matches: List<RadarMatch>, maxMatches: Int = 12) {
        if (matches.isEmpty()) return
        matches.take(maxMatches).forEach { match ->
            if (match.idEvent.isNotBlank()) {
                if (match.tvChannels.isNotEmpty()) {
                    tvChannelsMemoryMap[match.idEvent] = match.tvChannels
                }
                if (match.goals.isNotEmpty()) {
                    goalTimelineMemoryMap[match.idEvent] = match.goals
                }
            }
        }
    }

    private fun cacheMatchesInMemory(result: SportsRadarResult) {
        // Strict empty-cache protection: never pin an empty match list in memory for 15 minutes
        if (result.matches.isEmpty()) return
        result.matches.forEach { match ->
            if (match.idEvent.isNotBlank()) {
                if (match.tvChannels.isNotEmpty()) {
                    tvChannelsMemoryMap[match.idEvent] = match.tvChannels
                }
                if (match.goals.isNotEmpty()) {
                    goalTimelineMemoryMap[match.idEvent] = match.goals
                }
            }
        }
        _matchesMemoryCache.value = result
    }

    private suspend fun ensureFirebaseSignedIn(): Boolean {
        if (firebaseAuth.currentUser != null) return true
        return try {
            val user = withTimeoutOrNull(FIRESTORE_AUTH_TIMEOUT_MS) {
                firebaseAuth.signInAnonymously().await().user
            }
            user != null
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Firebase anonymous sign-in unavailable for Sports Radar read: ${e.message}")
            false
        }
    }

    private fun enrichMatchesWithCachedTv(matches: List<RadarMatch>): List<RadarMatch> {
        return matches.map { match ->
            if (match.tvChannels.isEmpty() && match.idEvent.isNotBlank()) {
                val cachedTv = tvChannelsMemoryMap[match.idEvent]
                if (!cachedTv.isNullOrEmpty()) match.copy(tvChannels = cachedTv) else match
            } else {
                match
            }
        }
    }

    private data class FirestoreDayDoc(
        val matches: List<RadarMatch>,
        val updatedAtMs: Long,
        val provider: String
    )

    private suspend fun fetchTwoDaysFromFirestore(
        todayUtc: String,
        tomorrowUtc: String,
        rangeKey: String,
        nowMs: Long,
        preferServer: Boolean = false
    ): SportsRadarResult? = coroutineScope {
        if (isFirestoreInQuotaBackoff(nowMs)) return@coroutineScope null
        // `firestore.control.rules` requires `isAuthenticated()` for `sports_radar/{dateUtc}` reads
        if (!ensureFirebaseSignedIn()) return@coroutineScope null
        try {
            val todayDef = async { fetchSingleDayFirestoreDoc(todayUtc, preferServer) }
            val tomorrowDef = async { fetchSingleDayFirestoreDoc(tomorrowUtc, preferServer) }
            val todayDoc = todayDef.await()
            val tomorrowDoc = tomorrowDef.await()

            if (todayDoc == null && tomorrowDoc == null) return@coroutineScope null

            val merged = ((todayDoc?.matches ?: emptyList()) + (tomorrowDoc?.matches ?: emptyList()))
                .distinctBy { it.idEvent.ifBlank { "${it.dateEvent}_${it.homeTeam}_${it.awayTeam}" } }
                .filter { it.idLeague.isNotBlank() }
                .let { enrichMatchesWithCachedTv(it) }
                .sortedWith(matchComparator())

            val latestUpdate = listOfNotNull(todayDoc?.updatedAtMs, tomorrowDoc?.updatedAtMs)
                .filter { it > 0L }
                .maxOrNull() ?: nowMs

            val isApiFootball = listOfNotNull(todayDoc?.provider, tomorrowDoc?.provider)
                .any { it.equals(PROVIDER_API_FOOTBALL, ignoreCase = true) }

            SportsRadarResult(
                dateUtc = rangeKey,
                matches = merged,
                source = if (isApiFootball) SportsRadarSource.FIRESTORE_API_FOOTBALL else SportsRadarSource.FIRESTORE,
                updatedAtEpochMs = latestUpdate
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            noteFirestoreError(e)
            Log.w(TAG, "Firestore 2-day read failed ($rangeKey): ${e.message}")
            null
        }
    }

    private suspend fun fetchSingleDayFirestoreDoc(
        dateUtc: String,
        preferServer: Boolean = false
    ): FirestoreDayDoc? {
        if (isFirestoreInQuotaBackoff()) return null
        return try {
            val docRef = firestore.collection(COLLECTION_SPORTS_RADAR).document(dateUtc)
            val snapshot = withTimeoutOrNull(FIRESTORE_READ_TIMEOUT_MS) {
                if (preferServer) {
                    try {
                        docRef.get(Source.SERVER).await()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (serverErr: Exception) {
                        noteFirestoreError(serverErr)
                        Log.w(TAG, "Firestore SERVER read failed for sports_radar/$dateUtc: ${serverErr.message}")
                        docRef.get(Source.CACHE).await()
                    }
                } else {
                    docRef.get().await()
                }
            } ?: return null

            if (!snapshot.exists()) return null

            val updatedAtMs = when (val rawTs = snapshot.get("updated_at") ?: snapshot.get("lastUpdated")) {
                is Timestamp -> rawTs.toDate().time
                is Number -> rawTs.toLong()
                else -> (snapshot.get("lastUpdated") as? Number)?.toLong() ?: 0L
            }
            val provider = snapshot.getString("provider")?.trim().orEmpty()

            @Suppress("UNCHECKED_CAST")
            val rawMatches = snapshot.get("matches") as? List<Map<String, Any?>> ?: emptyList()
            val matches = rawMatches.mapNotNull { parseFirestoreMatch(it) }
            FirestoreDayDoc(matches = matches, updatedAtMs = updatedAtMs, provider = provider)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            noteFirestoreError(e)
            Log.w(TAG, "Firestore read failed for sports_radar/$dateUtc: ${e.message}")
            null
        }
    }

    private suspend fun fetchTwoDaysFromEspnFallback(
        todayDate: LocalDate,
        tomorrowDate: LocalDate,
        rangeKey: String,
        nowMs: Long
    ): SportsRadarResult? {
        return try {
            val todayParam = todayDate.format(ESPN_DATE_FORMAT)
            val tomorrowParam = tomorrowDate.format(ESPN_DATE_FORMAT)
            val (todayMatches, todayOk) = fetchEspnForSingleDate(todayParam)
            val (tomorrowMatches, tomorrowOk) = fetchEspnForSingleDate(tomorrowParam)
            val anySucceeded = todayOk || tomorrowOk

            var matches = (todayMatches + tomorrowMatches)
                .distinctBy { it.idEvent }
                .sortedWith(matchComparator())

            if (matches.isEmpty() && anySucceeded) {
                Log.d(TAG, "ESPN returned 0 matches for $todayParam & $tomorrowParam; loading upcoming 7-day slate")
                val (defaultMatches, _) = fetchEspnForSingleDate(datesParam = null)
                val upcomingFromDefault = defaultMatches.filter { match ->
                    isWithinUpcomingWindow(match.dateEvent, todayDate, maxDaysAhead = 7L)
                }

                matches = if (upcomingFromDefault.isNotEmpty()) {
                    upcomingFromDefault.distinctBy { it.idEvent }.sortedWith(matchComparator())
                } else {
                    val probed = (2L..4L).flatMap { offset ->
                        fetchEspnForSingleDate(todayDate.plusDays(offset).format(ESPN_DATE_FORMAT)).first
                    }
                    probed.distinctBy { it.idEvent }.sortedWith(matchComparator())
                }
            }

            Log.d(TAG, "ESPN fallback returned ${matches.size} whitelisted matches for $rangeKey")
            SportsRadarResult(
                dateUtc = rangeKey,
                matches = matches,
                source = SportsRadarSource.ESPN_LIVE_FALLBACK,
                updatedAtEpochMs = nowMs
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "ESPN fallback fetch failed: ${e.message}", e)
            null
        }
    }

    private suspend fun fetchEspnForSingleDate(datesParam: String?): Pair<List<RadarMatch>, Boolean> = coroutineScope {
        val semaphore = Semaphore(6)
        val perLeagueResults = espnSupportedLeagues().map { league ->
            async {
                semaphore.withPermit {
                    try {
                        val response = espnApi.getLeagueScoreboard(
                            leagueSlug = league.espnSlug,
                            dates = datesParam
                        )
                        val parsed = response.events.orEmpty().mapNotNull { event ->
                            event.toRadarMatch(league)
                        }
                        parsed to true
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (e: Exception) {
                        Log.w(TAG, "ESPN fetch failed for ${league.espnSlug} (${datesParam ?: "default"}): ${e.message}")
                        emptyList<RadarMatch>() to false
                    }
                }
            }
        }.awaitAll()

        val anySucceeded = perLeagueResults.any { it.second }
        val sortedMatches = perLeagueResults
            .flatMap { it.first }
            .distinctBy { it.idEvent }
            .sortedWith(matchComparator())
        sortedMatches to anySucceeded
    }

    private fun EspnEventDto.toRadarMatch(league: WhitelistedLeague): RadarMatch? {
        val comp = competitions?.firstOrNull() ?: return null
        val homeComp = comp.competitors?.firstOrNull { it.homeAway.equals("home", ignoreCase = true) }
        val awayComp = comp.competitors?.firstOrNull { it.homeAway.equals("away", ignoreCase = true) }
        val homeName = homeComp?.team?.displayName?.trim().orEmpty()
        val awayName = awayComp?.team?.displayName?.trim().orEmpty()
        if (homeName.isBlank() || awayName.isBlank()) return null

        val effectiveStatus = comp.status ?: status
        val state = effectiveStatus?.type?.state?.trim()?.lowercase(Locale.US).orEmpty()
        val statusTypeName = effectiveStatus?.type?.name?.trim()?.uppercase(Locale.US).orEmpty()

        val displayClock = effectiveStatus?.displayClock?.trim().orEmpty()
        val rawStatus = when (state) {
            "in" -> when {
                statusTypeName.contains("HALFTIME") -> "HT"
                displayClock.isNotEmpty() -> displayClock
                else -> "LIVE"
            }
            "post" -> effectiveStatus?.type?.shortDetail?.trim()?.takeIf { it.isNotBlank() } ?: "FT"
            else -> if (statusTypeName.contains("POSTPONED") || statusTypeName.contains("CANCELED")) {
                "PST"
            } else {
                "NS"
            }
        }

        val hasStarted = state == "in" || state == "post"
        val homeScore = if (hasStarted) homeComp?.score?.trim().orEmpty() else ""
        val awayScore = if (hasStarted) awayComp?.score?.trim().orEmpty() else ""

        val isoTimestamp = (comp.date ?: date).orEmpty().trim()
        val dateEvent = if (isoTimestamp.length >= 10) isoTimestamp.substring(0, 10) else ""
        val timeUtc = isoTimestamp.substringAfter("T", "").substringBefore("Z").let { t ->
            if (t.length == 5) "$t:00" else t
        }

        val tvChannels = extractEspnBroadcasters(comp)

        return RadarMatch(
            idEvent = "$ESPN_EVENT_ID_PREFIX${id.orEmpty()}",
            idLeague = league.id,
            leagueName = league.displayNameEn,
            leagueBadgeUrl = "",
            homeTeam = homeName,
            awayTeam = awayName,
            homeBadgeUrl = homeComp?.team?.logo?.trim().orEmpty(),
            awayBadgeUrl = awayComp?.team?.logo?.trim().orEmpty(),
            timestampUtc = isoTimestamp,
            dateEvent = dateEvent,
            timeUtc = timeUtc,
            rawStatus = rawStatus,
            homeScore = homeScore,
            awayScore = awayScore,
            venue = comp.venue?.fullName?.trim().orEmpty(),
            tvChannels = tvChannels
        )
    }

    private fun extractEspnBroadcasters(comp: EspnCompetitionDto): List<MatchTvBroadcaster> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<MatchTvBroadcaster>()

        comp.geoBroadcasts.orEmpty().forEach { geo ->
            val rawName = geo.media?.shortName?.trim().orEmpty()
            val cleanName = normalizeBroadcasterAlias(rawName)
            if (cleanName.isNotEmpty() && seen.add(cleanName.lowercase(Locale.US))) {
                result.add(
                    MatchTvBroadcaster(
                        channelName = cleanName,
                        country = geo.region?.trim()?.uppercase(Locale.US).orEmpty(),
                        logoUrl = geo.media?.logo?.trim().orEmpty()
                    )
                )
            }
        }

        comp.broadcasts.orEmpty().forEach { b ->
            b.names.orEmpty().forEach { rawName ->
                val cleanName = normalizeBroadcasterAlias(rawName.trim())
                if (cleanName.isNotEmpty() && seen.add(cleanName.lowercase(Locale.US))) {
                    result.add(
                        MatchTvBroadcaster(
                            channelName = cleanName,
                            country = b.market?.trim().orEmpty(),
                            logoUrl = ""
                        )
                    )
                }
            }
        }

        return result
    }

    private fun normalizeBroadcasterAlias(name: String): String {
        return when (name.lowercase(Locale.US)) {
            "usa net" -> "USA Network"
            "fubo" -> "fuboTV"
            else -> name
        }
    }

    private fun matchComparator(): Comparator<RadarMatch> {
        return compareBy<RadarMatch> { match ->
            when {
                match.status.isLiveNow -> 0
                match.status == RadarMatchStatus.NOT_STARTED -> 1
                else -> 2
            }
        }
            .thenBy { it.leaguePriority }
            .thenBy { it.timestampUtc }
    }

    internal fun isStale(updatedAtMs: Long, nowMs: Long, maxAgeMs: Long): Boolean {
        if (updatedAtMs <= 0L) return true
        return (nowMs - updatedAtMs) > maxAgeMs
    }

    private fun hasFreshLocalDiskCache(rangeKey: String, nowMs: Long, ttlMs: Long): Boolean {
        val obRow = runCatching {
            radarCacheBox.query()
                .equal(SportsRadarCacheEntity_.dateRangeKey, rangeKey, StringOrder.CASE_INSENSITIVE)
                .build().use { it.findFirst() }
        }.getOrNull()
        if (obRow != null && obRow.payloadJson.isNotBlank() && !isStale(obRow.updatedAtMs, nowMs, ttlMs)) {
            return true
        }
        val cachedRange = prefs.getString(KEY_DATE_RANGE, null) ?: return false
        if (cachedRange != rangeKey) return false
        val updatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
        if (isStale(updatedAt, nowMs, ttlMs)) return false
        return !prefs.getString(KEY_MATCHES_JSON, null).isNullOrBlank()
    }

    private fun readLocalFallbackCache(
        rangeKey: String,
        nowMs: Long,
        ignoreTtl: Boolean = false,
        ttlMs: Long = activeScoreRefreshIntervalMs(nowMs)
    ): SportsRadarResult? {
        // Primary local cache: ObjectBox SportsRadarCacheEntity
        val obRow = runCatching {
            radarCacheBox.query()
                .equal(SportsRadarCacheEntity_.dateRangeKey, rangeKey, StringOrder.CASE_INSENSITIVE)
                .build().use { it.findFirst() }
        }.getOrNull()

        val (json, updatedAt) = if (obRow != null && obRow.payloadJson.isNotBlank() && (ignoreTtl || !isStale(obRow.updatedAtMs, nowMs, ttlMs))) {
            obRow.payloadJson to obRow.updatedAtMs
        } else {
            val cachedRange = prefs.getString(KEY_DATE_RANGE, null) ?: return null
            if (cachedRange != rangeKey) return null
            val prefsUpdatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
            if (!ignoreTtl && isStale(prefsUpdatedAt, nowMs, ttlMs)) return null
            val prefsJson = prefs.getString(KEY_MATCHES_JSON, null) ?: return null
            prefsJson to prefsUpdatedAt
        }

        return try {
            val rawArray: Array<RadarMatch>? = cacheGson.fromJson(json, Array<RadarMatch>::class.java)
            val matches: List<RadarMatch> = rawArray
                ?.filter { match ->
                    !match.idEvent.isNullOrBlank() &&
                        !match.homeTeam.isNullOrBlank() &&
                        !match.awayTeam.isNullOrBlank()
                }
                ?.map { match ->
                    val rawTv = match.tvChannels as? List<*> ?: emptyList<Any?>()
                    val safeTv = rawTv.mapNotNull { item ->
                        when (item) {
                            is MatchTvBroadcaster -> item
                            is Map<*, *> -> {
                                val name = (item["channelName"] ?: item["strChannel"])?.toString()?.trim().orEmpty()
                                if (name.isNotEmpty()) {
                                    MatchTvBroadcaster(
                                        channelName = name,
                                        country = (item["country"] ?: item["strCountry"])?.toString()?.trim().orEmpty(),
                                        logoUrl = (item["logoUrl"] ?: item["strLogo"])?.toString()?.trim().orEmpty()
                                    )
                                } else null
                            }
                            else -> null
                        }
                    }
                    if (safeTv.size != match.tvChannels.size) {
                        match.copy(tvChannels = safeTv)
                    } else match
                }
                .orEmpty()
            if (matches.isEmpty()) return null
            SportsRadarResult(
                dateUtc = rangeKey,
                matches = matches,
                source = SportsRadarSource.LOCAL_FALLBACK_CACHE,
                updatedAtEpochMs = updatedAt
            )
        } catch (e: Exception) {
            Log.w(TAG, "Failed to deserialize ObjectBox/local radar cache: ${e.message}")
            null
        }
    }

    private fun saveLocalFallbackCache(
        rangeKey: String,
        updatedAtMs: Long,
        matches: List<RadarMatch>,
        provider: String
    ) {
        if (matches.isEmpty()) return
        try {
            val json = cacheGson.toJson(matches)
            // Persist into ObjectBox SportsRadarCacheEntity (primary local cache)
            val existing = runCatching {
                radarCacheBox.query()
                    .equal(SportsRadarCacheEntity_.dateRangeKey, rangeKey, StringOrder.CASE_INSENSITIVE)
                    .build().use { it.findFirst() }
            }.getOrNull()
            val entity = (existing ?: SportsRadarCacheEntity(dateRangeKey = rangeKey)).copy(
                dateRangeKey = rangeKey,
                payloadJson = json,
                provider = provider,
                updatedAtMs = updatedAtMs
            )
            radarCacheBox.put(entity)

            // Keep lightweight SharedPreferences mirror in sync for backwards compatibility
            prefs.edit()
                .putString(KEY_DATE_RANGE, rangeKey)
                .putLong(KEY_UPDATED_AT, updatedAtMs)
                .putString(KEY_MATCHES_JSON, json)
                .putString(KEY_PROVIDER, provider)
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save ObjectBox/local radar cache: ${e.message}")
        }
    }
}
