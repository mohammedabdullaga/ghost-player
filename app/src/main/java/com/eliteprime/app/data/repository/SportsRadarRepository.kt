package com.eliteprime.app.data.repository

import android.content.Context
import android.util.Log
import com.eliteprime.app.BuildConfig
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
import com.eliteprime.app.data.remote.TheSportsDbApiService
import com.eliteprime.app.data.remote.TheSportsDbEventDto
import com.eliteprime.app.data.remote.TheSportsDbTvEventDto
import com.eliteprime.app.data.remote.TheSportsDbV2LivescoreDto
import com.eliteprime.app.data.remote.TheSportsDbV2TimelineEventDto
import com.eliteprime.app.di.LegacyMediaAuth
import com.eliteprime.app.di.LegacyMediaFirestore
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.gson.Gson
import dagger.hilt.android.qualifiers.ApplicationContext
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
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

@Singleton
class SportsRadarRepository @Inject constructor(
    @param:LegacyMediaFirestore private val firestore: FirebaseFirestore,
    @param:LegacyMediaAuth private val firebaseAuth: FirebaseAuth,
    private val espnApi: EspnScoreboardApiService,
    private val theSportsDbApi: TheSportsDbApiService,
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "SportsRadarRepo"
        private const val COLLECTION_SPORTS_RADAR = "sports_radar"
        private const val COLLECTION_SPORTS_RADAR_TV = "sports_radar_tv"
        private const val COLLECTION_SPORTS_RADAR_CHANNELS = "sports_radar_channels"
        // GHOST TV uses a separate Xtream server with different numeric stream IDs than Arena Live,
        // so matched channel IDs must stay local in RAM instead of sharing Firestore sports_radar_channels.
        private const val ENABLE_SHARED_CHANNEL_ID_FIRESTORE_CACHE = false
        private const val COLLECTION_SPORTS_RADAR_TIMELINE = "sports_radar_timeline"
        private const val PREFS_NAME = "sports_radar_fallback_cache"
        private const val KEY_DATE_RANGE = "cached_date_range_utc"
        private const val KEY_UPDATED_AT = "cached_updated_at_ms"
        private const val KEY_MATCHES_JSON = "cached_matches_json_v2"
        private const val KEY_PROVIDER = "cached_provider"
        private const val ESPN_EVENT_ID_PREFIX = "espn_"

        // Live score window: 13:00 GMT -> 04:00 GMT (5-min refresh)
        // Quiet hours:       04:00 GMT -> 13:00 GMT (60-min refresh)
        const val LIVE_WINDOW_START_UTC_HOUR = 13
        const val LIVE_WINDOW_END_UTC_HOUR = 4
        const val LIVE_WINDOW_REFRESH_MS = 5L * 60L * 1000L       // 5 minutes (13:00-04:00 GMT)
        const val OFF_PEAK_REFRESH_MS = 60L * 60L * 1000L         // 60 minutes (04:00-13:00 GMT)

        const val FIRESTORE_TV_TTL_MS = 6L * 60L * 60L * 1000L    // 6 hours
        const val FIRESTORE_EMPTY_TV_TTL_MS = 15L * 60L * 1000L   // 15 minutes retry if empty
        const val FIRESTORE_CHANNELS_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours for matched channel IDs
        const val FIRESTORE_EMPTY_CHANNELS_TTL_MS = 15L * 60L * 1000L // 15 minutes retry if empty
        const val FIRESTORE_TIMELINE_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours for finished match goals
        const val FIRESTORE_EMPTY_TIMELINE_TTL_MS = 15L * 60L * 1000L // 15 minutes retry if empty
        const val TRENDING_MEMORY_CACHE_TTL_MS = 15L * 60L * 1000L
        private const val FIRESTORE_READ_TIMEOUT_MS = 2_500L
        private const val FIRESTORE_AUTH_TIMEOUT_MS = 3_000L
        private const val MAX_FIRESTORE_MATCHES_PER_DAY = 150
        private const val MAX_FIRESTORE_TV_CHANNELS = 120
        private const val MAX_FIRESTORE_CHANNEL_GROUPS = 25
        private const val MAX_FIRESTORE_VARIANTS_PER_GROUP = 12
        private const val MATCHED_CHANNELS_SCHEMA_VERSION = 1
        private const val MAX_FIRESTORE_GOAL_EVENTS = 60
        private val VALID_EVENT_ID_REGEX = Regex("^[0-9]{4,12}$")
        private val ESPN_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

        /**
         * Returns true when [utcHour] (0..23) is inside the live match score window:
         * 13:00 GMT through 03:59 GMT (ending at 04:00 GMT).
         */
        fun isInLiveScoreWindowUtc(utcHour: Int): Boolean {
            return utcHour >= LIVE_WINDOW_START_UTC_HOUR || utcHour < LIVE_WINDOW_END_UTC_HOUR
        }

        /**
         * Returns the active cache refresh interval in milliseconds for [nowMs]:
         * - 5 minutes during 13:00–04:00 GMT
         * - 60 minutes during 04:00–13:00 GMT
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
         * When the same fixture appears in both v2 `schedule/previous` and `schedule/next`,
         * pick the copy with the more progressed lifecycle state (`FINISHED > LIVE/HT > NS`),
         * breaking ties by preferring populated scores.
         */
        internal fun pickMoreProgressedEvent(
            a: TheSportsDbEventDto,
            b: TheSportsDbEventDto
        ): TheSportsDbEventDto {
            val rankA = statusProgressionRank(a.strStatus)
            val rankB = statusProgressionRank(b.strStatus)
            if (rankA != rankB) return if (rankB > rankA) b else a
            val aHasScore = !a.intHomeScore.isNullOrBlank() && !a.intAwayScore.isNullOrBlank()
            val bHasScore = !b.intHomeScore.isNullOrBlank() && !b.intAwayScore.isNullOrBlank()
            return if (bHasScore && !aHasScore) b else a
        }

        /**
         * Overlays real-time scores, status, and match minute (`strProgress`) from TheSportsDB
         * v2 `livescore/soccer` onto a v2 schedule fixture.
         * Never regresses an already-FINISHED fixture back to LIVE or NOT_STARTED.
         */
        internal fun applyLivescoreOverlay(
            match: RadarMatch,
            live: TheSportsDbV2LivescoreDto?
        ): RadarMatch {
            if (live == null) return match
            val liveStatusRaw = live.strStatus?.trim().orEmpty()
            val liveParsedStatus = RadarMatchStatus.fromRaw(liveStatusRaw)

            // Monotonic guard: never revert a FINISHED match back to live/not-started
            if (match.status == RadarMatchStatus.FINISHED && liveParsedStatus != RadarMatchStatus.FINISHED) {
                val resolvedHome = match.homeScore.ifBlank { live.intHomeScore?.trim().orEmpty() }
                val resolvedAway = match.awayScore.ifBlank { live.intAwayScore?.trim().orEmpty() }
                return match.copy(homeScore = resolvedHome, awayScore = resolvedAway)
            }

            val progress = live.strProgress?.trim().orEmpty()
            val resolvedStatus = when {
                liveStatusRaw.uppercase(Locale.US) in setOf("1H", "2H", "ET", "LIVE", "IN PLAY") &&
                    progress.isNotEmpty() && progress != "0" -> {
                    if (progress.endsWith("'")) progress else "$progress'"
                }
                liveStatusRaw.isNotEmpty() -> liveStatusRaw
                else -> match.rawStatus
            }
            val resolvedHomeScore = live.intHomeScore?.trim()?.takeIf { it.isNotEmpty() } ?: match.homeScore
            val resolvedAwayScore = live.intAwayScore?.trim()?.takeIf { it.isNotEmpty() } ?: match.awayScore
            return match.copy(
                rawStatus = resolvedStatus,
                homeScore = resolvedHomeScore,
                awayScore = resolvedAwayScore
            )
        }

        /**
         * Filters TheSportsDB v2 `lookup/event_timeline` entries down to Goals (normal goals,
         * penalties, own goals), sorted chronologically by match minute.
         */
        internal fun parseGoalTimeline(events: List<TheSportsDbV2TimelineEventDto>): List<MatchGoalEvent> {
            return events
                .filter { dto ->
                    val type = dto.strTimeline?.trim().orEmpty()
                    val detail = dto.strTimelineDetail?.trim().orEmpty()
                    type.equals("Goal", ignoreCase = true) ||
                        detail.contains("Goal", ignoreCase = true) ||
                        detail.equals("Penalty", ignoreCase = true)
                }
                .filter { dto ->
                    val detail = dto.strTimelineDetail?.trim().orEmpty()
                    !detail.contains("Missed", ignoreCase = true) &&
                        !detail.contains("Cancelled", ignoreCase = true) &&
                        !detail.contains("Disallowed", ignoreCase = true)
                }
                .mapNotNull { dto ->
                    val player = dto.strPlayer?.trim().orEmpty()
                    if (player.isEmpty()) return@mapNotNull null
                    val rawAssist = dto.strAssist?.trim().orEmpty()
                    val assist = if (rawAssist.equals("NULL", ignoreCase = true) || rawAssist == "0") "" else rawAssist
                    val isHome = dto.strHome?.trim().equals("Yes", ignoreCase = true)
                    MatchGoalEvent(
                        playerName = player,
                        assistName = assist,
                        minute = dto.intTime?.trim().orEmpty(),
                        detail = dto.strTimelineDetail?.trim().orEmpty(),
                        isHome = isHome,
                        playerCutoutUrl = dto.strCutout?.trim().orEmpty()
                    )
                }
                .sortedWith(
                    compareBy<MatchGoalEvent> { it.minuteSortValue }
                        .thenBy { it.extraMinuteSortValue }
                )
        }
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    // Per-event official TV broadcaster cache (survives ViewModel recreation)
    private val tvChannelsMemoryMap = ConcurrentHashMap<String, List<MatchTvBroadcaster>>()

    // Per-event shared matched IPTV stream IDs cache (populated from Firestore or first local match)
    private val matchedChannelGroupsMemoryMap = ConcurrentHashMap<String, List<CachedMatchedChannelGroup>>()

    // Per-event finished match goal timeline cache (survives ViewModel recreation)
    private val goalTimelineMemoryMap = ConcurrentHashMap<String, List<MatchGoalEvent>>()

    // Deduplicates concurrent broadcaster lookups for the same match event ID
    private val inFlightTvLookups = ConcurrentHashMap<String, Deferred<List<MatchTvBroadcaster>>>()

    // Deduplicates concurrent Firestore matched-channel-ID lookups for the same match event ID
    private val inFlightMatchedChannelLookups = ConcurrentHashMap<String, Deferred<List<CachedMatchedChannelGroup>?>>()

    private fun configuredPremiumKey(): String? {
        val key = BuildConfig.THESPORTSDB_API_KEY.trim()
        return if (key.isNotEmpty() && key != "123") key else null
    }

    fun todayAndTomorrowRangeKey(): String {
        val today = LocalDate.now(ZoneOffset.UTC)
        val tomorrow = today.plusDays(1)
        return "${today.format(DateTimeFormatter.ISO_LOCAL_DATE)}..${tomorrow.format(DateTimeFormatter.ISO_LOCAL_DATE)}"
    }

    /**
     * Synchronous 0ms check for fresh in-memory 2-day matches.
     * Used by [RadarViewModel] on init so navigating back to Radar shows matches immediately.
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

    /**
     * Synchronous 0ms check for cached official TV broadcasters for a specific match event.
     */
    fun getCachedBroadcastersOrNull(eventId: String): List<MatchTvBroadcaster>? {
        if (eventId.isBlank()) return null
        return tvChannelsMemoryMap[eventId]
    }

    /**
     * Synchronous 0ms check for shared matched IPTV channel IDs cached in memory for [eventId].
     */
    fun getCachedMatchedChannelGroupsOrNull(eventId: String): List<CachedMatchedChannelGroup>? {
        if (eventId.isBlank()) return null
        return matchedChannelGroupsMemoryMap[eventId]
    }

    /**
     * Fetches shared matched IPTV channel IDs for [eventId] from memory or Cloud Firestore
     * (`sports_radar_channels/{eventId}`). Returns `null` on cache miss or stale doc so the
     * first user can run local matching and push the IDs back to Firestore.
     */
    suspend fun fetchMatchedChannelGroups(eventId: String): List<CachedMatchedChannelGroup>? = withContext(Dispatchers.IO) {
        val cleanId = eventId.trim()
        if (cleanId.isBlank() || cleanId.startsWith(ESPN_EVENT_ID_PREFIX) || !VALID_EVENT_ID_REGEX.matches(cleanId)) {
            return@withContext null
        }
        matchedChannelGroupsMemoryMap[cleanId]?.let { return@withContext it }
        if (!ENABLE_SHARED_CHANNEL_ID_FIRESTORE_CACHE) {
            return@withContext null
        }

        val existing = inFlightMatchedChannelLookups[cleanId]
        if (existing != null && existing.isActive) {
            return@withContext existing.await()
        }

        val deferred = repoScope.async {
            try {
                val fromFirestore = fetchMatchedChannelsFromFirestore(cleanId)
                if (fromFirestore != null) {
                    matchedChannelGroupsMemoryMap[cleanId] = fromFirestore
                }
                fromFirestore
            } finally {
                inFlightMatchedChannelLookups.remove(cleanId)
            }
        }

        val raced = inFlightMatchedChannelLookups.putIfAbsent(cleanId, deferred)
        if (raced != null && raced.isActive) {
            deferred.cancel()
            raced.await()
        } else {
            deferred.await()
        }
    }

    /**
     * Pushes locally matched IPTV channel IDs for [eventId] into RAM and shared Cloud Firestore
     * (`sports_radar_channels/{eventId}`) so all subsequent TV & mobile users open channels
     * almost instantly without scanning or indexing the full playlist.
     */
    fun saveMatchedChannelGroupsToFirestoreAsync(
        eventId: String,
        groups: List<CachedMatchedChannelGroup>
    ) {
        val cleanId = eventId.trim()
        if (!VALID_EVENT_ID_REGEX.matches(cleanId) || groups.isEmpty()) return
        val capped = groups.take(MAX_FIRESTORE_CHANNEL_GROUPS)
        matchedChannelGroupsMemoryMap[cleanId] = capped
        if (!ENABLE_SHARED_CHANNEL_ID_FIRESTORE_CACHE) return

        repoScope.launch {
            if (!ensureFirebaseSignedIn()) return@launch
            try {
                val serialized = capped.map { group ->
                    val variantIds = group.variantStreamIds
                        .distinct()
                        .filter { it > 0L }
                        .take(MAX_FIRESTORE_VARIANTS_PER_GROUP)
                        .ifEmpty { listOf(group.primaryStreamId) }
                    hashMapOf<String, Any>(
                        "primaryStreamId" to group.primaryStreamId,
                        "variantStreamIds" to variantIds,
                        "matchedLabel" to group.matchedLabel.take(120),
                        "displayName" to group.displayName.take(120),
                        "isArabic" to group.isArabicChannel,
                        "score" to group.score,
                        "broadcasterLogoUrl" to group.broadcasterLogoUrl.take(500),
                        "countryCode" to group.countryCode.take(8)
                    )
                }
                val payload = hashMapOf<String, Any>(
                    "idEvent" to cleanId,
                    "schemaVersion" to MATCHED_CHANNELS_SCHEMA_VERSION,
                    "updated_at" to FieldValue.serverTimestamp(),
                    "group_count" to serialized.size,
                    "groups" to serialized
                )
                firestore.collection(COLLECTION_SPORTS_RADAR_CHANNELS)
                    .document(cleanId)
                    .set(payload)
                    .await()
                Log.d(TAG, "Cached ${serialized.size} matched channel groups into Firestore sports_radar_channels/$cleanId")
            } catch (e: Exception) {
                // Expected PERMISSION_DENIED if another user already cached this match recently
                Log.d(TAG, "Skipped Firestore write for sports_radar_channels/$cleanId: ${e.message}")
            }
        }
    }

    private suspend fun fetchMatchedChannelsFromFirestore(eventId: String): List<CachedMatchedChannelGroup>? {
        return try {
            val snapshot = withTimeoutOrNull(FIRESTORE_READ_TIMEOUT_MS) {
                firestore.collection(COLLECTION_SPORTS_RADAR_CHANNELS)
                    .document(eventId)
                    .get()
                    .await()
            } ?: return null

            if (!snapshot.exists()) return null

            val schemaVersion = (snapshot.get("schemaVersion") as? Number)?.toInt() ?: 0
            if (schemaVersion != MATCHED_CHANNELS_SCHEMA_VERSION) return null

            val updatedAtMs = when (val rawTs = snapshot.get("updated_at")) {
                is Timestamp -> rawTs.toDate().time
                is Number -> rawTs.toLong()
                else -> 0L
            }

            @Suppress("UNCHECKED_CAST")
            val rawGroups = snapshot.get("groups") as? List<Map<String, Any?>> ?: emptyList()
            val groups = rawGroups.mapNotNull { item ->
                val primaryId = (item["primaryStreamId"] as? Number)?.toLong() ?: return@mapNotNull null
                if (primaryId <= 0L) return@mapNotNull null
                val rawVariants = item["variantStreamIds"] as? List<*> ?: emptyList<Any>()
                val variantIds = rawVariants.mapNotNull { (it as? Number)?.toLong() }
                    .filter { it > 0L }
                    .distinct()
                    .ifEmpty { listOf(primaryId) }
                CachedMatchedChannelGroup(
                    primaryStreamId = primaryId,
                    variantStreamIds = variantIds,
                    matchedLabel = item["matchedLabel"]?.toString()?.trim().orEmpty(),
                    displayName = item["displayName"]?.toString()?.trim().orEmpty(),
                    isArabicChannel = item["isArabic"] as? Boolean ?: false,
                    score = (item["score"] as? Number)?.toInt() ?: 90,
                    broadcasterLogoUrl = item["broadcasterLogoUrl"]?.toString()?.trim().orEmpty(),
                    countryCode = item["countryCode"]?.toString()?.trim().orEmpty()
                )
            }

            val ttlMs = if (groups.isEmpty()) FIRESTORE_EMPTY_CHANNELS_TTL_MS else FIRESTORE_CHANNELS_TTL_MS
            if (isStale(updatedAtMs, System.currentTimeMillis(), ttlMs)) {
                return null
            }

            Log.d(TAG, "Firestore sports_radar_channels/$eventId cache HIT (${groups.size} groups)")
            groups
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Firestore read failed for sports_radar_channels/$eventId: ${e.message}")
            null
        }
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
     * Fetches goal scorers & minutes for a finished match using a 3-layer cache:
     *  1. In-memory [goalTimelineMemoryMap] (0ms)
     *  2. Shared Cloud Firestore `sports_radar_timeline/{eventId}` (24h TTL, shared across all users)
     *  3. TheSportsDB API v2 `lookup/event_timeline/{eventId}` -> writes back to Firestore.
     */
    suspend fun getMatchGoalTimeline(eventId: String): List<MatchGoalEvent> = withContext(Dispatchers.IO) {
        val cleanId = eventId.trim()
        if (cleanId.isBlank() || cleanId.startsWith(ESPN_EVENT_ID_PREFIX) || !VALID_EVENT_ID_REGEX.matches(cleanId)) {
            return@withContext emptyList()
        }
        goalTimelineMemoryMap[cleanId]?.let { return@withContext it }

        // 1. Shared Cloud Firestore cache
        val firestoreGoals = fetchGoalTimelineFromFirestore(cleanId)
        if (firestoreGoals != null) {
            goalTimelineMemoryMap[cleanId] = firestoreGoals
            return@withContext firestoreGoals
        }

        // 2. TheSportsDB API v2 lookup/event_timeline/{eventId}
        val premiumKey = configuredPremiumKey() ?: return@withContext emptyList()
        val goals = try {
            val response = theSportsDbApi.lookupEventTimelineV2(apiKey = premiumKey, eventId = cleanId)
            parseGoalTimeline(response.allTimelineEvents())
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "v2 lookup/event_timeline/$cleanId failed: ${e.message}")
            return@withContext emptyList()
        }

        goalTimelineMemoryMap[cleanId] = goals
        writeGoalTimelineToFirestoreAsync(cleanId, goals)
        goals
    }

    private suspend fun fetchGoalTimelineFromFirestore(eventId: String): List<MatchGoalEvent>? {
        return try {
            val snapshot = withTimeoutOrNull(FIRESTORE_READ_TIMEOUT_MS) {
                firestore.collection(COLLECTION_SPORTS_RADAR_TIMELINE)
                    .document(eventId)
                    .get()
                    .await()
            } ?: return null

            if (!snapshot.exists()) return null

            val updatedAtMs = when (val rawTs = snapshot.get("updated_at")) {
                is Timestamp -> rawTs.toDate().time
                is Number -> rawTs.toLong()
                else -> 0L
            }

            @Suppress("UNCHECKED_CAST")
            val rawGoals = snapshot.get("goals") as? List<Map<String, Any?>> ?: emptyList()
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
            }

            val ttlMs = if (goals.isEmpty()) FIRESTORE_EMPTY_TIMELINE_TTL_MS else FIRESTORE_TIMELINE_TTL_MS
            if (isStale(updatedAtMs, System.currentTimeMillis(), ttlMs)) {
                return null
            }

            Log.d(TAG, "Firestore sports_radar_timeline/$eventId cache HIT (${goals.size} goals)")
            goals
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Firestore read failed for sports_radar_timeline/$eventId: ${e.message}")
            null
        }
    }

    private fun writeGoalTimelineToFirestoreAsync(eventId: String, goals: List<MatchGoalEvent>) {
        if (!VALID_EVENT_ID_REGEX.matches(eventId)) return
        repoScope.launch {
            if (!ensureFirebaseSignedIn()) return@launch
            try {
                val serialized = goals.take(MAX_FIRESTORE_GOAL_EVENTS).map { goal ->
                    hashMapOf<String, Any>(
                        "playerName" to goal.playerName,
                        "assistName" to goal.assistName,
                        "minute" to goal.minute,
                        "detail" to goal.detail,
                        "isHome" to goal.isHome,
                        "playerCutoutUrl" to goal.playerCutoutUrl
                    )
                }
                val payload = hashMapOf<String, Any>(
                    "idEvent" to eventId,
                    "provider" to "thesportsdb_v2",
                    "updated_at" to FieldValue.serverTimestamp(),
                    "goal_count" to serialized.size,
                    "goals" to serialized
                )
                firestore.collection(COLLECTION_SPORTS_RADAR_TIMELINE)
                    .document(eventId)
                    .set(payload)
                    .await()
                Log.d(TAG, "Cached ${serialized.size} goal events into Firestore sports_radar_timeline/$eventId")
            } catch (e: Exception) {
                Log.d(TAG, "Skipped Firestore write for sports_radar_timeline/$eventId: ${e.message}")
            }
        }
    }

    /**
     * Fetches Today + Tomorrow matches across all 16 whitelisted leagues & domestic cups.
     * Returns instantly from Singleton in-memory cache if fresh (< 15 min), otherwise reads
     * the shared Cloud Firestore cache (`sports_radar/{today}` + `sports_radar/{tomorrow}`)
     * before falling back to TheSportsDB Premium (2 fast calls) and writing back to Firestore
     * so every other user gets an instant cached Firestore hit.
     */
    suspend fun getTodayMatches(forceRefresh: Boolean = false): SportsRadarResult = withContext(Dispatchers.IO) {
        val todayDate = LocalDate.now(ZoneOffset.UTC)
        val tomorrowDate = todayDate.plusDays(1)
        val todayUtc = todayDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val tomorrowUtc = tomorrowDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val rangeKey = "$todayUtc..$tomorrowUtc"
        val nowMs = System.currentTimeMillis()

        // 0. Instant Singleton In-Memory Cache (0ms) unless explicit Refresh
        if (!forceRefresh) {
            getCachedMatchesIfFresh(nowMs)?.let { memCached ->
                Log.d(TAG, "Serving ${memCached.matches.size} 2-day matches from in-memory cache (0ms)")
                return@withContext memCached
            }
        }

        val premiumKey = configuredPremiumKey()
        val expectedProvider = if (premiumKey != null) "thesportsdb_v2_2day" else "espn_2day"

        val activeTtlMs = activeScoreRefreshIntervalMs(nowMs)

        // 1. Primary Source: Shared Cloud Firestore `sports_radar/{today}` + `sports_radar/{tomorrow}`
        //    Always query Source.SERVER (with cache fallback) so the 5-min refresh loop and manual
        //    refresh never get stuck on Firestore's local offline cache.
        val firestoreResult = fetchTwoDaysFromFirestore(
            todayUtc = todayUtc,
            tomorrowUtc = tomorrowUtc,
            rangeKey = rangeKey,
            nowMs = nowMs,
            preferServer = true
        )
        if (!forceRefresh &&
            firestoreResult != null &&
            firestoreResult.matches.isNotEmpty() &&
            !isStale(firestoreResult.updatedAtEpochMs, nowMs, activeTtlMs)
        ) {
            Log.d(TAG, "Serving ${firestoreResult.matches.size} 2-day matches from Firestore ($rangeKey, ttl=${activeTtlMs / 60_000L}m)")
            cacheMatchesInMemory(firestoreResult)
            return@withContext firestoreResult
        }

        // 2. Local Disk Fallback Cache unless forced refresh
        if (!forceRefresh) {
            val cached = readLocalFallbackCache(rangeKey, nowMs, expectedProvider = expectedProvider, ttlMs = activeTtlMs)
            if (cached != null && cached.matches.isNotEmpty()) {
                Log.d(TAG, "Serving ${cached.matches.size} 2-day matches from local disk cache ($rangeKey)")
                cacheMatchesInMemory(cached)
                return@withContext cached
            }
        }

        // 3. TheSportsDB Premium (ONLY 2 parallel calls: today + tomorrow -> fast ~300ms render!)
        //    Official TV broadcasters are resolved from shared Firestore `sports_radar_tv/{eventId}`
        //    and TheSportsDB API v2 (`X-API-KEY`) asynchronously & on-click so matches show immediately.
        val shouldWriteFirestore = firestoreResult == null ||
            firestoreResult.matches.isEmpty() ||
            isStale(firestoreResult.updatedAtEpochMs, nowMs, activeTtlMs)

        if (premiumKey != null) {
            val premiumResult = fetchTwoDaysFromTheSportsDbPremiumFast(
                premiumKey = premiumKey,
                todayUtc = todayUtc,
                tomorrowUtc = tomorrowUtc,
                rangeKey = rangeKey,
                nowMs = nowMs
            )
            if (premiumResult != null && premiumResult.matches.isNotEmpty()) {
                val enrichedMatches = enrichMatchesWithCachedTv(premiumResult.matches)
                val enrichedResult = premiumResult.copy(matches = enrichedMatches)
                Log.d(TAG, "Refreshed ${enrichedMatches.size} live 2-day matches from TheSportsDB (forceRefresh=$forceRefresh, writeFirestore=$shouldWriteFirestore)")
                cacheMatchesInMemory(enrichedResult)
                saveLocalFallbackCache(rangeKey, enrichedResult.updatedAtEpochMs, enrichedMatches, "thesportsdb_v2_2day")
                if (shouldWriteFirestore) {
                    writeTwoDaysToFirestoreAsync(todayUtc, tomorrowUtc, enrichedMatches, provider = "thesportsdb_v2")
                }
                return@withContext enrichedResult
            }
        }

        // 4. Free Fallback: ESPN Public Scoreboard API (Today + Tomorrow across all 16 competitions)
        val espnResult = fetchTwoDaysFromEspnFallback(todayDate, tomorrowDate, rangeKey, nowMs)
        if (espnResult != null && espnResult.matches.isNotEmpty()) {
            cacheMatchesInMemory(espnResult)
            saveLocalFallbackCache(rangeKey, espnResult.updatedAtEpochMs, espnResult.matches, "espn_2day")
            if (shouldWriteFirestore) {
                writeTwoDaysToFirestoreAsync(todayUtc, tomorrowUtc, espnResult.matches, provider = "espn")
            }
            return@withContext espnResult
        }

        // 5. Graceful degradation: serve stale Firestore or stale local cache if network failed
        if (firestoreResult != null && firestoreResult.matches.isNotEmpty()) {
            cacheMatchesInMemory(firestoreResult)
            return@withContext firestoreResult
        }

        val staleLocal = readLocalFallbackCache(rangeKey, nowMs, ignoreTtl = true)
        if (staleLocal != null && staleLocal.matches.isNotEmpty()) {
            cacheMatchesInMemory(staleLocal)
            return@withContext staleLocal
        }

        SportsRadarResult(
            dateUtc = rangeKey,
            matches = emptyList(),
            source = SportsRadarSource.ESPN_LIVE_FALLBACK,
            updatedAtEpochMs = nowMs
        )
    }

    /**
     * Ensures official TV broadcasters are populated for a clicked match using a 3-layer cache:
     *  1. In-memory [tvChannelsMemoryMap] (0ms)
     *  2. Shared Cloud Firestore `sports_radar_tv/{idEvent}` (~60-120ms, shared across ALL users)
     *  3. TheSportsDB API v2 `lookup/event_tv/{idEvent}` (`X-API-KEY`) -> writes back to Firestore
     *     so every subsequent user gets an instant Firestore cache hit.
     */
    suspend fun ensureBroadcastersLoaded(match: RadarMatch): RadarMatch = withContext(Dispatchers.IO) {
        if (match.tvChannels.isNotEmpty()) {
            if (match.idEvent.isNotBlank()) tvChannelsMemoryMap[match.idEvent] = match.tvChannels
            return@withContext match
        }
        val eventId = match.idEvent.trim()
        if (eventId.isBlank() || eventId.startsWith(ESPN_EVENT_ID_PREFIX)) {
            return@withContext match
        }
        tvChannelsMemoryMap[eventId]?.let { cachedTv ->
            return@withContext if (cachedTv.isEmpty()) match else match.copy(tvChannels = cachedTv)
        }

        val tvList = loadBroadcastersForEventDeduplicated(eventId)
        if (tvList.isEmpty()) match else match.copy(tvChannels = tvList)
    }

    /**
     * Quietly pre-warms shared matched channel IDs (`sports_radar_channels/{eventId}`) and
     * official TV broadcasters (`sports_radar_tv/{eventId}` -> API v2) for the top active/upcoming
     * matches in parallel so clicking any visible match opens channels almost instantaneously.
     */
    suspend fun preWarmBroadcasters(matches: List<RadarMatch>, maxMatches: Int = 12) = withContext(Dispatchers.IO) {
        val candidates = matches
            .asSequence()
            .filter { it.status != RadarMatchStatus.FINISHED }
            .filter { it.idEvent.isNotBlank() && !it.idEvent.startsWith(ESPN_EVENT_ID_PREFIX) }
            .filter { !matchedChannelGroupsMemoryMap.containsKey(it.idEvent) && !tvChannelsMemoryMap.containsKey(it.idEvent) }
            .take(maxMatches)
            .toList()

        if (candidates.isEmpty()) return@withContext

        candidates.chunked(4).forEach { batch ->
            coroutineScope {
                batch.map { match ->
                    async {
                        runCatching {
                            val cachedChannels = fetchMatchedChannelGroups(match.idEvent)
                            if (cachedChannels.isNullOrEmpty() && match.tvChannels.isEmpty()) {
                                loadBroadcastersForEventDeduplicated(match.idEvent)
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private suspend fun loadBroadcastersForEventDeduplicated(eventId: String): List<MatchTvBroadcaster> {
        tvChannelsMemoryMap[eventId]?.let { return it }

        val existing = inFlightTvLookups[eventId]
        if (existing != null && existing.isActive) {
            return existing.await()
        }

        val deferred = repoScope.async {
            try {
                // 1. Fast shared Firestore cache (`sports_radar_tv/{eventId}`)
                val firestoreTv = fetchTvBroadcastersFromFirestore(eventId)
                if (firestoreTv != null) {
                    tvChannelsMemoryMap[eventId] = firestoreTv
                    updateMatchTvInCaches(eventId, firestoreTv)
                    return@async firestoreTv
                }

                // 2. First-time cache miss: populate via TheSportsDB API v2 (`X-API-KEY`)
                Log.d(TAG, "Firestore sports_radar_tv/$eventId MISS -> populating via TheSportsDB v2")
                val premiumKey = configuredPremiumKey()
                val (tvList, provider) = if (premiumKey != null) {
                    fetchTvChannelsV2WithProvider(premiumKey, eventId)
                } else {
                    fetchTvChannelsV1("123", eventId) to "thesportsdb_v1"
                }

                tvChannelsMemoryMap[eventId] = tvList
                updateMatchTvInCaches(eventId, tvList)

                // 3. Write-through to shared Firestore cache so all other users get instant hits
                writeTvBroadcastersToFirestoreAsync(eventId, tvList, provider)
                tvList
            } finally {
                inFlightTvLookups.remove(eventId)
            }
        }

        val raced = inFlightTvLookups.putIfAbsent(eventId, deferred)
        return if (raced != null && raced.isActive) {
            deferred.cancel()
            raced.await()
        } else {
            deferred.await()
        }
    }

    private fun updateMatchTvInCaches(eventId: String, tvList: List<MatchTvBroadcaster>) {
        if (tvList.isEmpty()) return
        val current = _matchesMemoryCache.value ?: return
        var changed = false
        val updatedMatches = current.matches.map { m ->
            if (m.idEvent == eventId && m.tvChannels.isEmpty()) {
                changed = true
                m.copy(tvChannels = tvList)
            } else {
                m
            }
        }
        if (changed) {
            val updatedResult = current.copy(matches = updatedMatches)
            _matchesMemoryCache.value = updatedResult
            val providerKey = if (configuredPremiumKey() != null) "thesportsdb_v2_2day" else "espn_2day"
            saveLocalFallbackCache(updatedResult.dateUtc, updatedResult.updatedAtEpochMs, updatedMatches, providerKey)
        }
    }

    private fun cacheMatchesInMemory(result: SportsRadarResult) {
        result.matches.forEach { match ->
            if (match.idEvent.isNotBlank() && match.tvChannels.isNotEmpty()) {
                tvChannelsMemoryMap[match.idEvent] = match.tvChannels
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
        } catch (e: Exception) {
            Log.w(TAG, "Firebase anonymous sign-in unavailable for cache write: ${e.message}")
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

    private suspend fun fetchTwoDaysFromFirestore(
        todayUtc: String,
        tomorrowUtc: String,
        rangeKey: String,
        nowMs: Long,
        preferServer: Boolean = false
    ): SportsRadarResult? = coroutineScope {
        try {
            val todayDef = async { fetchSingleDayFirestoreDoc(todayUtc, preferServer) }
            val tomorrowDef = async { fetchSingleDayFirestoreDoc(tomorrowUtc, preferServer) }
            val todayDoc = todayDef.await()
            val tomorrowDoc = tomorrowDef.await()

            if (todayDoc == null && tomorrowDoc == null) return@coroutineScope null

            val merged = ((todayDoc?.first ?: emptyList()) + (tomorrowDoc?.first ?: emptyList()))
                .distinctBy { it.idEvent.ifBlank { "${it.dateEvent}_${it.homeTeam}_${it.awayTeam}" } }
                .filter { it.idLeague in WhitelistedLeague.ALL_IDS }
                .let { enrichMatchesWithCachedTv(it) }
                .sortedWith(matchComparator())

            val oldestValidUpdate = listOfNotNull(todayDoc?.second, tomorrowDoc?.second)
                .filter { it > 0L }
                .minOrNull() ?: nowMs

            SportsRadarResult(
                dateUtc = rangeKey,
                matches = merged,
                source = SportsRadarSource.FIRESTORE,
                updatedAtEpochMs = oldestValidUpdate
            )
        } catch (e: Exception) {
            Log.w(TAG, "Firestore 2-day read failed ($rangeKey): ${e.message}")
            null
        }
    }

    private suspend fun fetchSingleDayFirestoreDoc(
        dateUtc: String,
        preferServer: Boolean = false
    ): Pair<List<RadarMatch>, Long>? {
        return try {
            val docRef = firestore.collection(COLLECTION_SPORTS_RADAR).document(dateUtc)
            val snapshot = withTimeoutOrNull(FIRESTORE_READ_TIMEOUT_MS) {
                if (preferServer) {
                    try {
                        docRef.get(Source.SERVER).await()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        docRef.get().await()
                    }
                } else {
                    docRef.get().await()
                }
            } ?: return null

            if (!snapshot.exists()) return null

            val updatedAtMs = when (val rawTs = snapshot.get("updated_at")) {
                is Timestamp -> rawTs.toDate().time
                is Number -> rawTs.toLong()
                else -> 0L
            }

            @Suppress("UNCHECKED_CAST")
            val rawMatches = snapshot.get("matches") as? List<Map<String, Any?>> ?: emptyList()
            val matches = rawMatches.mapNotNull { parseFirestoreMatch(it) }
            matches to updatedAtMs
        } catch (e: Exception) {
            Log.w(TAG, "Firestore read failed for sports_radar/$dateUtc: ${e.message}")
            null
        }
    }

    private suspend fun fetchTvBroadcastersFromFirestore(eventId: String): List<MatchTvBroadcaster>? {
        if (!VALID_EVENT_ID_REGEX.matches(eventId)) return null
        return try {
            val snapshot = withTimeoutOrNull(FIRESTORE_READ_TIMEOUT_MS) {
                firestore.collection(COLLECTION_SPORTS_RADAR_TV)
                    .document(eventId)
                    .get()
                    .await()
            } ?: return null

            if (!snapshot.exists()) return null

            val updatedAtMs = when (val rawTs = snapshot.get("updated_at")) {
                is Timestamp -> rawTs.toDate().time
                is Number -> rawTs.toLong()
                else -> 0L
            }

            @Suppress("UNCHECKED_CAST")
            val rawTv = snapshot.get("tvChannels") as? List<Map<String, Any?>> ?: emptyList()
            val channels = rawTv.mapNotNull { item ->
                val chName = item["strChannel"]?.toString()?.trim().orEmpty()
                if (chName.isEmpty()) null else MatchTvBroadcaster(
                    channelName = chName,
                    country = item["strCountry"]?.toString()?.trim().orEmpty(),
                    logoUrl = item["strLogo"]?.toString()?.trim().orEmpty()
                )
            }

            val ttlMs = if (channels.isEmpty()) FIRESTORE_EMPTY_TV_TTL_MS else FIRESTORE_TV_TTL_MS
            if (isStale(updatedAtMs, System.currentTimeMillis(), ttlMs)) {
                return null
            }

            Log.d(TAG, "Firestore sports_radar_tv/$eventId cache HIT (${channels.size} broadcasters)")
            channels
        } catch (e: Exception) {
            Log.w(TAG, "Firestore read failed for sports_radar_tv/$eventId: ${e.message}")
            null
        }
    }

    private fun writeTwoDaysToFirestoreAsync(
        todayUtc: String,
        tomorrowUtc: String,
        matches: List<RadarMatch>,
        provider: String
    ) {
        if (matches.isEmpty()) return
        repoScope.launch {
            if (!ensureFirebaseSignedIn()) return@launch
            val byDate = matches.groupBy { it.dateEvent.trim() }
            listOf(todayUtc, tomorrowUtc).forEach { dateUtc ->
                val dayMatches = byDate[dateUtc].orEmpty().take(MAX_FIRESTORE_MATCHES_PER_DAY)
                if (dayMatches.isNotEmpty()) {
                    writeSingleDayToFirestore(dateUtc, dayMatches, provider)
                }
            }
        }
    }

    private suspend fun writeSingleDayToFirestore(
        dateUtc: String,
        matches: List<RadarMatch>,
        provider: String
    ) {
        try {
            val serialized = matches.map { match ->
                hashMapOf<String, Any>(
                    "idEvent" to match.idEvent,
                    "idLeague" to match.idLeague,
                    "strLeague" to match.leagueName,
                    "strLeagueBadge" to match.leagueBadgeUrl,
                    "strHomeTeam" to match.homeTeam,
                    "strAwayTeam" to match.awayTeam,
                    "strHomeTeamBadge" to match.homeBadgeUrl,
                    "strAwayTeamBadge" to match.awayBadgeUrl,
                    "strTimestamp" to match.timestampUtc,
                    "dateEvent" to match.dateEvent,
                    "strTime" to match.timeUtc,
                    "strStatus" to match.rawStatus,
                    "intHomeScore" to match.homeScore,
                    "intAwayScore" to match.awayScore,
                    "strVenue" to match.venue,
                    "tvChannels" to match.tvChannels.take(MAX_FIRESTORE_TV_CHANNELS).map { tv ->
                        hashMapOf(
                            "strChannel" to tv.channelName,
                            "strCountry" to tv.country,
                            "strLogo" to tv.logoUrl
                        )
                    }
                )
            }
            val payload = hashMapOf<String, Any>(
                "date" to dateUtc,
                "provider" to provider,
                "updated_at" to FieldValue.serverTimestamp(),
                "match_count" to serialized.size,
                "matches" to serialized
            )
            firestore.collection(COLLECTION_SPORTS_RADAR)
                .document(dateUtc)
                .set(payload)
                .await()
            Log.d(TAG, "Cached ${serialized.size} matches ($provider) into Firestore sports_radar/$dateUtc")
        } catch (e: Exception) {
            // Expected PERMISSION_DENIED if another user already wrote within the 15-min cooldown window
            Log.d(TAG, "Skipped Firestore write for sports_radar/$dateUtc: ${e.message}")
        }
    }

    private fun writeTvBroadcastersToFirestoreAsync(
        eventId: String,
        tvList: List<MatchTvBroadcaster>,
        provider: String
    ) {
        if (!VALID_EVENT_ID_REGEX.matches(eventId)) return
        repoScope.launch {
            if (!ensureFirebaseSignedIn()) return@launch
            try {
                val serializedTv = tvList.take(MAX_FIRESTORE_TV_CHANNELS).map { tv ->
                    hashMapOf(
                        "strChannel" to tv.channelName,
                        "strCountry" to tv.country,
                        "strLogo" to tv.logoUrl
                    )
                }
                val payload = hashMapOf<String, Any>(
                    "idEvent" to eventId,
                    "provider" to provider,
                    "updated_at" to FieldValue.serverTimestamp(),
                    "channel_count" to serializedTv.size,
                    "tvChannels" to serializedTv
                )
                firestore.collection(COLLECTION_SPORTS_RADAR_TV)
                    .document(eventId)
                    .set(payload)
                    .await()
                Log.d(TAG, "Cached ${serializedTv.size} broadcasters ($provider) into Firestore sports_radar_tv/$eventId")
            } catch (e: Exception) {
                // Expected PERMISSION_DENIED if another user already cached this match recently
                Log.d(TAG, "Skipped Firestore write for sports_radar_tv/$eventId: ${e.message}")
            }
        }
    }

    /**
     * Fetches Today + Tomorrow fixtures using 100% pure TheSportsDB API v2 (`X-API-KEY`):
     *  - `api/v2/json/schedule/previous/league/{id}` + `api/v2/json/schedule/next/league/{id}`
     *    across all 15 whitelisted leagues (batched in parallel — avoids stale v1 `eventsday.php` CDN caches!)
     *  - `api/v2/json/livescore/soccer` overlaid in real time for live goals, status, and match minute
     * Official TV broadcasters are resolved via shared Firestore `sports_radar_tv` + API v2 in background & on click.
     */
    private suspend fun fetchTwoDaysFromTheSportsDbPremiumFast(
        premiumKey: String,
        todayUtc: String,
        tomorrowUtc: String,
        rangeKey: String,
        nowMs: Long
    ): SportsRadarResult? = coroutineScope {
        try {
            val targetDates = setOf(todayUtc, tomorrowUtc)
            val liveScoresDef = async {
                try {
                    theSportsDbApi.getLiveSoccerScoresV2(apiKey = premiumKey)
                        .livescore.orEmpty()
                        .filter { !it.idEvent.isNullOrBlank() }
                        .associateBy { it.idEvent!!.trim() }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w(TAG, "TheSportsDB v2 livescore/soccer failed: ${e.message}")
                    emptyMap()
                }
            }

            // Query v2 schedule/previous + schedule/next across all 15 whitelisted leagues
            // in parallel batches of 5 leagues (10 concurrent requests per batch, well under 100/min limit)
            val rawEvents = mutableListOf<TheSportsDbEventDto>()
            WhitelistedLeague.entries.chunked(5).forEach { batch ->
                val batchEvents = batch.flatMap { league ->
                    listOf(
                        async {
                            try {
                                theSportsDbApi.getPreviousLeagueScheduleV2(apiKey = premiumKey, leagueId = league.id)
                                    .allEvents()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                Log.w(TAG, "v2 schedule/previous/league/${league.id} failed: ${e.message}")
                                emptyList()
                            }
                        },
                        async {
                            try {
                                theSportsDbApi.getNextLeagueScheduleV2(apiKey = premiumKey, leagueId = league.id)
                                    .allEvents()
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                Log.w(TAG, "v2 schedule/next/league/${league.id} failed: ${e.message}")
                                emptyList()
                            }
                        }
                    )
                }.awaitAll().flatten()
                rawEvents.addAll(batchEvents)
            }

            val liveByEventId = liveScoresDef.await()

            // Deduplicate by idEvent while keeping only Today + Tomorrow events and preferring more progressed statuses
            val dedupedByEventId = LinkedHashMap<String, TheSportsDbEventDto>()
            for (dto in rawEvents) {
                if (dto.idLeague !in WhitelistedLeague.ALL_IDS) continue
                if (dto.dateEvent?.trim() !in targetDates) continue
                val key = dto.idEvent?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "${dto.dateEvent}_${dto.strHomeTeam}_${dto.strAwayTeam}"
                val existing = dedupedByEventId[key]
                dedupedByEventId[key] = if (existing == null) dto else pickMoreProgressedEvent(existing, dto)
            }

            val filteredEvents = dedupedByEventId.values.toList()
            var liveOverlayHits = 0
            Log.d(TAG, "TheSportsDB pure v2 2-day ($rangeKey): ${filteredEvents.size} whitelisted matches, ${liveByEventId.size} v2 live scores")
            if (filteredEvents.isEmpty()) return@coroutineScope null

            val matches = filteredEvents.map { dto ->
                val eventId = dto.idEvent.orEmpty().trim()
                val cachedTv = if (eventId.isNotBlank()) tvChannelsMemoryMap[eventId].orEmpty() else emptyList()
                val baseMatch = dto.toRadarMatch(cachedTv)
                val liveDto = liveByEventId[eventId]
                if (liveDto != null) {
                    liveOverlayHits++
                    applyLivescoreOverlay(baseMatch, liveDto)
                } else {
                    baseMatch
                }
            }.sortedWith(matchComparator())

            Log.d(TAG, "Applied v2 livescore/soccer real-time overlay to $liveOverlayHits matches")

            SportsRadarResult(
                dateUtc = rangeKey,
                matches = matches,
                source = SportsRadarSource.THESPORTSDB_V2_PREMIUM,
                updatedAtEpochMs = nowMs
            )
        } catch (e: Exception) {
            Log.w(TAG, "TheSportsDB pure v2 2-day fetch failed: ${e.message}")
            null
        }
    }

    private suspend fun fetchTvChannelsV2WithProvider(
        premiumKey: String,
        eventId: String
    ): Pair<List<MatchTvBroadcaster>, String> {
        return try {
            val response = theSportsDbApi.lookupEventTvV2(apiKey = premiumKey, eventId = eventId)
            val list = dedupeTvEvents(response.allTvEvents())
            list to "thesportsdb_v2"
        } catch (e: Exception) {
            Log.w(TAG, "v2 lookup/event_tv/$eventId failed: ${e.message}")
            emptyList<MatchTvBroadcaster>() to "thesportsdb_v2"
        }
    }

    private suspend fun fetchTvChannelsV1(apiKey: String, eventId: String): List<MatchTvBroadcaster> {
        return try {
            val response = theSportsDbApi.lookupTvChannels(apiKey = apiKey, eventId = eventId)
            dedupeTvEvents(response.tvEvents.orEmpty())
        } catch (e: Exception) {
            Log.w(TAG, "lookuptv.php failed for event $eventId: ${e.message}")
            emptyList()
        }
    }

    private fun dedupeTvEvents(events: List<TheSportsDbTvEventDto>): List<MatchTvBroadcaster> {
        val seen = mutableSetOf<String>()
        return events.mapNotNull { tv ->
            val name = tv.strChannel?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val key = "${name.lowercase(Locale.US)}|${tv.strCountry?.trim()?.lowercase(Locale.US).orEmpty()}"
            if (!seen.add(key)) return@mapNotNull null
            MatchTvBroadcaster(
                channelName = name,
                country = tv.strCountry?.trim().orEmpty(),
                logoUrl = tv.strLogo?.trim().orEmpty()
            )
        }
    }

    private suspend fun fetchTwoDaysFromEspnFallback(
        todayDate: LocalDate,
        tomorrowDate: LocalDate,
        rangeKey: String,
        nowMs: Long
    ): SportsRadarResult? {
        return try {
            val rangeParam = "${todayDate.format(ESPN_DATE_FORMAT)}-${tomorrowDate.format(ESPN_DATE_FORMAT)}"
            var (matches, anySucceeded) = fetchEspnForDateRange(rangeParam)

            // Only extend to +4 days if at least one league returned HTTP 200 (genuine off-day).
            // If all calls errored (e.g. HTTP 400 / network error), skip firing another 15 failing requests!
            if (matches.isEmpty() && anySucceeded) {
                val extParam = "${todayDate.format(ESPN_DATE_FORMAT)}-${todayDate.plusDays(4).format(ESPN_DATE_FORMAT)}"
                Log.d(TAG, "ESPN returned 0 matches for $rangeParam; querying $extParam")
                matches = fetchEspnForDateRange(extParam).first
            }

            Log.d(TAG, "ESPN fallback returned ${matches.size} whitelisted matches for $rangeKey")
            SportsRadarResult(
                dateUtc = rangeKey,
                matches = matches,
                source = SportsRadarSource.ESPN_LIVE_FALLBACK,
                updatedAtEpochMs = nowMs
            )
        } catch (e: Exception) {
            Log.e(TAG, "ESPN fallback fetch failed: ${e.message}", e)
            null
        }
    }

    private suspend fun fetchEspnForDateRange(datesParam: String): Pair<List<RadarMatch>, Boolean> = coroutineScope {
        // Cap concurrent ESPN requests to 4 to avoid Retrofit.loadServiceMethod & socket thread storms on TV boot
        val semaphore = Semaphore(4)
        val perLeagueResults = WhitelistedLeague.entries.map { league ->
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
                    } catch (e: Exception) {
                        Log.w(TAG, "ESPN fetch failed for ${league.espnSlug} ($datesParam): ${e.message}")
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

    private fun parseFirestoreMatch(map: Map<String, Any?>): RadarMatch? {
        val idEvent = map["idEvent"]?.toString().orEmpty()
        val homeTeam = map["strHomeTeam"]?.toString().orEmpty()
        val awayTeam = map["strAwayTeam"]?.toString().orEmpty()
        if (homeTeam.isBlank() || awayTeam.isBlank()) return null

        @Suppress("UNCHECKED_CAST")
        val rawTv = map["tvChannels"] as? List<Map<String, Any?>> ?: emptyList()
        val tvChannels = rawTv.mapNotNull { item ->
            val chName = item["strChannel"]?.toString()?.trim().orEmpty()
            if (chName.isEmpty()) null else MatchTvBroadcaster(
                channelName = chName,
                country = item["strCountry"]?.toString()?.trim().orEmpty(),
                logoUrl = item["strLogo"]?.toString()?.trim().orEmpty()
            )
        }

        return RadarMatch(
            idEvent = idEvent,
            idLeague = map["idLeague"]?.toString().orEmpty(),
            leagueName = map["strLeague"]?.toString().orEmpty(),
            leagueBadgeUrl = map["strLeagueBadge"]?.toString().orEmpty(),
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeBadgeUrl = map["strHomeTeamBadge"]?.toString().orEmpty(),
            awayBadgeUrl = map["strAwayTeamBadge"]?.toString().orEmpty(),
            timestampUtc = map["strTimestamp"]?.toString().orEmpty(),
            dateEvent = map["dateEvent"]?.toString().orEmpty(),
            timeUtc = map["strTime"]?.toString().orEmpty(),
            rawStatus = map["strStatus"]?.toString().orEmpty().ifBlank { "NS" },
            homeScore = map["intHomeScore"]?.toString().orEmpty(),
            awayScore = map["intAwayScore"]?.toString().orEmpty(),
            venue = map["strVenue"]?.toString().orEmpty(),
            tvChannels = tvChannels
        )
    }

    private fun TheSportsDbEventDto.toRadarMatch(tvChannels: List<MatchTvBroadcaster>): RadarMatch {
        return RadarMatch(
            idEvent = idEvent.orEmpty(),
            idLeague = idLeague.orEmpty(),
            leagueName = strLeague.orEmpty(),
            leagueBadgeUrl = strLeagueBadge.orEmpty(),
            homeTeam = strHomeTeam.orEmpty(),
            awayTeam = strAwayTeam.orEmpty(),
            homeBadgeUrl = strHomeTeamBadge.orEmpty(),
            awayBadgeUrl = strAwayTeamBadge.orEmpty(),
            timestampUtc = strTimestamp.orEmpty(),
            dateEvent = dateEvent.orEmpty(),
            timeUtc = strTime.orEmpty(),
            rawStatus = strStatus.orEmpty().ifBlank { "NS" },
            homeScore = intHomeScore.orEmpty(),
            awayScore = intAwayScore.orEmpty(),
            venue = strVenue.orEmpty(),
            tvChannels = tvChannels
        )
    }

    private fun matchComparator(): Comparator<RadarMatch> {
        return compareBy<RadarMatch> { match ->
            when {
                match.status.isLiveNow -> 0
                match.status == RadarMatchStatus.NOT_STARTED -> 1
                else -> 2
            }
        }.thenBy { it.timestampUtc }
    }

    internal fun isStale(updatedAtMs: Long, nowMs: Long, maxAgeMs: Long): Boolean {
        if (updatedAtMs <= 0L) return true
        return (nowMs - updatedAtMs) > maxAgeMs
    }

    private fun readLocalFallbackCache(
        rangeKey: String,
        nowMs: Long,
        ignoreTtl: Boolean = false,
        expectedProvider: String? = null,
        ttlMs: Long = activeScoreRefreshIntervalMs(nowMs)
    ): SportsRadarResult? {
        val cachedRange = prefs.getString(KEY_DATE_RANGE, null) ?: return null
        if (cachedRange != rangeKey) return null
        if (expectedProvider != null) {
            val cachedProvider = prefs.getString(KEY_PROVIDER, null)
            if (cachedProvider != expectedProvider) return null
        }
        val updatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
        if (!ignoreTtl && isStale(updatedAt, nowMs, ttlMs)) return null

        val json = prefs.getString(KEY_MATCHES_JSON, null) ?: return null
        return try {
            // Deserialize via concrete Array class instead of TypeToken<List<...>> so R8
            // generic erasure can never yield LinkedTreeMap instances at runtime.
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
            Log.w(TAG, "Failed to deserialize fallback cache: ${e.message}")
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
            prefs.edit()
                .putString(KEY_DATE_RANGE, rangeKey)
                .putLong(KEY_UPDATED_AT, updatedAtMs)
                .putString(KEY_MATCHES_JSON, json)
                .putString(KEY_PROVIDER, provider)
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save local fallback cache: ${e.message}")
        }
    }
}
