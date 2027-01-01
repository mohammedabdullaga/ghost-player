package com.eliteprime.app.data.personalization

import com.eliteprime.app.data.local.entity.TasteProfileEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import com.eliteprime.app.data.remote.TmdbTrendingResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
                originalLanguage = "tr",
                genreIdsCsv = "18,10759",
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

    @Test
    fun `tmdb genre mapping is language-aware and prevents English drama from polluting Turkish or Arabic`() {
        val enDrama = TasteScoringEngine.tmdbGenresToKeys(listOf(18), originalLanguage = "en")
        assertEquals(setOf("drama"), enDrama)
        assertFalse("turkish_drama" in enDrama)
        assertFalse("arabic_khaliji" in enDrama)

        val trDrama = TasteScoringEngine.tmdbGenresToKeys(listOf(18, 10759), originalLanguage = "tr")
        assertTrue("drama" in trDrama)
        assertTrue("action" in trDrama)
        assertTrue("turkish_drama" in trDrama)
        assertFalse("arabic_khaliji" in trDrama)

        val arCrime = TasteScoringEngine.tmdbGenresToKeys(listOf(80), originalLanguage = "ar")
        assertTrue("crime" in arCrime)
        assertTrue("arabic_khaliji" in arCrime)
        assertFalse("turkish_drama" in arCrime)
    }

    @Test
    fun `tmdbId plus normalizedTitle match does not double count`() {
        val now = 1_750_000_000_000L
        val prewarm = listOf(
            TmdbPrewarmItemEntity(
                tmdbId = 550,
                mediaType = "movie",
                sourceType = TasteScoringEngine.SOURCE_RECOMMENDATIONS,
                normalizedTitle = "fight club",
                title = "Fight Club",
                relevanceScore = 1.0,
                cachedAtMs = now
            )
        )
        val affinity = TasteScoringEngine.buildAffinityProfile(null, emptyList(), prewarm, nowMs = now)

        val bothMatch = TasteScoringEngine.CandidateDescriptor(
            contentKey = "movie:1",
            contentType = "movie",
            title = "Fight Club [4K]",
            tmdbId = 550
        )
        val idOnlyMatch = TasteScoringEngine.CandidateDescriptor(
            contentKey = "movie:2",
            contentType = "movie",
            title = "Localized Different Title",
            tmdbId = 550
        )

        val bothScore = TasteScoringEngine.scoreCandidate(bothMatch, affinity)
        val idOnlyScore = TasteScoringEngine.scoreCandidate(idOnlyMatch, affinity)
        assertEquals(idOnlyScore, bothScore, 0.0001)
    }

    @Test
    fun `log-damped affinity weights stay bounded even after heavy binge watching`() {
        val now = 1_750_000_000_000L
        val heavySignals = (1..30).map { i ->
            TasteSignalEntity(
                contentKey = "series:$i",
                contentType = "series",
                title = "Drama Show $i",
                genresCsv = "drama",
                signalType = TasteScoringEngine.SIGNAL_COMPLETED,
                weight = TasteScoringEngine.WEIGHT_COMPLETED,
                createdAtMs = now - i * 1_000L
            )
        }
        val affinity = TasteScoringEngine.buildAffinityProfile(null, heavySignals, emptyList(), nowMs = now)
        val dramaWeight = affinity.genreWeights["drama"] ?: 0.0
        assertTrue("Expected drama weight <= 9.0, got $dramaWeight", dramaWeight <= 9.0)
        assertTrue("Expected drama weight > 6.0, got $dramaWeight", dramaWeight > 6.0)
    }

    @Test
    fun `bayesian rating favors high-confidence hit over 1-vote 10_0 obscure item`() {
        val mainstreamHit = TasteScoringEngine.bayesianRating(voteAverage = 8.2, voteCount = 5000)
        val obscureTen = TasteScoringEngine.bayesianRating(voteAverage = 10.0, voteCount = 1)
        assertTrue("Mainstream 8.2 (5000 votes) should beat 10.0 (1 vote)", mainstreamHit > obscureTen)
    }

    @Test
    fun `selectBecauseYouWatched enforces completed exclusion, title dedup, and per-genre diversity cap`() {
        val now = 1_750_000_000_000L
        val profile = TasteProfileEntity(
            onboardingCompleted = true,
            selectedGenresCsv = "action,comedy"
        )
        val signals = listOf(
            TasteSignalEntity(
                contentKey = "movie:completed1",
                contentType = "movie",
                title = "Already Finished Action",
                genresCsv = "action",
                signalType = TasteScoringEngine.SIGNAL_COMPLETED,
                weight = TasteScoringEngine.WEIGHT_COMPLETED,
                createdAtMs = now - 10_000L
            )
        )
        val affinity = TasteScoringEngine.buildAffinityProfile(profile, signals, emptyList(), nowMs = now)

        val candidates = listOf(
            // Should be excluded (already completed)
            TasteScoringEngine.CandidateDescriptor("movie:completed1", "movie", "Already Finished Action", "Action", "Action", 0, 9.0),
            // Duplicate normalized title in 4K & FHD -> only one should appear
            TasteScoringEngine.CandidateDescriptor("movie:a1", "movie", "Mad Max [4K]", "Action", "Action", 0, 8.9),
            TasteScoringEngine.CandidateDescriptor("movie:a1_fhd", "movie", "Mad Max [FHD]", "Action", "Action", 0, 8.8),
            // Remaining action items
            TasteScoringEngine.CandidateDescriptor("movie:a2", "movie", "Action Two", "Action", "Action", 0, 8.7),
            TasteScoringEngine.CandidateDescriptor("movie:a3", "movie", "Action Three", "Action", "Action", 0, 8.6),
            TasteScoringEngine.CandidateDescriptor("movie:a4", "movie", "Action Four", "Action", "Action", 0, 8.5),
            // Comedy items should get slots once Action hits cap = 2
            TasteScoringEngine.CandidateDescriptor("movie:c1", "movie", "Comedy One", "Comedy", "Comedy", 0, 8.0),
            TasteScoringEngine.CandidateDescriptor("movie:c2", "movie", "Comedy Two", "Comedy", "Comedy", 0, 7.9)
        )

        val selected = TasteScoringEngine.selectBecauseYouWatched(
            candidates = candidates,
            profile = affinity,
            limit = 4,
            maxPerPrimaryGenre = 2
        ) { it }

        val keys = selected.map { it.contentKey }
        assertEquals(4, keys.size)
        assertFalse("Completed title should be excluded", "movie:completed1" in keys)
        assertFalse("Duplicate FHD variant should be deduplicated", "movie:a1_fhd" in keys)
        assertEquals(2, keys.count { it.startsWith("movie:a") })
        assertEquals(2, keys.count { it.startsWith("movie:c") })
    }

    @Test
    fun `cached TMDB metadata enriches blank IPTV genres during scoring`() {
        val now = 1_750_000_000_000L
        val profile = TasteProfileEntity(
            onboardingCompleted = true,
            selectedGenresCsv = "scifi"
        )
        val prewarm = listOf(
            TmdbPrewarmItemEntity(
                tmdbId = 157336,
                mediaType = "movie",
                sourceType = TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS,
                normalizedTitle = "interstellar",
                title = "Interstellar",
                originalLanguage = "en",
                genreIdsCsv = "878,18",
                voteAverage = 8.4,
                voteCount = 30_000,
                relevanceScore = 1.4,
                cachedAtMs = now
            )
        )
        val affinity = TasteScoringEngine.buildAffinityProfile(profile, emptyList(), prewarm, nowMs = now)

        // IPTV item has blank genreText and generic category
        val blankGenreIptvMovie = TasteScoringEngine.CandidateDescriptor(
            contentKey = "movie:42",
            contentType = "movie",
            title = "Interstellar [4K]",
            categoryName = "2025 VIP",
            genreText = "",
            tmdbId = 157336
        )

        val resolved = TasteScoringEngine.resolveCandidateGenres(blankGenreIptvMovie, affinity)
        assertTrue("Expected cached TMDB genre 'scifi' to enrich blank IPTV item", "scifi" in resolved)
        assertTrue("Expected cached TMDB genre 'drama' to enrich blank IPTV item", "drama" in resolved)
        assertTrue(TasteScoringEngine.scoreCandidate(blankGenreIptvMovie, affinity) > 15.0)
    }

    @Test
    fun `profile scoping helpers preserve legacy main rows and isolate custom profiles`() {
        assertEquals(1L, TastePersonalizationRepository.profileEntityIdFor("profile_main"))
        assertEquals(1L, TastePersonalizationRepository.profileEntityIdFor("main"))
        assertEquals(1L, TastePersonalizationRepository.profileEntityIdFor(""))
        val kidsEntityId = TastePersonalizationRepository.profileEntityIdFor("profile_kids")
        val guestEntityId = TastePersonalizationRepository.profileEntityIdFor("guest_42")
        assertTrue(kidsEntityId > 1L)
        assertTrue(guestEntityId > 1L)
        assertNotEquals(kidsEntityId, guestEntityId)

        assertTrue(TastePersonalizationRepository.matchesProfile("", "profile_main"))
        assertTrue(TastePersonalizationRepository.matchesProfile("main", "profile_main"))
        assertTrue(TastePersonalizationRepository.matchesProfile("profile_main", "profile_main"))
        assertFalse(TastePersonalizationRepository.matchesProfile("", "profile_kids"))
        assertTrue(TastePersonalizationRepository.matchesProfile("profile_kids", "profile_kids"))
        assertFalse(TastePersonalizationRepository.matchesProfile("profile_kids", "profile_main"))
    }

    @Test
    fun `buildDynamicTmdbEntities merges recommendations and similar, excludes seed, and preserves metadata`() {
        val recs = listOf(
            TmdbTrendingResult(id = 100, title = "Seed Title", vote_average = 8.5, vote_count = 1000),
            TmdbTrendingResult(
                id = 200,
                title = "Rec One",
                original_language = "tr",
                genre_ids = listOf(18, 80),
                vote_average = 8.3,
                vote_count = 1200
            )
        )
        val sims = listOf(
            TmdbTrendingResult(
                id = 200,
                title = "Rec One",
                original_language = "tr",
                genre_ids = listOf(18, 80),
                vote_average = 8.3,
                vote_count = 1200
            ),
            TmdbTrendingResult(
                id = 300,
                title = "Similar Only",
                original_language = "en",
                genre_ids = listOf(53),
                vote_average = 7.4,
                vote_count = 400
            )
        )

        val entities = TastePersonalizationRepository.buildDynamicTmdbEntities(
            profileId = "adult_2",
            seedContentKey = "movie:100",
            seedTmdbId = 100,
            mediaType = "movie",
            signalMultiplier = 1.45,
            recommendations = recs,
            similar = sims
        )

        assertEquals(2, entities.size)
        assertFalse("Seed item should be excluded", entities.any { it.tmdbId == 100 })
        val top = entities.first()
        assertEquals(200, top.tmdbId)
        assertEquals("adult_2", top.profileId)
        assertEquals("movie:100", top.seedContentKey)
        assertEquals("tr", top.originalLanguage)
        assertEquals(1200, top.voteCount)
        assertEquals(TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS, top.sourceType)
        assertTrue(top.relevanceScore > entities[1].relevanceScore)
    }
}
