package com.eliteprime.app.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, coroutine-friendly TTL cache with in-flight request coalescing for artwork URL probes.
 *
 * Prevents duplicate concurrent or repeated HEAD/GET probes when multiple catalog items or shelves
 * share the same provider poster/backdrop URL.
 */
internal class UrlProbeCache(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val positiveTtlMs: Long = DEFAULT_POSITIVE_TTL_MS,
    private val negativeTtlMs: Long = DEFAULT_NEGATIVE_TTL_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private data class Entry(
        val result: Boolean,
        val expiresAtMs: Long
    )

    private val cache = ConcurrentHashMap<String, Entry>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    suspend fun getOrProbe(url: String, probe: suspend () -> Boolean): Boolean {
        while (true) {
            val now = clockMs()
            cache[url]?.let { entry ->
                if (now < entry.expiresAtMs) return entry.result
                cache.remove(url, entry)
            }

            val newDeferred = CompletableDeferred<Boolean>()
            val existing = inFlight.putIfAbsent(url, newDeferred)
            if (existing != null) {
                try {
                    return existing.await()
                } catch (_: CancellationException) {
                    // Propagate if THIS caller was cancelled; if only the original prober was
                    // cancelled, loop so an active waiter can take over cleanly.
                    currentCoroutineContext().ensureActive()
                }
            } else {
                try {
                    val result = probe()
                    val finishedAt = clockMs()
                    val ttl = if (result) positiveTtlMs else negativeTtlMs
                    if (cache.size >= maxEntries) {
                        evictExpiredOrClear(finishedAt)
                    }
                    cache[url] = Entry(result = result, expiresAtMs = finishedAt + ttl)
                    inFlight.remove(url, newDeferred)
                    newDeferred.complete(result)
                    return result
                } catch (e: CancellationException) {
                    inFlight.remove(url, newDeferred)
                    newDeferred.cancel(e)
                    throw e
                } catch (t: Throwable) {
                    inFlight.remove(url, newDeferred)
                    newDeferred.completeExceptionally(t)
                    throw t
                } finally {
                    inFlight.remove(url, newDeferred)
                }
            }
        }
    }

    fun clear() {
        cache.clear()
    }

    private fun evictExpiredOrClear(nowMs: Long) {
        val iterator = cache.entries.iterator()
        while (iterator.hasNext()) {
            if (nowMs >= iterator.next().value.expiresAtMs) {
                iterator.remove()
            }
        }
        if (cache.size >= maxEntries) {
            cache.clear()
        }
    }

    companion object {
        const val DEFAULT_POSITIVE_TTL_MS: Long = 30L * 60L * 1000L // 30 minutes
        const val DEFAULT_NEGATIVE_TTL_MS: Long = 2L * 60L * 1000L  // 2 minutes
        const val DEFAULT_MAX_ENTRIES: Int = 1024
    }
}
