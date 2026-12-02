package com.eliteprime.app.player.intro

import com.eliteprime.app.data.remote.TheIntroDbResponse
import com.eliteprime.app.data.remote.TheIntroDbSegment
import com.eliteprime.app.data.repository.TheIntroDbRepository
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroSkipEngineTest {

    @Test
    fun normalizeSegment_ignoresNullNullAndShortOrZeroPlaceholders() {
        val duration = 3_000_000L

        assertNull(IntroSkipEngine.normalizeSegment(TheIntroDbSegment(null, null), duration))
        assertNull(IntroSkipEngine.normalizeSegment(TheIntroDbSegment(0L, 0L), duration))
        assertNull(IntroSkipEngine.normalizeSegment(TheIntroDbSegment(50_000L, 50_000L), duration))
        assertNull(IntroSkipEngine.normalizeSegment(TheIntroDbSegment(60_000L, 50_000L), duration))
        assertNull(IntroSkipEngine.normalizeSegment(TheIntroDbSegment(10_000L, 11_999L), duration))
    }

    @Test
    fun normalizeSegment_resolvesNullableStartAndEndCorrectly() {
        val duration = 8_348_000L

        val movieIntro = IntroSkipEngine.normalizeSegment(
            TheIntroDbSegment(startMs = null, endMs = 119_000L),
            duration
        )
        assertNotNull(movieIntro)
        assertEquals(0L, movieIntro!!.startMs)
        assertEquals(119_000L, movieIntro.endMs)
        assertTrue(movieIntro.hasExplicitEnd)

        val finalCredits = IntroSkipEngine.normalizeSegment(
            TheIntroDbSegment(startMs = 2_568_000L, endMs = null),
            2_620_000L
        )
        assertNotNull(finalCredits)
        assertEquals(2_568_000L, finalCredits!!.startMs)
        assertEquals(2_620_000L, finalCredits.endMs)
        assertFalse(finalCredits.hasExplicitEnd)
    }

    @Test
    fun shortIntro_usesThreeSecondLeadInWindow() {
        val response = TheIntroDbResponse(
            tvdbId = 82459,
            type = "tv",
            season = 2,
            episode = 18,
            intro = listOf(TheIntroDbSegment(startMs = 284_000L, endMs = 292_000L)),
            credits = listOf(TheIntroDbSegment(startMs = 2_568_000L, endMs = null))
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = 2_620_000L,
            isTvEpisode = true
        )

        assertFalse(processed.isDriftDetected)
        assertNull(IntroSkipEngine.evaluateOverlay(processed, 280_999L))

        val leadInOverlay = IntroSkipEngine.evaluateOverlay(processed, 281_000L)
        assertTrue(leadInOverlay is ActiveSkipOverlay.SkipIntro)
        assertEquals(292_000L, (leadInOverlay as ActiveSkipOverlay.SkipIntro).targetPositionMs)

        val midOverlay = IntroSkipEngine.evaluateOverlay(processed, 291_999L)
        assertTrue(midOverlay is ActiveSkipOverlay.SkipIntro)

        // Immediately hidden once seeked to end_ms
        assertNull(IntroSkipEngine.evaluateOverlay(processed, 292_000L))
    }

    @Test
    fun tvEpisode_triggersNextEpisodeAtCreditsStart_andDoesNotShowMovieExitOverlay() {
        val response = TheIntroDbResponse(
            tvdbId = 82459,
            type = "tv",
            season = 2,
            episode = 18,
            credits = listOf(TheIntroDbSegment(startMs = 2_568_000L, endMs = null))
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = 2_620_000L,
            isTvEpisode = true
        )

        assertEquals(2_568_000L, processed.tvNextEpisodeTriggerMs)
        assertFalse(IntroSkipEngine.shouldTriggerTvNextEpisode(processed, 2_567_999L))
        assertTrue(IntroSkipEngine.shouldTriggerTvNextEpisode(processed, 2_568_000L))
        assertNull(IntroSkipEngine.evaluateOverlay(processed, 2_570_000L))
    }

    @Test
    fun movie_handlesMultipleCreditsBlocksWithMidCreditsSceneAndFinalExit() {
        val duration = 7_500_000L
        val response = TheIntroDbResponse(
            tvdbId = 247,
            type = "movie",
            intro = listOf(TheIntroDbSegment(startMs = null, endMs = 119_000L)),
            credits = listOf(
                TheIntroDbSegment(startMs = 7_300_000L, endMs = 7_380_000L), // mid-credits block
                TheIntroDbSegment(startMs = 7_420_000L, endMs = null)        // final credits to EOF
            )
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = duration,
            isTvEpisode = false
        )

        assertFalse(processed.isDriftDetected)
        assertNull(processed.tvNextEpisodeTriggerMs)

        // Intro at start (start_ms = null -> 0L)
        val introOverlay = IntroSkipEngine.evaluateOverlay(processed, 0L)
        assertTrue(introOverlay is ActiveSkipOverlay.SkipIntro)
        assertEquals(119_000L, (introOverlay as ActiveSkipOverlay.SkipIntro).targetPositionMs)

        // First credits block (has explicit end_ms -> Skip Credits to post-credits scene)
        val midCreditsOverlay = IntroSkipEngine.evaluateOverlay(processed, 7_310_000L)
        assertTrue(midCreditsOverlay is ActiveSkipOverlay.SkipCredits)
        assertEquals(7_380_000L, (midCreditsOverlay as ActiveSkipOverlay.SkipCredits).targetPositionMs)

        // Post-credits scene between blocks -> no overlay
        assertNull(IntroSkipEngine.evaluateOverlay(processed, 7_400_000L))

        // Final credits (end_ms == null -> non-intrusive Back/Exit button)
        val finalCreditsOverlay = IntroSkipEngine.evaluateOverlay(processed, 7_450_000L)
        assertTrue(finalCreditsOverlay is ActiveSkipOverlay.MovieEndExit)
    }

    @Test
    fun minorTrimmedCreditsOvershoot_preservesRecapAndIntro_andFallsBackTvNextEpisode() {
        // Real-world IPTV MKV case (FROM S1E7): credits start 37s past player duration
        val duration = 2_878_033L
        val response = TheIntroDbResponse(
            tvdbId = 401003,
            type = "tv",
            season = 1,
            episode = 7,
            recap = listOf(TheIntroDbSegment(0L, 121_000L)),
            intro = listOf(TheIntroDbSegment(373_000L, 486_000L)),
            credits = listOf(TheIntroDbSegment(2_915_000L, null))
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = duration,
            isTvEpisode = true
        )

        assertFalse(processed.isDriftDetected)
        assertEquals(1, processed.recaps.size)
        assertEquals(1, processed.intros.size)
        assertEquals(duration - 45_000L, processed.tvNextEpisodeTriggerMs)

        val recapOverlay = IntroSkipEngine.evaluateOverlay(processed, 2_000L)
        assertTrue(recapOverlay is ActiveSkipOverlay.SkipRecap)
        assertEquals(121_000L, (recapOverlay as ActiveSkipOverlay.SkipRecap).targetPositionMs)

        val introOverlay = IntroSkipEngine.evaluateOverlay(processed, 370_000L)
        assertTrue(introOverlay is ActiveSkipOverlay.SkipIntro)
        assertEquals(486_000L, (introOverlay as ActiveSkipOverlay.SkipIntro).targetPositionMs)

        assertTrue(IntroSkipEngine.shouldTriggerTvNextEpisode(processed, duration - 45_000L))
    }

    @Test
    fun driftGuard_whenCreditsStartSeverelyExceedsDuration_suppressesIntroRecapAndSets45sTvFallback() {
        val duration = 2_400_000L
        val response = TheIntroDbResponse(
            tvdbId = 12345,
            type = "tv",
            season = 1,
            episode = 1,
            recap = listOf(TheIntroDbSegment(0L, 45_000L)),
            intro = listOf(TheIntroDbSegment(120_000L, 180_000L)),
            credits = listOf(TheIntroDbSegment(2_750_000L, null)) // +350s > 180s overshoot limit
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = duration,
            isTvEpisode = true
        )

        assertTrue(processed.isDriftDetected)
        assertTrue(processed.intros.isEmpty())
        assertTrue(processed.recaps.isEmpty())
        assertEquals(duration - 45_000L, processed.tvNextEpisodeTriggerMs)
        assertNull(IntroSkipEngine.evaluateOverlay(processed, 150_000L))
        assertTrue(IntroSkipEngine.shouldTriggerTvNextEpisode(processed, duration - 45_000L))
    }

    @Test
    fun driftGuard_whenCreditsTailExceeds240Seconds_suppressesIntroRecapAndSets45sTvFallback() {
        val duration = 3_000_000L
        val response = TheIntroDbResponse(
            tvdbId = 12345,
            type = "tv",
            season = 1,
            episode = 2,
            intro = listOf(TheIntroDbSegment(60_000L, 120_000L)),
            credits = listOf(TheIntroDbSegment(2_600_000L, null)) // 400s tail > 240s
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = duration,
            isTvEpisode = true
        )

        assertTrue(processed.isDriftDetected)
        assertTrue(processed.intros.isEmpty())
        assertEquals(duration - 45_000L, processed.tvNextEpisodeTriggerMs)
    }

    @Test
    fun dismissedSegment_isNotShownAgain() {
        val processed = IntroSkipEngine.processResponse(
            response = TheIntroDbResponse(
                type = "tv",
                season = 1,
                episode = 1,
                intro = listOf(TheIntroDbSegment(50_000L, 110_000L))
            ),
            playerDurationMs = 2_500_000L,
            isTvEpisode = true
        )

        val overlay = IntroSkipEngine.evaluateOverlay(processed, 60_000L)
        assertNotNull(overlay)
        val afterDismiss = IntroSkipEngine.evaluateOverlay(
            segments = processed,
            positionMs = 65_000L,
            dismissedSegmentIds = setOf(overlay!!.segmentId)
        )
        assertNull(afterDismiss)
    }

    @Test
    fun gsonParsing_matchesVerifiedV4TvAndMovieSchemas() {
        val gson = Gson()

        val tvJson = """
            {
              "tvdb_id": 82459,
              "type": "tv",
              "season": 2,
              "episode": 18,
              "intro": [{ "start_ms": 284000, "end_ms": 292000 }],
              "credits": [{ "start_ms": 2568000, "end_ms": null }]
            }
        """.trimIndent()
        val tv = gson.fromJson(tvJson, TheIntroDbResponse::class.java)
        assertEquals(82459, tv.tvdbId)
        assertEquals("tv", tv.type)
        assertEquals(2, tv.season)
        assertEquals(18, tv.episode)
        assertEquals(284_000L, tv.intro?.first()?.startMs)
        assertNull(tv.credits?.first()?.endMs)

        val movieJson = """
            {
              "tvdb_id": 247,
              "type": "movie",
              "intro": [{ "start_ms": null, "end_ms": 119000 }],
              "credits": [{ "start_ms": 8177000, "end_ms": 8348000 }]
            }
        """.trimIndent()
        val movie = gson.fromJson(movieJson, TheIntroDbResponse::class.java)
        assertEquals(247, movie.tvdbId)
        assertEquals("movie", movie.type)
        assertNull(movie.intro?.first()?.startMs)
        assertEquals(119_000L, movie.intro?.first()?.endMs)
        assertEquals(8_348_000L, movie.credits?.first()?.endMs)
    }

    @Test
    fun cleanTitleForTmdbSearch_stripsIptvTagsAndExtractsYear() {
        val (movieTitle, movieYear) = TheIntroDbRepository.cleanTitleForTmdbSearch("EN - Fight Club (1999) [4K]")
        assertEquals("Fight Club", movieTitle)
        assertEquals(1999, movieYear)

        val (seriesTitle, seriesYear) = TheIntroDbRepository.cleanTitleForTmdbSearch("AR | Breaking Bad S02E18 FHD")
        assertEquals("Breaking Bad", seriesTitle)
        assertNull(seriesYear)

        val (colonTitle, colonYear) = TheIntroDbRepository.cleanTitleForTmdbSearch("AR - CSI: Miami (2002) [FHD]")
        assertEquals("CSI: Miami", colonTitle)
        assertEquals(2002, colonYear)

        val (arabicTitle, _) = TheIntroDbRepository.cleanTitleForTmdbSearch("AR - الهيبة [HD]")
        assertEquals("الهيبة", arabicTitle)
    }

    @Test
    fun recapAtStartOfEpisode_showsSkipRecapThenSkipIntro() {
        val response = TheIntroDbResponse(
            tvdbId = 999,
            type = "tv",
            season = 1,
            episode = 3,
            recap = listOf(TheIntroDbSegment(startMs = null, endMs = 45_000L)),
            intro = listOf(TheIntroDbSegment(startMs = 45_000L, endMs = 95_000L)),
            credits = listOf(TheIntroDbSegment(startMs = 2_500_000L, endMs = null))
        )

        val processed = IntroSkipEngine.processResponse(
            response = response,
            playerDurationMs = 2_600_000L,
            isTvEpisode = true
        )

        val atZero = IntroSkipEngine.evaluateOverlay(processed, 0L)
        assertTrue(atZero is ActiveSkipOverlay.SkipRecap)
        assertEquals(45_000L, (atZero as ActiveSkipOverlay.SkipRecap).targetPositionMs)

        // Even during the 3s lead-in before intro (43s), Recap stays active until Intro begins at 45s
        val at43s = IntroSkipEngine.evaluateOverlay(processed, 43_000L)
        assertTrue(at43s is ActiveSkipOverlay.SkipRecap)

        // Once seeked to 45s (recap end), SkipIntro triggers cleanly
        val at45s = IntroSkipEngine.evaluateOverlay(processed, 45_000L)
        assertTrue(at45s is ActiveSkipOverlay.SkipIntro)
        assertEquals(95_000L, (at45s as ActiveSkipOverlay.SkipIntro).targetPositionMs)
    }
}
