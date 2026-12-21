package com.eliteprime.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeroLanguagePrioritizerTest {

    private data class FakeHero(
        val id: Int,
        val categoryName: String?,
        val rawTitle: String,
        val cleanTitle: String = rawTitle,
        val overview: String? = null,
        val hasArtwork: Boolean = true
    )

    @Test
    fun `kurdish sorani title and plot are classified as other language even without category`() {
        val soraniPlot = "نزیکەی دە ساڵ دوای جەنگی جیهانی دووەم، کۆمەڵێک تاوانباری نەوجەوان دەنێردرێنە قوتابخانەی چاکسازی تایبەتی شوونان."
        assertEquals(
            HeroLanguageTier.OTHER_LANGUAGE,
            HeroLanguagePrioritizer.classify(
                categoryName = null,
                rawTitle = "Rainbow  پەلکە زێرینە (JP)",
                overview = soraniPlot
            )
        )
        assertEquals(
            HeroLanguageTier.OTHER_LANGUAGE,
            HeroLanguagePrioritizer.classify(
                categoryName = "ANIME",
                rawTitle = "Rainbow (JP)",
                overview = soraniPlot
            )
        )
    }

    @Test
    fun `kurdish and other non-arabic non-english categories are demoted`() {
        val demotedCategories = listOf(
            "KU | ANIME",
            "KU SERIES",
            "KURDISH SERIES",
            "مسلسلات كردية",
            "کوردی",
            "NETFLIX | FRENCH FILMS",
            "NETFLIX | GREEK",
            "FR | FILMS 2025",
            "TR | TURKISH SERIES",
            "مسلسلات تركية",
            "أفلام هندية",
            "DE | KINO",
            "ES | LATINO",
            "FA | IRANIAN",
            "RU | MOVIES",
            "PL | FILMY"
        )
        for (cat in demotedCategories) {
            assertEquals(
                "Expected OTHER_LANGUAGE for category: $cat",
                HeroLanguageTier.OTHER_LANGUAGE,
                HeroLanguagePrioritizer.classifyCategoryName(cat)
            )
        }
    }

    @Test
    fun `arabic and english categories are preferred`() {
        val preferredCategories = listOf(
            "AR | أفلام عربية",
            "أفلام أجنبية 4K",
            "مسلسلات عربية",
            "مسلسلات أجنبية مترجمة",
            "رمضان 2026",
            "SHAHID VIP",
            "NETFLIX MOVIES",
            "DISNEY+",
            "APPLE TV+",
            "MARVEL",
            "EN | TOP MOVIES",
            "UK | SERIES",
            "US | DRAMA",
            "4K HDR DOLBY",
            "ACTION MOVIES"
        )
        for (cat in preferredCategories) {
            assertEquals(
                "Expected PREFERRED for category: $cat",
                HeroLanguageTier.PREFERRED,
                HeroLanguagePrioritizer.classifyCategoryName(cat)
            )
        }
    }

    @Test
    fun `english movie titles with common two-letter words are not falsely demoted`() {
        val englishTitles = listOf(
            "It Ends with Us (2024)",
            "In Time (2011)",
            "No Country for Old Men (2007)",
            "The Italian Job (2003)",
            "The French Dispatch (2021)",
            "La La Land (2016)",
            "Attack on Titan (JP)"
        )
        for (title in englishTitles) {
            assertEquals(
                "Expected PREFERRED for English title: $title",
                HeroLanguageTier.PREFERRED,
                HeroLanguagePrioritizer.classify(
                    categoryName = "TOP MOVIES",
                    rawTitle = title,
                    overview = "A compelling story about survival and friendship in a changing world."
                )
            )
        }
    }

    @Test
    fun `arabic title and plot remain preferred`() {
        assertEquals(
            HeroLanguageTier.PREFERRED,
            HeroLanguagePrioritizer.classify(
                categoryName = "مسلسلات رمضان 2026",
                rawTitle = "المداح",
                overview = "تدور أحداث المسلسل حول صابر الذي يخوض صراعاً جديداً لحماية عائلته."
            )
        )
    }

    @Test
    fun `prioritize excludes kurdish and foreign items when arabic or english items exist`() {
        val candidates = listOf(
            FakeHero(1, "مسلسلات كردية", "Rainbow  پەلکە زێرینە (JP)", overview = "نزیکەی دە ساڵ دوای جەنگی جیهانی دووەم."),
            FakeHero(2, "FR | FILMS", "Lupin", overview = "Un gentleman cambrioleur se venge."),
            FakeHero(3, "AR | أفلام عربية", "ولاد رزق 3", overview = "تعود العصابة في عملية جديدة ومثيرة."),
            FakeHero(4, "EN | TOP MOVIES", "Dune: Part Two", overview = "Paul Atreides unites with Chani and the Fremen while seeking revenge."),
            FakeHero(5, "NETFLIX MOVIES", "Extraction 2", overview = "Back from the brink of death, Tyler Rake embarks on another mission."),
            FakeHero(6, "DISNEY+", "Inside Out 2", overview = "Teenager Riley's mind headquarters undergoes a sudden demolition."),
            FakeHero(7, "SHAHID VIP", "تحت الأرض", overview = "دراما مشوقة تدور في أجواء غامضة حول أسرار الماضي.")
        )

        val selected = HeroLanguagePrioritizer.selectHeroBannerItems(
            candidates = candidates,
            shuffleWithinTier = false,
            minPlotLength = 20,
            cleanTitleOf = { it.cleanTitle },
            categoryNameOf = { it.categoryName },
            rawTitleOf = { it.rawTitle },
            overviewOf = { it.overview },
            hasArtworkOf = { it.hasArtwork }
        )

        assertEquals(listOf(3, 4, 5, 6, 7), selected.map { it.id })
    }

    @Test
    fun `prefers arabic or english items with artwork over kurdish-only plots`() {
        val candidates = listOf(
            FakeHero(
                id = 1,
                categoryName = "KU | ANIME",
                rawTitle = "Rainbow  پەلکە زێرینە (JP)",
                overview = "نزیکەی دە ساڵ دوای جەنگی جیهانی دووەم، کۆمەڵێک تاوانباری نەوجەوان."
            ),
            FakeHero(
                id = 2,
                categoryName = "AR | مسلسلات عربية",
                rawTitle = "الحشاشين",
                overview = null
            ),
            FakeHero(
                id = 3,
                categoryName = "EN | SERIES",
                rawTitle = "Breaking Bad",
                overview = null
            )
        )

        val selected = HeroLanguagePrioritizer.selectHeroBannerItems(
            candidates = candidates,
            shuffleWithinTier = false,
            minPlotLength = 20,
            cleanTitleOf = { it.cleanTitle },
            categoryNameOf = { it.categoryName },
            rawTitleOf = { it.rawTitle },
            overviewOf = { it.overview },
            hasArtworkOf = { it.hasArtwork }
        )

        assertEquals(listOf(2, 3), selected.map { it.id })
    }

    @Test
    fun `falls back gracefully when playlist only contains other-language items`() {
        val candidates = listOf(
            FakeHero(
                id = 1,
                categoryName = "KU | ANIME",
                rawTitle = "Rainbow  پەلکە زێرینە (JP)",
                overview = "نزیکەی دە ساڵ دوای جەنگی جیهانی دووەم، کۆمەڵێک تاوانباری نەوجەوان."
            ),
            FakeHero(
                id = 2,
                categoryName = "FR | SERIES",
                rawTitle = "Lupin",
                overview = "Inspiré par les aventures d'Arsène Lupin, Assane Diop prépare sa vengeance."
            )
        )

        val selected = HeroLanguagePrioritizer.selectHeroBannerItems(
            candidates = candidates,
            shuffleWithinTier = false,
            minPlotLength = 20,
            cleanTitleOf = { it.cleanTitle },
            categoryNameOf = { it.categoryName },
            rawTitleOf = { it.rawTitle },
            overviewOf = { it.overview },
            hasArtworkOf = { it.hasArtwork }
        )

        assertTrue(selected.isNotEmpty())
        assertEquals(listOf(1, 2), selected.map { it.id })
    }
}
