package com.eliteprime.app.data.config

import com.eliteprime.app.data.remote.TmdbImageLogo
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.domain.model.BrandButtonShape
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.BrandThemeConfig
import com.eliteprime.app.domain.model.BrandUiConfig
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.ui.components.resolveOrderedHomeRows
import com.eliteprime.app.ui.theme.resolveBrandPaletteSpec
import com.eliteprime.app.ui.theme.toComposePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudflareBrandConfigTest {

    @Test
    fun `parses Cloudflare Worker config JSON with theme, ordered hosts, updates, maintenance, and cards`() {
        val rawJson = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "inside_logo_url": "https://meem-control-panel.workers.dev/assets/meem_tv/logos/logo.webp",
              "theme": {
                "primary_hex": "#38BDF8",
                "secondary_hex": "#F59E0B",
                "background_hex": "#090E1A",
                "surface_hex": "#111A2E",
                "default_preset": "midnight_navy"
              },
              "hosts": [
                "http://primary.meem.tv",
                "http://user:pass@evil.host",
                "https://backup.meem.tv/"
              ],
              "update": {
                "latest_version_code": 40,
                "min_version_code": 36,
                "apk_url": "https://meem-control-panel.workers.dev/assets/meem_tv/apks/v40.apk",
                "force_update": false
              },
              "maintenance": {
                "enabled": true,
                "message": "Server maintenance in progress"
              },
              "brand_cards": [
                {
                  "id": 2,
                  "brand_id": "meem_tv",
                  "title": "OSN Movies",
                  "image_url": "https://meem-control-panel.workers.dev/assets/meem_tv/cards/osn.webp",
                  "content_type": "vod",
                  "category_ids": ["50", "51"],
                  "sort_order": 2,
                  "enabled": true
                },
                {
                  "id": 1,
                  "brand_id": "meem_tv",
                  "title": "beIN Sports",
                  "image_url": "https://meem-control-panel.workers.dev/assets/meem_tv/cards/bein.webp",
                  "content_type": "live",
                  "category_ids": ["10", "11"],
                  "sort_order": 1,
                  "enabled": true
                },
                {
                  "id": 3,
                  "brand_id": "meem_tv",
                  "title": "Disabled Card",
                  "image_url": "",
                  "content_type": "series",
                  "category_ids": ["99"],
                  "sort_order": 0,
                  "enabled": false
                }
              ],
              "updated_at": "2026-12-26T09:00:00.000Z"
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(rawJson, "meem_tv")
        assertNotNull(parsed)
        requireNotNull(parsed)

        assertEquals("meem_tv", parsed.brandId)
        assertEquals("MeeM TV", parsed.appName)
        assertEquals(
            "https://meem-control-panel.workers.dev/assets/meem_tv/logos/logo.webp",
            parsed.resolvedInsideLogoUrl()
        )
        assertEquals(0xFF38BDF8L, parsed.theme.primaryArgb())
        assertEquals(0xFFF59E0BL, parsed.theme.secondaryArgb())
        assertEquals(0xFF090E1AL, parsed.theme.backgroundArgb())
        assertEquals(0xFF111A2EL, parsed.theme.surfaceArgb())

        // Credential-bearing host is stripped; trailing slash normalized
        assertEquals(
            listOf("http://primary.meem.tv", "https://backup.meem.tv"),
            parsed.resolvedHosts()
        )

        assertTrue(parsed.maintenance.enabled)
        assertEquals("Server maintenance in progress", parsed.maintenance.message)

        // Enabled cards sorted by sortOrder ASC
        val enabledCards = parsed.enabledBrandCards()
        assertEquals(2, enabledCards.size)
        assertEquals("beIN Sports", enabledCards[0].title)
        assertEquals(listOf("10", "11"), enabledCards[0].categoryIds)
        assertEquals("OSN Movies", enabledCards[1].title)

        // Version 35 < min_version_code 36 -> forces update even if force_update=false
        val forcedUpdate = parsed.toAppUpdateConfigOrNull(currentVersionCode = 35)
        assertNotNull(forcedUpdate)
        assertEquals(40, forcedUpdate?.resolvedVersionCode)
        assertTrue(forcedUpdate?.force_update == true)

        // Version 40 is up to date -> null
        assertNull(parsed.toAppUpdateConfigOrNull(currentVersionCode = 40))
    }

    @Test
    fun `rejects insecure http APK URLs and falls back cleanly on invalid hex colors`() {
        val rawJson = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "theme": {
                "primary_hex": "not-a-hex",
                "secondary_hex": "#ZZZ",
                "background_hex": "#090E1A",
                "surface_hex": "#111A2E",
                "default_preset": "midnight_navy"
              },
              "hosts": [],
              "update": {
                "latest_version_code": 99,
                "min_version_code": 99,
                "apk_url": "http://insecure.example.com/app.apk",
                "force_update": true
              }
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(rawJson, "meem_tv")
        requireNotNull(parsed)

        // Falls back to MeeM Classic hexes & default host
        assertEquals(BrandThemeConfig.MEEM_CLASSIC.primaryHex, parsed.theme.primaryHex)
        assertEquals(BrandThemeConfig.MEEM_CLASSIC.secondaryHex, parsed.theme.secondaryHex)
        assertEquals(BrandConfig.DEFAULT_HOSTS, parsed.hosts)

        // Insecure HTTP APK URL is rejected
        assertNull(parsed.toAppUpdateConfigOrNull(currentVersionCode = 35))
    }

    @Test
    fun `offline defaults support meem_tv Classic Teal and arena_live Velvet Rose`() {
        val meem = BrandConfig.defaultFor("meem_tv")
        assertEquals("MeeM TV", meem.appName)
        assertEquals("#0B0E14", meem.theme.backgroundHex)
        assertEquals("#00D2C4", meem.theme.primaryHex)
        assertEquals(BrandThemeConfig.PRESET_MEEM_CLASSIC, meem.theme.defaultPreset)

        val arena = BrandConfig.defaultFor("arena_live")
        assertEquals("Arena Live", arena.appName)
        assertEquals("#140B14", arena.theme.backgroundHex)
        assertEquals("#221322", arena.theme.surfaceHex)
        assertEquals("#E879A9", arena.theme.primaryHex)
        assertEquals("#E6C29F", arena.theme.secondaryHex)
        assertEquals(BrandThemeConfig.PRESET_VELVET_ROSE, arena.theme.defaultPreset)
    }

    @Test
    fun `parses Phase 2 UI controls and clamps invalid shape or radius values safely`() {
        val rawJson = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "ui": {
                "button_shape": "rounded",
                "card_radius_dp": 18,
                "hero_logo_enabled": false,
                "navbar_show_labels": false,
                "allow_user_theme_switch": false,
                "home_row_order": ["brand_cards", "continue_watching", "arabic_drama", "movies"]
              }
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(rawJson, "meem_tv")
        requireNotNull(parsed)
        assertEquals(BrandButtonShape.ROUNDED, parsed.ui.resolvedButtonShape())
        assertEquals(18, parsed.ui.resolvedCardRadiusDp())
        assertFalse(parsed.ui.heroLogoEnabled)
        assertFalse(parsed.ui.navbarShowLabels)
        assertFalse(parsed.ui.allowUserThemeSwitch)
        assertEquals(
            listOf("brand_cards", "continue_watching", "arabic_drama", "movies"),
            parsed.ui.homeRowOrder
        )

        val clamped = BrandUiConfig(buttonShape = "invalid", cardRadiusDp = 999, homeRowOrder = emptyList()).sanitized()
        assertEquals(BrandButtonShape.PILL, clamped.resolvedButtonShape())
        assertEquals(32, clamped.resolvedCardRadiusDp())
        assertEquals(BrandUiConfig.DEFAULT_HOME_ROW_ORDER, clamped.homeRowOrder)
    }

    @Test
    fun `resolveBrandPaletteSpec honors dual presets, Cloudflare hex overrides, and allowUserThemeSwitch`() {
        val customMidnight = BrandConfig(
            brandId = "meem_tv",
            theme = BrandThemeConfig(
                primaryHex = "#22D3EE",
                secondaryHex = "#FBBF24",
                backgroundHex = "#090E1A",
                surfaceHex = "#111A2E",
                defaultPreset = BrandThemeConfig.PRESET_MIDNIGHT_NAVY
            ),
            ui = BrandUiConfig(allowUserThemeSwitch = true)
        )

        // Default preset applies Cloudflare hex overrides
        val defaultSpec = resolveBrandPaletteSpec(customMidnight, userThemePreset = null)
        assertEquals(0xFF22D3EEL, defaultSpec.primaryArgb)
        assertEquals(0xFFFBBF24L, defaultSpec.secondaryArgb)
        assertEquals(0xFF090E1AL, defaultSpec.backgroundArgb)

        // User switches to Velvet Rose & Champagne when allowed
        val velvetSpec = resolveBrandPaletteSpec(customMidnight, userThemePreset = BrandThemeConfig.PRESET_VELVET_ROSE)
        assertEquals(0xFF140B14L, velvetSpec.backgroundArgb)
        assertEquals(0xFF221322L, velvetSpec.surfaceArgb)
        assertEquals(0xFF2E1A2EL, velvetSpec.surfaceElevatedArgb)
        assertEquals(0xFFE879A9L, velvetSpec.primaryArgb)
        assertEquals(0xFFE6C29FL, velvetSpec.secondaryArgb)
        assertEquals(0xFFFDF2F8L, velvetSpec.textPrimaryArgb)
        assertEquals(0xFFC4A7B8L, velvetSpec.textSecondaryArgb)
        assertEquals(0xFF3A2338L, velvetSpec.dividerArgb)

        // Blocked when allowUserThemeSwitch = false
        val lockedConfig = customMidnight.copy(ui = BrandUiConfig(allowUserThemeSwitch = false))
        val lockedSpec = resolveBrandPaletteSpec(lockedConfig, userThemePreset = BrandThemeConfig.PRESET_VELVET_ROSE)
        assertEquals(BrandThemeConfig.PRESET_MIDNIGHT_NAVY, lockedSpec.presetKey)
        assertEquals(0xFF22D3EEL, lockedSpec.primaryArgb)
    }

    @Test
    fun `TmdbLogoRepository selects English then language-neutral then any available logo`() {
        val logos = listOf(
            TmdbImageLogo(file_path = "/ar-logo.png", iso_639_1 = "ar", vote_average = 9.0, width = 800),
            TmdbImageLogo(file_path = "/neutral.png", iso_639_1 = null, vote_average = 6.0, width = 700),
            TmdbImageLogo(file_path = "/en-low.png", iso_639_1 = "en", vote_average = 5.0, width = 500),
            TmdbImageLogo(file_path = "/en-best.png", iso_639_1 = "en", vote_average = 8.5, width = 600),
            TmdbImageLogo(file_path = "/en-svg.svg", iso_639_1 = "en", vote_average = 9.9, width = 1000)
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w500/en-best.png",
            TmdbLogoRepository.selectBestLogoUrl(logos)
        )

        val noEnglish = logos.filter { it.iso_639_1 != "en" }
        assertEquals(
            "https://image.tmdb.org/t/p/w500/neutral.png",
            TmdbLogoRepository.selectBestLogoUrl(noEnglish)
        )

        val onlyArabic = logos.filter { it.iso_639_1 == "ar" }
        assertEquals(
            "https://image.tmdb.org/t/p/w500/ar-logo.png",
            TmdbLogoRepository.selectBestLogoUrl(onlyArabic)
        )
        assertNull(TmdbLogoRepository.selectBestLogoUrl(emptyList()))
    }

    @Test
    fun `resolveOrderedHomeRows floats remote brand_cards immediately beneath hero_stage`() {
        val ordered = resolveOrderedHomeRows(
            remoteRowOrder = listOf("brand_cards", "continue_watching", "arabic_drama", "movies"),
            enabledLocalShelves = listOf(
                HomeShelfId.HERO_STAGE,
                HomeShelfId.TOP_MATCHES,
                HomeShelfId.CONTINUE_WATCHING,
                HomeShelfId.EXPLORE_BY_BRAND
            )
        )
        assertEquals("hero_stage", ordered[0])
        assertEquals("brand_cards", ordered[1])
        assertEquals("continue_watching", ordered[2])
        assertEquals("arabic_drama", ordered[3])
        assertEquals("movies", ordered[4])
        assertTrue("top_matches" in ordered)
    }

    @Test
    fun `resolveOrderedHomeRows respects custom local order and hidden shelves when user customized layout`() {
        val ordered = resolveOrderedHomeRows(
            remoteRowOrder = listOf(
                "brand_cards",
                "continue_watching",
                "trending_turkish",
                "arabic_drama",
                "movies"
            ),
            enabledLocalShelves = listOf(
                HomeShelfId.HERO_STAGE,
                HomeShelfId.CONTINUE_WATCHING,
                HomeShelfId.RECENTLY_ADDED_MOVIES
                // EXPLORE_BY_BRAND intentionally disabled locally
            ),
            hasCustomLocalOrder = true
        )
        assertEquals(
            listOf("hero_stage", "continue_watching", "movies", "trending_turkish", "arabic_drama"),
            ordered
        )
        assertFalse("brand_cards" in ordered)
    }

    @Test
    fun `resolveOrderedHomeRows positions top_matches and trending_now and normalizes sports_radar alias`() {
        val ordered = resolveOrderedHomeRows(
            remoteRowOrder = listOf(
                "brand_cards",
                "sports_radar",
                "trending_now",
                "continue_watching"
            ),
            enabledLocalShelves = listOf(
                HomeShelfId.HERO_STAGE,
                HomeShelfId.EXPLORE_BY_BRAND,
                HomeShelfId.TOP_MATCHES,
                HomeShelfId.TRENDING_NOW,
                HomeShelfId.CONTINUE_WATCHING
            )
        )
        assertEquals(
            listOf("hero_stage", "brand_cards", "top_matches", "trending_now", "continue_watching"),
            ordered
        )
    }

    @Test
    fun `6-hour and foreground TTL cache freshness and config URL builder behave safely`() {
        val now = 1_700_000_000_000L
        val sixHours = CloudflareConfigRepository.DEFAULT_CACHE_TTL_MS
        val foregroundTtl = CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS

        assertFalse(CloudflareConfigRepository.isCacheFresh(0L, now, sixHours))
        assertTrue(CloudflareConfigRepository.isCacheFresh(now - (sixHours - 1_000L), now, sixHours))
        assertFalse(CloudflareConfigRepository.isCacheFresh(now - sixHours, now, sixHours))
        assertFalse(CloudflareConfigRepository.isCacheFresh(now + 10_000L, now, sixHours))

        assertTrue(CloudflareConfigRepository.isCacheFresh(now - (foregroundTtl - 1_000L), now, foregroundTtl))
        assertFalse(CloudflareConfigRepository.isCacheFresh(now - foregroundTtl, now, foregroundTtl))

        assertEquals(
            "https://meem-control-panel.workers.dev/api/v1/config/meem_tv",
            CloudflareConfigRepository.buildConfigUrl("https://meem-control-panel.workers.dev/", "meem_tv")
        )
        assertNull(CloudflareConfigRepository.buildConfigUrl("", "meem_tv"))
        assertNull(CloudflareConfigRepository.buildConfigUrl("ftp://bad.host", "meem_tv"))
    }

    @Test
    fun `resolveBrandStyle and resolveBrandShapes share unified geometry across all current and future themes`() {
        val ui = BrandUiConfig(buttonShape = BrandButtonShape.PILL.wireValue, cardRadiusDp = 16)
        val classic = com.eliteprime.app.ui.theme.resolveBrandStyle(BrandThemeConfig.PRESET_MEEM_CLASSIC, ui = ui)
        val midnight = com.eliteprime.app.ui.theme.resolveBrandStyle(BrandThemeConfig.PRESET_MIDNIGHT_NAVY, ui = ui)
        val velvet = com.eliteprime.app.ui.theme.resolveBrandStyle(BrandThemeConfig.PRESET_VELVET_ROSE, ui = ui)
        val custom = com.eliteprime.app.ui.theme.resolveBrandStyle(BrandThemeConfig.PRESET_CUSTOM, ui = ui)
        val futureTheme = com.eliteprime.app.ui.theme.resolveBrandStyle("future_emerald_theme", ui = ui)

        assertEquals(classic, futureTheme)

        // All themes share identical hero, card, poster, button, chip, and border geometry
        listOf(classic, midnight, velvet, custom, futureTheme).forEach { style ->
            assertEquals(classic.heroCornerDp, style.heroCornerDp)
            assertEquals(classic.posterCornerDp, style.posterCornerDp)
            assertEquals(classic.cardCornerDp, style.cardCornerDp)
            assertEquals(classic.buttonCornerDp, style.buttonCornerDp)
            assertEquals(classic.chipCornerDp, style.chipCornerDp)
            assertEquals(classic.borderWidthDp, style.borderWidthDp)
            assertEquals(classic.focusedBorderWidthDp, style.focusedBorderWidthDp)
            assertEquals(classic.sectionAccentStyle, style.sectionAccentStyle)
            assertTrue(style.isFullPillButtons)
        }

        // resolveBrandShapes respects BrandUiConfig identically across all presets (no preset overrides)
        val classicShapes = com.eliteprime.app.ui.theme.resolveBrandShapes(ui, BrandThemeConfig.PRESET_MEEM_CLASSIC)
        val midnightShapes = com.eliteprime.app.ui.theme.resolveBrandShapes(ui, BrandThemeConfig.PRESET_MIDNIGHT_NAVY)
        val velvetShapes = com.eliteprime.app.ui.theme.resolveBrandShapes(ui, BrandThemeConfig.PRESET_VELVET_ROSE)
        val customShapes = com.eliteprime.app.ui.theme.resolveBrandShapes(ui, BrandThemeConfig.PRESET_CUSTOM)
        assertEquals(classicShapes, midnightShapes)
        assertEquals(classicShapes, velvetShapes)
        assertEquals(classicShapes, customShapes)
        assertEquals(BrandButtonShape.PILL, midnightShapes.buttonStyle)
    }

    @Test
    fun `AppColors applyTheme switches reactive palette across all 3 themes and restores original classic colors`() {
        try {
            com.eliteprime.app.ui.theme.AppColors.applyTheme(
                com.eliteprime.app.ui.theme.MidnightNavyPalette,
                com.eliteprime.app.ui.theme.MidnightCinemaStyle
            )
            assertEquals(androidx.compose.ui.graphics.Color(0xFF090E1A), com.eliteprime.app.ui.theme.AppColors.Canvas)
            assertEquals(androidx.compose.ui.graphics.Color(0xFF38BDF8), com.eliteprime.app.ui.theme.AppColors.Brand)
            assertEquals(androidx.compose.ui.graphics.Color(0xFFF59E0B), com.eliteprime.app.ui.theme.AppColors.BrandStrong)

            com.eliteprime.app.ui.theme.AppColors.applyTheme(
                com.eliteprime.app.ui.theme.VelvetRosePalette,
                com.eliteprime.app.ui.theme.VelvetRoseStyle
            )
            assertEquals(androidx.compose.ui.graphics.Color(0xFF140B14), com.eliteprime.app.ui.theme.AppColors.Canvas)
            assertEquals(androidx.compose.ui.graphics.Color(0xFFE879A9), com.eliteprime.app.ui.theme.AppColors.Brand)
            assertEquals(androidx.compose.ui.graphics.Color(0xFFE6C29F), com.eliteprime.app.ui.theme.AppColors.BrandStrong)

            com.eliteprime.app.ui.theme.AppColors.applyTheme(
                com.eliteprime.app.ui.theme.MeemClassicPalette,
                com.eliteprime.app.ui.theme.MeemClassicStyle
            )
            assertEquals(androidx.compose.ui.graphics.Color(0xFF0B0E14), com.eliteprime.app.ui.theme.AppColors.Canvas)
            assertEquals(androidx.compose.ui.graphics.Color(0xFF00D2C4), com.eliteprime.app.ui.theme.AppColors.Brand)
            assertEquals(androidx.compose.ui.graphics.Color(0xFF00E5FF), com.eliteprime.app.ui.theme.AppColors.BrandStrong)
        } finally {
            com.eliteprime.app.ui.theme.AppColors.applyTheme(
                com.eliteprime.app.ui.theme.MeemClassicPalette,
                com.eliteprime.app.ui.theme.MeemClassicStyle
            )
        }
    }

    @Test
    fun `BrandIntroConfig strictly caps duration at 15 seconds and requires safe HTTPS media`() {
        val overLimitVideo = com.eliteprime.app.domain.model.BrandIntroConfig(
            enabled = true,
            mediaType = "VIDEO",
            mediaUrl = "https://meem-control-panel.hamodchk.workers.dev/assets/intros/opener.mp4",
            durationSec = 25
        )
        assertTrue(overLimitVideo.isPlayable())
        assertEquals(15, overLimitVideo.resolvedDurationSec())
        assertEquals(15_000L, overLimitVideo.resolvedDurationMs())
        assertEquals("video", overLimitVideo.resolvedMediaType())

        val underLimitImage = com.eliteprime.app.domain.model.BrandIntroConfig(
            enabled = true,
            mediaType = "image",
            mediaUrl = "https://cdn.example.com/intro.webp",
            durationSec = 0
        )
        assertTrue(underLimitImage.isPlayable())
        assertEquals(1, underLimitImage.resolvedDurationSec())
        assertEquals(1_000L, underLimitImage.resolvedDurationMs())

        val insecureHttp = overLimitVideo.copy(mediaUrl = "http://insecure.example.com/intro.mp4")
        assertNull(insecureHttp.resolvedMediaUrl())
        assertFalse(insecureHttp.isPlayable())

        val disabled = overLimitVideo.copy(enabled = false)
        assertFalse(disabled.isPlayable())
    }

    @Test
    fun `parseBrandConfigJson parses custom buyer theme and 15-second intro payload`() {
        val json = """
            {
              "brand_id": "royal_tv",
              "app_name": "Royal TV",
              "theme": {
                "default_preset": "custom",
                "custom_theme_name": "Royal Emerald & Gold",
                "background_hex": "#0B1612",
                "surface_hex": "#13261F",
                "primary_hex": "#10B981",
                "secondary_hex": "#F59E0B"
              },
              "intro": {
                "enabled": true,
                "media_type": "video",
                "media_url": "https://meem-control-panel.hamodchk.workers.dev/assets/intros/royal.mp4",
                "duration_sec": 12
              },
              "ui": {
                "allow_user_theme_switch": false,
                "button_shape": "pill",
                "card_radius_dp": 20
              },
              "hosts": ["https://stream.royal.example"]
            }
        """.trimIndent()

        val parsed = requireNotNull(CloudflareConfigRepository.parseBrandConfigJson(json))
        assertEquals("royal_tv", parsed.brandId)
        assertEquals(BrandThemeConfig.PRESET_CUSTOM, parsed.theme.defaultPreset)
        assertEquals("Royal Emerald & Gold", parsed.theme.customThemeName)
        assertTrue(parsed.theme.isCustomThemeConfigured())
        assertTrue(parsed.intro.isPlayable())
        assertEquals(12, parsed.intro.durationSec)
        assertEquals(12_000L, parsed.intro.resolvedDurationMs())

        val palette = resolveBrandPaletteSpec(
            brandConfig = parsed,
            userThemePreset = BrandThemeConfig.PRESET_VELVET_ROSE
        )
        assertEquals(BrandThemeConfig.PRESET_CUSTOM, palette.presetKey)
        assertEquals(0xFF0B1612L, palette.backgroundArgb)
        assertEquals(0xFF13261FL, palette.surfaceArgb)
        assertEquals(0xFF10B981L, palette.primaryArgb)
        assertEquals(0xFFF59E0BL, palette.secondaryArgb)

        val style = com.eliteprime.app.ui.theme.resolveBrandStyle(
            presetKey = palette.presetKey,
            brandPalette = palette.toComposePalette(),
            ui = parsed.ui,
            customDisplayName = parsed.theme.customThemeName
        )
        assertEquals("Royal Emerald & Gold", style.displayName)
        assertTrue(style.isFullPillButtons)
        assertEquals(20, style.cardCornerDp.value.toInt())
    }

    @Test
    fun `BrandCardConfig parses item_order and stably sorts Live VOD and Series items`() {
        val json = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "brand_cards": [
                {
                  "id": 7,
                  "brand_id": "meem_tv",
                  "title": "beIN Sports",
                  "content_type": "live",
                  "surface_scope": "live",
                  "category_ids": ["427"],
                  "item_order": ["104", "102", "104", "  ", "999"],
                  "sort_order": 0,
                  "enabled": true
                }
              ]
            }
        """.trimIndent()

        val parsed = requireNotNull(CloudflareConfigRepository.parseBrandConfigJson(json))
        val card = parsed.brandCards.single()
        assertEquals(listOf("104", "102", "999"), card.normalizedItemOrder())

        val channels = listOf(
            101L to "beIN 1",
            102L to "beIN 2",
            103L to "beIN 3",
            104L to "beIN 4",
            105L to "beIN 5"
        )
        val sorted = card.sortItemsByAdminOrder(channels) { it.first.toString() }
        // Ranked IDs (104, 102) appear first in exact admin order; unranked (101, 103, 105) preserve relative order
        assertEquals(listOf(104L, 102L, 101L, 103L, 105L), sorted.map { it.first })
    }

    @Test
    fun `buildConfigUrl appends fresh bypass query when forceRefresh is requested`() {
        assertEquals(
            "https://meem-control-panel.hamodchk.workers.dev/api/v1/config/meem_tv",
            CloudflareConfigRepository.buildConfigUrl(
                "https://meem-control-panel.hamodchk.workers.dev/",
                "meem_tv",
                fresh = false
            )
        )
        assertEquals(
            "https://meem-control-panel.hamodchk.workers.dev/api/v1/config/meem_tv?fresh=1&_ts=123456789",
            CloudflareConfigRepository.buildConfigUrl(
                "https://meem-control-panel.hamodchk.workers.dev/",
                "meem_tv",
                fresh = true,
                timestampMs = 123456789L
            )
        )
    }

    @Test
    fun `BrandHeroBannerConfig enforces HTTPS image safety and supports image-only, message-only, and combined modes`() {
        val full = com.eliteprime.app.domain.model.BrandHeroBannerConfig(
            enabled = true,
            imageUrl = "https://meem-control-panel.hamodchk.workers.dev/assets/meem_tv/heroes/test-hero-banner.png",
            badge = "ANNOUNCEMENT",
            title = "Welcome to MeeM TV",
            message = "Enjoy Ultra HD Live Channels & Cinema."
        )
        assertTrue(full.isActive())
        assertTrue(full.hasTextContent())
        assertEquals(
            "https://meem-control-panel.hamodchk.workers.dev/assets/meem_tv/heroes/test-hero-banner.png",
            full.resolvedImageUrl()
        )

        val imageOnly = full.copy(badge = "", title = "", message = "")
        assertTrue(imageOnly.isActive())
        assertFalse(imageOnly.hasTextContent())

        val messageOnly = full.copy(imageUrl = "", title = "", message = "Maintenance tonight at 2 AM")
        assertTrue(messageOnly.isActive())
        assertTrue(messageOnly.hasTextContent())
        assertNull(messageOnly.resolvedImageUrl())

        val insecureImageOnly = imageOnly.copy(imageUrl = "http://insecure.example.com/banner.png")
        assertNull(insecureImageOnly.resolvedImageUrl())
        assertFalse(insecureImageOnly.isActive())
        assertFalse(insecureImageOnly.sanitized().enabled)

        val disabled = full.copy(enabled = false)
        assertFalse(disabled.isActive())
    }

    @Test
    fun `parseBrandConfigJson deserializes and sanitizes hero_banner payload`() {
        val json = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "hero_banner": {
                "enabled": true,
                "image_url": "https://meem-control-panel.hamodchk.workers.dev/assets/meem_tv/heroes/test-hero-banner.png",
                "badge": "FEATURED",
                "title": "Welcome to MeeM TV",
                "message": "Read this banner image and announcement right from Home."
              }
            }
        """.trimIndent()

        val parsed = requireNotNull(CloudflareConfigRepository.parseBrandConfigJson(json))
        assertTrue(parsed.heroBanner.isActive())
        assertEquals("FEATURED", parsed.heroBanner.badge)
        assertEquals("Welcome to MeeM TV", parsed.heroBanner.title)
        assertEquals("Read this banner image and announcement right from Home.", parsed.heroBanner.message)
        assertEquals(
            "https://meem-control-panel.hamodchk.workers.dev/assets/meem_tv/heroes/test-hero-banner.png",
            parsed.heroBanner.resolvedImageUrl()
        )
    }

    @Test
    fun `parseBrandConfigJson deserializes commentary_studio channels and maps CommentaryAudioSource dynamically`() {
        val json = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "commentary_studio": {
                "enabled": true,
                "channels": [
                  {
                    "id": 2,
                    "name": "beIN SD 2 (Arabic)",
                    "short_label": "beIN 2",
                    "stream_url": "http://v-77.life/timeshiftaccount/timeshiftghost/208190",
                    "sort_order": 1,
                    "enabled": true
                  },
                  {
                    "id": 1,
                    "name": "beIN SD 1 (Arabic)",
                    "short_label": "beIN 1",
                    "stream_url": "http://v-77.life/timeshiftaccount/timeshiftghost/208189",
                    "sort_order": 0,
                    "enabled": true
                  },
                  {
                    "id": 3,
                    "name": "Disabled Channel",
                    "short_label": "OFF",
                    "stream_url": "http://v-77.life/timeshiftaccount/timeshiftghost/999",
                    "sort_order": 2,
                    "enabled": false
                  },
                  {
                    "id": 4,
                    "name": "Bad Scheme",
                    "short_label": "BAD",
                    "stream_url": "javascript:alert(1)",
                    "sort_order": 3,
                    "enabled": true
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = requireNotNull(CloudflareConfigRepository.parseBrandConfigJson(json))
        assertTrue(parsed.commentaryStudio.enabled)

        val sources = com.eliteprime.app.data.model.CommentaryAudioSource.fromBrandConfig(parsed)
        assertEquals(3, sources.size) // Original + 2 valid enabled channels sorted by sort_order
        assertTrue(sources[0].isDefault)
        assertEquals("beIN SD 1 (Arabic)", sources[1].name)
        assertEquals("beIN 1", sources[1].shortLabel)
        assertEquals("http://v-77.life/timeshiftaccount/timeshiftghost/208189", sources[1].streamUrl)
        assertEquals("beIN SD 2 (Arabic)", sources[2].name)
        assertEquals("beIN 2", sources[2].shortLabel)

        // When studio is disabled from the panel, only Original audio remains
        val disabledConfig = parsed.copy(commentaryStudio = parsed.commentaryStudio.copy(enabled = false))
        val disabledSources = com.eliteprime.app.data.model.CommentaryAudioSource.fromBrandConfig(disabledConfig)
        assertEquals(1, disabledSources.size)
        assertTrue(disabledSources.single().isDefault)
    }

    @Test
    fun `parseBrandConfigJson deserializes commentary_studio rename and tuning controls with clamping`() {
        val json = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "commentary_studio": {
                "enabled": true,
                "title": "  استوديو التعليق العربي  ",
                "button_label": "التعليق",
                "welcome_description": "اختر المعلق المفضل لديك.",
                "show_welcome_dialog": false,
                "auto_sync_enabled": false,
                "periodic_resync_minutes": 99,
                "drift_threshold_ms": 50,
                "default_delay_step_ms": 250,
                "auto_prompt_foreign_channels": true,
                "channels": [
                  {
                    "id": 1,
                    "name": "beIN SD 1 (Arabic)",
                    "short_label": "beIN 1",
                    "stream_url": "http://v-77.life/timeshiftaccount/timeshiftghost/208189",
                    "sort_order": 0,
                    "enabled": true
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = requireNotNull(CloudflareConfigRepository.parseBrandConfigJson(json))
        val studio = parsed.commentaryStudio

        assertTrue(studio.isAvailableInApp())
        assertEquals("استوديو التعليق العربي", studio.resolvedTitle("Fallback"))
        assertEquals("التعليق", studio.resolvedButtonLabel("Audio Sync"))
        assertEquals("اختر المعلق المفضل لديك.", studio.resolvedWelcomeDescription("Default Desc"))
        assertFalse(studio.showWelcomeDialog)
        assertFalse(studio.autoSyncEnabled)
        assertEquals(30, studio.periodicResyncMinutes)
        assertEquals(150, studio.driftThresholdMs)
        assertEquals(250, studio.defaultDelayStepMs)
        assertTrue(studio.autoPromptForeignChannels)

        // When disabled or with zero channels, isAvailableInApp() returns false
        assertFalse(studio.copy(enabled = false).isAvailableInApp())
        assertFalse(studio.copy(channels = emptyList()).isAvailableInApp())

        // Blank button_label falls back to title, and blank title falls back to localized string
        val titleOnly = studio.copy(buttonLabel = "")
        assertEquals("استوديو التعليق العربي", titleOnly.resolvedButtonLabel("Audio Sync"))
        val blankBoth = studio.copy(title = "", buttonLabel = "", welcomeDescription = "")
        assertEquals("Fallback", blankBoth.resolvedTitle("Fallback"))
        assertEquals("Audio Sync", blankBoth.resolvedButtonLabel("Audio Sync"))
        assertEquals("Default Desc", blankBoth.resolvedWelcomeDescription("Default Desc"))
    }

    @Test
    fun `dynamic brand name helpers replace all MeeM references for white-label reseller brands`() {
        val defaultBrand = BrandConfig.defaultFor(BrandConfig.DEFAULT_BRAND_ID)
        assertEquals("MeeM TV", defaultBrand.resolvedAppName())
        assertFalse(defaultBrand.isCustomBrandName())
        assertEquals("م", defaultBrand.resolvedBrandMonogram())
        assertEquals("MeeM", defaultBrand.resolvedClassicThemeBrandPrefix())
        assertEquals("MeeM TV Dev Team", defaultBrand.resolvedDevTeamName())
        assertEquals("MeeM TV", defaultBrand.resolvedAccountDisplayName(""))

        val reseller = BrandConfig(
            brandId = "royal_vision",
            appName = "  Royal Vision TV  "
        )
        assertEquals("Royal Vision TV", reseller.resolvedAppName())
        assertTrue(reseller.isCustomBrandName())
        assertEquals("R", reseller.resolvedBrandMonogram())
        assertEquals("Royal Vision TV", reseller.resolvedClassicThemeBrandPrefix())
        assertEquals("Royal Vision TV Dev Team", reseller.resolvedDevTeamName())
        assertEquals(
            "Need help? Contact Royal Vision TV Support on WhatsApp.",
            reseller.resolvedSupportMessage("Need help? Contact MeeM TV Support on WhatsApp.")
        )
        // Legacy saved "MeeM TV" account name auto-updates to reseller's brand name
        assertEquals("Royal Vision TV", reseller.resolvedAccountDisplayName("MeeM TV"))
        assertEquals("Royal Vision TV", reseller.resolvedAccountDisplayName(""))
        assertEquals("VIP Account", reseller.resolvedAccountDisplayName("VIP Account"))

        val arabicReseller = BrandConfig(brandId = "sama_tv", appName = "سما تي في")
        assertEquals("س", arabicReseller.resolvedBrandMonogram())
        assertEquals("سما تي في", arabicReseller.resolvedClassicThemeBrandPrefix())
    }

    @Test
    fun `custom buyer theme colors propagate through AppColors even on classic or custom presets`() {
        val buyerBrand = BrandConfig(
            brandId = "royal_gold",
            appName = "Royal Gold TV",
            theme = BrandThemeConfig(
                primaryHex = "#F59E0B",
                secondaryHex = "#FDE68A",
                backgroundHex = "#0E0C07",
                surfaceHex = "#1C1810",
                defaultPreset = BrandThemeConfig.PRESET_CUSTOM,
                customThemeName = "Royal Gold"
            )
        )

        val customSpec = resolveBrandPaletteSpec(buyerBrand)
        assertEquals(BrandThemeConfig.PRESET_CUSTOM, customSpec.presetKey)
        assertEquals(0xFFF59E0BL, customSpec.primaryArgb)
        assertEquals(0xFF0E0C07L, customSpec.backgroundArgb)
        assertEquals(0xFF1C1810L, customSpec.surfaceArgb)

        val customPalette = customSpec.toComposePalette()
        val customStyle = com.eliteprime.app.ui.theme.resolveBrandStyle(
            presetKey = customPalette.presetKey,
            brandPalette = customPalette,
            ui = buyerBrand.ui,
            customDisplayName = buyerBrand.theme.customThemeName,
            appName = buyerBrand.resolvedAppName()
        )
        com.eliteprime.app.ui.theme.AppColors.applyTheme(customPalette, customStyle)
        assertFalse(com.eliteprime.app.ui.theme.AppColors.isExactClassicDefault)
        assertEquals(customPalette.primary, com.eliteprime.app.ui.theme.AppColors.Brand)
        assertEquals(customPalette.background, com.eliteprime.app.ui.theme.AppColors.Canvas)

        // Custom hex overrides on meem_classic preset also propagate instead of being ignored
        val classicWithBuyerColors = buyerBrand.copy(
            theme = buyerBrand.theme.copy(defaultPreset = BrandThemeConfig.PRESET_MEEM_CLASSIC)
        )
        val overriddenPalette = resolveBrandPaletteSpec(classicWithBuyerColors).toComposePalette()
        com.eliteprime.app.ui.theme.AppColors.applyTheme(overriddenPalette, customStyle)
        assertFalse(com.eliteprime.app.ui.theme.AppColors.isExactClassicDefault)
        assertEquals(overriddenPalette.primary, com.eliteprime.app.ui.theme.AppColors.Brand)

        // Reset back to exact MeeM Classic default
        com.eliteprime.app.ui.theme.AppColors.applyTheme(
            com.eliteprime.app.ui.theme.MeemClassicPalette,
            com.eliteprime.app.ui.theme.MeemClassicStyle
        )
        assertTrue(com.eliteprime.app.ui.theme.AppColors.isExactClassicDefault)
    }

    @Test
    fun `hero image framing fields deserialize and clamp safely`() {
        val rawJson = """
            {
              "brand_id": "arena_live",
              "app_name": "Arena Live",
              "ui": {
                "hero_image_fit": "full_bleed",
                "hero_image_top_crop_pct": 85,
                "hero_image_zoom_pct": 210
              }
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(rawJson, "arena_live")
        assertNotNull(parsed)
        assertEquals(com.eliteprime.app.domain.model.HeroImageFit.FULL_BLEED, parsed!!.ui.resolvedHeroImageFit())
        assertEquals(55, parsed.ui.resolvedHeroImageTopCropPct())
        assertEquals(160, parsed.ui.resolvedHeroImageZoomPct())

        val defaults = com.eliteprime.app.domain.model.BrandUiConfig()
        assertEquals(com.eliteprime.app.domain.model.HeroImageFit.FIT_16_9, defaults.resolvedHeroImageFit())
        assertEquals(30, defaults.resolvedHeroImageTopCropPct())
        assertEquals(100, defaults.resolvedHeroImageZoomPct())
    }

    @Test
    fun `cloudflare app config deserializes tmdb key, proxy hosts, byedpi flag and projects to control plane without firestore`() {
        val rawJson = """
            {
              "brand_id": "arena_live",
              "app_name": "Arena Live",
              "tmdb_api_key": "abc123def456",
              "proxy_hosts": ["https://cdn.sharkbh.online:443/x", "backup.sharkbh.online", "cdn.sharkbh.online"],
              "byedpi_available": false,
              "announcement_banner": "Big Match Tonight",
              "support": {
                "whatsapp": "+97311112222",
                "telegram": "https://t.me/arenalive",
                "website": "https://arenalive.example.com",
                "message": "Reach Arena Live Support"
              },
              "hosts": ["http://cf.no8k.xyz", "http://backup.no8k.xyz"]
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(rawJson, "arena_live")
        assertNotNull(parsed)
        assertEquals("abc123def456", parsed!!.resolvedTmdbApiKey())
        assertEquals(listOf("cdn.sharkbh.online", "backup.sharkbh.online"), parsed.resolvedProxyHosts())
        assertFalse(parsed.byedpiAvailable)
        assertEquals("Big Match Tonight", parsed.announcementBanner)

        val projected = parsed.toControlPlaneConfig()
        assertEquals("Arena Live", projected.appDisplayName)
        assertEquals("http://cf.no8k.xyz", projected.streamBaseUrl)
        assertEquals("http://backup.no8k.xyz", projected.backupHosts)
        assertEquals("Big Match Tonight", projected.announcementBanner)
        assertEquals("+97311112222", projected.supportWhatsappNumber)
        assertEquals("https://t.me/arenalive", projected.supportTelegramUrl)
        assertEquals("https://arenalive.example.com", projected.supportWebsiteUrl)
        assertTrue(projected.cloudUserSyncEnabled)
        assertFalse(projected.proxyEnabled)
    }

    @Test
    fun `cloudflare config parses live_stream_format with hls default and supports m3u8 and ts`() {
        val defaultJson = """{"brand_id":"arena_live","app_name":"Arena Live"}"""
        val defaultParsed = CloudflareConfigRepository.parseBrandConfigJson(defaultJson, "arena_live")
        assertNotNull(defaultParsed)
        assertEquals("hls", defaultParsed!!.liveStreamFormat)
        assertEquals(
            com.eliteprime.app.domain.model.LiveStreamFormatMode.HLS,
            defaultParsed.resolvedLiveStreamFormat()
        )

        val m3u8Json = """{"brand_id":"arena_live","app_name":"Arena Live","live_stream_format":"m3u8"}"""
        val m3u8Parsed = CloudflareConfigRepository.parseBrandConfigJson(m3u8Json, "arena_live")
        assertEquals("m3u8", m3u8Parsed!!.liveStreamFormat)
        assertEquals(
            com.eliteprime.app.domain.model.LiveStreamFormatMode.M3U8,
            m3u8Parsed.resolvedLiveStreamFormat()
        )

        val tsJson = """{"brand_id":"arena_live","app_name":"Arena Live","live_stream_format":"ts"}"""
        val tsParsed = CloudflareConfigRepository.parseBrandConfigJson(tsJson, "arena_live")
        assertEquals("ts", tsParsed!!.liveStreamFormat)
        assertEquals(
            com.eliteprime.app.domain.model.LiveStreamFormatMode.MPEG_TS,
            tsParsed.resolvedLiveStreamFormat()
        )

        val invalidJson = """{"brand_id":"arena_live","app_name":"Arena Live","live_stream_format":"rtmp"}"""
        val invalidParsed = CloudflareConfigRepository.parseBrandConfigJson(invalidJson, "arena_live")
        assertEquals("hls", invalidParsed!!.liveStreamFormat)
        assertEquals(
            com.eliteprime.app.domain.model.LiveStreamFormatMode.HLS,
            invalidParsed.resolvedLiveStreamFormat()
        )
    }

    @Test
    fun `cloudflare config parses profile_avatars and resolves main and kids defaults cleanly`() {
        val raw = """
            {
              "brand_id": "meem_tv",
              "app_name": "MeeM TV",
              "profile_avatars": [
                {
                  "id": 1,
                  "brand_id": "meem_tv",
                  "avatar_key": "man_main",
                  "label": "Classic Man",
                  "image_url": "https://meem-control-panel.hamodchk.workers.dev/assets/shared/avatars/man_main.webp",
                  "is_kids": false,
                  "is_default_main": true,
                  "is_default_kids": false,
                  "sort_order": 0,
                  "enabled": true
                },
                {
                  "id": 2,
                  "brand_id": "meem_tv",
                  "avatar_key": "kid_main",
                  "label": "Kids Boy",
                  "image_url": "https://meem-control-panel.hamodchk.workers.dev/assets/shared/avatars/kid_main.webp",
                  "is_kids": true,
                  "is_default_main": false,
                  "is_default_kids": true,
                  "sort_order": 1,
                  "enabled": true
                },
                {
                  "id": 3,
                  "brand_id": "meem_tv",
                  "avatar_key": "girl_1",
                  "label": "Hijab Girl",
                  "image_url": "https://meem-control-panel.hamodchk.workers.dev/assets/shared/avatars/girl_1.webp",
                  "is_kids": false,
                  "is_default_main": false,
                  "is_default_kids": false,
                  "sort_order": 2,
                  "enabled": true
                }
              ]
            }
        """.trimIndent()

        val parsed = CloudflareConfigRepository.parseBrandConfigJson(raw, "meem_tv")
        assertNotNull(parsed)
        assertEquals(3, parsed!!.enabledProfileAvatars().size)
        assertEquals("man_main", parsed.defaultMainAvatar()?.normalizedKey())
        assertEquals("kid_main", parsed.defaultKidsAvatar()?.normalizedKey())

        // Exact match
        assertEquals("girl_1", parsed.resolveProfileAvatar("girl_1", isKids = false)?.normalizedKey())
        // Legacy keys seamlessly resolve to Cloudflare defaults
        assertEquals("man_main", parsed.resolveProfileAvatar("cinema", isKids = false)?.normalizedKey())
        assertEquals("man_main", parsed.resolveProfileAvatar("sports", isKids = false)?.normalizedKey())
        assertEquals("kid_main", parsed.resolveProfileAvatar("kids", isKids = true)?.normalizedKey())

        // UserProfile.sanitized preserves dynamic Cloudflare keys
        val customProfile = com.eliteprime.app.domain.model.UserProfile(
            id = "p1",
            name = "Sara",
            avatarKey = "girl_1",
            isKids = false
        ).sanitized()
        assertEquals("girl_1", customProfile.avatarKey)
    }
}



