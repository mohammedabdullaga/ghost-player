package com.eliteprime.app.data.repository

import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.model.VodBrandFilterEngine
import com.eliteprime.app.data.model.VodBrandRegistry
import com.eliteprime.app.data.model.VodBrandSortOption
import com.eliteprime.app.data.model.VodBrandTagFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VodBrandFilterTest {

    private fun movie(
        id: Long,
        name: String,
        catId: String,
        added: String = "1700000000",
        rating: Double = 0.0,
        releaseDate: String? = null,
        backdropUrl: String? = "https://img.example/$id-bg.jpg",
        plot: String? = null
    ) = Movie(
        id = id,
        name = name,
        streamIcon = "https://img.example/$id.jpg",
        backdropUrl = backdropUrl,
        added = added,
        remoteCategoryId = catId,
        rating = rating,
        releaseDate = releaseDate,
        plot = plot
    )

    @Test
    fun registryContainsAllSevenBrandsWithExactCategoryIds() {
        assertEquals(7, VodBrandRegistry.BRANDS.size)

        val netflix = VodBrandRegistry.findById("netflix")!!
        assertEquals(listOf("233", "234", "235", "236", "334", "346", "351"), netflix.allCategoryIds)
        assertEquals(listOf("334", "346"), netflix.subCategories.first { it.id == "french" }.categoryIds)
        val greek = netflix.subCategories.first { it.id == "greek" }
        assertTrue(greek.isOptional)
        assertEquals(listOf("351"), greek.categoryIds)

        assertEquals(listOf("239", "240"), VodBrandRegistry.findById("disney_plus")!!.allCategoryIds)
        assertEquals(listOf("241", "242"), VodBrandRegistry.findById("apple_tv")!!.allCategoryIds)
        assertEquals(listOf("195"), VodBrandRegistry.findById("marvel")!!.allCategoryIds)
        assertEquals(listOf("196"), VodBrandRegistry.findById("dc")!!.allCategoryIds)
        assertEquals(listOf("226", "263"), VodBrandRegistry.findById("wwe")!!.allCategoryIds)
        assertEquals(
            listOf("156", "182", "874", "330", "926", "276"),
            VodBrandRegistry.findById("uhd_hdr_dolby")!!.allCategoryIds
        )
    }

    @Test
    fun parseYearPrefersReleaseDateThenTitle() {
        assertEquals(2025, VodBrandFilterEngine.parseYear("Old Title (2019)", "2025-03-14"))
        assertEquals(2024, VodBrandFilterEngine.parseYear("EN: Dune Part Two (2024) [4K]"))
        assertEquals(2023, VodBrandFilterEngine.parseYear("AR - الفيلم الرائع [2023]"))
        assertEquals(2022, VodBrandFilterEngine.parseYear("Batman 2022 UHD"))
    }

    @Test
    fun cleanMovieTitleStripsPrefixesAndQualityBrackets() {
        assertEquals("Extraction 2 (2023)", VodBrandFilterEngine.cleanMovieTitle("NF: Extraction 2 (2023) [4K]"))
        assertEquals("The Dark Knight", VodBrandFilterEngine.cleanMovieTitle("EN - The Dark Knight [HDR]"))
    }

    @Test
    fun netflixSubCategoryCountsAndFilteringWorkInMemory() {
        val netflix = VodBrandRegistry.findById("netflix")!!
        val items = listOf(
            movie(1, "NF: Glass Onion (2022)", "233", added = "1700000100", rating = 7.4),
            movie(2, "NF: Squid Movie (2023)", "234", added = "1700000200", rating = 8.1),
            movie(3, "NF: Lupin Film (2021)", "334", added = "1700000050", rating = 7.0),
            movie(4, "NF: Athena (2022)", "346", added = "1700000300", rating = 7.9),
            movie(5, "GR: Maestro Film (2023)", "351", added = "1700000150", rating = 8.0)
        ).map(VodBrandFilterEngine::toBrandMovieItem)

        val counts = VodBrandFilterEngine.computeSubCategoryCounts(netflix, items)
        assertEquals(5, counts[VodBrandRegistry.SUB_CATEGORY_ALL])
        assertEquals(1, counts["movies"])
        assertEquals(2, counts["french"])
        assertEquals(1, counts["greek"])

        val frenchOnly = VodBrandFilterEngine.filterAndSort(
            brand = netflix,
            allItems = items,
            selectedSubCategoryId = "french"
        )
        assertEquals(listOf(4L, 3L), frenchOnly.map { it.streamId })
    }

    @Test
    fun sortingSupportsNewestAddedYearRatingAndTitleAz() {
        val marvel = VodBrandRegistry.findById("marvel")!!
        val items = listOf(
            movie(10, "Iron Man (2008)", "195", added = "1700000100", rating = 7.9),
            movie(20, "Avengers Endgame (2019)", "195", added = "1700000500", rating = 8.4),
            movie(30, "Deadpool & Wolverine (2024)", "195", added = "1700000300", rating = 7.7)
        ).map(VodBrandFilterEngine::toBrandMovieItem)

        assertEquals(
            listOf(20L, 30L, 10L),
            VodBrandFilterEngine.filterAndSort(marvel, items, sortOption = VodBrandSortOption.NEWEST_ADDED).map { it.streamId }
        )
        assertEquals(
            listOf(30L, 20L, 10L),
            VodBrandFilterEngine.filterAndSort(marvel, items, sortOption = VodBrandSortOption.YEAR_NEWEST).map { it.streamId }
        )
        assertEquals(
            listOf(20L, 10L, 30L),
            VodBrandFilterEngine.filterAndSort(marvel, items, sortOption = VodBrandSortOption.RATING_HIGH_TO_LOW).map { it.streamId }
        )
        assertEquals(
            listOf(20L, 30L, 10L),
            VodBrandFilterEngine.filterAndSort(marvel, items, sortOption = VodBrandSortOption.TITLE_AZ).map { it.streamId }
        )
    }

    @Test
    fun uhdBrandTagFiltersAndArabicEnglishSearchWork() {
        val uhd = VodBrandRegistry.findById("uhd_hdr_dolby")!!
        val items = listOf(
            movie(1, "ولاد رزق 3 (2024) 4K", "156", added = "1700000400"),
            movie(2, "Oppenheimer (2023) 4K", "182", added = "1700000300"),
            movie(3, "Dune Part Two (2024) HDR Dolby Vision", "874", added = "1700000500")
        ).map(VodBrandFilterEngine::toBrandMovieItem)

        val tags = VodBrandFilterEngine.availableTagFilters(items)
        assertTrue(VodBrandTagFilter.UHD_4K in tags)
        assertTrue(VodBrandTagFilter.HDR in tags)
        assertTrue(VodBrandTagFilter.ARABIC in tags)
        assertTrue(VodBrandTagFilter.ENGLISH in tags)

        val hdrOnly = VodBrandFilterEngine.filterAndSort(uhd, items, tagFilter = VodBrandTagFilter.HDR)
        assertEquals(listOf(3L), hdrOnly.map { it.streamId })

        val arabicSearch = VodBrandFilterEngine.filterAndSort(uhd, items, searchQuery = "ولاد رزق")
        assertEquals(listOf(1L), arabicSearch.map { it.streamId })

        val englishSearch = VodBrandFilterEngine.filterAndSort(uhd, items, searchQuery = "oppenheimer")
        assertEquals(listOf(2L), englishSearch.map { it.streamId })
        assertFalse(items[0].isEnglish)
        assertTrue(items[0].isArabic)
    }

    @Test
    fun pickHeroMoviePrefersNewestWithBackdropAndOverview() {
        val items = listOf(
            movie(1, "Older Rich", "233", added = "1700000100", plot = "Full overview text"),
            movie(2, "Newest Without Plot", "233", added = "1700000900", plot = null),
            movie(3, "Newer Rich", "233", added = "1700000500", plot = "Featured movie synopsis")
        ).map(VodBrandFilterEngine::toBrandMovieItem)

        val hero = VodBrandFilterEngine.pickHeroMovie(items)
        assertNotNull(hero)
        assertEquals(3L, hero!!.streamId)
    }
}
