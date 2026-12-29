package com.eliteprime.app.data.personalization

import com.eliteprime.app.data.local.entity.TasteProfileEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteScoringEngineTest {

    @Test
    fun `watch duration enforces strict greater-than 3 minute threshold and 85 percent completion`() {
        assertFalse(TasteScoringEngine.qualifiesForWatchSignal(179_999L))
        assertFalse(TasteScoringEngine.qualifiesForWatchSignal(180_000L))
        assertTrue(TasteScoringEngine.qualifiesForWatchSignal(180_001L))

        assertFalse(TasteScoringEngine.qualifiesForCompletionSignal(84_000L, 100_000L))
        assertTrue(TasteScoringEngine.qualifiesForCompletionSignal(85_000L, 100_000L))
    }

    @Test
    fun `ranking boosts TMDB prewarmed matches and genre affinities while filtering skipped items`() {
        val now = 1_750_000_000_000L
        val profile = TasteProfileEntity(
            onboardingCompleted = true,
            selectedGenresCsv = "turkish_drama,crime",
            selectedBrandsCsv = "netflix"
        )
        val signals = listOf(
            TasteSignalEntity(
                contentKey = "series:10",
                contentType = "series",
                title = "Kurulus Osman",
                categoryName = "Turkish VIP",
                genresCsv = "turkish_drama,drama",
                brandKey = "turkish_ott",
                signalType = TasteScoringEngine.SIGNAL_FAVORITE,
                weight = TasteScoringEngine.WEIGHT_FAVORITE,
                createdAtMs = now - 60_000L
            ),
            TasteSignalEntity(
                contentKey = "movie:99",
                contentType = "movie",
                title = "Skipped Comedy",
                categoryName = "Comedy",
                genresCsv = "comedy",
                signalType = TasteScoringEngine.SIGNAL_SKIP,
                weight = TasteScoringEngine.WEIGHT_SKIP,
                createdAtMs = now - 30_000L
            )
        )
        val prewarm = listOf(
            TmdbPrewarmItemEntity(
                tmdbId = 777,
                mediaType = "tv",
                sourceType = "recommendations",
                normalizedTitle = "ertuğrul resurrection",
                title = "Ertuğrul Resurrection",
                relevanceScore = 1.4
            )
        )

        val affinity = TasteScoringEngine.buildAffinityProfile(profile, signals, prewarm, nowMs = now)
        assertTrue(affinity.hasPersonalizationData)
        assertEquals("Kurulus Osman", affinity.anchorTitle)

        val items = listOf(
            TasteScoringEngine.CandidateDescriptor("movie:99", "movie", "Skipped Comedy", "Comedy", "Comedy", 0, 7.5),
            TasteScoringEngine.CandidateDescriptor("movie:1", "movie", "Random Family Film", "Kids", "Family", 0, 8.0),
            TasteScoringEngine.CandidateDescriptor("series:2", "series", "Netflix Crime Documentary", "Netflix", "Crime", 0, 7.0),
            TasteScoringEngine.CandidateDescriptor("series:3", "series", "Ertuğrul Resurrection [4K]", "Turkish Drama", "Drama", 777, 8.2)
        )

        val ranked = TasteScoringEngine.rankItems(items, affinity, filterSkipped = true) { it }
        assertEquals(3, ranked.size)
        assertEquals("series:3", ranked[0].contentKey) // TMDB prewarm + Turkish Drama
        assertEquals("series:2", ranked[1].contentKey) // Netflix + Crime affinity
        assertFalse(ranked.any { it.contentKey == "movie:99" })

        val byw = TasteScoringEngine.selectBecauseYouWatched(
            candidates = items,
            profile = affinity,
            excludeKeys = setOf("series:2"),
            limit = 10
        ) { it }
        assertEquals(listOf("series:3"), byw.map { it.contentKey })
    }

    @Test
    fun `empty personalization profile preserves original catalog ordering untouched`() {
        val affinity = TasteScoringEngine.buildAffinityProfile(null, emptyList(), emptyList())
        assertFalse(affinity.hasPersonalizationData)

        val original = listOf(
            TasteScoringEngine.CandidateDescriptor("movie:1", "movie", "Alpha"),
            TasteScoringEngine.CandidateDescriptor("movie:2", "movie", "Beta"),
            TasteScoringEngine.CandidateDescriptor("movie:3", "movie", "Gamma")
        )
        val ranked = TasteScoringEngine.rankItems(original, affinity) { it }
        assertEquals(original, ranked)
    }
}
