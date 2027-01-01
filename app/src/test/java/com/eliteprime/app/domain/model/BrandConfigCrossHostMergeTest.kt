package com.eliteprime.app.domain.model

import com.eliteprime.app.data.config.CloudflareConfigRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandConfigCrossHostMergeTest {

    @Test
    fun `mergeWithPartnerCatalog keeps installed app identity and switches host packages and approved cross-host cards`() {
        val meemConfig = BrandConfig(
            brandId = "meem_tv",
            appName = "MeeM TV",
            insideLogoUrl = "https://cdn.example.com/meem-logo.png",
            tmdbApiKey = "meem-tmdb-key",
            liveStreamFormat = "hls",
            proxyHosts = listOf("meem-proxy.example.com"),
            byedpiAvailable = true,
            announcementBanner = "MeeM Welcome",
            support = BrandSupportConfig(whatsapp = "+97311111111", message = "MeeM Support"),
            theme = BrandThemeConfig.MEEM_CLASSIC,
            heroBanner = BrandHeroBannerConfig(enabled = true, title = "MeeM Hero"),
            featuredEvent = BrandFeaturedEventConfig(
                enabled = true,
                title = "MeeM Match",
                channelId = "101",
                channelName = "MeeM Sports 1"
            ),
            kidsProfile = BrandKidsProfileConfig(
                enabled = true,
                homeLiveCategoryId = "10",
                liveCategoryIds = listOf("10", "11"),
                vodCategoryIds = listOf("20"),
                seriesCategoryIds = listOf("30")
            ),
            hosts = listOf("http://meem-host.example.com"),
            linkedBrandIds = listOf("arena_live"),
            partnerBrands = listOf(
                BrandPartnerConfig(
                    brandId = "arena_live",
                    hosts = listOf("http://arena-host.example.com")
                )
            ),
            brandCards = listOf(
                // 1) Approved cross-host card matched by title + content_type
                BrandCardConfig(
                    id = 1L,
                    brandId = "meem_tv",
                    title = "beIN Sports",
                    imageUrl = "https://cdn.example.com/meem-bein.webp",
                    contentType = "live",
                    surfaceScope = "live",
                    showOnHome = true,
                    categoryIds = listOf("12"),
                    itemOrder = listOf("1001"),
                    sortOrder = 0,
                    enabled = true,
                    crossHostEnabled = true
                ),
                // 2) Approved cross-host card matched by custom cross_host_key (titles differ)
                BrandCardConfig(
                    id = 2L,
                    brandId = "meem_tv",
                    title = "Shahid VIP",
                    imageUrl = "https://cdn.example.com/meem-shahid.webp",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = listOf("44"),
                    sortOrder = 1,
                    enabled = true,
                    crossHostEnabled = true,
                    crossHostKey = "shahid"
                ),
                // 3) NOT marked cross-host -> must NOT appear on partner host
                BrandCardConfig(
                    id = 3L,
                    brandId = "meem_tv",
                    title = "MeeM Exclusive",
                    imageUrl = "https://cdn.example.com/meem-excl.webp",
                    contentType = "live",
                    surfaceScope = "live",
                    categoryIds = listOf("99"),
                    sortOrder = 2,
                    enabled = true,
                    crossHostEnabled = false
                ),
                // 4) Marked cross-host, but Arena has NO matching card -> must be hidden (never broken!)
                BrandCardConfig(
                    id = 4L,
                    brandId = "meem_tv",
                    title = "OSN Plus",
                    imageUrl = "https://cdn.example.com/meem-osn.webp",
                    contentType = "series",
                    surfaceScope = "series",
                    categoryIds = listOf("77"),
                    sortOrder = 3,
                    enabled = true,
                    crossHostEnabled = true
                )
            )
        )

        val arenaConfig = BrandConfig(
            brandId = "arena_live",
            appName = "Arena Live",
            insideLogoUrl = "https://cdn.example.com/arena-logo.png",
            liveStreamFormat = "ts",
            proxyHosts = listOf("arena-proxy.example.com"),
            announcementBanner = "Arena Announcement",
            support = BrandSupportConfig(whatsapp = "+97399999999"),
            theme = BrandThemeConfig.VELVET_ROSE,
            heroBanner = BrandHeroBannerConfig(enabled = true, title = "Arena Hero"),
            featuredEvent = BrandFeaturedEventConfig(
                enabled = true,
                title = "Arena Derby",
                channelId = "8888",
                channelName = "Arena Sports 4K"
            ),
            kidsProfile = BrandKidsProfileConfig(
                enabled = true,
                homeLiveCategoryId = "420",
                liveCategoryIds = listOf("420", "421"),
                vodCategoryIds = listOf("510"),
                seriesCategoryIds = listOf("610"),
                brandCardIds = listOf(501L)
            ),
            hosts = listOf("http://arena-host.example.com", "http://arena-backup.example.com"),
            brandCards = listOf(
                BrandCardConfig(
                    id = 501L,
                    brandId = "arena_live",
                    title = "  BEIN   Sports ",
                    imageUrl = "https://cdn.example.com/arena-bein.webp",
                    contentType = "live",
                    surfaceScope = "live",
                    categoryIds = listOf("201", "202"),
                    itemOrder = listOf("9001", "9002"),
                    sortOrder = 0,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 502L,
                    brandId = "arena_live",
                    title = "Shahid Movies",
                    imageUrl = "https://cdn.example.com/arena-shahid.webp",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = listOf("705"),
                    sortOrder = 1,
                    enabled = true,
                    crossHostKey = "shahid"
                ),
                BrandCardConfig(
                    id = 503L,
                    brandId = "arena_live",
                    title = "MeeM Exclusive",
                    imageUrl = "https://cdn.example.com/arena-excl.webp",
                    contentType = "live",
                    surfaceScope = "live",
                    categoryIds = listOf("999"),
                    sortOrder = 2,
                    enabled = true,
                    crossHostEnabled = false
                )
            )
        )

        val merged = BrandConfig.mergeWithPartnerCatalog(meemConfig, arenaConfig)

        // 1) App Identity & Visuals stay 100% MeeM TV
        assertEquals("meem_tv", merged.brandId)
        assertEquals("arena_live", merged.resolvedCatalogBrandId())
        assertTrue(merged.isUsingPartnerCatalog())
        assertEquals("MeeM TV", merged.appName)
        assertEquals("https://cdn.example.com/meem-logo.png", merged.insideLogoUrl)
        assertEquals(BrandThemeConfig.MEEM_CLASSIC, merged.theme)
        assertEquals("MeeM Hero", merged.heroBanner.title)
        assertEquals("MeeM Welcome", merged.announcementBanner)
        assertEquals("+97311111111", merged.support.whatsapp)
        assertEquals("meem-tmdb-key", merged.tmdbApiKey)

        // 2) Server / Catalog settings switch to Arena Live
        assertEquals(listOf("http://arena-host.example.com", "http://arena-backup.example.com"), merged.hosts)
        assertEquals(listOf("arena-proxy.example.com"), merged.proxyHosts)
        assertEquals("ts", merged.liveStreamFormat)
        assertEquals("Arena Derby", merged.featuredEvent.title)
        assertEquals("8888", merged.featuredEvent.channelId)
        assertEquals("420", merged.kidsProfile.homeLiveCategoryId)
        assertEquals(listOf("420", "421"), merged.kidsProfile.liveCategoryIds)
        assertEquals(listOf("510"), merged.kidsProfile.vodCategoryIds)
        assertEquals(listOf("610"), merged.kidsProfile.seriesCategoryIds)
        // Kids brand_card_ids remapped from Arena card 501 -> MeeM card 1
        assertEquals(listOf(1L), merged.kidsProfile.brandCardIds)

        // 3) Brand Cards: only approved & matched cards show, with MeeM visuals + Arena category_ids
        assertEquals(2, merged.brandCards.size)
        val bein = merged.brandCards[0]
        assertEquals(1L, bein.id)
        assertEquals("beIN Sports", bein.title)
        assertEquals("https://cdn.example.com/meem-bein.webp", bein.imageUrl)
        assertTrue(bein.showOnHome)
        assertEquals(listOf("201", "202"), bein.categoryIds)
        assertEquals(listOf("9001", "9002"), bein.itemOrder)

        val shahid = merged.brandCards[1]
        assertEquals(2L, shahid.id)
        assertEquals("Shahid VIP", shahid.title)
        assertEquals("https://cdn.example.com/meem-shahid.webp", shahid.imageUrl)
        assertEquals(listOf("705"), shahid.categoryIds)
    }

    @Test
    fun `mergeWithPartnerCatalog preserves parent card when matched sub-cards survive`() {
        val meemConfig = BrandConfig(
            brandId = "meem_tv",
            brandCards = listOf(
                BrandCardConfig(
                    id = 10L,
                    title = "Netflix",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = emptyList(),
                    sortOrder = 0,
                    enabled = true,
                    crossHostEnabled = true
                ),
                BrandCardConfig(
                    id = 11L,
                    parentCardId = 10L,
                    title = "Netflix Kids",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = listOf("15"),
                    sortOrder = 1,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 12L,
                    parentCardId = 10L,
                    title = "Netflix Unmatched",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = listOf("16"),
                    sortOrder = 2,
                    enabled = true
                )
            )
        )
        val arenaConfig = BrandConfig(
            brandId = "arena_live",
            brandCards = listOf(
                BrandCardConfig(
                    id = 200L,
                    title = "Netflix",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = emptyList(),
                    sortOrder = 0,
                    enabled = true
                ),
                BrandCardConfig(
                    id = 201L,
                    parentCardId = 200L,
                    title = "Netflix Kids",
                    contentType = "vod",
                    surfaceScope = "movies",
                    categoryIds = listOf("808", "809"),
                    sortOrder = 1,
                    enabled = true
                )
            )
        )

        val merged = BrandConfig.mergeWithPartnerCatalog(meemConfig, arenaConfig)
        assertEquals(2, merged.brandCards.size)
        val main = merged.brandCards.first { !it.isSubCard }
        val sub = merged.brandCards.first { it.isSubCard }
        assertEquals(10L, main.id)
        assertEquals(11L, sub.id)
        assertEquals(10L, sub.parentCardId)
        assertEquals(listOf("808", "809"), sub.categoryIds)
    }

    @Test
    fun `parseBrandConfigJson deserializes partner_brands and card cross_host fields`() {
        val raw = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "hosts": ["http://meem.example.com"],
              "linked_brand_ids": ["arena_live", "meem_tv"],
              "partner_brands": [
                {
                  "brand_id": "arena_live",
                  "hosts": ["http://arena.example.com"],
                  "proxy_hosts": ["arena-proxy.example.com"]
                }
              ],
              "brand_cards": [
                {
                  "id": 7,
                  "brand_id": "meem_tv",
                  "title": "Sports",
                  "content_type": "live",
                  "category_ids": ["1"],
                  "enabled": true,
                  "cross_host_enabled": true,
                  "cross_host_key": "sports-main"
                }
              ]
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(raw, "meem_tv")
        assertNotNull(parsed)
        assertEquals(listOf("arena_live"), parsed!!.linkedBrandIds)
        assertEquals(1, parsed.partnerBrands.size)
        assertEquals("arena_live", parsed.partnerBrands[0].brandId)
        assertEquals(listOf("http://arena.example.com"), parsed.partnerBrands[0].hosts)
        assertFalse(parsed.isUsingPartnerCatalog())
        assertEquals(true, parsed.brandCards[0].crossHostEnabled)
        assertEquals("sports-main", parsed.brandCards[0].crossHostKey)
    }
}
