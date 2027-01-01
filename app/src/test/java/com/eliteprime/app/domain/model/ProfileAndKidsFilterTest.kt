package com.eliteprime.app.domain.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileAndKidsFilterTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun `BrandConfig parses and sanitizes featured_event and kids_profile`() {
        val raw = """
            {
              "brand_id": "arena-live",
              "featured_event": {
                "enabled": true,
                "badge": "  UCL FINAL  ",
                "title": "  Real Madrid vs Man City  ",
                "subtitle": "  Tonight 22:00 KSA  ",
                "channel_id": " 90412 ",
                "channel_name": "beIN Sports 1 HD",
                "image_url": "http://insecure.example.com/banner.png",
                "cta_label": "  Watch Live  "
              },
              "kids_profile": {
                "enabled": true,
                "live_category_ids": ["10", " 20 ", "", "10"],
                "vod_category_ids": ["101", "102"],
                "series_category_ids": ["201"],
                "brand_card_ids": [5, 0, -2, 8, 5]
              }
            }
        """.trimIndent()

        val parsed = json.decodeFromString(BrandConfig.serializer(), raw)
        val event = parsed.featuredEvent.sanitized()
        assertTrue(event.isActive())
        assertEquals("UCL FINAL", event.badge)
        assertEquals("Real Madrid vs Man City", event.title)
        assertEquals("Tonight 22:00 KSA", event.subtitle)
        assertEquals(90412L, event.resolvedChannelIdLong())
        assertEquals("Watch Live", event.ctaLabel)
        // Non-HTTPS URL must be stripped for security
        assertNull(event.resolvedImageUrl())
        assertEquals("", event.imageUrl)

        val kids = parsed.kidsProfile.sanitized()
        assertTrue(kids.enabled)
        assertEquals(listOf("10", "20"), kids.liveCategoryIds)
        assertEquals(listOf("101", "102"), kids.vodCategoryIds)
        assertEquals(listOf("201"), kids.seriesCategoryIds)
        assertEquals(listOf(5L, 8L), kids.brandCardIds)
    }

    @Test
    fun `BrandFeaturedEventConfig becomes inactive without target channel or title`() {
        val noChannel = BrandFeaturedEventConfig(
            enabled = true,
            title = "Big Match",
            channelId = "",
            channelName = ""
        ).sanitized()
        assertFalse(noChannel.isActive())

        val noTitle = BrandFeaturedEventConfig(
            enabled = true,
            title = "   ",
            channelId = "42"
        ).sanitized()
        assertFalse(noTitle.isActive())

        val validHttps = BrandFeaturedEventConfig(
            enabled = true,
            title = "UFC Main Event",
            channelName = "SSC 1",
            imageUrl = "https://cdn.example.com/ufc.jpg"
        ).sanitized()
        assertTrue(validHttps.isActive())
        assertEquals("https://cdn.example.com/ufc.jpg", validHttps.resolvedImageUrl())
    }

    @Test
    fun `UserProfile hashes and verifies 4-digit PINs securely`() {
        val hash1 = UserProfile.hashPin("1234")
        val hash2 = UserProfile.hashPin("1234")
        val hashOther = UserProfile.hashPin("9999")

        assertEquals(64, hash1.length)
        assertEquals(hash1, hash2)
        assertNotEquals(hash1, hashOther)
        assertEquals("", UserProfile.hashPin("123"))
        assertEquals("", UserProfile.hashPin("abcd"))

        val locked = UserProfile.defaultMain().copy(pinHash = hash1)
        assertTrue(locked.hasPin())
        assertTrue(locked.verifyPin("1234"))
        assertFalse(locked.verifyPin("0000"))
        assertFalse(locked.verifyPin("12345"))

        val unlocked = UserProfile.defaultMain()
        assertFalse(unlocked.hasPin())
        assertTrue(unlocked.verifyPin(""))
    }

    @Test
    fun `UserProfile sanitized enforces safe defaults and caps`() {
        val messy = UserProfile(
            id = "  ",
            name = "   ",
            avatarKey = "nonexistent",
            avatarColorHex = "not-a-color",
            isKids = true,
            themePreset = "invalid_preset",
            favoriteMovieIds = listOf(1L, 2L, 1L)
        ).sanitized()

        assertEquals(UserProfile.DEFAULT_MAIN_ID, messy.id)
        assertEquals("Kids", messy.name)
        assertEquals(ProfileAvatarPresets.AVATAR_KIDS, messy.avatarKey)
        assertEquals("#F59E0B", messy.avatarColorHex)
        assertNull(messy.themePreset)
        assertEquals(listOf(1L, 2L), messy.favoriteMovieIds)
    }

    @Test
    fun `KidsCatalogFilter enforces explicit category allowlists when configured`() {
        val config = BrandKidsProfileConfig(
            enabled = true,
            liveCategoryIds = listOf("10", "11"),
            vodCategoryIds = listOf("50"),
            seriesCategoryIds = listOf("80")
        )

        assertTrue(KidsCatalogFilter.isAllowedLiveCategory("10", "Spacetoon", config))
        assertFalse(KidsCatalogFilter.isAllowedLiveCategory("99", "Kids Cartoon", config))
        assertFalse(KidsCatalogFilter.isAllowedLiveCategory("10", "Adults 18+ VIP", config))

        assertTrue(KidsCatalogFilter.isAllowedVodCategory("50", "Disney Classics", config))
        assertFalse(KidsCatalogFilter.isAllowedVodCategory("51", "Disney", config))

        assertTrue(KidsCatalogFilter.isAllowedSeriesCategory("80", "Anime", config))
        assertFalse(KidsCatalogFilter.isAllowedSeriesCategory("81", "Kids Series", config))
    }

    @Test
    fun `KidsCatalogFilter uses safe keyword fallback and blocks adult or horror`() {
        val emptyConfig = BrandKidsProfileConfig(enabled = true)

        assertTrue(KidsCatalogFilter.isAllowedLiveCategory("1", "MBC 3 & Spacetoon", emptyConfig))
        assertTrue(KidsCatalogFilter.isAllowedVodCategory("2", "أفلام أطفال وكرتون", emptyConfig))
        assertTrue(KidsCatalogFilter.isAllowedSeriesCategory("3", "Disney Pixar Family", emptyConfig))

        assertFalse(KidsCatalogFilter.isAllowedLiveCategory("4", "beIN Sports Premium", emptyConfig))
        assertFalse(KidsCatalogFilter.isAllowedVodCategory("5", "Kids Horror 18+", emptyConfig))
        assertFalse(KidsCatalogFilter.isAllowedVodCategory("6", "أفلام رعب", emptyConfig))
    }

    @Test
    fun `KidsCatalogFilter strictly allows only admin-approved Brand Cards and their non-blocked children`() {
        val netflix = BrandCardConfig(id = 1L, title = "Netflix", contentType = "vod", categoryIds = listOf("100"))
        val netflixKids = BrandCardConfig(id = 2L, parentCardId = 1L, title = "Netflix Kids", contentType = "vod", categoryIds = listOf("101"))
        val horror = BrandCardConfig(id = 3L, title = "Horror Club", contentType = "vod", categoryIds = listOf("102"))
        val spacetoon = BrandCardConfig(id = 4L, title = "Spacetoon", contentType = "live", categoryIds = listOf("10"))
        val cards = listOf(netflix, netflixKids, horror, spacetoon)

        val explicit = BrandKidsProfileConfig(brandCardIds = listOf(2L, 3L))
        val explicitResult = KidsCatalogFilter.filterBrandCards(cards, explicit)
        // id=3 is blocked by horror keyword, id=2 is explicitly allowed
        assertEquals(listOf(2L), explicitResult.map { it.id })

        // Approving a parent card also approves its non-blocked sub-card
        val parentApproved = BrandKidsProfileConfig(brandCardIds = listOf(1L))
        assertEquals(listOf(1L, 2L), KidsCatalogFilter.filterBrandCards(cards, parentApproved).map { it.id })

        // Empty brandCardIds -> strict opt-in: no generic/unapproved Brand Cards leak into Kids Mode
        val noExplicitCards = BrandKidsProfileConfig(vodCategoryIds = listOf("101"))
        assertEquals(emptyList<Long>(), KidsCatalogFilter.filterBrandCards(cards, noExplicitCards).map { it.id })
    }
}
