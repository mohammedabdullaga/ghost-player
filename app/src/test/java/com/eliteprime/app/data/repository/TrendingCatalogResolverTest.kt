package com.eliteprime.app.data.repository

import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.TrendingMediaItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendingCatalogResolverTest {

    @Test
    fun `poster URL resolves TMDB relative paths and falls back to local poster`() {
        val tmdbRelative = TrendingMediaItem(
            mediaId = "movie_550",
            tmdbId = 550,
            type = "movie",
            title = "Fight Club",
            posterPath = "/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
            viewsCount = 42,
            lastWatchedAtMs = 0L
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w342/pB8BM7pdSp6B6Ih7QZ4DrQ3PmJK.jpg",
            tmdbRelative.resolvedPosterUrl()
        )

        val emptyPath = tmdbRelative.copy(posterPath = "")
        assertEquals("https://iptv.local/poster.jpg", emptyPath.resolvedPosterUrl("https://iptv.local/poster.jpg"))
    }

    @Test
    fun `cleanTitleForTmdbSearch normalizes noisy IPTV titles consistently for catalog fallback`() {
        val (cleanMovie, _) = TheIntroDbRepository.cleanTitleForTmdbSearch("EN - Fight Club (1999) [4K]")
        val (cleanSeries, _) = TheIntroDbRepository.cleanTitleForTmdbSearch("AR | Breaking Bad [FHD]")

        assertEquals("Fight Club", cleanMovie)
        assertEquals("Breaking Bad", cleanSeries)

        val movie = Movie(id = 101L, name = "EN - Fight Club (1999) [4K]", tmdbId = 550L)
        val series = Series(id = 202L, name = "AR | Breaking Bad [FHD]", tmdbId = 1396L)
        assertEquals(550L, movie.tmdbId)
        assertEquals(1396L, series.tmdbId)
        assertTrue(movie.id > 0)
        assertFalse(series.name.isBlank())
        assertNull(movie.backdropUrl)
    }

    @Test
    fun `isWithinWeeklyWindow keeps active items under 7 days and expires older ones`() {
        val nowMs = 1_750_000_000_000L
        val sixDaysAgo = nowMs - (6L * 24L * 60L * 60L * 1000L)
        val exactlySevenDaysAgo = nowMs - TrendingMediaRepository.WEEKLY_ACTIVE_WINDOW_MS
        val eightDaysAgo = nowMs - (8L * 24L * 60L * 60L * 1000L)

        assertTrue(TrendingMediaRepository.isWithinWeeklyWindow(nowMs - 1_000L, nowMs))
        assertTrue(TrendingMediaRepository.isWithinWeeklyWindow(sixDaysAgo, nowMs))
        assertFalse(TrendingMediaRepository.isWithinWeeklyWindow(exactlySevenDaysAgo, nowMs))
        assertFalse(TrendingMediaRepository.isWithinWeeklyWindow(eightDaysAgo, nowMs))
        assertFalse(TrendingMediaRepository.isWithinWeeklyWindow(0L, nowMs))
    }

    @Test
    fun `movie and series resolvers strictly separate types and preserve ranking order`() {
        val trendingItems = listOf(
            TrendingMediaItem(
                mediaId = "tv_1396",
                tmdbId = 1396,
                type = "tv",
                title = "Breaking Bad",
                posterPath = "/bb.jpg",
                viewsCount = 120,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "movie_550",
                tmdbId = 550,
                type = "movie",
                title = "Fight Club",
                posterPath = "/fc.jpg",
                viewsCount = 95,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "movie_9999",
                tmdbId = 9999,
                type = "movie",
                title = "Inception",
                posterPath = "/inc.jpg",
                viewsCount = 60,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_1399",
                tmdbId = 1399,
                type = "tv",
                title = "Game of Thrones",
                posterPath = "/got.jpg",
                viewsCount = 45,
                lastWatchedAtMs = 1000L
            )
        )

        val localMovies = listOf(
            Movie(id = 10L, name = "EN - Fight Club (1999) [4K]", tmdbId = 550L),
            Movie(id = 11L, name = "Inception (2010) [FHD]", tmdbId = 0L) // fallback title match
        )
        val localSeries = listOf(
            Series(id = 20L, name = "AR | Breaking Bad [FHD]", tmdbId = 1396L),
            Series(id = 21L, name = "Game of Thrones", tmdbId = 1399L)
        )

        val moviesOnly = TrendingMediaRepository.resolveLocalMoviesFromList(trendingItems, localMovies)
        assertEquals(listOf(10L, 11L), moviesOnly.map { it.id })

        val seriesOnly = TrendingMediaRepository.resolveLocalSeriesFromList(trendingItems, localSeries)
        assertEquals(listOf(20L, 21L), seriesOnly.map { it.id })

        val combinedHome = TrendingMediaRepository.resolveLocalHomeItemsFromLists(
            trendingItems,
            localMovies,
            localSeries
        )
        assertEquals(4, combinedHome.size)
        assertTrue(combinedHome[0] is Series && (combinedHome[0] as Series).id == 20L)
        assertTrue(combinedHome[1] is Movie && (combinedHome[1] as Movie).id == 10L)
        assertTrue(combinedHome[2] is Movie && (combinedHome[2] as Movie).id == 11L)
        assertTrue(combinedHome[3] is Series && (combinedHome[3] as Series).id == 21L)
    }
}
