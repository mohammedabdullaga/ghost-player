package com.eliteprime.app.domain.model

import com.eliteprime.app.data.config.CloudflareConfigRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandConfigSurfaceTest {

    @Test
    fun `homeBrandCards excludes unpinned live, vod, and series catalog cards`() {
        val config = BrandConfig(
            brandCards = listOf(
                BrandCardConfig(
                    id = 1L,
                    title = "beIN Sports",
                    contentType = BrandCardConfig.CONTENT_TYPE_LIVE,
                    surfaceScope = "",
                    showOnHome = false,
                    categoryIds = listOf("10"),
                    sortOrder = 0,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 2L,
                    title = "Netflix Movies",
                    contentType = BrandCardConfig.CONTENT_TYPE_VOD,
                    surfaceScope = BrandCardConfig.SURFACE_MOVIES,
                    showOnHome = false,
                    categoryIds = listOf("20"),
                    sortOrder = 1,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 3L,
                    title = "Shahid Series",
                    contentType = BrandCardConfig.CONTENT_TYPE_SERIES,
                    surfaceScope = BrandCardConfig.SURFACE_SERIES,
                    showOnHome = false,
                    categoryIds = listOf("30"),
                    sortOrder = 2,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 4L,
                    title = "Ramadan 2026",
                    contentType = BrandCardConfig.CONTENT_TYPE_SERIES,
                    surfaceScope = BrandCardConfig.SURFACE_HOME,
                    showOnHome = true,
                    categoryIds = listOf("40"),
                    sortOrder = 3,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 5L,
                    title = "Pinned Featured Live",
                    contentType = BrandCardConfig.CONTENT_TYPE_LIVE,
                    surfaceScope = BrandCardConfig.SURFACE_LIVE,
                    showOnHome = true,
                    categoryIds = listOf("50"),
                    sortOrder = 1,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 6L,
                    title = "Hidden Home Campaign",
                    contentType = BrandCardConfig.CONTENT_TYPE_SERIES,
                    surfaceScope = BrandCardConfig.SURFACE_HOME,
                    showOnHome = true,
                    categoryIds = listOf("60"),
                    sortOrder = 0,
                    enabled = false
                )
            )
        )

        val homeCards = config.homeBrandCards()
        assertEquals(listOf("Pinned Featured Live", "Ramadan 2026"), homeCards.map { it.title })

        assertEquals(listOf("beIN Sports", "Pinned Featured Live"), config.liveBrandCards().map { it.title })
        assertEquals(listOf("Netflix Movies"), config.moviesBrandCards().map { it.title })
        assertEquals(listOf("Shahid Series", "Ramadan 2026"), config.seriesBrandCards().map { it.title })

        assertEquals(homeCards, config.cardsForSurface("home"))
        assertEquals(config.liveBrandCards(), config.cardsForSurface("live"))
        assertEquals(config.moviesBrandCards(), config.cardsForSurface("movies"))
        assertEquals(config.moviesBrandCards(), config.cardsForSurface("vod"))
        assertEquals(config.seriesBrandCards(), config.cardsForSurface("series"))
    }

    @Test
    fun `parseBrandConfigJson deserializes surface_scope and show_on_home safely`() {
        val rawJson = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "hosts": ["http://newbh4k.store"],
              "brand_cards": [
                {
                  "id": 11,
                  "brand_id": "meem_tv",
                  "title": "beIN Sports",
                  "content_type": "live",
                  "surface_scope": "live",
                  "show_on_home": false,
                  "category_ids": ["10"],
                  "sort_order": 0,
                  "enabled": true
                },
                {
                  "id": 12,
                  "brand_id": "meem_tv",
                  "title": "Ramadan Spotlight",
                  "content_type": "series",
                  "surface_scope": "home",
                  "show_on_home": true,
                  "category_ids": ["99"],
                  "sort_order": 1,
                  "enabled": true
                }
              ]
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(rawJson)
        assertNotNull(parsed)
        val cards = parsed!!.brandCards
        assertEquals(2, cards.size)
        assertEquals(BrandCardConfig.SURFACE_LIVE, cards[0].resolvedSurfaceScope())
        assertFalse(cards[0].isPinnedToHome())
        assertEquals(BrandCardConfig.SURFACE_HOME, cards[1].resolvedSurfaceScope())
        assertTrue(cards[1].isPinnedToHome())
        assertEquals(listOf("Ramadan Spotlight"), parsed.homeBrandCards().map { it.title })
    }

    @Test
    fun `resolvedHomeBrandCards falls back to live network brands when zero cards are pinned to Home`() {
        val unpinnedConfig = BrandConfig(
            brandCards = listOf(
                BrandCardConfig(id = 1L, title = "beIN Sports", contentType = "live", showOnHome = false, sortOrder = 0, enabled = true),
                BrandCardConfig(id = 2L, title = "Netflix Movies", contentType = "vod", showOnHome = false, sortOrder = 1, enabled = true),
                BrandCardConfig(id = 3L, title = "Shahid Series", contentType = "series", showOnHome = false, sortOrder = 2, enabled = true)
            )
        )

        assertTrue(unpinnedConfig.homeBrandCards().isEmpty())
        assertEquals(listOf("beIN Sports"), unpinnedConfig.resolvedHomeBrandCards().map { it.title })
    }
}
