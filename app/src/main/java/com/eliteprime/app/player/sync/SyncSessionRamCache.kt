package com.eliteprime.app.player.sync

import java.util.Locale

/**
 * In-memory (RAM) snapshot of an active match audio-sync session for a primary live channel.
 * Preserved across channel leave/return and stream rebuffering within the same app process
 * (and automatically cleared when the process exits or the TTL expires).
 */
data class CachedSyncSession(
    val primaryChannelKey: String,
    val commentaryUrl: String,
    val commentaryName: String,
    val audioOffsetMs: Long,
    val primaryCorner: ScoreboardCorner? = null,
    val updatedAtElapsedMs: Long
)

/**
 * Pure-Kotlin, thread-safe bounded RAM cache for live match commentary sync sessions.
 *
 * Uses canonical stream path keys so returning to the same live channel (even after IPTV
 * backup host failover or query-token rotation) restores the commentary channel, corner hint,
 * and last known sync offset immediately.
 */
class SyncSessionRamCache(
    private val maxEntries: Int = 16,
    private val ttlMs: Long = DEFAULT_TTL_MS
) {
    companion object {
        // Covers a full match + halftime + extra time + penalties
        const val DEFAULT_TTL_MS: Long = 150L * 60L * 1000L // 2.5 hours

        private val NUMERIC_STREAM_SEGMENT_REGEX = Regex("""^(\d{2,})(?:\.[a-z0-9]+)?$""", RegexOption.IGNORE_CASE)

        /**
         * Derives a stable canonical channel key from a live stream URL so Xtream host failover
         * (e.g. `http://host1/live/user/pass/12345.ts` vs `http://host2/live/user/pass/12345.ts`)
         * resolves to the same RAM cache entry.
         */
        fun canonicalChannelKey(streamUrl: String?): String {
            val trimmed = streamUrl?.trim().orEmpty()
            if (trimmed.isEmpty()) return ""
            val withoutQuery = trimmed.substringBefore('?').substringBefore('#').trimEnd('/')
            val lastSegment = withoutQuery.substringAfterLast('/')
            val numericMatch = NUMERIC_STREAM_SEGMENT_REGEX.matchEntire(lastSegment)
            if (numericMatch != null) {
                return "stream_${numericMatch.groupValues[1]}"
            }
            return withoutQuery.lowercase(Locale.US)
        }
    }

    private val entries = LinkedHashMap<String, CachedSyncSession>(maxEntries + 1, 0.75f, true)

    @Synchronized
    fun put(
        primaryStreamUrl: String?,
        commentaryUrl: String,
        commentaryName: String,
        audioOffsetMs: Long,
        primaryCorner: ScoreboardCorner?,
        nowElapsedMs: Long
    ) {
        val key = canonicalChannelKey(primaryStreamUrl)
        if (key.isEmpty() || commentaryUrl.isBlank()) return

        pruneExpiredLocked(nowElapsedMs)
        entries[key] = CachedSyncSession(
            primaryChannelKey = key,
            commentaryUrl = commentaryUrl,
            commentaryName = commentaryName,
            audioOffsetMs = audioOffsetMs,
            primaryCorner = primaryCorner,
            updatedAtElapsedMs = nowElapsedMs
        )
        while (entries.size > maxEntries) {
            val eldestKey = entries.entries.firstOrNull()?.key ?: break
            entries.remove(eldestKey)
        }
    }

    @Synchronized
    fun get(primaryStreamUrl: String?, nowElapsedMs: Long): CachedSyncSession? {
        val key = canonicalChannelKey(primaryStreamUrl)
        if (key.isEmpty()) return null
        val entry = entries[key] ?: return null
        val ageMs = nowElapsedMs - entry.updatedAtElapsedMs
        if (ageMs < 0L || ageMs > ttlMs) {
            entries.remove(key)
            return null
        }
        return entry
    }

    @Synchronized
    fun remove(primaryStreamUrl: String?) {
        val key = canonicalChannelKey(primaryStreamUrl)
        if (key.isEmpty()) return
        entries.remove(key)
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }

    @Synchronized
    fun size(): Int = entries.size

    private fun pruneExpiredLocked(nowElapsedMs: Long) {
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            val ageMs = nowElapsedMs - entry.updatedAtElapsedMs
            if (ageMs < 0L || ageMs > ttlMs) {
                iterator.remove()
            }
        }
    }
}
