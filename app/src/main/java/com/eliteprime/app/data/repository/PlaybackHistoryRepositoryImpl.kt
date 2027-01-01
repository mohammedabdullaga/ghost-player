package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.PlaybackHistory_
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Episode
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.personalization.TastePersonalizationRepository
import com.eliteprime.app.domain.model.ProfileHistoryRecord
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.kotlin.query
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackHistoryRepositoryImpl @Inject constructor(
    private val boxStore: BoxStore,
    private val userCloudSyncRepository: UserCloudSyncRepository,
    private val tastePersonalizationRepository: TastePersonalizationRepository,
    private val profileRepository: ProfileRepository
) : PlaybackHistoryRepository {
    
    private val historyBox = boxStore.boxFor(PlaybackHistory::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val episodeBox = boxStore.boxFor(Episode::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    private val pendingUpdates = ConcurrentHashMap<String, PlaybackHistory>()
    private val _pendingUpdatesFlow = MutableStateFlow<Map<String, PlaybackHistory>>(emptyMap())

    init {
        repositoryScope.launch {
            // Cleanup legacy/invalid records from previous bugs
            runCatching { historyBox.query().equal(PlaybackHistory_.providerId, 0L).build().use { it.remove() } }
            
            while (true) {
                delay(30000)
                runCatching { flushPendingUpdates() }
            }
        }
    }

    private fun generateKey(streamId: Long, type: String, providerId: Long): String {
        return "${providerId}_${type}_$streamId"
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun getRecentlyWatched(limit: Int): Flow<List<PlaybackHistory>> {
        val dbFlow = historyBox.query().orderDesc(PlaybackHistory_.lastPlayedAt).build().flow()

        return combine(dbFlow, _pendingUpdatesFlow, profileRepository.activeProfile) { dbList, pending, activeProfile ->
            val allItems = mutableListOf<PlaybackHistory>()
            if (activeProfile.isDefaultMain()) {
                allItems.addAll(dbList)

                val pendingItems = runCatching {
                    synchronized(pendingUpdates) { ArrayList(pending.values) }
                }.getOrDefault(emptyList())

                pendingItems.forEach { pendingItem ->
                    val existingIndex = allItems.indexOfFirst { it.streamId == pendingItem.streamId && it.type == pendingItem.type }
                    if (existingIndex >= 0) {
                        allItems[existingIndex] = pendingItem
                    } else {
                        allItems.add(pendingItem)
                    }
                }
            } else {
                activeProfile.historyRecords.forEach { rec ->
                    allItems.add(rec.toPlaybackHistory())
                }
            }

            // Deduplicate: If multiple items belong to the same series, only keep the latest one
            val groupedBySeriesOrMovie = mutableMapOf<String, PlaybackHistory>()
            allItems.sortedByDescending { it.lastPlayedAt }.forEach { item ->
                // Filter out invalid/incomplete records and non-VOD content (live / catchup)
                if (item.providerId == 0L) return@forEach
                if (item.type == "live" || item.type == "catchup") return@forEach
                if (item.type == "series" && (item.seriesId == null || item.seriesId == 0L)) return@forEach

                val groupKey = if (item.seriesId != null && item.seriesId != 0L) {
                    "series_${item.seriesId}"
                } else {
                    "${item.type}_${item.streamId}"
                }

                if (!groupedBySeriesOrMovie.containsKey(groupKey)) {
                    groupedBySeriesOrMovie[groupKey] = item
                }
            }

            groupedBySeriesOrMovie.values
                .sortedByDescending { it.lastPlayedAt }
                .take(limit)
        }
    }

    private fun isSameHistoryType(a: String, b: String): Boolean {
        if (a == b) return true
        return (a == "series" || a == "series_episode") && (b == "series" || b == "series_episode")
    }

    private fun findDbEntry(streamId: Long, type: String, providerId: Long): PlaybackHistory? {
        return runCatching {
            historyBox.query()
                .equal(PlaybackHistory_.streamId, streamId)
                .build().use { q ->
                    val matches = q.find().filter { isSameHistoryType(it.type, type) }
                    matches.firstOrNull { it.providerId == providerId } ?: matches.firstOrNull()
                }
        }.getOrNull()
    }

    override suspend fun getPlaybackHistory(streamId: Long, type: String, providerId: Long): PlaybackHistory? {
        if (!profileRepository.activeProfile.value.isDefaultMain()) {
            return profileRepository.findActiveHistoryRecord(streamId, type)?.toPlaybackHistory()
        }

        val key = generateKey(streamId, type, providerId)
        val pending = synchronized(pendingUpdates) {
            pendingUpdates[key]
                ?: pendingUpdates.values.firstOrNull {
                    it.streamId == streamId && isSameHistoryType(it.type, type) && it.providerId == providerId
                }
        }
        val dbEntry = findDbEntry(streamId, type, providerId)

        if (pending != null) {
            if (pending.id == 0L && dbEntry != null) {
                pending.id = dbEntry.id
            }
            return pending
        }
        return dbEntry
    }

    override suspend fun recordPlayback(history: PlaybackHistory) = withContext(Dispatchers.IO) {
        if (!profileRepository.activeProfile.value.isDefaultMain()) {
            if (history.type != "live" && history.type != "catchup") {
                val base = profileRepository.findActiveHistoryRecord(history.streamId, history.type)
                val merged = if (base != null) {
                    history.copy(
                        name = history.name.ifBlank { base.name },
                        posterUrl = history.posterUrl?.takeIf { it.isNotBlank() } ?: base.posterUrl,
                        backdropUrl = history.backdropUrl?.takeIf { it.isNotBlank() } ?: base.backdropUrl,
                        seriesId = history.seriesId?.takeIf { it > 0L } ?: base.seriesId,
                        seasonNumber = history.seasonNumber?.takeIf { it > 0 } ?: base.seasonNumber,
                        episodeNumber = history.episodeNumber?.takeIf { it > 0 } ?: base.episodeNumber,
                        lastPositionMs = if (history.lastPositionMs > 0L) history.lastPositionMs else base.lastPositionMs,
                        durationMs = if (history.durationMs > 0L) history.durationMs else base.durationMs
                    )
                } else {
                    history
                }
                profileRepository.upsertHistoryRecord(ProfileHistoryRecord.fromPlaybackHistory(merged))
                emitTasteWatchSignal(merged)
            }
            return@withContext
        }

        val key = generateKey(history.streamId, history.type, history.providerId)
        val existing = getPlaybackHistory(history.streamId, history.type, history.providerId)
        val dbEntry = findDbEntry(history.streamId, history.type, history.providerId)
        val base = existing ?: dbEntry

        if (base != null) {
            history.id = if (base.id != 0L) base.id else (dbEntry?.id ?: 0L)
            // Preserve metadata if missing in new record (crucial for cross-device synced series before episodes hydrate)
            if (history.name.isBlank() && base.name.isNotBlank()) history.name = base.name
            if (history.posterUrl.isNullOrBlank()) history.posterUrl = base.posterUrl
            if (history.backdropUrl.isNullOrBlank()) history.backdropUrl = base.backdropUrl
            if (history.seriesId == null || history.seriesId == 0L) history.seriesId = base.seriesId
            if (history.seasonNumber == null || history.seasonNumber == 0) history.seasonNumber = base.seasonNumber
            if (history.episodeNumber == null || history.episodeNumber == 0) history.episodeNumber = base.episodeNumber
            if (history.lastPositionMs == 0L) history.lastPositionMs = base.lastPositionMs
            if (history.durationMs == 0L) history.durationMs = base.durationMs
        }

        historyBox.put(history)
        syncProgressToContent(history)
        synchronized(pendingUpdates) {
            pendingUpdates.remove(key)
            _pendingUpdatesFlow.value = pendingUpdates.toMap()
        }
        if (history.type != "live" && history.type != "catchup") {
            userCloudSyncRepository.notifyHistoryUpdated(immediate = false)
        }
    }

    override suspend fun updateResumePosition(
        streamId: Long,
        type: String,
        providerId: Long,
        positionMs: Long,
        durationMs: Long
    ) {
        if (!profileRepository.activeProfile.value.isDefaultMain()) {
            if (type != "live" && type != "catchup") {
                val base = profileRepository.findActiveHistoryRecord(streamId, type)
                val updated = (base ?: ProfileHistoryRecord(
                    streamId = streamId,
                    type = type,
                    providerId = providerId
                )).copy(
                    lastPositionMs = positionMs,
                    durationMs = durationMs,
                    lastPlayedAt = System.currentTimeMillis()
                )
                profileRepository.upsertHistoryRecord(updated)
                emitTasteWatchSignal(updated.toPlaybackHistory())
            }
            return
        }

        val key = generateKey(streamId, type, providerId)
        val existing = getPlaybackHistory(streamId, type, providerId)
        
        val item = if (existing != null) {
            existing.copy(lastPositionMs = positionMs, durationMs = durationMs, lastPlayedAt = System.currentTimeMillis())
        } else {
            PlaybackHistory(
                streamId = streamId,
                type = type,
                providerId = providerId,
                lastPositionMs = positionMs,
                durationMs = durationMs,
                lastPlayedAt = System.currentTimeMillis()
            )
        }
        
        if (item.id != 0L) {
            runCatching { historyBox.put(item) }
        }
        syncProgressToContent(item)
        synchronized(pendingUpdates) {
            pendingUpdates[key] = item
            _pendingUpdatesFlow.value = pendingUpdates.toMap()
        }
    }

    private fun syncProgressToContent(history: PlaybackHistory) {
        when (history.type) {
            "movie" -> {
                val movie = movieBox.get(history.streamId)
                if (movie != null) {
                    movie.watchProgress = history.lastPositionMs
                    movie.totalDuration = history.durationMs
                    movie.lastWatchedAt = history.lastPlayedAt
                    movieBox.put(movie)
                }
            }
            "series", "series_episode" -> {
                episodeBox.get(history.streamId)?.let { ep ->
                    ep.watchProgress = history.lastPositionMs
                    ep.totalDuration = history.durationMs
                    ep.lastWatchedAt = history.lastPlayedAt
                    episodeBox.put(ep)
                }
            }
        }
        emitTasteWatchSignal(history)
    }

    private fun emitTasteWatchSignal(history: PlaybackHistory) {
        when (history.type) {
            "movie" -> {
                val movie = movieBox.get(history.streamId)
                tastePersonalizationRepository.recordWatchSignalAsync(
                    streamId = history.streamId,
                    contentType = "movie",
                    title = movie?.name ?: history.name,
                    categoryName = movie?.category?.target?.categoryName.orEmpty(),
                    rawGenre = movie?.genre.orEmpty(),
                    watchDurationMs = history.lastPositionMs,
                    totalDurationMs = history.durationMs,
                    tmdbId = movie?.tmdbId?.toInt() ?: 0
                )
            }
            "series", "series_episode" -> {
                val targetSeriesId = history.seriesId?.takeIf { it > 0L } ?: history.streamId
                val series = seriesBox.get(targetSeriesId)
                tastePersonalizationRepository.recordWatchSignalAsync(
                    streamId = targetSeriesId,
                    contentType = "series",
                    title = series?.name ?: history.name,
                    categoryName = series?.category?.target?.categoryName.orEmpty(),
                    rawGenre = series?.genre.orEmpty(),
                    watchDurationMs = history.lastPositionMs,
                    totalDurationMs = history.durationMs,
                    tmdbId = series?.tmdbId?.toInt() ?: 0
                )
            }
        }
    }

    override suspend fun deleteHistory(streamId: Long, type: String, providerId: Long) = withContext(Dispatchers.IO) {
        if (!profileRepository.activeProfile.value.isDefaultMain()) {
            profileRepository.deleteActiveHistoryRecord(streamId, type)
            return@withContext
        }
        val key = generateKey(streamId, type, providerId)
        synchronized(pendingUpdates) {
            pendingUpdates.remove(key)
            _pendingUpdatesFlow.value = pendingUpdates.toMap()
        }
        
        val entity = findDbEntry(streamId, type, providerId)
            
        if (entity != null) {
            historyBox.remove(entity.id)
        }
        userCloudSyncRepository.notifyHistoryDeleted(streamId, type)
    }

    override suspend fun clearAll() = withContext(Dispatchers.IO) {
        if (!profileRepository.activeProfile.value.isDefaultMain()) {
            profileRepository.clearActiveHistoryRecords()
            return@withContext
        }
        val cleared = runCatching { historyBox.all }.getOrDefault(emptyList())
        synchronized(pendingUpdates) {
            pendingUpdates.clear()
            _pendingUpdatesFlow.value = emptyMap()
        }
        historyBox.removeAll()
        userCloudSyncRepository.notifyAllHistoryCleared(cleared)
    }

    private fun flushPendingUpdates() {
        if (pendingUpdates.isEmpty()) return
        
        runCatching {
            val items = synchronized(pendingUpdates) {
                ArrayList(pendingUpdates.values)
            }
            if (items.isEmpty()) return
            
            historyBox.put(items)
            items.forEach { item ->
                syncProgressToContent(item)
                val key = generateKey(item.streamId, item.type, item.providerId)
                synchronized(pendingUpdates) {
                    val current = pendingUpdates[key]
                    if (current != null && current.lastPlayedAt <= item.lastPlayedAt) {
                        pendingUpdates.remove(key)
                    }
                }
            }
            _pendingUpdatesFlow.value = synchronized(pendingUpdates) { pendingUpdates.toMap() }
            if (items.any { it.type != "live" && it.type != "catchup" }) {
                userCloudSyncRepository.notifyHistoryUpdated(immediate = false)
            }
        }.onFailure { e ->
            Log.e("PlaybackHistoryRepo", "Error flushing pending updates", e)
        }
    }
}
