package com.eliteprime.app.ui.screens.brands

import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.BrandConfig
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DynamicBrandCardLogicTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun subCardsAreExcludedFromOuterShelvesAndReturnedBySubCardsFor() {
        val raw = """
            {
              "brand_id": "meem_tv",
              "brand_cards": [
                {
                  "id": 10,
                  "brand_id": "meem_tv",
                  "parent_card_id": null,
                  "title": "Netflix",
                  "content_type": "vod",
                  "surface_scope": "movies",
                  "show_on_home": true,
                  "category_ids": [],
                  "sort_order": 0,
                  "enabled": true
                },
                {
                  "id": 11,
                  "brand_id": "meem_tv",
                  "parent_card_id": 10,
                  "title": "Netflix Action",
                  "content_type": "vod",
                  "surface_scope": "movies",
                  "show_on_home": true,
                  "category_ids": ["101"],
                  "sort_order": 2,
                  "enabled": true
                },
                {
                  "id": 12,
                  "brand_id": "meem_tv",
                  "parent_card_id": 10,
                  "title": "Netflix Kids",
                  "content_type": "vod",
                  "surface_scope": "movies",
                  "show_on_home": false,
                  "category_ids": ["102"],
                  "sort_order": 1,
                  "enabled": true
                },
                {
                  "id": 13,
                  "brand_id": "meem_tv",
                  "parent_card_id": 10,
                  "title": "Netflix Hidden",
                  "content_type": "series",
                  "surface_scope": "movies",
                  "show_on_home": false,
                  "category_ids": ["103"],
                  "sort_order": 0,
                  "enabled": false
                }
              ]
            }
        """.trimIndent()

        val config = json.decodeFromString<BrandConfig>(raw)

        // Outer shelves only include top-level Main Cards (never Sub-Cards, even if show_on_home was true)
        assertEquals(listOf("Netflix"), config.moviesBrandCards().map { it.title })
        assertEquals(listOf("Netflix"), config.homeBrandCards().map { it.title })
        assertEquals(listOf("Netflix"), config.enabledBrandCards().map { it.title })
        assertNull(config.moviesBrandCards().first().parentCardId)
        assertFalse(config.moviesBrandCards().first().isSubCard)

        // Sub-Cards under Netflix are sorted by sort_order and exclude disabled ones
        val subs = config.subCardsFor(10L)
        assertEquals(listOf("Netflix Kids", "Netflix Action"), subs.map { it.title })
        assertTrue(subs.all { it.isSubCard && it.parentCardId == 10L })
    }

    @Test
    fun combineBrandCardItemsDeduplicatesAndAddsTypeBadgesWhenMixed() {
        val mainItem = DynamicCatalogItem(id = 1L, title = "Shared Movie", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD)
        val subVod = listOf(
            DynamicCatalogItem(id = 1L, title = "Shared Movie", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD),
            DynamicCatalogItem(id = 2L, title = "Kids Movie", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD)
        )
        val subSeries = listOf(
            DynamicCatalogItem(id = 1L, title = "Series With Same Numeric Id", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_SERIES)
        )

        val combined = combineBrandCardItems(mainItem.let(::listOf), listOf(subVod, subSeries))

        assertEquals(3, combined.size)
        assertEquals(listOf("Shared Movie", "Kids Movie", "Series With Same Numeric Id"), combined.map { it.title })
        assertTrue(combined.all { it.showTypeBadge })
    }

    @Test
    fun combineBrandCardItemsSingleTypeKeepsOriginalBadgeFlag() {
        val sub1 = listOf(
            DynamicCatalogItem(id = 10L, title = "Action 1", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD)
        )
        val sub2 = listOf(
            DynamicCatalogItem(id = 20L, title = "Kids 1", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD)
        )

        val combined = combineBrandCardItems(emptyList(), listOf(sub1, sub2))
        assertEquals(2, combined.size)
        assertTrue(combined.none { it.showTypeBadge })
    }

    @Test
    fun filterDynamicCatalogItemsMatchesArabicAndEnglishAndRanksPrefixFirst() {
        val catalog = listOf(
            DynamicCatalogItem(id = 1L, title = "The Dark Knight", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD),
            DynamicCatalogItem(id = 2L, title = "Dark", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_SERIES),
            DynamicCatalogItem(id = 3L, title = "تحت الأرض - مترجم", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_SERIES),
            DynamicCatalogItem(id = 4L, title = "Spider-Man", imageUrl = null, contentType = BrandCardConfig.CONTENT_TYPE_VOD)
        )

        // Blank query preserves exact admin order
        assertEquals(catalog.map { it.id }, filterDynamicCatalogItems(catalog, "   ").map { it.id })

        // English prefix match ("Dark") ranks ahead of mid-title match ("The Dark Knight")
        val darkMatches = filterDynamicCatalogItems(catalog, "dark")
        assertEquals(listOf(2L, 1L), darkMatches.map { it.id })

        // Arabic orthographic normalization ("الارض" matches "الأرض")
        val arabicMatches = filterDynamicCatalogItems(catalog, "تحت الارض")
        assertEquals(listOf(3L), arabicMatches.map { it.id })

        // Punctuation-insensitive match ("spider man" matches "Spider-Man")
        val spiderMatches = filterDynamicCatalogItems(catalog, "spider man")
        assertEquals(listOf(4L), spiderMatches.map { it.id })
    }
}
