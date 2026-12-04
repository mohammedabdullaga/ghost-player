package com.eliteprime.app.data.repository

import android.content.Context
import android.util.Log
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.LocalTrendingMedia
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.TrendingMediaItem
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrendingMediaRepository @Inject constructor(
    private val firestore: FirebaseFirestore,
    private val firebaseAuth: FirebaseAuth,
    private val boxStore: BoxStore,
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "TrendingMediaRepo"
        private const val COLLECTION_TRENDING = "trending_media"
        private const val PREFS_NAME = "trending_media_dedupe_prefs"
        private const val KEY_PREFIX = "last_logged_"

        const val DEDUPE_WINDOW_MS = 24L * 60L * 60L * 1000L       // 24 hours per device
        const val WEEKLY_ACTIVE_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L // 7-day rolling window
        const val MEMORY_CACHE_TTL_MS = 15L * 60L * 1000L          // 15 minutes shared cache
        const val CONTINUOUS_WATCH_THRESHOLD_SECONDS = 180         // 3 minutes
        const val MIN_UNIQUE_VIEWERS_FOR_TRENDING = 3              // At least 3 different people must watch
        const val MAX_TRACKED_VIEWER_UIDS = 200
        private const val FIRESTORE_FETCH_LIMIT = 100L
        private const val FIRESTORE_TIMEOUT_MS = 4_000L

        /**
         * Returns true if [lastWatchedAtMs] is within the active rolling 7-day window.
         * Items not watched for over 7 days automatically drop off the weekly trending chart.
         */
        fun isWithinWeeklyWindow(
            lastWatchedAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (lastWatchedAtMs <= 0L) return false
            return (nowMs - lastWatchedAtMs) < WEEKLY_ACTIVE_WINDOW_MS
        }

        /**
         * A title only counts as Trending when:
         *  1. At least [MIN_UNIQUE_VIEWERS_FOR_TRENDING] (3) different users watched it, AND
         *  2. It was watched within the active 7-day rolling window.
         */
        fun qualifiesAsTrending(
            uniqueViewersCount: Int,
            lastWatchedAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            return uniqueViewersCount >= MIN_UNIQUE_VIEWERS_FOR_TRENDING &&
                isWithinWeeklyWindow(lastWatchedAtMs, nowMs)
        }

        internal fun normalizeTitleKey(rawTitle: String): String {
            val (cleaned, _) = TheIntroDbRepository.cleanTitleForTmdbSearch(rawTitle)
            return cleaned.lowercase(Locale.US)
                .replace(Regex("""[^\p{L}\p{Nd}]+"""), " ")
                .trim()
        }

        internal fun resolveLocalMoviesFromList(
            items: List<TrendingMediaItem>,
            movies: List<Movie>
        ): List<LocalTrendingMedia<Movie>> {
            val moviesByTmdb = movies.filter { it.tmdbId > 0L }.associateBy { it.tmdbId }
            val moviesByCleanTitle by lazy { movies.associateBy { normalizeTitleKey(it.name) } }
            val seenIds = HashSet<Long>()
            return items.filter { it.isMovie }.mapNotNull { item ->
                val matched = moviesByTmdb[item.tmdbId.toLong()]
                    ?: moviesByCleanTitle[normalizeTitleKey(item.title)]
                if (matched != null && seenIds.add(matched.id)) {
                    LocalTrendingMedia(
                        media = matched,
                        viewsCount = item.viewsCount,
                        uniqueViewersCount = item.uniqueViewersCount
                    )
                } else null
            }
        }

        internal fun resolveLocalSeriesFromList(
            items: List<TrendingMediaItem>,
            seriesList: List<Series>
        ): List<LocalTrendingMedia<Series>> {
            val seriesByTmdb = seriesList.filter { it.tmdbId > 0L }.associateBy { it.tmdbId }
            val seriesByCleanTitle by lazy { seriesList.associateBy { normalizeTitleKey(it.name) } }
            val seenIds = HashSet<Long>()
            return items.filter { !it.isMovie }.mapNotNull { item ->
                val matched = seriesByTmdb[item.tmdbId.toLong()]
                    ?: seriesByCleanTitle[normalizeTitleKey(item.title)]
                if (matched != null && seenIds.add(matched.id)) {
                    LocalTrendingMedia(
                        media = matched,
                        viewsCount = item.viewsCount,
                        uniqueViewersCount = item.uniqueViewersCount
                    )
                } else null
            }
        }

        internal fun resolveLocalHomeItemsFromLists(
            items: List<TrendingMediaItem>,
            movies: List<Movie>,
            seriesList: List<Series>
        ): List<LocalTrendingMedia<Any>> {
            val moviesByTmdb = movies.filter { it.tmdbId > 0L }.associateBy { it.tmdbId }
            val seriesByTmdb = seriesList.filter { it.tmdbId > 0L }.associateBy { it.tmdbId }
            val moviesByCleanTitle by lazy { movies.associateBy { normalizeTitleKey(it.name) } }
            val seriesByCleanTitle by lazy { seriesList.associateBy { normalizeTitleKey(it.name) } }
            val seenMovieIds = HashSet<Long>()
            val seenSeriesIds = HashSet<Long>()

            return items.mapNotNull { item ->
                if (item.isMovie) {
                    val matched = moviesByTmdb[item.tmdbId.toLong()]
                        ?: moviesByCleanTitle[normalizeTitleKey(item.title)]
                    if (matched != null && seenMovieIds.add(matched.id)) {
                        LocalTrendingMedia<Any>(
                            media = matched,
                            viewsCount = item.viewsCount,
                            uniqueViewersCount = item.uniqueViewersCount
                        )
                    } else null
                } else {
                    val matched = seriesByTmdb[item.tmdbId.toLong()]
                        ?: seriesByCleanTitle[normalizeTitleKey(item.title)]
                    if (matched != null && seenSeriesIds.add(matched.id)) {
                        LocalTrendingMedia<Any>(
                            media = matched,
                            viewsCount = item.viewsCount,
                            uniqueViewersCount = item.uniqueViewersCount
                        )
                    } else null
                }
            }
        }

        internal fun resolveAgainstLists(
            items: List<TrendingMediaItem>,
            movies: List<Movie>,
            seriesList: List<Series>
        ): List<ResolvedTrendingMedia> {
            val moviesByTmdb = movies.filter { it.tmdbId > 0L }.associateBy { it.tmdbId }
            val seriesByTmdb = seriesList.filter { it.tmdbId > 0L }.associateBy { it.tmdbId }

            val moviesByCleanTitle by lazy {
                movies.associateBy { normalizeTitleKey(it.name) }
            }
            val seriesByCleanTitle by lazy {
                seriesList.associateBy { normalizeTitleKey(it.name) }
            }

            return items.map { item ->
                if (item.isMovie) {
                    val matched = moviesByTmdb[item.tmdbId.toLong()]
                        ?: moviesByCleanTitle[normalizeTitleKey(item.title)]
                    ResolvedTrendingMedia(
                        item = item,
                        localMovieId = matched?.id,
                        localTitle = matched?.name,
                        localPosterUrl = matched?.streamIcon
                    )
                } else {
                    val matched = seriesByTmdb[item.tmdbId.toLong()]
                        ?: seriesByCleanTitle[normalizeTitleKey(item.title)]
                    ResolvedTrendingMedia(
                        item = item,
                        localSeriesId = matched?.id,
                        localTitle = matched?.name,
                        localPosterUrl = matched?.cover
                    )
                }
            }
        }
    }

    private val dedupePrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // Shared in-memory cache of active weekly Firestore items (reused across Home, Movies, Series & Radar)
    @Volatile
    private var cachedWeeklyRawItems: List<TrendingMediaItem>? = null

    @Volatile
    private var cachedWeeklyFetchedAtMs: Long = 0L

    fun buildMediaId(type: String, tmdbId: Int): String = "${type}_$tmdbId"

    internal fun shouldLogWatchView(mediaId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val lastLogged = dedupePrefs.getLong(KEY_PREFIX + mediaId, 0L)
        if (lastLogged <= 0L) return true
        return (nowMs - lastLogged) >= DEDUPE_WINDOW_MS
    }

    internal fun markWatchViewLogged(mediaId: String, nowMs: Long = System.currentTimeMillis()) {
        dedupePrefs.edit().putLong(KEY_PREFIX + mediaId, nowMs).apply()
    }

    fun invalidateMemoryCache() {
        cachedWeeklyRawItems = null
        cachedWeeklyFetchedAtMs = 0L
    }

    /**
     * Atomically records a watch view on `trending_media/{type}_{tmdbId}` after >3 continuous minutes
     * of playback:
     * - If the doc doesn't exist: creates it with `views_count = 1`.
     * - If active (watched within last 7 days): increments `views_count` by `+1` and refreshes `last_watched_at`.
     * - If inactive for >7 days: resets `views_count = 1` and refreshes `last_watched_at` so stale titles
     *   restart cleanly in the current weekly window.
     * Locally deduplicated to at most once per mediaId per 24 hours per device.
     */
    suspend fun recordWatchView(
        tmdbId: Int,
        type: String, // "movie" or "tv"
        title: String,
        posterPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || type !in setOf("movie", "tv")) {
            Log.d(TAG, "Ignoring watch view: invalid tmdbId=$tmdbId or type=$type")
            return@withContext false
        }

        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) return@withContext false
        val cleanPoster = posterPath.trim().take(500)

        val mediaId = buildMediaId(type, tmdbId)
        val nowMs = System.currentTimeMillis()
        if (!shouldLogWatchView(mediaId, nowMs)) {
            Log.d(TAG, "Skipping trending increment for $mediaId (already logged within 24h)")
            return@withContext false
        }

        try {
            // Ensure silent Anonymous Auth is active before writing (required by firestore.rules)
            if (firebaseAuth.currentUser == null) {
                firebaseAuth.signInAnonymously().await()
            }
            val currentUid = firebaseAuth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: return@withContext false

            val docRef = firestore.collection(COLLECTION_TRENDING).document(mediaId)
            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    val createPayload = hashMapOf(
                        "tmdb_id" to tmdbId,
                        "type" to type,
                        "title" to cleanTitle,
                        "poster_path" to cleanPoster,
                        "views_count" to 1,
                        "unique_viewers_count" to 1,
                        "viewer_uids" to listOf(currentUid),
                        "last_watched_at" to FieldValue.serverTimestamp()
                    )
                    transaction.set(docRef, createPayload)
                } else {
                    val existingLastWatchedMs = when (val rawTs = snapshot.get("last_watched_at")) {
                        is Timestamp -> rawTs.toDate().time
                        is Number -> rawTs.toLong()
                        else -> 0L
                    }
                    if (isWithinWeeklyWindow(existingLastWatchedMs, nowMs)) {
                        @Suppress("UNCHECKED_CAST")
                        val existingUids = (snapshot.get("viewer_uids") as? List<*>)
                            ?.mapNotNull { it as? String }
                            ?.filter { it.isNotBlank() }
                            .orEmpty()
                        val updatedUids = if (currentUid !in existingUids && existingUids.size < MAX_TRACKED_VIEWER_UIDS) {
                            existingUids + currentUid
                        } else {
                            existingUids
                        }
                        transaction.update(
                            docRef,
                            mapOf(
                                "views_count" to FieldValue.increment(1),
                                "unique_viewers_count" to updatedUids.size,
                                "viewer_uids" to updatedUids,
                                "last_watched_at" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        // Inactive for 7+ days -> reset weekly counters and distinct viewer set
                        transaction.update(
                            docRef,
                            mapOf(
                                "views_count" to 1,
                                "unique_viewers_count" to 1,
                                "viewer_uids" to listOf(currentUid),
                                "last_watched_at" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()

            markWatchViewLogged(mediaId, nowMs)
            invalidateMemoryCache()
            Log.i(TAG, "Recorded weekly trending watch view for $mediaId ('$cleanTitle', uid=${currentUid.take(6)}…)")
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Failed to record trending watch view for $mediaId: ${e.message}")
            false
        }
    }

    /**
     * Fetches active weekly trending items from Cloud Firestore (`last_watched_at >= now - 7 days`),
     * sorted by `views_count` descending (then `last_watched_at` descending).
     * Shared across Home, Movies, Series, and Radar via a 15-minute in-memory cache.
     */
    private suspend fun fetchActiveWeeklyRawItems(forceRefresh: Boolean = false): List<TrendingMediaItem> =
        withContext(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val existing = cachedWeeklyRawItems
            if (!forceRefresh && existing != null && (nowMs - cachedWeeklyFetchedAtMs) < MEMORY_CACHE_TTL_MS) {
                return@withContext existing.filter {
                    qualifiesAsTrending(it.uniqueViewersCount, it.lastWatchedAtMs, nowMs)
                }
            }

            val cutoffTimestamp = Timestamp(Date(nowMs - WEEKLY_ACTIVE_WINDOW_MS))
            val freshItems = try {
                val query = firestore.collection(COLLECTION_TRENDING)
                    .whereGreaterThanOrEqualTo("last_watched_at", cutoffTimestamp)
                    .orderBy("last_watched_at", Query.Direction.DESCENDING)
                    .limit(FIRESTORE_FETCH_LIMIT)
                val snapshot = withTimeoutOrNull(FIRESTORE_TIMEOUT_MS) {
                    if (forceRefresh) {
                        try {
                            query.get(Source.SERVER).await()
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (_: Exception) {
                            query.get().await()
                        }
                    } else {
                        query.get().await()
                    }
                } ?: return@withContext existing.orEmpty()

                snapshot.documents.mapNotNull { doc ->
                    val tmdbId = (doc.getLong("tmdb_id") ?: 0L).toInt()
                    val type = doc.getString("type").orEmpty()
                    val title = doc.getString("title").orEmpty()
                    if (tmdbId <= 0 || title.isBlank() || type !in setOf("movie", "tv")) {
                        return@mapNotNull null
                    }
                    val posterPath = doc.getString("poster_path").orEmpty()
                    val viewsCount = doc.getLong("views_count") ?: 0L
                    val viewerUidsSize = (doc.get("viewer_uids") as? List<*>)?.size ?: 0
                    val uniqueViewers = maxOf(
                        (doc.getLong("unique_viewers_count") ?: 0L).toInt(),
                        viewerUidsSize
                    )
                    val lastWatchedMs = when (val rawTs = doc.get("last_watched_at")) {
                        is Timestamp -> rawTs.toDate().time
                        is Number -> rawTs.toLong()
                        else -> 0L
                    }
                    if (!qualifiesAsTrending(uniqueViewers, lastWatchedMs, nowMs)) {
                        return@mapNotNull null
                    }
                    TrendingMediaItem(
                        mediaId = doc.id,
                        tmdbId = tmdbId,
                        type = type,
                        title = title,
                        posterPath = posterPath,
                        viewsCount = viewsCount,
                        lastWatchedAtMs = lastWatchedMs,
                        uniqueViewersCount = uniqueViewers
                    )
                }.sortedWith(
                    compareByDescending<TrendingMediaItem> { it.uniqueViewersCount }
                        .thenByDescending { it.viewsCount }
                        .thenByDescending { it.lastWatchedAtMs }
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Failed to fetch weekly trending_media from Firestore: ${e.message}")
                return@withContext existing.orEmpty()
            }

            cachedWeeklyRawItems = freshItems
            cachedWeeklyFetchedAtMs = nowMs
            freshItems
        }

    /**
     * Fetches the top weekly trending movies & series ordered by `views_count` descending
     * and resolves each item against the user's loaded ObjectBox catalog.
     */
    suspend fun getTopTrending(
        limit: Int = 40,
        forceRefresh: Boolean = false
    ): List<ResolvedTrendingMedia> = withContext(Dispatchers.IO) {
        val items = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh).take(limit)
        if (items.isEmpty()) return@withContext emptyList()
        resolveAgainstLocalCatalog(items)
    }

    /**
     * Returns weekly trending Movies resolved directly to local [Movie] entities
     * paired with their view counts for the Movies page row.
     */
    suspend fun getTopTrendingLocalMovies(
        limit: Int = 20,
        forceRefresh: Boolean = false
    ): List<LocalTrendingMedia<Movie>> = withContext(Dispatchers.IO) {
        val movieItems = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh)
            .filter { it.isMovie }
        if (movieItems.isEmpty()) return@withContext emptyList()

        try {
            val movies = runCatching { boxStore.boxFor(Movie::class.java).all }.getOrDefault(emptyList())
            resolveLocalMoviesFromList(movieItems, movies).take(limit)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    /**
     * Returns weekly trending Series resolved directly to local [Series] entities
     * paired with their view counts for the Series page row.
     */
    suspend fun getTopTrendingLocalSeries(
        limit: Int = 20,
        forceRefresh: Boolean = false
    ): List<LocalTrendingMedia<Series>> = withContext(Dispatchers.IO) {
        val seriesItems = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh)
            .filter { !it.isMovie }
        if (seriesItems.isEmpty()) return@withContext emptyList()

        try {
            val seriesList = runCatching { boxStore.boxFor(Series::class.java).all }.getOrDefault(emptyList())
            resolveLocalSeriesFromList(seriesItems, seriesList).take(limit)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    /**
     * Returns combined weekly trending Movies & Series resolved to local [Movie] / [Series]
     * entities paired with their view counts for the Home screen quick-access row.
     */
    suspend fun getTopTrendingLocalHomeItems(
        limit: Int = 20,
        forceRefresh: Boolean = false
    ): List<LocalTrendingMedia<Any>> = withContext(Dispatchers.IO) {
        val items = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh)
        if (items.isEmpty()) return@withContext emptyList()

        try {
            val movies = runCatching { boxStore.boxFor(Movie::class.java).all }.getOrDefault(emptyList())
            val seriesList = runCatching { boxStore.boxFor(Series::class.java).all }.getOrDefault(emptyList())
            resolveLocalHomeItemsFromLists(items, movies, seriesList).take(limit)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    internal fun resolveAgainstLocalCatalog(items: List<TrendingMediaItem>): List<ResolvedTrendingMedia> {
        return try {
            val movies = runCatching { boxStore.boxFor(Movie::class.java).all }.getOrDefault(emptyList())
            val seriesList = runCatching { boxStore.boxFor(Series::class.java).all }.getOrDefault(emptyList())
            resolveAgainstLists(items, movies, seriesList)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }
}
