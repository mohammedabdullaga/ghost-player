package com.eliteprime.app.data.repository

import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.SeriesBrandFilterEngine
import com.eliteprime.app.data.model.SeriesBrandRegistry
import com.eliteprime.app.data.model.SeriesBrandSortOption
import com.eliteprime.app.data.model.SeriesBrandTagFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesBrandFilterTest {

    private fun series(
        id: Long,
        name: String,
        catId: String,
        lastModified: String = "1700000000",
        rating: Double = 0.0,
        releaseDate: String? = null,
        backdropUrl: String? = "https://img.example/$id-bg.jpg",
        plot: String? = null
    ) = Series(
        id = id,
        name = name,
        cover = "https://img.example/$id.jpg",
        backdropUrl = backdropUrl,
        lastModified = lastModified,
        remoteCategoryId = catId,
        rating = rating,
        releaseDate = releaseDate,
        plot = plot
    )

    @Test
    fun registryContainsAllSeriesBrandsWithExactCategoryIds() {
        assertEquals(13, SeriesBrandRegistry.BRANDS.size)

        val netflix = SeriesBrandRegistry.findById("netflix")!!
        assertEquals(
            listOf("76", "77", "78", "80", "81", "104", "109", "130", "410"),
            netflix.allCategoryIds
        )
        assertEquals(listOf("76"), netflix.subCategories.first { it.id == "series" }.categoryIds)
        assertEquals(listOf("77"), netflix.subCategories.first { it.id == "asia" }.categoryIds)
        assertEquals(listOf("78"), netflix.subCategories.first { it.id == "wwe" }.categoryIds)
        assertEquals(listOf("80"), netflix.subCategories.first { it.id == "anime" }.categoryIds)
        assertEquals(listOf("81"), netflix.subCategories.first { it.id == "kids" }.categoryIds)
        assertEquals(listOf("104", "109"), netflix.subCategories.first { it.id == "fr" }.categoryIds)
        assertEquals(listOf("130"), netflix.subCategories.first { it.id == "de" }.categoryIds)
        assertEquals(listOf("410"), netflix.subCategories.first { it.id == "es" }.categoryIds)

        val shahid = SeriesBrandRegistry.findById("shahid")!!
        assertEquals(listOf("16", "49"), shahid.allCategoryIds)
        assertEquals(listOf("16"), shahid.subCategories.first { it.id == "originals" }.categoryIds)
        assertEquals(listOf("49"), shahid.subCategories.first { it.id == "kids" }.categoryIds)

        assertEquals(listOf("18"), SeriesBrandRegistry.findById("tod")!!.allCategoryIds)
        assertEquals(listOf("19"), SeriesBrandRegistry.findById("viu")!!.allCategoryIds)
        assertEquals(listOf("17"), SeriesBrandRegistry.findById("watch_it")!!.allCategoryIds)
        assertEquals(listOf("82", "412"), SeriesBrandRegistry.findById("prime_video")!!.allCategoryIds)
        assertEquals(listOf("89"), SeriesBrandRegistry.findById("disney_plus")!!.allCategoryIds)
        assertEquals(listOf("90"), SeriesBrandRegistry.findById("discovery")!!.allCategoryIds)

        val turkish = SeriesBrandRegistry.findById("turkish_ott_tv")!!
        assertEquals(listOf("97", "98", "94", "95", "99", "820", "822", "821"), turkish.allCategoryIds)
        assertEquals(listOf("blutv", "tabii", "exxen"), turkish.primarySubCategories.map { it.id })
        assertEquals(listOf("now_tv", "tv8", "atv", "showtv"), turkish.optionalSubCategories.map { it.id })

        val uhd = SeriesBrandRegistry.findById("uhd_4k_series")!!
        assertEquals(listOf("36", "37"), uhd.allCategoryIds)

        assertEquals(listOf("131"), SeriesBrandRegistry.findById("marvel_studios")!!.allCategoryIds)
        assertEquals(listOf("855"), SeriesBrandRegistry.findById("wwe")!!.allCategoryIds)
        assertEquals(listOf("423"), SeriesBrandRegistry.findById("adult_swim")!!.allCategoryIds)
    }

    @Test
    fun netflixSubCategoriesCountAndFilterCorrectlyInMemory() {
        val netflix = SeriesBrandRegistry.findById("netflix")!!
        val items = listOf(
            series(1, "NF: Stranger Things (2016)", "76", lastModified = "1700000100", rating = 8.7),
            series(2, "NF: Squid Game (2021)", "77", lastModified = "1700000300", rating = 8.0),
            series(3, "FR: Lupin (2021)", "104", lastModified = "1700000200", rating = 7.5),
            series(4, "FR: Miraculous (2022)", "109", lastModified = "1700000400", rating = 7.2),
            series(5, "DE: Dark (2017)", "130", lastModified = "1700000050", rating = 8.8),
            series(6, "ES: Elite (2018)", "410", lastModified = "1700000250", rating = 7.3)
        ).map(SeriesBrandFilterEngine::toBrandSeriesItem)

        val counts = SeriesBrandFilterEngine.computeSubCategoryCounts(netflix, items)
        assertEquals(6, counts[SeriesBrandRegistry.SUB_CATEGORY_ALL])
        assertEquals(1, counts["series"])
        assertEquals(1, counts["asia"])
        assertEquals(2, counts["fr"])
        assertEquals(1, counts["de"])
        assertEquals(1, counts["es"])

        val frOnly = SeriesBrandFilterEngine.filterAndSort(
            brand = netflix,
            allItems = items,
            selectedSubCategoryId = "fr"
        )
        assertEquals(listOf(4L, 3L), frOnly.map { it.seriesId })
    }

    @Test
    fun turkishOttOptionalTabsFilterWithoutDroppingFromAll() {
        val turkish = SeriesBrandRegistry.findById("turkish_ott_tv")!!
        val items = listOf(
            series(10, "Behzat C", "97", lastModified = "1700000100", rating = 8.4),
            series(11, "Prens", "98", lastModified = "1700000200", rating = 8.6),
            series(12, "Gassal", "94", lastModified = "1700000300", rating = 8.9),
            series(13, "Gibi", "95", lastModified = "1700000150", rating = 9.0),
            series(14, "Kizil Goncalar", "99", lastModified = "1700000400", rating = 8.2),
            series(15, "Survivor", "820", lastModified = "1700000050", rating = 6.5)
        ).map(SeriesBrandFilterEngine::toBrandSeriesItem)

        val all = SeriesBrandFilterEngine.filterAndSort(turkish, items)
        assertEquals(6, all.size)

        val bluTv = SeriesBrandFilterEngine.filterAndSort(turkish, items, selectedSubCategoryId = "blutv")
        assertEquals(listOf(11L, 10L), bluTv.map { it.seriesId })

        val nowTv = SeriesBrandFilterEngine.filterAndSort(turkish, items, selectedSubCategoryId = "now_tv")
        assertEquals(listOf(14L), nowTv.map { it.seriesId })
    }

    @Test
    fun sortingSupportsNewestAddedRatingAndTitleAz() {
        val shahid = SeriesBrandRegistry.findById("shahid")!!
        val items = listOf(
            series(1, "Zainab", "16", lastModified = "1700000100", rating = 6.5),
            series(2, "Al Hayba", "16", lastModified = "1700000300", rating = 8.9),
            series(3, "Bab Al Hara", "16", lastModified = "1700000200", rating = 7.8)
        ).map(SeriesBrandFilterEngine::toBrandSeriesItem)

        assertEquals(
            listOf(2L, 3L, 1L),
            SeriesBrandFilterEngine.filterAndSort(shahid, items, sortOption = SeriesBrandSortOption.NEWEST_ADDED).map { it.seriesId }
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            SeriesBrandFilterEngine.filterAndSort(shahid, items, sortOption = SeriesBrandSortOption.RATING_HIGH_TO_LOW).map { it.seriesId }
        )
        assertEquals(
            listOf(2L, 3L, 1L),
            SeriesBrandFilterEngine.filterAndSort(shahid, items, sortOption = SeriesBrandSortOption.TITLE_AZ).map { it.seriesId }
        )

        val itemsDiffOrder = listOf(
            series(10, "Charlie (2021)", "16", lastModified = "1700000300", rating = 5.0),
            series(11, "Alpha (2025)", "16", lastModified = "1700000100", rating = 9.2),
            series(12, "Bravo (2023)", "16", lastModified = "1700000200", rating = 7.4)
        ).map(SeriesBrandFilterEngine::toBrandSeriesItem)

        assertEquals(
            listOf(10L, 12L, 11L),
            SeriesBrandFilterEngine.filterAndSort(shahid, itemsDiffOrder, sortOption = SeriesBrandSortOption.NEWEST_ADDED).map { it.seriesId }
        )
        assertEquals(
            listOf(11L, 12L, 10L),
            SeriesBrandFilterEngine.filterAndSort(shahid, itemsDiffOrder, sortOption = SeriesBrandSortOption.YEAR_NEWEST).map { it.seriesId }
        )
        assertEquals(
            listOf(11L, 12L, 10L),
            SeriesBrandFilterEngine.filterAndSort(shahid, itemsDiffOrder, sortOption = SeriesBrandSortOption.RATING_HIGH_TO_LOW).map { it.seriesId }
        )
        assertEquals(
            listOf(11L, 12L, 10L),
            SeriesBrandFilterEngine.filterAndSort(shahid, itemsDiffOrder, sortOption = SeriesBrandSortOption.TITLE_AZ).map { it.seriesId }
        )
    }

    @Test
    fun searchIsArabicAndEnglishTolerantAndHeroPicksLatestWithArtwork() {
        val uhd = SeriesBrandRegistry.findById("uhd_4k_series")!!
        val items = listOf(
            series(1, "4K: أصحاب الأرض", "36", lastModified = "1700000100", rating = 8.4, plot = "قصة درامية عربية شيقة"),
            series(2, "EN: The Last of Us [4K]", "37", lastModified = "1700000300", rating = 9.0, plot = "Post-apocalyptic survival journey"),
            series(3, "4K: بدون صورة", "36", lastModified = "1700000500", rating = 7.0, backdropUrl = null, plot = null)
        ).map(SeriesBrandFilterEngine::toBrandSeriesItem)

        // Arabic alef normalization: searching اصحاب matches أصحاب
        val arabicMatches = SeriesBrandFilterEngine.filterAndSort(uhd, items, searchQuery = "اصحاب")
        assertEquals(listOf(1L), arabicMatches.map { it.seriesId })

        val englishMatches = SeriesBrandFilterEngine.filterAndSort(uhd, items, searchQuery = "last of us")
        assertEquals(listOf(2L), englishMatches.map { it.seriesId })

        // Tag filters distinguish Arabic vs Foreign inside 4K Series
        val tags = SeriesBrandFilterEngine.availableTagFilters(items)
        assertTrue(SeriesBrandTagFilter.UHD_4K in tags)
        assertTrue(SeriesBrandTagFilter.ARABIC in tags)
        assertTrue(SeriesBrandTagFilter.ENGLISH in tags)

        val arabic4k = SeriesBrandFilterEngine.filterAndSort(uhd, items, tagFilter = SeriesBrandTagFilter.ARABIC)
        assertEquals(setOf(1L, 3L), arabic4k.map { it.seriesId }.toSet())

        val hero = SeriesBrandFilterEngine.pickHeroSeries(items)
        assertNotNull(hero)
        assertEquals(2L, hero!!.seriesId)
        assertFalse(hero.cleanTitle.startsWith("EN:"))
    }
}
