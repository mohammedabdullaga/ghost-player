package com.eliteprime.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LastDestinationStoreTest {

    @Test
    fun `movie player route maps safely to movie_details page and never returns player`() {
        val playerSnapshot = NavDestinationSnapshot(
            routeTemplate = "player/{id}/{type}/{title}?url={url}&from={from}",
            args = mapOf(
                "id" to 42819L,
                "type" to "movie",
                "title" to "Inception"
            )
        )

        val safe = LastDestinationStore.resolveSafeRoute(
            current = playerSnapshot,
            previousSafeRoute = "home"
        )

        assertEquals("movie_details/42819", safe)
    }

    @Test
    fun `series player route maps to previous series_details or resolves via episode lookup`() {
        val playerSnapshot = NavDestinationSnapshot(
            routeTemplate = "player/{id}/{type}/{title}?url={url}&from={from}",
            args = mapOf(
                "id" to 9001L,
                "type" to "series",
                "title" to "Episode 1"
            )
        )

        val fromPrevious = LastDestinationStore.resolveSafeRoute(
            current = playerSnapshot,
            previousSafeRoute = "series_details/777"
        )
        assertEquals("series_details/777", fromPrevious)

        val fromEpisodeLookup = LastDestinationStore.resolveSafeRoute(
            current = playerSnapshot,
            previousSafeRoute = "home",
            resolveSeriesIdForEpisode = { episodeId -> if (episodeId == 9001L) 555L else null }
        )
        assertEquals("series_details/555", fromEpisodeLookup)
    }

    @Test
    fun `live and catchup player routes map to originating non-streaming screen`() {
        val liveFromBrand = NavDestinationSnapshot(
            routeTemplate = "player/{id}/{type}/{title}?url={url}&from={from}",
            args = mapOf("id" to 101L, "type" to "live", "from" to "brand")
        )
        assertEquals(
            "brand_catalog/bein",
            LastDestinationStore.resolveSafeRoute(liveFromBrand, previousSafeRoute = "brand_catalog/bein")
        )

        val liveFromRadar = NavDestinationSnapshot(
            routeTemplate = "player/{id}/{type}/{title}?url={url}&from={from}",
            args = mapOf("id" to 101L, "type" to "live", "from" to "radar")
        )
        assertEquals(
            "radar",
            LastDestinationStore.resolveSafeRoute(liveFromRadar, previousSafeRoute = "home")
        )

        val catchupPlayer = NavDestinationSnapshot(
            routeTemplate = "player/{id}/{type}/{title}?url={url}&from={from}",
            args = mapOf("id" to 101L, "type" to "catchup", "from" to "catchup")
        )
        assertEquals(
            "catchup",
            LastDestinationStore.resolveSafeRoute(catchupPlayer, previousSafeRoute = "catchup")
        )
    }

    @Test
    fun `brand cards, categories, and login resolve accurately`() {
        assertNull(LastDestinationStore.resolveSafeRoute(NavDestinationSnapshot("login"), null))

        assertEquals(
            "brand_movies/netflix",
            LastDestinationStore.resolveSafeRoute(
                NavDestinationSnapshot("brand_movies/{brandId}", mapOf("brandId" to "netflix")),
                "movies"
            )
        )

        assertEquals(
            "brand_series/shahid",
            LastDestinationStore.resolveSafeRoute(
                NavDestinationSnapshot("brand_series/{brandId}", mapOf("brandId" to "shahid")),
                "series"
            )
        )

        assertEquals(
            "brand_catalog/bein",
            LastDestinationStore.resolveSafeRoute(
                NavDestinationSnapshot("brand_catalog/{brandKey}", mapOf("brandKey" to "bein")),
                "home"
            )
        )

        assertEquals(
            "movie_category_detail/12/Action%20Movies",
            LastDestinationStore.resolveSafeRoute(
                NavDestinationSnapshot(
                    "movie_category_detail/{catId}/{catName}",
                    mapOf("catId" to "12", "catName" to "Action Movies")
                ),
                "movies"
            )
        )
    }

    @Test
    fun `sanitizeForRestore strictly blocks player, login, and home while normalizing TV routes`() {
        assertNull(LastDestinationStore.sanitizeForRestore("player/123/movie/Test", isTv = false))
        assertNull(LastDestinationStore.sanitizeForRestore("player/123/live/beIN", isTv = true))
        assertNull(LastDestinationStore.sanitizeForRestore("login", isTv = false))
        assertNull(LastDestinationStore.sanitizeForRestore("home", isTv = true))
        assertNull(LastDestinationStore.sanitizeForRestore("unknown_route/123", isTv = false))

        assertEquals("movie_details/123", LastDestinationStore.sanitizeForRestore("movie_details/123", isTv = true))
        assertEquals("brand_movies/netflix", LastDestinationStore.sanitizeForRestore("brand_movies/netflix", isTv = false))
        assertEquals("continue_watching", LastDestinationStore.sanitizeForRestore("my_area?tab=continue_watching", isTv = true))
        assertEquals("trending", LastDestinationStore.sanitizeForRestore("my_area", isTv = true))
        assertEquals(
            "series_category_detail/44/Drama",
            LastDestinationStore.sanitizeForRestore("vod_category_detail/series/44/Drama", isTv = true)
        )
    }

    @Test
    fun `shouldDeferBackCommit holds deeper card on back-pop but commits immediately on forward nav`() {
        // Rapid Back from movie page to movies/home is deferred so Back-Back-Exit preserves the movie page
        assertTrue(
            LastDestinationStore.shouldDeferBackCommit(
                currentCommittedRoute = "movie_details/123",
                newSafeRoute = "movies",
                isBackPop = true
            )
        )
        assertTrue(
            LastDestinationStore.shouldDeferBackCommit(
                currentCommittedRoute = "brand_movies/netflix",
                newSafeRoute = "home",
                isBackPop = true
            )
        )

        // Even if a NavController relaunch didn't classify the transition as a pop,
        // returning straight to Home from a deeper content screen still defers
        assertTrue(
            LastDestinationStore.shouldDeferBackCommit(
                currentCommittedRoute = "series_details/17737",
                newSafeRoute = "home",
                isBackPop = false
            )
        )

        // Forward navigation to another content card commits immediately
        assertFalse(
            LastDestinationStore.shouldDeferBackCommit(
                currentCommittedRoute = "movie_details/123",
                newSafeRoute = "brand_movies/disney",
                isBackPop = false
            )
        )

        // Leaving Settings back to Home commits immediately
        assertFalse(
            LastDestinationStore.shouldDeferBackCommit(
                currentCommittedRoute = "settings",
                newSafeRoute = "home",
                isBackPop = true
            )
        )
    }

    @Test
    fun `requiresAutoPreviewSuppression flags live and brand_catalog routes to prevent bandwidth drain`() {
        assertTrue(LastDestinationStore.requiresAutoPreviewSuppression("live"))
        assertTrue(LastDestinationStore.requiresAutoPreviewSuppression("brand_catalog/bein"))
        assertTrue(LastDestinationStore.requiresAutoPreviewSuppression("brand_catalog/sky"))

        assertFalse(LastDestinationStore.requiresAutoPreviewSuppression("movie_details/123"))
        assertFalse(LastDestinationStore.requiresAutoPreviewSuppression("series_details/456"))
        assertFalse(LastDestinationStore.requiresAutoPreviewSuppression("brand_movies/netflix"))
        assertFalse(LastDestinationStore.requiresAutoPreviewSuppression("brand_series/shahid"))
        assertFalse(LastDestinationStore.requiresAutoPreviewSuppression("movies"))
    }
}
