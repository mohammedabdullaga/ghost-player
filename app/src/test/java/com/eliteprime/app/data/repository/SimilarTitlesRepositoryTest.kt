package com.eliteprime.app.data.repository

import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import com.eliteprime.app.data.remote.TmdbTrendingResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarTitlesRepositoryTest {

    @Test
    fun `mergeTmdbCandidates deduplicates recommendations and similar and excludes seed`() {
        val sourceKey = SimilarTitlesRepository.cacheKeyForTmdb("movie", 27205)
        val merged = SimilarTitlesRepository.mergeTmdbCandidates(
            recommendations = listOf(
                TmdbTrendingResult(id = 27205, title = "Inception", vote_average = 8.4), // seed excluded
                TmdbTrendingResult(id = 157336, title = "Interstellar", vote_average = 8.4),
                TmdbTrendingResult(id = 11324, title = "Shutter Island", vote_average = 8.2)
            ),
            similar = listOf(
                TmdbTrendingResult(id = 157336, title = "Interstellar", vote_average = 8.4), // overlap boost
                TmdbTrendingResult(id = 1124, title = "The Prestige", vote_average = 8.2)
            ),
            seedTmdbId = 27205,
            mediaType = "movie",
            sourceKey = sourceKey,
            nowMs = 1_700_000_000_000L
        )

        assertEquals(3, merged.size)
        assertEquals(157336, merged.first().tmdbId) // boosted by appearing in both recommendations & similar
        assertTrue(merged.none { it.tmdbId == 27205 })
        assertTrue(merged.all { it.sourceType == sourceKey && SimilarTitlesRepository.isDetailCacheSource(it.sourceType) })
        assertFalse(SimilarTitlesRepository.isDetailCacheSource("recommendations"))
        assertFalse(SimilarTitlesRepository.isDetailCacheSource("discover"))
    }

    @Test
    fun `selectPlayableMovies matches only local catalog titles and falls back to same-genre`() {
        val seed = Movie(
            id = 100L,
            name = "4K | Inception (2010)",
            tmdbId = 27205L,
            genre = "Science Fiction, Action, Thriller",
            remoteCategoryId = "cat_scifi"
        )
        val seedDuplicateEdition = Movie(
            id = 101L,
            name = "FHD | Inception (2010)",
            tmdbId = 27205L,
            genre = "Science Fiction",
            remoteCategoryId = "cat_scifi"
        )
        val localInterstellar = Movie(
            id = 200L,
            name = "UHD | Interstellar (2014)",
            tmdbId = 0L, // matched by normalized title
            genre = "Science Fiction, Drama",
            streamIcon = "https://img/interstellar.jpg",
            rating = 8.6,
            remoteCategoryId = "cat_other"
        )
        val localPrestige = Movie(
            id = 201L,
            name = "The Prestige",
            tmdbId = 1124L, // matched by exact tmdbId
            genre = "Drama, Mystery",
            streamIcon = "https://img/prestige.jpg",
            rating = 8.2,
            remoteCategoryId = "cat_drama"
        )
        val sameGenreFallback = Movie(
            id = 300L,
            name = "Tenet",
            genre = "Action, Thriller, Science Fiction",
            streamIcon = "https://img/tenet.jpg",
            rating = 7.4,
            remoteCategoryId = "cat_other"
        )
        val differentGenreSameCat = Movie(
            id = 301L,
            name = "Random Romance",
            genre = "Romance, Comedy",
            streamIcon = "https://img/rom.jpg",
            rating = 7.0,
            remoteCategoryId = "cat_scifi"
        )

        val tmdbCandidates = listOf(
            TmdbPrewarmItemEntity(tmdbId = 999999, normalizedTitle = "not on server", title = "Not On Server", relevanceScore = 2.0),
            TmdbPrewarmItemEntity(tmdbId = 157336, normalizedTitle = "interstellar", title = "Interstellar", relevanceScore = 1.8),
            TmdbPrewarmItemEntity(tmdbId = 1124, normalizedTitle = "the prestige", title = "The Prestige", relevanceScore = 1.4)
        )
        val localCatalog = listOf(seed, seedDuplicateEdition, localInterstellar, localPrestige, sameGenreFallback, differentGenreSameCat)

        val selected = SimilarTitlesRepository.selectPlayableMovies(
            seed = seed,
            seedCategoryName = "Sci-Fi",
            tmdbCandidates = tmdbCandidates,
            candidateLookup = { localCatalog },
            fallbackPool = listOf(seedDuplicateEdition, differentGenreSameCat, sameGenreFallback),
            limit = 4
        )

        // Interstellar & The Prestige first (TMDB matches), then Tenet (higher genre overlap) before Random Romance,
        // and NEVER the seed or its duplicate quality edition or unplayable "Not On Server"
        assertEquals(listOf(200L, 201L, 300L, 301L), selected.map { it.id })
    }

    @Test
    fun `selectPlayableSeries falls back cleanly to same-genre local series when TMDB has no matches`() {
        val seed = Series(
            id = 10L,
            name = "Breaking Bad",
            tmdbId = 1396L,
            genre = "Crime, Drama, Thriller",
            remoteCategoryId = "cat_drama"
        )
        val sameGenreOtherCat = Series(
            id = 20L,
            name = "Ozark",
            genre = "Crime, Drama, Thriller",
            cover = "https://img/ozark.jpg",
            rating = 8.4,
            remoteCategoryId = "cat_netflix"
        )
        val unrelatedSameCat = Series(
            id = 21L,
            name = "Cooking Show",
            genre = "Documentary",
            cover = "https://img/cook.jpg",
            rating = 7.0,
            remoteCategoryId = "cat_drama"
        )

        val selected = SimilarTitlesRepository.selectPlayableSeries(
            seed = seed,
            seedCategoryName = "Drama",
            tmdbCandidates = emptyList(),
            candidateLookup = { emptyList() },
            fallbackPool = listOf(unrelatedSameCat, sameGenreOtherCat),
            limit = 5
        )

        assertEquals(listOf(20L, 21L), selected.map { it.id })
    }
}
