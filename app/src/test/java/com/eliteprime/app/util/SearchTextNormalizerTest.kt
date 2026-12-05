package com.eliteprime.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTextNormalizerTest {

    @Test
    fun `arabic hamza teh marbuta alef maqsura and diacritics match seamlessly`() {
        assertTrue(SearchTextNormalizer.matchesQuery("تحت الأرض - مترجم", "تحت الارض"))
        assertTrue(SearchTextNormalizer.matchesQuery("تحت الارض - مترجم", "تحت الأرض"))
        assertTrue(SearchTextNormalizer.matchesQuery("S - Yeralti تحت الأرض", "تحت الارض"))
        assertTrue(SearchTextNormalizer.matchesQuery("SHAHID - الأرض الطيبة [FHD]", "الارض الطيبه"))
        assertTrue(SearchTextNormalizer.matchesQuery("أبُو جَبَل", "ابو جبل"))
        assertTrue(SearchTextNormalizer.matchesQuery("AR - ليلى (2024)", "ليلي"))
        assertTrue(SearchTextNormalizer.matchesQuery("فيلم ولاد رزق ٣", "ولاد رزق 3"))
    }

    @Test
    fun `space-insensitive and multi-word token search works`() {
        assertTrue(SearchTextNormalizer.matchesQuery("AR - أبو جبل", "ابوجبل"))
        assertTrue(SearchTextNormalizer.matchesQuery("AR - أبوجبل", "ابو جبل"))
        assertTrue(SearchTextNormalizer.matchesQuery("تحت الأرض - مترجم", "تحت مترجم"))
        assertTrue(SearchTextNormalizer.matchesQuery("Spider-Man: No Way Home", "spider man"))
    }

    @Test
    fun `turkish and latin accented characters fold properly`() {
        assertTrue(SearchTextNormalizer.matchesQuery("TR - Yeraltı - مترجم", "yeralti"))
        assertTrue(SearchTextNormalizer.matchesQuery("TR - Çukur [4K]", "cukur"))
        assertTrue(SearchTextNormalizer.matchesQuery("FR - Café Society", "cafe"))
    }

    @Test
    fun `unrelated titles do not match`() {
        assertFalse(SearchTextNormalizer.matchesQuery("أرض النفاق", "تحت الارض"))
        assertFalse(SearchTextNormalizer.matchesQuery("Breaking Bad", "تحت الارض"))
        assertFalse(SearchTextNormalizer.matchesQuery("ولاد رزق 2", "ولاد رزق 3"))
    }

    @Test
    fun `extractSearchableTitle preserves title when suffix is present and scores startsWith highest`() {
        assertEquals("تحت الأرض", SearchTextNormalizer.extractSearchableTitle("تحت الأرض - مترجم"))
        assertEquals("Yeralti تحت الارض", SearchTextNormalizer.extractSearchableTitle("S - Yeralti تحت الارض"))

        val q = SearchTextNormalizer.prepareQuery("تحت الارض")
        val directStartScore = SearchTextNormalizer.scoreSearchMatch("تحت الأرض - مترجم", q)
        val mixedTitleScore = SearchTextNormalizer.scoreSearchMatch("S - Yeralti تحت الأرض", q)

        assertEquals(100, directStartScore)
        assertTrue(directStartScore > mixedTitleScore)
        assertTrue(mixedTitleScore >= 75)
    }

    @Test
    fun `expandTokenForDbQuery generates Arabic hamza teh marbuta alef maqsura digit and Turkish variants within budget`() {
        val ardVariants = SearchTextNormalizer.expandTokenForDbQuery("الارض")
        assertTrue(ardVariants.size in 1..12)
        assertTrue(ardVariants.containsAll(listOf("الارض", "الأرض", "الإرض", "الآرض")))

        val tayebaVariants = SearchTextNormalizer.expandTokenForDbQuery("الطيبه")
        assertTrue(tayebaVariants.size in 1..12)
        assertTrue(tayebaVariants.containsAll(listOf("الطيبه", "الطيبة")))

        val laylaVariants = SearchTextNormalizer.expandTokenForDbQuery("ليلي")
        assertTrue(laylaVariants.size in 1..12)
        assertTrue(laylaVariants.containsAll(listOf("ليلي", "ليلى")))

        val digitVariants = SearchTextNormalizer.expandTokenForDbQuery("3")
        assertEquals(listOf("3", "٣"), digitVariants)

        val yeraltiVariants = SearchTextNormalizer.expandTokenForDbQuery("yeralti")
        assertTrue(yeraltiVariants.containsAll(listOf("yeralti", "yeraltı")))

        val cukurVariants = SearchTextNormalizer.expandTokenForDbQuery("cukur")
        assertTrue(cukurVariants.containsAll(listOf("cukur", "çukur")))
    }

    @Test
    fun `expandTokenForDbQuery picks bounded anchor substring for long multi-variant Arabic words`() {
        val variants = SearchTextNormalizer.expandTokenForDbQuery("الاستثنائيه")
        assertTrue("Expected variants within budget 1..8, got ${variants.size}", variants.size in 1..8)
        assertTrue(
            "Expected at least one anchor variant to match 'الاستثنائية', got $variants",
            variants.any { "الاستثنائية".contains(it) }
        )
    }
}
