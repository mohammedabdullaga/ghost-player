package com.eliteprime.app.data.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class UrlProbeCacheTest {

    @Test
    fun concurrentProbesForSameUrlCoalesceIntoSingleNetworkCall() = runBlocking {
        val cache = UrlProbeCache()
        val probeCount = AtomicInteger(0)
        val probeStarted = CompletableDeferred<Unit>()
        val releaseProbe = CompletableDeferred<Unit>()
        val url = "https://photo-tmdb.com/stalker_portal/screenshots/437/43660.jpg"

        val deferredResults = (1..18).map {
            async(Dispatchers.Default) {
                cache.getOrProbe(url) {
                    probeCount.incrementAndGet()
                    probeStarted.complete(Unit)
                    releaseProbe.await()
                    true
                }
            }
        }

        probeStarted.await()
        // Release once the probe is in flight; all other concurrent callers should share it.
        releaseProbe.complete(Unit)
        val results = deferredResults.awaitAll()

        assertEquals(18, results.size)
        assertTrue(results.all { it })
        assertEquals(1, probeCount.get())
    }

    @Test
    fun positiveAndNegativeEntriesRespectSeparateTtls() = runBlocking {
        val now = AtomicLong(1_000L)
        val cache = UrlProbeCache(
            clockMs = { now.get() },
            positiveTtlMs = 30_000L,
            negativeTtlMs = 5_000L
        )
        val okCount = AtomicInteger(0)
        val badCount = AtomicInteger(0)

        assertTrue(cache.getOrProbe("https://img.example/ok.jpg") { okCount.incrementAndGet(); true })
        assertTrue(cache.getOrProbe("https://img.example/ok.jpg") { okCount.incrementAndGet(); true })
        assertEquals(1, okCount.get())

        assertFalse(cache.getOrProbe("https://img.example/bad.jpg") { badCount.incrementAndGet(); false })
        assertFalse(cache.getOrProbe("https://img.example/bad.jpg") { badCount.incrementAndGet(); false })
        assertEquals(1, badCount.get())

        // Advance past negative TTL (5s) but still within positive TTL (30s)
        now.addAndGet(6_000L)
        assertTrue(cache.getOrProbe("https://img.example/ok.jpg") { okCount.incrementAndGet(); true })
        assertEquals(1, okCount.get())

        assertTrue(cache.getOrProbe("https://img.example/bad.jpg") { badCount.incrementAndGet(); true })
        assertEquals(2, badCount.get())

        // Advance past positive TTL
        now.addAndGet(31_000L)
        assertTrue(cache.getOrProbe("https://img.example/ok.jpg") { okCount.incrementAndGet(); true })
        assertEquals(2, okCount.get())
    }

    @Test
    fun clearInvalidatesCachedEntries() = runBlocking {
        val cache = UrlProbeCache()
        val count = AtomicInteger(0)
        val url = "https://img.example/poster.jpg"

        assertTrue(cache.getOrProbe(url) { count.incrementAndGet(); true })
        assertEquals(1, count.get())

        cache.clear()
        assertTrue(cache.getOrProbe(url) { count.incrementAndGet(); true })
        assertEquals(2, count.get())
    }

    @Test
    fun cancellingFirstInFlightProberAllowsWaiterToCompleteProbe() = runBlocking {
        val cache = UrlProbeCache()
        val attempts = AtomicInteger(0)
        val firstStarted = CompletableDeferred<Unit>()
        val blockFirst = CompletableDeferred<Unit>()
        val url = "https://img.example/takeover.jpg"

        val first = async(Dispatchers.Default) {
            cache.getOrProbe(url) {
                val n = attempts.incrementAndGet()
                if (n == 1) {
                    firstStarted.complete(Unit)
                    blockFirst.await()
                }
                true
            }
        }

        firstStarted.await()

        val second = async(Dispatchers.Default) {
            cache.getOrProbe(url) {
                attempts.incrementAndGet()
                true
            }
        }

        // Give second a brief moment to attach to inFlight, then cancel first
        kotlinx.coroutines.delay(50)
        first.cancel()

        assertTrue(second.await())
        assertEquals(2, attempts.get())
    }
}
