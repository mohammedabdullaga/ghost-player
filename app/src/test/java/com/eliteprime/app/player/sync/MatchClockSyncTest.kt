package com.eliteprime.app.player.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchClockSyncTest {

    @Test
    fun parseStandardMatchClock_extractsMinutesAndSeconds() {
        val fragments = listOf(
            OcrTextFragment("LIV 2 - 1 ARS"),
            OcrTextFragment("34:15", OcrBounds(10, 5, 60, 25))
        )
        val parsed = MatchClockParser.parseBestClock(fragments)
        assertNotNull(parsed)
        assertEquals(34 * 60 + 15, parsed!!.totalSeconds)
        assertEquals("34:15", parsed.displayText)
        assertEquals(OcrBounds(10, 5, 60, 25), parsed.bounds)
    }

    @Test
    fun parseOcrGlitches_normalizesLookalikesAndSeparators() {
        val parsed1 = MatchClockParser.parseBestClock(listOf(OcrTextFragment("O4:l5")))
        assertEquals(4 * 60 + 15, parsed1?.totalSeconds)

        val parsed2 = MatchClockParser.parseBestClock(listOf(OcrTextFragment("67.08")))
        assertEquals(67 * 60 + 8, parsed2?.totalSeconds)

        val parsed3 = MatchClockParser.parseBestClock(listOf(OcrTextFragment("S9;59")))
        assertEquals(59 * 60 + 59, parsed3?.totalSeconds)
    }

    @Test
    fun parseStoppageClocks_handlesCombinedAndSplitFormats() {
        val combined = MatchClockParser.parseBestClock(listOf(OcrTextFragment("90+03:42")))
        assertEquals(93 * 60 + 42, combined?.totalSeconds)
        assertTrue(combined?.isAddedTime == true)

        val split = MatchClockParser.parseBestClock(
            listOf(
                OcrTextFragment("45:00", OcrBounds(10, 10, 50, 30)),
                OcrTextFragment("+02:15", OcrBounds(55, 10, 95, 30))
            )
        )
        assertEquals(47 * 60 + 15, split?.totalSeconds)
        assertEquals("45+02:15", split?.displayText)
    }

    @Test
    fun parseRejectsWallClocksAndInvalidSeconds() {
        assertNull(MatchClockParser.parseBestClock(listOf(OcrTextFragment("22:45:12"))))
        assertNull(MatchClockParser.parseBestClock(listOf(OcrTextFragment("14:30 PM"))))
        assertNull(MatchClockParser.parseBestClock(listOf(OcrTextFragment("34:65"))))
        assertNull(MatchClockParser.parseBestClock(listOf(OcrTextFragment("RMA 3 - 2 BAR"))))
    }

    @Test
    fun calculate_commentaryAheadBy3s_returnsNegative3000ms() {
        // Primary ticks 34:14 -> 34:15 at ~1000ms, Commentary ticks 34:17 -> 34:18 at ~1000ms
        val primary = listOf(
            ClockObservation(34 * 60 + 14, 875L, "34:14"),
            ClockObservation(34 * 60 + 15, 1125L, "34:15"),
            ClockObservation(34 * 60 + 15, 1875L, "34:15"),
            ClockObservation(34 * 60 + 16, 2125L, "34:16")
        )
        val commentary = listOf(
            ClockObservation(34 * 60 + 17, 875L, "34:17"),
            ClockObservation(34 * 60 + 18, 1125L, "34:18"),
            ClockObservation(34 * 60 + 18, 1875L, "34:18"),
            ClockObservation(34 * 60 + 19, 2125L, "34:19")
        )

        val result = MatchClockSyncCalculator.calculate(primary, commentary) as SyncCalculationResult.Success
        assertEquals(-3000L, result.deltaMs)
        assertEquals(false, result.alreadySynced)
    }

    @Test
    fun calculate_commentaryBehindBy3400ms_returnsPositive3400ms() {
        // Primary ticks to 34:18 at 1000ms; Commentary ticks to 34:15 at 1400ms (400ms later)
        // At t=1400ms, Primary is at 34:18.4 and Commentary is at 34:15.0 -> +3400ms needed
        val primary = listOf(
            ClockObservation(34 * 60 + 17, 900L, "34:17"),
            ClockObservation(34 * 60 + 18, 1100L, "34:18")
        )
        val commentary = listOf(
            ClockObservation(34 * 60 + 14, 1300L, "34:14"),
            ClockObservation(34 * 60 + 15, 1500L, "34:15")
        )

        val result = MatchClockSyncCalculator.calculate(primary, commentary) as SyncCalculationResult.Success
        assertEquals(3400L, result.deltaMs)
    }

    @Test
    fun calculate_within250ms_reportsAlreadySynced() {
        val primary = listOf(
            ClockObservation(10 * 60 + 0, 900L, "10:00"),
            ClockObservation(10 * 60 + 1, 1100L, "10:01")
        )
        val commentary = listOf(
            ClockObservation(10 * 60 + 0, 1000L, "10:00"),
            ClockObservation(10 * 60 + 1, 1200L, "10:01")
        )

        val result = MatchClockSyncCalculator.calculate(primary, commentary) as SyncCalculationResult.Success
        assertTrue(result.alreadySynced)
        assertEquals(0L, result.deltaMs)
    }

    @Test
    fun calculate_frozenClock_failsWithClockNotTicking() {
        val primary = listOf(
            ClockObservation(45 * 60, 1000L, "45:00"),
            ClockObservation(45 * 60, 2000L, "45:00")
        )
        val commentary = listOf(
            ClockObservation(45 * 60, 1000L, "45:00"),
            ClockObservation(45 * 60, 2000L, "45:00")
        )

        val result = MatchClockSyncCalculator.calculate(primary, commentary) as SyncCalculationResult.Failure
        assertEquals(SyncFailureReason.CLOCK_NOT_TICKING, result.reason)
    }

    @Test
    fun calculate_commentaryAheadByOverOneMinute_succeedsWithout30sLimit() {
        // Primary ticks 34:14 -> 34:15, Commentary ticks 35:29 -> 35:30 (75s ahead -> -75_000ms)
        val primary = listOf(
            ClockObservation(34 * 60 + 14, 900L, "34:14"),
            ClockObservation(34 * 60 + 15, 1100L, "34:15")
        )
        val commentary = listOf(
            ClockObservation(35 * 60 + 29, 900L, "35:29"),
            ClockObservation(35 * 60 + 30, 1100L, "35:30")
        )

        val result = MatchClockSyncCalculator.calculate(primary, commentary) as SyncCalculationResult.Success
        assertEquals(-75_000L, result.deltaMs)
        assertEquals(false, result.alreadySynced)
    }

    @Test
    fun calculate_commentaryBehindByOverTwoMinutes_succeedsWithout30sLimit() {
        // Primary ticks 62:04 -> 62:05, Commentary ticks 59:59 -> 60:00 (125s behind -> +125_000ms)
        val primary = listOf(
            ClockObservation(62 * 60 + 4, 900L, "62:04"),
            ClockObservation(62 * 60 + 5, 1100L, "62:05")
        )
        val commentary = listOf(
            ClockObservation(59 * 60 + 59, 900L, "59:59"),
            ClockObservation(60 * 60 + 0, 1100L, "60:00")
        )

        val result = MatchClockSyncCalculator.calculate(primary, commentary) as SyncCalculationResult.Success
        assertEquals(125_000L, result.deltaMs)
        assertEquals(false, result.alreadySynced)
    }

    @Test
    fun calculate_explicitMaxAllowedOffset_enforcesCallerCap() {
        val primary = listOf(
            ClockObservation(12 * 60 + 0, 900L, "12:00"),
            ClockObservation(12 * 60 + 1, 1100L, "12:01")
        )
        val commentary = listOf(
            ClockObservation(42 * 60 + 0, 900L, "42:00"),
            ClockObservation(42 * 60 + 1, 1100L, "42:01")
        )

        val result = MatchClockSyncCalculator.calculate(
            primaryObservations = primary,
            commentaryObservations = commentary,
            maxAllowedOffsetMs = 300_000L
        ) as SyncCalculationResult.Failure
        assertEquals(SyncFailureReason.OFFSET_TOO_LARGE, result.reason)
    }

    @Test
    fun parseArabicIndicAndPersianDigits_extractsMatchClock() {
        val arabic = MatchClockParser.parseBestClock(listOf(OcrTextFragment("٣٤:١٥")))
        assertEquals(34 * 60 + 15, arabic?.totalSeconds)
        assertEquals("34:15", arabic?.displayText)

        val persian = MatchClockParser.parseBestClock(listOf(OcrTextFragment("۰۴:۱۵")))
        assertEquals(4 * 60 + 15, persian?.totalSeconds)
        assertEquals("04:15", persian?.displayText)
    }

    @Test
    fun parseSpacedAndPrimeSeparators_extractsMatchClock() {
        val spaced = MatchClockParser.parseBestClock(listOf(OcrTextFragment("34 : 15")))
        assertEquals(34 * 60 + 15, spaced?.totalSeconds)

        val spacedGlitch = MatchClockParser.parseBestClock(listOf(OcrTextFragment("O4 : l5")))
        assertEquals(4 * 60 + 15, spacedGlitch?.totalSeconds)

        val prime = MatchClockParser.parseBestClock(listOf(OcrTextFragment("67'08")))
        assertEquals(67 * 60 + 8, prime?.totalSeconds)

        val curlyPrime = MatchClockParser.parseBestClock(listOf(OcrTextFragment("67\u201908")))
        assertEquals(67 * 60 + 8, curlyPrime?.totalSeconds)

        val spacedStoppage = MatchClockParser.parseBestClock(listOf(OcrTextFragment("90 + 02 : 15")))
        assertEquals(92 * 60 + 15, spacedStoppage?.totalSeconds)
        assertTrue(spacedStoppage?.isAddedTime == true)
    }

    @Test
    fun ramCache_canonicalKeyMatchesAcrossFailoverHostsAndQueryParams() {
        val cache = SyncSessionRamCache()
        cache.put(
            primaryStreamUrl = "http://host1.example.com:8080/live/user/pass/208189.ts?token=abc",
            commentaryUrl = "http://comm.example.com/111.ts",
            commentaryName = "beIN Sports 1 AR",
            audioOffsetMs = -4200L,
            primaryCorner = ScoreboardCorner.TOP_LEFT,
            nowElapsedMs = 10_000L
        )

        val restored = cache.get(
            primaryStreamUrl = "https://backup-host2.example.com/live/user/pass/208189.m3u8?token=xyz",
            nowElapsedMs = 60_000L
        )
        assertNotNull(restored)
        assertEquals("http://comm.example.com/111.ts", restored!!.commentaryUrl)
        assertEquals("beIN Sports 1 AR", restored.commentaryName)
        assertEquals(-4200L, restored.audioOffsetMs)
        assertEquals(ScoreboardCorner.TOP_LEFT, restored.primaryCorner)
    }

    @Test
    fun ramCache_enforcesTtlExpiryLruEvictionAndExplicitRemove() {
        val cache = SyncSessionRamCache(maxEntries = 2, ttlMs = 10_000L)
        cache.put("http://h/live/u/p/101.ts", "http://c/1.ts", "Comm 1", 1000L, ScoreboardCorner.TOP_LEFT, 1_000L)
        cache.put("http://h/live/u/p/102.ts", "http://c/2.ts", "Comm 2", 2000L, ScoreboardCorner.TOP_RIGHT, 2_000L)

        // Touch 101 so 102 becomes least-recently-used
        assertNotNull(cache.get("http://h/live/u/p/101.ts", 3_000L))

        // Inserting 103 should evict 102 (LRU)
        cache.put("http://h/live/u/p/103.ts", "http://c/3.ts", "Comm 3", 3000L, null, 4_000L)
        assertEquals(2, cache.size())
        assertNull(cache.get("http://h/live/u/p/102.ts", 4_500L))
        assertNotNull(cache.get("http://h/live/u/p/101.ts", 4_500L))

        // Explicit remove (Original Audio opt-out)
        cache.remove("http://h/live/u/p/101.ts")
        assertNull(cache.get("http://h/live/u/p/101.ts", 5_000L))

        // TTL expiry (103 updated at 4_000L, ttl = 10_000L -> expired at 15_000L)
        assertNull(cache.get("http://h/live/u/p/103.ts", 15_000L))
    }
}
