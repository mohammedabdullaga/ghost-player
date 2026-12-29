package com.eliteprime.app.data.repository

import android.content.Context
import android.os.Build
import android.util.Log
import com.eliteprime.app.data.config.ControlPlaneRepository
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.LiveStream_
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.PlaybackHistory_
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.eliteprime.app.data.local.entity.XtreamAccount
import com.eliteprime.app.data.local.entity.XtreamAccount_
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import io.objectbox.reactive.DataSubscription
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class CloudHistoryEntry(
    val streamId: Long,
    val type: String,
    val name: String = "",
    val lastPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val seriesId: Long? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val containerExtension: String? = null
)

@Serializable
data class CloudHistoryPayload(
    val items: List<CloudHistoryEntry> = emptyList(),
    val deletedKeys: Map<String, Long> = emptyMap()
)

data class UserCloudSyncState(
    val isEnabled: Boolean = true,
    val isSyncing: Boolean = false,
    val usernameKey: String? = null,
    val lastSyncedAtMs: Long = 0L,
    val syncedFavoritesCount: Int = 0,
    val syncedHistoryCount: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

internal data class FavoriteMergeResult(
    val mergedFavorites: Set<Long>,
    val mergedRemoved: Set<Long>
)

internal data class RemoteUserSyncDocument(
    val favoriteLiveIds: Set<Long> = emptySet(),
    val favoriteMovieIds: Set<Long> = emptySet(),
    val favoriteSeriesIds: Set<Long> = emptySet(),
    val removedLiveIds: Set<Long> = emptySet(),
    val removedMovieIds: Set<Long> = emptySet(),
    val removedSeriesIds: Set<Long> = emptySet(),
    val historyPayload: CloudHistoryPayload = CloudHistoryPayload()
)

/**
 * Cross-device cloud sync for per-user Favorites (Live, Movies, Series) and Continue Watching
 * history stored in `meem-tv-control` Firestore under `user_sync/{usernameKey}`.
 *
 * Key design choices:
 * - Keyed strictly by sanitized lowercase Xtream `username` (zero passwords or PII ever stored).
 * - Compact single-document design (`< 70 KB` hard cap enforced by Firestore rules) for minimal
 *   Spark free-tier read/write usage (1 read on login/launch, debounced/throttled writes).
 * - Observes ObjectBox `LiveStream`, `Movie`, and `Series` favorite changes automatically so all
 *   15+ screens stay in sync without duplicating hooks, and merges cleanly with tombstones so
 *   un-favoriting and deleting Continue Watching items sync accurately across TV and Mobile.
 */
@Singleton
class UserCloudSyncRepository @Inject constructor(
    private val boxStore: BoxStore,
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val controlPlaneRepository: ControlPlaneRepository,
    private val json: Json,
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "UserCloudSyncRepo"
        const val COLLECTION_USER_SYNC = "user_sync"
        const val SCHEMA_VERSION = 1

        private const val PREFS_NAME = "meem_user_cloud_sync_prefs"
        private const val KEY_LAST_SYNC_PREFIX = "last_sync_ms_"
        private const val KEY_PENDING_PREFIX = "pending_deltas_"
        private const val KEY_EXTENSION_CACHE = "cloud_history_ext_cache"

        private const val MAX_FAVORITE_IDS = 500
        private const val MAX_REMOVED_IDS = 200
        private const val MAX_FAV_CSV_CHARS = 8000
        private const val MAX_REMOVED_CSV_CHARS = 4000
        private const val MAX_HISTORY_ITEMS = 50
        private const val MAX_DELETED_HISTORY_KEYS = 80
        private const val MAX_HISTORY_JSON_CHARS = 32000

        private const val FAVORITE_SCAN_DEBOUNCE_MS = 600L
        private const val FAVORITE_PUSH_DEBOUNCE_MS = 4000L
        private const val HISTORY_DELETE_PUSH_DEBOUNCE_MS = 2000L
        private const val HISTORY_ACTIVE_MIN_INTERVAL_MS = 90_000L
        private const val LAUNCH_PULL_COOLDOWN_MS = 3L * 60L * 1000L

        private val VALID_USERNAME_KEY_REGEX = Regex("^[a-z0-9][a-z0-9._-]{0,63}$")

        /**
         * Produces a deterministic, Firestore-rule-compliant document ID from an Xtream username
         * ONLY (no password). Normal alphanumeric usernames stay readable in Firebase Console
         * (e.g. `ahmed_tv`), while unusual/Unicode usernames get a collision-safe SHA-256 suffix.
         */
        fun sanitizeUsernameKey(username: String?): String? {
            val normalized = username?.trim()?.lowercase(Locale.ROOT).orEmpty()
            if (normalized.isEmpty()) return null
            if (VALID_USERNAME_KEY_REGEX.matches(normalized)) {
                return normalized
            }
            val asciiSafe = normalized
                .map { ch ->
                    if (ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '_' || ch == '-') ch else '_'
                }
                .joinToString("")
                .trim('_')
                .take(48)
            val hash8 = sha256Hex(normalized).take(8)
            val candidate = if (asciiSafe.isNotEmpty()) "u_${asciiSafe}_$hash8" else "u_$hash8"
            return candidate.take(64)
        }

        internal fun historyItemKey(type: String, streamId: Long): String =
            "${type.trim().lowercase(Locale.ROOT)}_$streamId"

        internal fun isSyncableHistoryType(type: String): Boolean {
            val t = type.trim().lowercase(Locale.ROOT)
            return t.isNotEmpty() && t != "live" && t != "catchup"
        }

        internal fun encodeIdCsv(ids: Collection<Long>, maxCount: Int, maxChars: Int): String {
            val sorted = ids.asSequence().filter { it > 0L }.distinct().sorted().take(maxCount).toList()
            if (sorted.isEmpty()) return ""
            val sb = StringBuilder()
            for (id in sorted) {
                val token = id.toString()
                val needed = if (sb.isEmpty()) token.length else token.length + 1
                if (sb.length + needed > maxChars) break
                if (sb.isNotEmpty()) sb.append(',')
                sb.append(token)
            }
            return sb.toString()
        }

        internal fun decodeIdCsv(csv: String?): Set<Long> {
            if (csv.isNullOrBlank()) return emptySet()
            return csv.split(',')
                .asSequence()
                .mapNotNull { it.trim().toLongOrNull() }
                .filter { it > 0L }
                .toSet()
        }

        internal fun mergeFavorites(
            localFavs: Set<Long>,
            remoteFavs: Set<Long>,
            localAdded: Set<Long>,
            localRemoved: Set<Long>,
            remoteRemoved: Set<Long>
        ): FavoriteMergeResult {
            val mergedFavs = ((remoteFavs - localRemoved) + (localFavs - remoteRemoved) + localAdded)
                .asSequence()
                .filter { it > 0L }
                .take(MAX_FAVORITE_IDS)
                .toSet()
            val mergedRemoved = ((remoteRemoved + localRemoved) - localAdded - mergedFavs)
                .asSequence()
                .filter { it > 0L }
                .take(MAX_REMOVED_IDS)
                .toSet()
            return FavoriteMergeResult(
                mergedFavorites = mergedFavs,
                mergedRemoved = mergedRemoved
            )
        }

        internal fun mergeHistory(
            localItems: List<CloudHistoryEntry>,
            remoteItems: List<CloudHistoryEntry>,
            localDeletedKeys: Map<String, Long>,
            remoteDeletedKeys: Map<String, Long>
        ): CloudHistoryPayload {
            val mergedDeleted = LinkedHashMap<String, Long>()
            for ((k, ts) in remoteDeletedKeys) {
                if (ts > 0L) mergedDeleted[k] = ts
            }
            for ((k, ts) in localDeletedKeys) {
                if (ts > (mergedDeleted[k] ?: 0L)) {
                    mergedDeleted[k] = ts
                }
            }

            val byKey = LinkedHashMap<String, CloudHistoryEntry>()
            fun consider(entry: CloudHistoryEntry) {
                if (entry.streamId <= 0L || !isSyncableHistoryType(entry.type)) return
                val key = historyItemKey(entry.type, entry.streamId)
                val deletedAt = mergedDeleted[key] ?: 0L
                if (deletedAt >= entry.lastPlayedAt) return

                val existing = byKey[key]
                if (existing == null ||
                    entry.lastPlayedAt > existing.lastPlayedAt ||
                    (entry.lastPlayedAt == existing.lastPlayedAt && entry.lastPositionMs > existing.lastPositionMs)
                ) {
                    byKey[key] = entry.copy(
                        name = entry.name.take(160),
                        posterUrl = entry.posterUrl?.take(400) ?: existing?.posterUrl,
                        backdropUrl = entry.backdropUrl?.take(400) ?: existing?.backdropUrl,
                        seriesId = entry.seriesId?.takeIf { it > 0L } ?: existing?.seriesId,
                        seasonNumber = entry.seasonNumber?.takeIf { it > 0 } ?: existing?.seasonNumber,
                        episodeNumber = entry.episodeNumber?.takeIf { it > 0 } ?: existing?.episodeNumber,
                        containerExtension = entry.containerExtension?.trim()?.takeIf { it.isNotEmpty() }?.take(12)
                            ?: existing?.containerExtension
                    )
                } else if (existing.containerExtension.isNullOrBlank() && !entry.containerExtension.isNullOrBlank()) {
                    byKey[key] = existing.copy(
                        containerExtension = entry.containerExtension.trim().take(12)
                    )
                }
            }

            remoteItems.forEach(::consider)
            localItems.forEach(::consider)

            // Prune deleted tombstones if item was re-watched more recently, and cap size
            val prunedDeleted = mergedDeleted
                .filter { (key, deletedAt) ->
                    val active = byKey[key]
                    active == null || deletedAt >= active.lastPlayedAt
                }
                .entries
                .sortedByDescending { it.value }
                .take(MAX_DELETED_HISTORY_KEYS)
                .associate { it.key to it.value }

            val mergedItems = byKey.values
                .sortedByDescending { it.lastPlayedAt }
                .take(MAX_HISTORY_ITEMS)

            return CloudHistoryPayload(
                items = mergedItems,
                deletedKeys = prunedDeleted
            )
        }

        internal fun encodeHistoryPayloadBounded(
            payload: CloudHistoryPayload,
            jsonParser: Json = Json
        ): String {
            var items = payload.items.take(MAX_HISTORY_ITEMS)
            var deleted = payload.deletedKeys.entries
                .sortedByDescending { it.value }
                .take(MAX_DELETED_HISTORY_KEYS)
                .associate { it.key to it.value }

            while (true) {
                val encoded = jsonParser.encodeToString(CloudHistoryPayload(items = items, deletedKeys = deleted))
                if (encoded.length <= MAX_HISTORY_JSON_CHARS) {
                    return encoded
                }
                if (items.size > 1) {
                    items = items.dropLast(1)
                } else if (deleted.size > 10) {
                    deleted = deleted.entries.take(deleted.size / 2).associate { it.key to it.value }
                } else {
                    return jsonParser.encodeToString(CloudHistoryPayload())
                }
            }
        }

        internal fun decodeHistoryPayload(raw: String?, jsonParser: Json = Json): CloudHistoryPayload {
            if (raw.isNullOrBlank()) return CloudHistoryPayload()
            return runCatching { jsonParser.decodeFromString<CloudHistoryPayload>(raw) }
                .getOrDefault(CloudHistoryPayload())
        }

        private fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    @Serializable
    private data class PendingUserDeltas(
        val addedLive: Set<Long> = emptySet(),
        val removedLive: Set<Long> = emptySet(),
        val addedMovies: Set<Long> = emptySet(),
        val removedMovies: Set<Long> = emptySet(),
        val addedSeries: Set<Long> = emptySet(),
        val removedSeries: Set<Long> = emptySet(),
        val deletedHistoryKeys: Map<String, Long> = emptyMap(),
        val historyDirty: Boolean = false
    ) {
        fun hasAnyChange(): Boolean =
            addedLive.isNotEmpty() || removedLive.isNotEmpty() ||
                addedMovies.isNotEmpty() || removedMovies.isNotEmpty() ||
                addedSeries.isNotEmpty() || removedSeries.isNotEmpty() ||
                deletedHistoryKeys.isNotEmpty() || historyDirty
    }

    private val accountBox = boxStore.boxFor(XtreamAccount::class.java)
    private val liveBox = boxStore.boxFor(LiveStream::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val episodeBox = boxStore.boxFor(Episode::class.java)
    private val historyBox = boxStore.boxFor(PlaybackHistory::class.java)

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val deltaLock = Any()

    private val isApplyingCloudSync = AtomicBoolean(false)
    private val isCatalogSyncRunning = AtomicBoolean(false)

    @Volatile
    private var snapshotUsernameKey: String? = null
    @Volatile
    private var lastFavLiveIds: Set<Long> = emptySet()
    @Volatile
    private var lastFavMovieIds: Set<Long> = emptySet()
    @Volatile
    private var lastFavSeriesIds: Set<Long> = emptySet()

    @Volatile
    private var lastHistoryCloudPushMs: Long = 0L
    @Volatile
    private var lastLaunchPullMs: Long = 0L

    private var favoriteScanJob: Job? = null
    private var debouncedPushJob: Job? = null
    private val boxSubscriptions = mutableListOf<DataSubscription>()

    private val _syncState = MutableStateFlow(UserCloudSyncState())
    val syncState: StateFlow<UserCloudSyncState> = _syncState.asStateFlow()

    init {
        scope.launch {
            initializeLocalSnapshotsForActiveAccount()
            attachFavoriteObservers()
        }
        scope.launch {
            controlPlaneRepository.config.collect { cfg ->
                _syncState.value = _syncState.value.copy(isEnabled = cfg.cloudUserSyncEnabled)
            }
        }
    }

    /**
     * Marks whether a full Xtream catalog sync is currently populating ObjectBox so mass box
     * writes do not trigger false favorite-change detections.
     */
    fun setCatalogSyncInProgress(inProgress: Boolean) {
        isCatalogSyncRunning.set(inProgress)
        if (!inProgress) {
            scope.launch {
                refreshLocalFavoriteSnapshotsOnly()
            }
        }
    }

    /**
     * Called on app start — pulls cloud favorites & Continue Watching if enabled and outside cooldown.
     */
    fun triggerLaunchSync() {
        scope.launch {
            if (!isSyncEnabled()) return@launch
            val account = getActiveAccount() ?: return@launch
            val usernameKey = sanitizeUsernameKey(account.username) ?: return@launch
            val now = System.currentTimeMillis()
            val pending = loadPendingDeltas(usernameKey)
            if (!pending.hasAnyChange() && lastLaunchPullMs > 0L && (now - lastLaunchPullMs) < LAUNCH_PULL_COOLDOWN_MS) {
                return@launch
            }
            syncNow()
        }
    }

    /**
     * Triggers an immediate full two-way sync (pull + merge + restore local + push if needed).
     * Safe to invoke after login, after catalog sync, or from the "Sync Now" button in Settings.
     */
    suspend fun syncNow(): Boolean = withContext(Dispatchers.IO) {
        if (!isSyncEnabled()) {
            _syncState.value = _syncState.value.copy(
                isEnabled = false,
                isSyncing = false,
                statusMessage = "Disabled in Control Panel",
                errorMessage = null
            )
            return@withContext false
        }

        val account = getActiveAccount()
        val usernameKey = sanitizeUsernameKey(account?.username)
        if (account == null || usernameKey == null) {
            _syncState.value = _syncState.value.copy(
                isSyncing = false,
                usernameKey = null,
                statusMessage = "Sign in with an IPTV account to enable cloud sync"
            )
            return@withContext false
        }

        syncMutex.withLock {
            _syncState.value = _syncState.value.copy(
                isEnabled = true,
                isSyncing = true,
                usernameKey = usernameKey,
                errorMessage = null
            )

            try {
                // Capture any latest local favorite toggles before merging
                captureLocalFavoriteChanges(usernameKey)

                val uid = ensureAuthenticatedUid()
                if (uid == null) {
                    val msg = "Enable Anonymous sign-in in Firebase Console (meem-tv-control) for Cloud Sync"
                    _syncState.value = _syncState.value.copy(
                        isSyncing = false,
                        errorMessage = msg,
                        statusMessage = "Cloud Auth setup required"
                    )
                    return@withLock false
                }

                val docRef = firestore.collection(COLLECTION_USER_SYNC).document(usernameKey)
                val snapshot = docRef.get().await()
                val remoteDoc = if (snapshot.exists()) {
                    RemoteUserSyncDocument(
                        favoriteLiveIds = decodeIdCsv(snapshot.getString("favoriteLiveIds")),
                        favoriteMovieIds = decodeIdCsv(snapshot.getString("favoriteMovieIds")),
                        favoriteSeriesIds = decodeIdCsv(snapshot.getString("favoriteSeriesIds")),
                        removedLiveIds = decodeIdCsv(snapshot.getString("removedLiveIds")),
                        removedMovieIds = decodeIdCsv(snapshot.getString("removedMovieIds")),
                        removedSeriesIds = decodeIdCsv(snapshot.getString("removedSeriesIds")),
                        historyPayload = decodeHistoryPayload(snapshot.getString("historyJson"), json)
                    )
                } else {
                    RemoteUserSyncDocument()
                }

                val pending = loadPendingDeltas(usernameKey)
                val localLiveFavs = queryFavoriteLiveIds()
                val localMovieFavs = queryFavoriteMovieIds()
                val localSeriesFavs = queryFavoriteSeriesIds()
                val localHistoryEntries = queryLocalHistoryEntries(account.id)

                val mergedLive = mergeFavorites(
                    localFavs = localLiveFavs,
                    remoteFavs = remoteDoc.favoriteLiveIds,
                    localAdded = pending.addedLive,
                    localRemoved = pending.removedLive,
                    remoteRemoved = remoteDoc.removedLiveIds
                )
                val mergedMovies = mergeFavorites(
                    localFavs = localMovieFavs,
                    remoteFavs = remoteDoc.favoriteMovieIds,
                    localAdded = pending.addedMovies,
                    localRemoved = pending.removedMovies,
                    remoteRemoved = remoteDoc.removedMovieIds
                )
                val mergedSeries = mergeFavorites(
                    localFavs = localSeriesFavs,
                    remoteFavs = remoteDoc.favoriteSeriesIds,
                    localAdded = pending.addedSeries,
                    localRemoved = pending.removedSeries,
                    remoteRemoved = remoteDoc.removedSeriesIds
                )
                val mergedHistory = mergeHistory(
                    localItems = localHistoryEntries,
                    remoteItems = remoteDoc.historyPayload.items,
                    localDeletedKeys = pending.deletedHistoryKeys,
                    remoteDeletedKeys = remoteDoc.historyPayload.deletedKeys
                )

                // 1. Apply merged favorites & Continue Watching locally into ObjectBox
                applyMergedStateLocally(
                    accountId = account.id,
                    targetLiveFavs = mergedLive.mergedFavorites,
                    targetMovieFavs = mergedMovies.mergedFavorites,
                    targetSeriesFavs = mergedSeries.mergedFavorites,
                    targetHistory = mergedHistory
                )

                // Update in-memory snapshots immediately after local apply
                snapshotUsernameKey = usernameKey
                lastFavLiveIds = queryFavoriteLiveIds()
                lastFavMovieIds = queryFavoriteMovieIds()
                lastFavSeriesIds = queryFavoriteSeriesIds()

                // 2. Push to Firestore ONLY if remote differs or doc does not exist yet
                val favLiveCsv = encodeIdCsv(mergedLive.mergedFavorites, MAX_FAVORITE_IDS, MAX_FAV_CSV_CHARS)
                val favMovieCsv = encodeIdCsv(mergedMovies.mergedFavorites, MAX_FAVORITE_IDS, MAX_FAV_CSV_CHARS)
                val favSeriesCsv = encodeIdCsv(mergedSeries.mergedFavorites, MAX_FAVORITE_IDS, MAX_FAV_CSV_CHARS)
                val remLiveCsv = encodeIdCsv(mergedLive.mergedRemoved, MAX_REMOVED_IDS, MAX_REMOVED_CSV_CHARS)
                val remMovieCsv = encodeIdCsv(mergedMovies.mergedRemoved, MAX_REMOVED_IDS, MAX_REMOVED_CSV_CHARS)
                val remSeriesCsv = encodeIdCsv(mergedSeries.mergedRemoved, MAX_REMOVED_IDS, MAX_REMOVED_CSV_CHARS)
                val historyJsonStr = encodeHistoryPayloadBounded(mergedHistory, json)

                val remoteMatches = snapshot.exists() &&
                    (snapshot.getString("favoriteLiveIds") ?: "") == favLiveCsv &&
                    (snapshot.getString("favoriteMovieIds") ?: "") == favMovieCsv &&
                    (snapshot.getString("favoriteSeriesIds") ?: "") == favSeriesCsv &&
                    (snapshot.getString("removedLiveIds") ?: "") == remLiveCsv &&
                    (snapshot.getString("removedMovieIds") ?: "") == remMovieCsv &&
                    (snapshot.getString("removedSeriesIds") ?: "") == remSeriesCsv &&
                    (snapshot.getString("historyJson") ?: "") == historyJsonStr

                val hasAnythingToSeed = mergedLive.mergedFavorites.isNotEmpty() ||
                    mergedMovies.mergedFavorites.isNotEmpty() ||
                    mergedSeries.mergedFavorites.isNotEmpty() ||
                    mergedHistory.items.isNotEmpty() ||
                    mergedHistory.deletedKeys.isNotEmpty() ||
                    pending.hasAnyChange()

                if (!remoteMatches && (snapshot.exists() || hasAnythingToSeed)) {
                    val deviceLabel = buildDeviceLabel()
                    val payload = hashMapOf<String, Any>(
                        "schemaVersion" to SCHEMA_VERSION,
                        "favoriteLiveIds" to favLiveCsv,
                        "favoriteMovieIds" to favMovieCsv,
                        "favoriteSeriesIds" to favSeriesCsv,
                        "removedLiveIds" to remLiveCsv,
                        "removedMovieIds" to remMovieCsv,
                        "removedSeriesIds" to remSeriesCsv,
                        "historyJson" to historyJsonStr,
                        "updatedAt" to FieldValue.serverTimestamp(),
                        "updatedByDevice" to deviceLabel,
                        "updatedByUid" to uid
                    )
                    docRef.set(payload).await()
                    lastHistoryCloudPushMs = System.currentTimeMillis()
                    Log.i(
                        TAG,
                        "Pushed user_sync/$usernameKey: favs(L=${mergedLive.mergedFavorites.size}, M=${mergedMovies.mergedFavorites.size}, S=${mergedSeries.mergedFavorites.size}), history=${mergedHistory.items.size}"
                    )
                } else {
                    Log.d(
                        TAG,
                        "Cloud user_sync/$usernameKey already up to date (skipped write): favs=${mergedLive.mergedFavorites.size + mergedMovies.mergedFavorites.size + mergedSeries.mergedFavorites.size}, history=${mergedHistory.items.size}"
                    )
                }

                // Clear pending deltas once successfully synced
                clearPendingDeltas(usernameKey)

                val nowMs = System.currentTimeMillis()
                lastLaunchPullMs = nowMs
                prefs.edit().putLong(KEY_LAST_SYNC_PREFIX + usernameKey, nowMs).apply()

                val totalFavs = mergedLive.mergedFavorites.size +
                    mergedMovies.mergedFavorites.size +
                    mergedSeries.mergedFavorites.size
                _syncState.value = UserCloudSyncState(
                    isEnabled = true,
                    isSyncing = false,
                    usernameKey = usernameKey,
                    lastSyncedAtMs = nowMs,
                    syncedFavoritesCount = totalFavs,
                    syncedHistoryCount = mergedHistory.items.size,
                    statusMessage = "Synced ($totalFavs favorites • ${mergedHistory.items.size} history)",
                    errorMessage = null
                )
                true
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Cloud sync failed for user_sync/$usernameKey: ${e.message}")
                _syncState.value = _syncState.value.copy(
                    isSyncing = false,
                    usernameKey = usernameKey,
                    errorMessage = e.message ?: "Sync failed",
                    statusMessage = "Offline — changes queued locally"
                )
                false
            }
        }
    }

    /**
     * Notifies that local Continue Watching progress was recorded/updated.
     * Throttled during active playback to protect Spark free-tier write quotas.
     */
    fun notifyHistoryUpdated(immediate: Boolean = false) {
        if (isApplyingCloudSync.get()) return
        scope.launch {
            val usernameKey = sanitizeUsernameKey(getActiveAccount()?.username) ?: return@launch
            mutatePendingDeltas(usernameKey) { it.copy(historyDirty = true) }
            if (!isSyncEnabled()) return@launch
            val now = System.currentTimeMillis()
            if (immediate) {
                scheduleDebouncedPush(delayMs = 1500L)
            } else if ((now - lastHistoryCloudPushMs) >= HISTORY_ACTIVE_MIN_INTERVAL_MS) {
                scheduleDebouncedPush(delayMs = 4000L)
            }
        }
    }

    /**
     * Records a Continue Watching item deletion tombstone so it is also removed on other devices.
     */
    fun notifyHistoryDeleted(streamId: Long, type: String) {
        if (isApplyingCloudSync.get() || !isSyncableHistoryType(type) || streamId <= 0L) return
        scope.launch {
            val usernameKey = sanitizeUsernameKey(getActiveAccount()?.username) ?: return@launch
            val key = historyItemKey(type, streamId)
            val now = System.currentTimeMillis()
            mutatePendingDeltas(usernameKey) { current ->
                current.copy(
                    deletedHistoryKeys = current.deletedHistoryKeys + (key to now),
                    historyDirty = true
                )
            }
            if (isSyncEnabled()) {
                scheduleDebouncedPush(delayMs = HISTORY_DELETE_PUSH_DEBOUNCE_MS)
            }
        }
    }

    /**
     * Records deletion tombstones for all locally cleared Continue Watching items.
     */
    fun notifyAllHistoryCleared(clearedEntries: List<PlaybackHistory>) {
        if (isApplyingCloudSync.get()) return
        scope.launch {
            val usernameKey = sanitizeUsernameKey(getActiveAccount()?.username) ?: return@launch
            val now = System.currentTimeMillis()
            val newTombstones = clearedEntries
                .filter { it.streamId > 0L && isSyncableHistoryType(it.type) }
                .associate { historyItemKey(it.type, it.streamId) to now }
            mutatePendingDeltas(usernameKey) { current ->
                current.copy(
                    deletedHistoryKeys = current.deletedHistoryKeys + newTombstones,
                    historyDirty = true
                )
            }
            if (isSyncEnabled()) {
                scheduleDebouncedPush(delayMs = HISTORY_DELETE_PUSH_DEBOUNCE_MS)
            }
        }
    }

    /**
     * Flushes any pending favorite or Continue Watching progress changes (e.g. when pausing/stopping
     * playback or moving the app to the background).
     */
    fun flushPendingChangesToCloud() {
        scope.launch {
            if (!isSyncEnabled()) return@launch
            val usernameKey = sanitizeUsernameKey(getActiveAccount()?.username) ?: return@launch
            captureLocalFavoriteChanges(usernameKey)
            val pending = loadPendingDeltas(usernameKey)
            if (pending.hasAnyChange()) {
                syncNow()
            }
        }
    }

    /**
     * Resets in-memory tracking on account logout / account switch (never deletes the user's cloud data).
     */
    fun onAccountClearedOrSwitched() {
        debouncedPushJob?.cancel()
        favoriteScanJob?.cancel()
        snapshotUsernameKey = null
        lastFavLiveIds = emptySet()
        lastFavMovieIds = emptySet()
        lastFavSeriesIds = emptySet()
        lastLaunchPullMs = 0L
        lastHistoryCloudPushMs = 0L
        _syncState.value = UserCloudSyncState(
            isEnabled = isSyncEnabled(),
            usernameKey = null,
            statusMessage = null,
            errorMessage = null
        )
    }

    private fun isSyncEnabled(): Boolean = controlPlaneRepository.currentConfig().cloudUserSyncEnabled

    private fun getActiveAccount(): XtreamAccount? = runCatching {
        accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
    }.getOrNull()

    private fun initializeLocalSnapshotsForActiveAccount() {
        val account = getActiveAccount()
        val key = sanitizeUsernameKey(account?.username)
        snapshotUsernameKey = key
        if (key != null) {
            lastFavLiveIds = queryFavoriteLiveIds()
            lastFavMovieIds = queryFavoriteMovieIds()
            lastFavSeriesIds = queryFavoriteSeriesIds()
            val lastSyncMs = prefs.getLong(KEY_LAST_SYNC_PREFIX + key, 0L)
            val totalFavs = lastFavLiveIds.size + lastFavMovieIds.size + lastFavSeriesIds.size
            val histCount = account?.let { queryLocalHistoryEntries(it.id).size } ?: 0
            _syncState.value = UserCloudSyncState(
                isEnabled = isSyncEnabled(),
                isSyncing = false,
                usernameKey = key,
                lastSyncedAtMs = lastSyncMs,
                syncedFavoritesCount = totalFavs,
                syncedHistoryCount = histCount,
                statusMessage = if (lastSyncMs > 0L) {
                    "Synced ($totalFavs favorites • $histCount history)"
                } else {
                    "Ready to sync for @$key"
                }
            )
        }
    }

    private fun refreshLocalFavoriteSnapshotsOnly() {
        val key = sanitizeUsernameKey(getActiveAccount()?.username) ?: return
        snapshotUsernameKey = key
        lastFavLiveIds = queryFavoriteLiveIds()
        lastFavMovieIds = queryFavoriteMovieIds()
        lastFavSeriesIds = queryFavoriteSeriesIds()
    }

    private fun attachFavoriteObservers() {
        fun onFavoriteBoxChanged() {
            if (isApplyingCloudSync.get() || isCatalogSyncRunning.get()) return
            favoriteScanJob?.cancel()
            favoriteScanJob = scope.launch {
                delay(FAVORITE_SCAN_DEBOUNCE_MS)
                if (isApplyingCloudSync.get() || isCatalogSyncRunning.get()) return@launch
                val usernameKey = sanitizeUsernameKey(getActiveAccount()?.username) ?: return@launch
                val changed = captureLocalFavoriteChanges(usernameKey)
                if (changed && isSyncEnabled()) {
                    scheduleDebouncedPush(delayMs = FAVORITE_PUSH_DEBOUNCE_MS)
                }
            }
        }

        boxSubscriptions += boxStore.subscribe(LiveStream::class.java).observer { onFavoriteBoxChanged() }
        boxSubscriptions += boxStore.subscribe(Movie::class.java).observer { onFavoriteBoxChanged() }
        boxSubscriptions += boxStore.subscribe(Series::class.java).observer { onFavoriteBoxChanged() }
    }

    private fun captureLocalFavoriteChanges(usernameKey: String): Boolean {
        val currentLive = queryFavoriteLiveIds()
        val currentMovies = queryFavoriteMovieIds()
        val currentSeries = queryFavoriteSeriesIds()

        if (snapshotUsernameKey != usernameKey) {
            snapshotUsernameKey = usernameKey
            lastFavLiveIds = currentLive
            lastFavMovieIds = currentMovies
            lastFavSeriesIds = currentSeries
            return false
        }

        val addedLive = currentLive - lastFavLiveIds
        val removedLive = lastFavLiveIds - currentLive
        val addedMovies = currentMovies - lastFavMovieIds
        val removedMovies = lastFavMovieIds - currentMovies
        val addedSeries = currentSeries - lastFavSeriesIds
        val removedSeries = lastFavSeriesIds - currentSeries

        if (addedLive.isEmpty() && removedLive.isEmpty() &&
            addedMovies.isEmpty() && removedMovies.isEmpty() &&
            addedSeries.isEmpty() && removedSeries.isEmpty()
        ) {
            return false
        }

        lastFavLiveIds = currentLive
        lastFavMovieIds = currentMovies
        lastFavSeriesIds = currentSeries

        mutatePendingDeltas(usernameKey) { prev ->
            prev.copy(
                addedLive = (prev.addedLive - removedLive) + addedLive,
                removedLive = (prev.removedLive - addedLive) + removedLive,
                addedMovies = (prev.addedMovies - removedMovies) + addedMovies,
                removedMovies = (prev.removedMovies - addedMovies) + removedMovies,
                addedSeries = (prev.addedSeries - removedSeries) + addedSeries,
                removedSeries = (prev.removedSeries - addedSeries) + removedSeries
            )
        }
        return true
    }

    private fun scheduleDebouncedPush(delayMs: Long) {
        debouncedPushJob?.cancel()
        debouncedPushJob = scope.launch {
            delay(delayMs)
            syncNow()
        }
    }

    private fun applyMergedStateLocally(
        accountId: Long,
        targetLiveFavs: Set<Long>,
        targetMovieFavs: Set<Long>,
        targetSeriesFavs: Set<Long>,
        targetHistory: CloudHistoryPayload
    ) {
        isApplyingCloudSync.set(true)
        try {
            boxStore.runInTx {
                // 1. Live favorites
                val currentLiveFavs = queryFavoriteLiveIds()
                val liveToAdd = targetLiveFavs - currentLiveFavs
                val liveToRemove = currentLiveFavs - targetLiveFavs
                if (liveToAdd.isNotEmpty() || liveToRemove.isNotEmpty()) {
                    val toPut = mutableListOf<LiveStream>()
                    liveBox.get(liveToAdd.toList()).forEach { item ->
                        if (!item.isFavorite) {
                            item.isFavorite = true
                            toPut.add(item)
                        }
                    }
                    liveBox.get(liveToRemove.toList()).forEach { item ->
                        if (item.isFavorite) {
                            item.isFavorite = false
                            toPut.add(item)
                        }
                    }
                    if (toPut.isNotEmpty()) liveBox.put(toPut)
                }

                // 2. Movie favorites
                val currentMovieFavs = queryFavoriteMovieIds()
                val moviesToAdd = targetMovieFavs - currentMovieFavs
                val moviesToRemove = currentMovieFavs - targetMovieFavs
                if (moviesToAdd.isNotEmpty() || moviesToRemove.isNotEmpty()) {
                    val toPut = mutableListOf<Movie>()
                    movieBox.get(moviesToAdd.toList()).forEach { item ->
                        if (!item.isFavorite) {
                            item.isFavorite = true
                            toPut.add(item)
                        }
                    }
                    movieBox.get(moviesToRemove.toList()).forEach { item ->
                        if (item.isFavorite) {
                            item.isFavorite = false
                            toPut.add(item)
                        }
                    }
                    if (toPut.isNotEmpty()) movieBox.put(toPut)
                }

                // 3. Series favorites
                val currentSeriesFavs = queryFavoriteSeriesIds()
                val seriesToAdd = targetSeriesFavs - currentSeriesFavs
                val seriesToRemove = currentSeriesFavs - targetSeriesFavs
                if (seriesToAdd.isNotEmpty() || seriesToRemove.isNotEmpty()) {
                    val toPut = mutableListOf<Series>()
                    seriesBox.get(seriesToAdd.toList()).forEach { item ->
                        if (!item.isFavorite) {
                            item.isFavorite = true
                            toPut.add(item)
                        }
                    }
                    seriesBox.get(seriesToRemove.toList()).forEach { item ->
                        if (item.isFavorite) {
                            item.isFavorite = false
                            toPut.add(item)
                        }
                    }
                    if (toPut.isNotEmpty()) seriesBox.put(toPut)
                }

                // 4. Continue Watching history
                val existingHistory = historyBox.all
                val existingByKey = existingHistory
                    .filter { isSyncableHistoryType(it.type) }
                    .associateBy { historyItemKey(it.type, it.streamId) }

                // Remove items deleted on another device
                val idsToRemove = mutableListOf<Long>()
                for ((key, row) in existingByKey) {
                    val deletedAt = targetHistory.deletedKeys[key] ?: 0L
                    if (deletedAt >= row.lastPlayedAt) {
                        idsToRemove.add(row.id)
                    }
                }
                if (idsToRemove.isNotEmpty()) {
                    historyBox.removeByIds(idsToRemove)
                }

                // Upsert merged history entries & reflect progress on Movie/Episode rows
                val historyToPut = mutableListOf<PlaybackHistory>()
                val moviesProgressToPut = mutableListOf<Movie>()
                val episodesProgressToPut = mutableListOf<Episode>()

                for (entry in targetHistory.items) {
                    val key = historyItemKey(entry.type, entry.streamId)
                    val existing = existingByKey[key]
                    val needsUpsert = existing == null ||
                        entry.lastPlayedAt > existing.lastPlayedAt ||
                        (entry.lastPlayedAt == existing.lastPlayedAt && entry.lastPositionMs > existing.lastPositionMs) ||
                        existing.providerId != accountId

                    if (needsUpsert) {
                        val row = PlaybackHistory(
                            id = existing?.id ?: 0L,
                            streamId = entry.streamId,
                            providerId = accountId,
                            name = entry.name.ifBlank { existing?.name.orEmpty() },
                            type = entry.type,
                            lastPositionMs = entry.lastPositionMs,
                            durationMs = entry.durationMs,
                            lastPlayedAt = entry.lastPlayedAt,
                            backdropUrl = entry.backdropUrl ?: existing?.backdropUrl,
                            posterUrl = entry.posterUrl ?: existing?.posterUrl,
                            seriesId = entry.seriesId ?: existing?.seriesId,
                            seasonNumber = entry.seasonNumber ?: existing?.seasonNumber,
                            episodeNumber = entry.episodeNumber ?: existing?.episodeNumber
                        )
                        historyToPut.add(row)
                    }

                    when (entry.type) {
                        "movie" -> {
                            movieBox.get(entry.streamId)?.let { movie ->
                                if (entry.lastPlayedAt > movie.lastWatchedAt ||
                                    (entry.lastPlayedAt == movie.lastWatchedAt && entry.lastPositionMs > movie.watchProgress)
                                ) {
                                    movie.watchProgress = entry.lastPositionMs
                                    movie.totalDuration = entry.durationMs
                                    movie.lastWatchedAt = entry.lastPlayedAt
                                    moviesProgressToPut.add(movie)
                                }
                            }
                        }
                        "series", "series_episode" -> {
                            episodeBox.get(entry.streamId)?.let { ep ->
                                if (entry.lastPlayedAt > ep.lastWatchedAt ||
                                    (entry.lastPlayedAt == ep.lastWatchedAt && entry.lastPositionMs > ep.watchProgress)
                                ) {
                                    ep.watchProgress = entry.lastPositionMs
                                    ep.totalDuration = entry.durationMs
                                    ep.lastWatchedAt = entry.lastPlayedAt
                                    episodesProgressToPut.add(ep)
                                }
                            }
                        }
                    }
                }

                if (historyToPut.isNotEmpty()) historyBox.put(historyToPut)
                if (moviesProgressToPut.isNotEmpty()) movieBox.put(moviesProgressToPut)
                if (episodesProgressToPut.isNotEmpty()) episodeBox.put(episodesProgressToPut)
            }
            cacheSyncedExtensions(targetHistory.items)
        } finally {
            isApplyingCloudSync.set(false)
        }
    }

    /**
     * Returns the cloud-synced container extension (e.g. `mkv`, `mp4`) for a Continue Watching item
     * if available, so playback on a freshly switched device uses the right extension immediately.
     */
    fun getCachedExtension(streamId: Long, type: String): String? {
        if (streamId <= 0L) return null
        val normalized = if (type == "series_episode") "series" else type.lowercase(Locale.US)
        val map = loadCachedExtensions()
        return map["${normalized}_$streamId"]
            ?: if (normalized == "series") map["series_episode_$streamId"] else null
    }

    private fun cacheSyncedExtensions(items: List<CloudHistoryEntry>) {
        val extMap = loadCachedExtensions().toMutableMap()
        var changed = false
        for (entry in items) {
            val ext = entry.containerExtension?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val key = historyItemKey(
                if (entry.type == "series_episode") "series" else entry.type,
                entry.streamId
            )
            if (extMap[key] != ext) {
                extMap[key] = ext
                changed = true
            }
        }
        if (changed) {
            val trimmed = extMap.entries.toList().takeLast(MAX_HISTORY_ITEMS * 2).associate { it.key to it.value }
            prefs.edit().putString(KEY_EXTENSION_CACHE, json.encodeToString(trimmed)).apply()
        }
    }

    private fun loadCachedExtensions(): Map<String, String> {
        val raw = prefs.getString(KEY_EXTENSION_CACHE, null) ?: return emptyMap()
        return runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    private fun queryFavoriteLiveIds(): Set<Long> = runCatching {
        liveBox.query(LiveStream_.isFavorite.equal(true)).build().use {
            it.property(LiveStream_.id).findLongs().toSet()
        }
    }.getOrDefault(emptySet())

    private fun queryFavoriteMovieIds(): Set<Long> = runCatching {
        movieBox.query(Movie_.isFavorite.equal(true)).build().use {
            it.property(Movie_.id).findLongs().toSet()
        }
    }.getOrDefault(emptySet())

    private fun queryFavoriteSeriesIds(): Set<Long> = runCatching {
        seriesBox.query(Series_.isFavorite.equal(true)).build().use {
            it.property(Series_.id).findLongs().toSet()
        }
    }.getOrDefault(emptySet())

    private fun queryLocalHistoryEntries(accountId: Long): List<CloudHistoryEntry> = runCatching {
        historyBox.query()
            .orderDesc(PlaybackHistory_.lastPlayedAt)
            .build().use { q ->
                q.find()
                    .asSequence()
                    .filter { it.streamId > 0L && (it.providerId == accountId || it.providerId > 0L) && isSyncableHistoryType(it.type) }
                    .take(MAX_HISTORY_ITEMS)
                    .map { row ->
                        val normalizedType = if (row.type == "series_episode") "series" else row.type
                        val resolvedExt = when (normalizedType) {
                            "movie" -> runCatching { movieBox.get(row.streamId)?.containerExtension }.getOrNull()
                            "series" -> runCatching { episodeBox.get(row.streamId)?.containerExtension }.getOrNull()
                            else -> null
                        }?.trim()?.takeIf { it.isNotEmpty() } ?: getCachedExtension(row.streamId, normalizedType)
                        CloudHistoryEntry(
                            streamId = row.streamId,
                            type = normalizedType,
                            name = row.name.take(160),
                            lastPositionMs = row.lastPositionMs.coerceAtLeast(0L),
                            durationMs = row.durationMs.coerceAtLeast(0L),
                            lastPlayedAt = row.lastPlayedAt.coerceAtLeast(0L),
                            posterUrl = row.posterUrl?.take(400),
                            backdropUrl = row.backdropUrl?.take(400),
                            seriesId = row.seriesId,
                            seasonNumber = row.seasonNumber,
                            episodeNumber = row.episodeNumber,
                            containerExtension = resolvedExt?.take(12)
                        )
                    }
                    .toList()
            }
    }.getOrDefault(emptyList())

    private suspend fun ensureAuthenticatedUid(): String? {
        return try {
            val current = firebaseAuth.currentUser
            if (current != null) return current.uid
            val result = firebaseAuth.signInAnonymously().await()
            result.user?.uid
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Primary Firebase Auth anonymous sign-in unavailable: ${e.message}")
            null
        }
    }

    private fun buildDeviceLabel(): String {
        val raw = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android" }
        return raw.take(64)
    }

    private fun loadPendingDeltas(usernameKey: String): PendingUserDeltas = synchronized(deltaLock) {
        val raw = prefs.getString(KEY_PENDING_PREFIX + usernameKey, null) ?: return PendingUserDeltas()
        runCatching { json.decodeFromString<PendingUserDeltas>(raw) }.getOrDefault(PendingUserDeltas())
    }

    private fun mutatePendingDeltas(usernameKey: String, transform: (PendingUserDeltas) -> PendingUserDeltas) {
        synchronized(deltaLock) {
            val updated = transform(loadPendingDeltas(usernameKey))
            prefs.edit().putString(KEY_PENDING_PREFIX + usernameKey, json.encodeToString(updated)).apply()
        }
    }

    private fun clearPendingDeltas(usernameKey: String) {
        synchronized(deltaLock) {
            prefs.edit().remove(KEY_PENDING_PREFIX + usernameKey).apply()
        }
    }
}
