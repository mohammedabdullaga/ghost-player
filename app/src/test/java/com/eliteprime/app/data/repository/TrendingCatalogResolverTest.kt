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
    fun `qualifiesAsTrending requires at least 3 distinct viewers within the last 7 days`() {
        val nowMs = 1_750_000_000_000L
        val oneHourAgo = nowMs - 3_600_000L
        val eightDaysAgo = nowMs - (8L * 24L * 60L * 60L * 1000L)

        // Fewer than 3 unique viewers should NEVER appear as trending
        assertFalse(TrendingMediaRepository.qualifiesAsTrending(0, oneHourAgo, nowMs))
        assertFalse(TrendingMediaRepository.qualifiesAsTrending(1, oneHourAgo, nowMs))
        assertFalse(TrendingMediaRepository.qualifiesAsTrending(2, oneHourAgo, nowMs))

        // 3 or more distinct viewers within 7 days qualifies
        assertTrue(TrendingMediaRepository.qualifiesAsTrending(3, oneHourAgo, nowMs))
        assertTrue(TrendingMediaRepository.qualifiesAsTrending(12, oneHourAgo, nowMs))

        // Even 10 viewers expires after 7 days of inactivity
        assertFalse(TrendingMediaRepository.qualifiesAsTrending(10, eightDaysAgo, nowMs))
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
        assertEquals(listOf(10L, 11L), moviesOnly.map { it.media.id })
        assertEquals(listOf(95L, 60L), moviesOnly.map { it.viewsCount })

        val seriesOnly = TrendingMediaRepository.resolveLocalSeriesFromList(trendingItems, localSeries)
        assertEquals(listOf(20L, 21L), seriesOnly.map { it.media.id })
        assertEquals(listOf(120L, 45L), seriesOnly.map { it.viewsCount })

        val combinedHome = TrendingMediaRepository.resolveLocalHomeItemsFromLists(
            trendingItems,
            localMovies,
            localSeries
        )
        assertEquals(4, combinedHome.size)
        assertTrue(combinedHome[0].media is Series && (combinedHome[0].media as Series).id == 20L)
        assertEquals(120L, combinedHome[0].viewsCount)
        assertTrue(combinedHome[1].media is Movie && (combinedHome[1].media as Movie).id == 10L)
        assertEquals(95L, combinedHome[1].viewsCount)
        assertTrue(combinedHome[2].media is Movie && (combinedHome[2].media as Movie).id == 11L)
        assertEquals(60L, combinedHome[2].viewsCount)
        assertTrue(combinedHome[3].media is Series && (combinedHome[3].media as Series).id == 21L)
        assertEquals(45L, combinedHome[3].viewsCount)
    }

    @Test
    fun `arabic orthographic variants and server wrappers match across Arena Live and GHOST TV`() {
        val trendingFromArenaLive = listOf(
            TrendingMediaItem(
                mediaId = "tv_1001",
                tmdbId = 1001,
                type = "tv",
                title = "الأرض",
                posterPath = "",
                viewsCount = 80,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_1002",
                tmdbId = 1002,
                type = "tv",
                title = "مسلسل الأرض الطيبة - مترجم (2024)",
                posterPath = "",
                viewsCount = 70,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "movie_1003",
                tmdbId = 1003,
                type = "movie",
                title = "فيلم ولاد رزق ٣",
                posterPath = "",
                viewsCount = 65,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_1004",
                tmdbId = 1004,
                type = "tv",
                title = "أبو جبل",
                posterPath = "",
                viewsCount = 55,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_1005",
                tmdbId = 1005,
                type = "tv",
                title = "الحفرة (Çukur)",
                posterPath = "",
                viewsCount = 50,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_1006",
                tmdbId = 1006,
                type = "tv",
                title = "كريستال",
                posterPath = "",
                viewsCount = 40,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_1007",
                tmdbId = 1007,
                type = "tv",
                title = "ليلى",
                posterPath = "",
                viewsCount = 35,
                lastWatchedAtMs = 1000L
            )
        )

        // GHOST TV catalog entries with no TMDB IDs and different Arabic spelling / IPTV tags
        val ghostMovies = listOf(
            Movie(id = 301L, name = "AR | ولاد رزق 3 [4K]", tmdbId = 0L),
            Movie(id = 302L, name = "AR | ولاد رزق 2 [4K]", tmdbId = 0L)
        )
        val ghostSeries = listOf(
            Series(id = 401L, name = "الارض", tmdbId = 0L),
            Series(id = 402L, name = "SHAHID - الارض الطيبه [FHD]", tmdbId = 0L),
            Series(id = 403L, name = "AR - ابوجبل", tmdbId = 0L),
            Series(id = 404L, name = "TR | Cukur", tmdbId = 0L),
            Series(id = 405L, name = "مسلسل كرستال", tmdbId = 0L),
            Series(id = 406L, name = "AR - ليلي (2024)", tmdbId = 0L)
        )

        val resolved = TrendingMediaRepository.resolveAgainstLists(
            trendingFromArenaLive,
            ghostMovies,
            ghostSeries
        )

        assertEquals(401L, resolved[0].localSeriesId) // الأرض -> الارض
        assertEquals(402L, resolved[1].localSeriesId) // مسلسل الأرض الطيبة - مترجم -> SHAHID - الارض الطيبه [FHD]
        assertEquals(301L, resolved[2].localMovieId)  // فيلم ولاد رزق ٣ -> AR | ولاد رزق 3 [4K]
        assertEquals(403L, resolved[3].localSeriesId) // أبو جبل -> AR - ابوجبل
        assertEquals(404L, resolved[4].localSeriesId) // الحفرة (Çukur) -> TR | Cukur
        assertEquals(405L, resolved[5].localSeriesId) // كريستال -> مسلسل كرستال
        assertEquals(406L, resolved[6].localSeriesId) // ليلى -> AR - ليلي (2024)
    }

    @Test
    fun `fuzzy matcher prevents false positives across unrelated Arabic titles and different sequels`() {
        val trendingItems = listOf(
            TrendingMediaItem(
                mediaId = "tv_2001",
                tmdbId = 2001,
                type = "tv",
                title = "الأرض",
                posterPath = "",
                viewsCount = 50,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "movie_2002",
                tmdbId = 2002,
                type = "movie",
                title = "ولاد رزق 3",
                posterPath = "",
                viewsCount = 45,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "movie_2003",
                tmdbId = 2003,
                type = "movie",
                title = "Fast 5",
                posterPath = "",
                viewsCount = 40,
                lastWatchedAtMs = 1000L
            )
        )

        val ghostMovies = listOf(
            Movie(id = 501L, name = "ولاد رزق 2", tmdbId = 0L),
            Movie(id = 502L, name = "Fast 9", tmdbId = 0L)
        )
        val ghostSeries = listOf(
            Series(id = 601L, name = "أرض النفاق", tmdbId = 0L)
        )

        val resolved = TrendingMediaRepository.resolveAgainstLists(trendingItems, ghostMovies, ghostSeries)
        assertNull(resolved[0].localSeriesId) // الأرض must NOT match أرض النفاق
        assertNull(resolved[1].localMovieId)  // ولاد رزق 3 must NOT match ولاد رزق 2
        assertNull(resolved[2].localMovieId)  // Fast 5 must NOT match Fast 9
    }

    @Test
    fun `mixed script bilingual titles without separator and single-letter prefixes match GHOST TV`() {
        val trendingFromArenaLive = listOf(
            TrendingMediaItem(
                mediaId = "tv_3001",
                tmdbId = 0,
                type = "tv",
                title = "S - Yeralti تحت الارض",
                posterPath = "",
                viewsCount = 90,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_3002",
                tmdbId = 0,
                type = "tv",
                title = "S - Yeraltı تحت الارض",
                posterPath = "",
                viewsCount = 85,
                lastWatchedAtMs = 1000L
            ),
            TrendingMediaItem(
                mediaId = "tv_3003",
                tmdbId = 0,
                type = "tv",
                title = "تحت الارض",
                posterPath = "",
                viewsCount = 80,
                lastWatchedAtMs = 1000L
            )
        )

        val ghostSeriesArabic = listOf(
            Series(id = 701L, name = "تحت الأرض - مترجم", tmdbId = 0L)
        )
        val resolvedArabic = TrendingMediaRepository.resolveAgainstLists(
            trendingFromArenaLive,
            emptyList(),
            ghostSeriesArabic
        )
        assertEquals(701L, resolvedArabic[0].localSeriesId) // S - Yeralti تحت الارض -> تحت الأرض - مترجم
        assertEquals(701L, resolvedArabic[1].localSeriesId) // S - Yeraltı تحت الارض -> تحت الأرض - مترجم
        assertEquals(701L, resolvedArabic[2].localSeriesId) // تحت الارض -> تحت الأرض - مترجم

        // Also verify Latin/Turkish side matches when GHOST TV only has the Turkish name
        val ghostSeriesTurkish = listOf(
            Series(id = 702L, name = "TR - Yeraltı - مترجم", tmdbId = 0L)
        )
        val resolvedTurkish = TrendingMediaRepository.resolveAgainstLists(
            listOf(trendingFromArenaLive[0]),
            emptyList(),
            ghostSeriesTurkish
        )
        assertEquals(702L, resolvedTurkish[0].localSeriesId) // S - Yeralti تحت الارض -> TR - Yeraltı - مترجم
    }

    @Test
    fun `homonym disambiguation picks Turkish series over Egyptian series when trending item is bilingual or foreign`() {
        val trendingTurkishYeralti = TrendingMediaItem(
            mediaId = "tv_281234",
            tmdbId = 281234,
            type = "tv",
            title = "S - Yeralti تحت الارض",
            posterPath = "",
            viewsCount = 150,
            lastWatchedAtMs = 1000L
        )

        // GHOST TV has BOTH the older Egyptian series (even listed first, with 4K + a different tmdbId!)
        // and the Turkish subtitled series.
        val ghostSeries = listOf(
            Series(
                id = 801L,
                name = "AR - تحت الأرض [4K]",
                remoteCategoryId = "10",
                tmdbId = 54321L, // Different TMDB ID (Egyptian series)
                releaseDate = "2013-07-10",
                lastModified = "1600000000"
            ),
            Series(
                id = 802L,
                name = "تحت الأرض - مترجم",
                remoteCategoryId = "20",
                tmdbId = 0L, // Not yet enriched on GHOST TV
                releaseDate = "2026-01-20",
                lastModified = "1740000000"
            )
        )
        val categories = mapOf(
            "10" to "مسلسلات مصرية",
            "20" to "مسلسلات تركية مترجمة"
        )

        // 1. With category metadata: must pick Turkish (802L) over Egyptian (801L)
        val resolvedWithCats = TrendingMediaRepository.resolveAgainstLists(
            items = listOf(trendingTurkishYeralti),
            movies = emptyList(),
            seriesList = ghostSeries,
            seriesCategoryNames = categories
        )
        assertEquals(802L, resolvedWithCats[0].localSeriesId)

        // 2. Even WITHOUT category metadata or release dates (just raw names):
        //    "S - Yeralti تحت الارض" must still pick "تحت الأرض - مترجم" (802L) over "تحت الأرض" (801L)
        val minimalSeries = listOf(
            Series(id = 801L, name = "تحت الأرض", tmdbId = 0L),
            Series(id = 802L, name = "تحت الأرض - مترجم", tmdbId = 0L)
        )
        val resolvedMinimal = TrendingMediaRepository.resolveAgainstLists(
            items = listOf(trendingTurkishYeralti),
            movies = emptyList(),
            seriesList = minimalSeries
        )
        assertEquals(802L, resolvedMinimal[0].localSeriesId)

        // 3. Reverse direction: when a native Egyptian trending series is matched,
        //    it must pick the Egyptian series (801L), NOT the Turkish subtitled one (802L)
        val trendingEgyptian = TrendingMediaItem(
            mediaId = "tv_99999",
            tmdbId = 99999,
            type = "tv",
            title = "مسلسل تحت الأرض",
            posterPath = "",
            viewsCount = 50,
            lastWatchedAtMs = 1000L
        )
        val resolvedEgyptian = TrendingMediaRepository.resolveAgainstLists(
            items = listOf(trendingEgyptian),
            movies = emptyList(),
            seriesList = listOf(
                Series(id = 802L, name = "تحت الأرض - مترجم", remoteCategoryId = "20"),
                Series(id = 801L, name = "تحت الأرض", remoteCategoryId = "10")
            ),
            seriesCategoryNames = categories
        )
        assertEquals(801L, resolvedEgyptian[0].localSeriesId)
    }
}
