package com.eliteprime.app.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Strongly typed mirror of `GET /api/v1/config/:brandId` from the multi-tenant Cloudflare Worker.
 * Every field carries safe offline fallbacks so the app boots cleanly with zero network access
 * or before the Cloudflare panel is deployed.
 */
@Serializable
data class BrandConfig(
    @SerialName("brand_id")
    val brandId: String = DEFAULT_BRAND_ID,
    @SerialName("app_name")
    val appName: String = DEFAULT_APP_NAME,
    @SerialName("inside_logo_url")
    val insideLogoUrl: String = "",
    @SerialName("tmdb_api_key")
    val tmdbApiKey: String = "",
    @SerialName("live_stream_format")
    val liveStreamFormat: String = DEFAULT_LIVE_STREAM_FORMAT,
    @SerialName("proxy_hosts")
    val proxyHosts: List<String> = emptyList(),
    @SerialName("byedpi_available")
    val byedpiAvailable: Boolean = true,
    @SerialName("announcement_banner")
    val announcementBanner: String = "",
    val support: BrandSupportConfig = BrandSupportConfig(),
    val theme: BrandThemeConfig = BrandThemeConfig.MEEM_CLASSIC,
    val intro: BrandIntroConfig = BrandIntroConfig(),
    @SerialName("hero_banner")
    val heroBanner: BrandHeroBannerConfig = BrandHeroBannerConfig(),
    @SerialName("featured_event")
    val featuredEvent: BrandFeaturedEventConfig = BrandFeaturedEventConfig(),
    @SerialName("kids_profile")
    val kidsProfile: BrandKidsProfileConfig = BrandKidsProfileConfig(),
    @SerialName("commentary_studio")
    val commentaryStudio: BrandCommentaryStudioConfig = BrandCommentaryStudioConfig(),
    val ui: BrandUiConfig = BrandUiConfig(),
    val hosts: List<String> = DEFAULT_HOSTS,
    @SerialName("linked_brand_ids")
    val linkedBrandIds: List<String> = emptyList(),
    @SerialName("partner_brands")
    val partnerBrands: List<BrandPartnerConfig> = emptyList(),
    @SerialName("active_catalog_brand_id")
    val activeCatalogBrandId: String = "",
    val update: BrandUpdateConfig = BrandUpdateConfig(),
    val maintenance: BrandMaintenanceConfig = BrandMaintenanceConfig(),
    @SerialName("brand_cards")
    val brandCards: List<BrandCardConfig> = emptyList(),
    @SerialName("profile_avatars")
    val profileAvatars: List<BrandProfileAvatar> = emptyList(),
    @SerialName("updated_at")
    val updatedAt: String = ""
) {
    fun resolvedCatalogBrandId(): String =
        activeCatalogBrandId.trim().lowercase().ifBlank { brandId.trim().lowercase() }

    fun isUsingPartnerCatalog(): Boolean =
        !resolvedCatalogBrandId().equals(brandId.trim(), ignoreCase = true)

    fun resolvedPartnerBrands(): List<BrandPartnerConfig> {
        val selfId = brandId.trim().lowercase()
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<BrandPartnerConfig>()
        for (partner in partnerBrands) {
            val cleanId = partner.brandId.trim().lowercase()
            if (cleanId.isBlank() || cleanId == selfId || !seen.add(cleanId)) continue
            val cleanHosts = partner.resolvedHosts()
            if (cleanHosts.isEmpty()) continue
            result.add(
                partner.copy(
                    brandId = cleanId,
                    hosts = cleanHosts,
                    proxyHosts = partner.resolvedProxyHosts()
                )
            )
        }
        return result
    }
    /**
     * Ordered primary + backup API hosts with unsafe/credential-bearing URLs filtered out.
     */
    fun resolvedHosts(): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in hosts) {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank() || trimmed.contains('@') || trimmed.any { it.isWhitespace() }) continue
            val normalized = if (
                trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
            if (!ControlPlaneConfig.isSafeHttpUrl(normalized)) continue
            if (seen.add(normalized.lowercase())) {
                result.add(normalized)
            }
        }
        return result
    }

    fun resolvedTmdbApiKey(): String? =
        tmdbApiKey.trim().takeIf { it.isNotBlank() && it.none { ch -> ch.isWhitespace() } }

    fun resolvedLiveStreamFormat(): LiveStreamFormatMode =
        LiveStreamFormatMode.fromPanelDefault(liveStreamFormat, LiveStreamFormatMode.HLS)

    fun resolvedProxyHosts(): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in proxyHosts) {
            val cleaned = raw.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .substringBefore(':')
                .trim()
                .lowercase()
            if (cleaned.isBlank() || cleaned.contains('@') || cleaned.any { it.isWhitespace() }) continue
            if (seen.add(cleaned)) result.add(cleaned)
        }
        return result
    }

    /**
     * Projects Cloudflare's [BrandConfig] into [ControlPlaneConfig] so legacy consumers
     * (Maintenance overlay, Announcement ticker, Settings support card, NetworkManager)
     * run 100% off Cloudflare without calling Firestore `meem_control/public_config`.
     */
    fun toControlPlaneConfig(): ControlPlaneConfig {
        val activeHosts = resolvedHosts()
        val primaryStreamUrl = activeHosts.firstOrNull() ?: ControlPlaneConfig.DEFAULT_STREAM_BASE_URL
        val backupList = activeHosts.drop(1).joinToString(",")
        val sanitizedTheme = theme.sanitized()
        val cleanSupport = support.sanitized()
        return ControlPlaneConfig.DEFAULT.copy(
            streamBaseUrl = primaryStreamUrl,
            backupHosts = backupList,
            appDisplayName = resolvedAppName(),
            inAppLogoUrl = resolvedInsideLogoUrl().orEmpty(),
            primaryAccentHex = sanitizedTheme.primaryHex,
            surfaceColorHex = sanitizedTheme.surfaceHex,
            maintenanceMode = maintenance.enabled,
            maintenanceMessage = maintenance.message.trim(),
            announcementBanner = announcementBanner.trim(),
            minSupportedVersionCode = update.minVersionCode.coerceAtLeast(1),
            latestVersionCode = update.latestVersionCode.coerceAtLeast(1),
            forceUpdate = update.forceUpdate,
            apkDownloadUrl = update.apkUrl.trim(),
            proxyEnabled = false,
            proxyMode = ControlPlaneConfig.PROXY_MODE_OPTIONAL,
            commentaryStudioEnabled = commentaryStudio.enabled,
            cloudUserSyncEnabled = true,
            supportWhatsappNumber = cleanSupport.whatsapp.ifBlank { ControlPlaneConfig.DEFAULT.supportWhatsappNumber },
            supportTelegramUrl = cleanSupport.telegram,
            supportWebsiteUrl = cleanSupport.website,
            supportMessage = resolvedSupportMessage(cleanSupport.message)
        )
    }

    fun resolvedAppName(): String = appName.trim().ifBlank { DEFAULT_APP_NAME }

    fun isCustomBrandName(): Boolean =
        !resolvedAppName().equals(DEFAULT_APP_NAME, ignoreCase = true)

    fun resolvedBrandMonogram(): String {
        val name = resolvedAppName()
        if (name.equals(DEFAULT_APP_NAME, ignoreCase = true) ||
            name.startsWith("meem", ignoreCase = true)
        ) {
            return "م"
        }
        val firstChar = name.firstOrNull { it.isLetterOrDigit() } ?: 'M'
        return firstChar.uppercaseChar().toString()
    }

    fun resolvedClassicThemeBrandPrefix(): String {
        val name = resolvedAppName()
        return if (name.equals(DEFAULT_APP_NAME, ignoreCase = true) ||
            name.startsWith("meem ", ignoreCase = true) ||
            name.equals("meem", ignoreCase = true)
        ) {
            "MeeM"
        } else {
            name
        }
    }

    fun resolvedDevTeamName(): String = "${resolvedAppName()} Dev Team"

    fun resolvedSupportMessage(rawMessage: String): String {
        val name = resolvedAppName()
        val trimmed = rawMessage.trim()
        if (trimmed.isBlank()) {
            return "Need help? Contact $name Support on WhatsApp."
        }
        if (isCustomBrandName() && trimmed.contains(DEFAULT_APP_NAME, ignoreCase = true)) {
            return trimmed.replace(DEFAULT_APP_NAME, name, ignoreCase = true)
        }
        return trimmed
    }

    fun resolvedAccountDisplayName(accountName: String?): String {
        val trimmed = accountName.orEmpty().trim()
        val appDisplay = resolvedAppName()
        return when {
            trimmed.isBlank() -> appDisplay
            isCustomBrandName() && trimmed.equals(DEFAULT_APP_NAME, ignoreCase = true) -> appDisplay
            else -> trimmed
        }
    }

    fun resolvedInsideLogoUrl(): String? =
        insideLogoUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }

    fun enabledBrandCards(contentType: String? = null): List<BrandCardConfig> =
        brandCards
            .asSequence()
            .filter { it.enabled && !it.isSubCard }
            .filter { contentType == null || it.contentType.equals(contentType, ignoreCase = true) }
            .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
            .toList()

    fun enabledProfileAvatars(): List<BrandProfileAvatar> =
        profileAvatars
            .asSequence()
            .filter { it.enabled && it.normalizedKey().isNotBlank() && it.resolvedImageUrl() != null }
            .sortedWith(compareBy<BrandProfileAvatar> { it.sortOrder }.thenBy { it.id })
            .toList()

    fun defaultMainAvatar(): BrandProfileAvatar? {
        val enabled = enabledProfileAvatars()
        if (enabled.isEmpty()) return null
        return enabled.firstOrNull { it.isDefaultMain }
            ?: enabled.firstOrNull { !it.isKids }
            ?: enabled.first()
    }

    fun defaultKidsAvatar(): BrandProfileAvatar? {
        val enabled = enabledProfileAvatars()
        if (enabled.isEmpty()) return null
        return enabled.firstOrNull { it.isDefaultKids }
            ?: enabled.firstOrNull { it.isKids }
            ?: defaultMainAvatar()
    }

    /**
     * Resolves the Cloudflare profile portrait for a household profile:
     * 1. Exact match by `avatarKey` (e.g. `man_main`, `girl_1`, or any admin-uploaded key).
     * 2. Legacy/default fallback: Kids profiles -> [defaultKidsAvatar], Main/regular profiles -> [defaultMainAvatar].
     */
    fun resolveProfileAvatar(avatarKey: String, isKids: Boolean): BrandProfileAvatar? {
        val enabled = enabledProfileAvatars()
        if (enabled.isEmpty()) return null
        val normalized = avatarKey.trim().lowercase()
        if (normalized.isNotEmpty()) {
            enabled.firstOrNull { it.normalizedKey() == normalized }?.let { return it }
        }
        return if (isKids) defaultKidsAvatar() else defaultMainAvatar()
    }

    /**
     * Returns enabled Sub-Cards nested under [parentCardId], sorted by admin `sort_order` then `id`.
     */
    fun subCardsFor(parentCardId: Long): List<BrandCardConfig> =
        if (parentCardId <= 0L) {
            emptyList()
        } else {
            brandCards
                .asSequence()
                .filter { it.enabled && it.parentCardId == parentCardId }
                .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
                .toList()
        }

    /**
     * Returns ONLY top-level Main Cards explicitly assigned to Home (`surface_scope == "home"` or
     * `show_on_home == true`), preventing Sub-Cards and unpinned catalog cards from leaking onto Home.
     */
    fun homeBrandCards(): List<BrandCardConfig> =
        brandCards
            .asSequence()
            .filter { it.isPinnedToHome() }
            .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
            .toList()

    /**
     * Returns cards for the Home "Explore by Brand" shelf:
     * - If Cloudflare explicitly pins cards to Home (`show_on_home == true` or `surface_scope == "home"`),
     *   returns only those pinned cards.
     * - Otherwise falls back to Live TV network brand cards (`liveBrandCards()`) so Home matches the
     *   original MeeM TV Explore-by-Brand shelf without leaking VOD Movies or Series catalog cards.
     */
    fun resolvedHomeBrandCards(): List<BrandCardConfig> =
        homeBrandCards().ifEmpty { liveBrandCards() }

    /**
     * Returns enabled top-level Main Cards for the Live TV surface (`surface_scope == "live"` or `content_type == "live"`).
     */
    fun liveBrandCards(): List<BrandCardConfig> =
        brandCards
            .asSequence()
            .filter {
                it.enabled && !it.isSubCard && (
                    it.resolvedSurfaceScope() == BrandCardConfig.SURFACE_LIVE ||
                        it.contentType.equals(BrandCardConfig.CONTENT_TYPE_LIVE, ignoreCase = true)
                    )
            }
            .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
            .toList()

    /**
     * Returns enabled top-level Main Cards for the Movies (VOD) surface (`surface_scope == "movies"` or `content_type == "vod"`).
     */
    fun moviesBrandCards(): List<BrandCardConfig> =
        brandCards
            .asSequence()
            .filter {
                it.enabled && !it.isSubCard && (
                    it.resolvedSurfaceScope() == BrandCardConfig.SURFACE_MOVIES ||
                        it.contentType.equals(BrandCardConfig.CONTENT_TYPE_VOD, ignoreCase = true)
                    )
            }
            .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
            .toList()

    /**
     * Returns enabled top-level Main Cards for the Series surface (`surface_scope == "series"` or `content_type == "series"`).
     */
    fun seriesBrandCards(): List<BrandCardConfig> =
        brandCards
            .asSequence()
            .filter {
                it.enabled && !it.isSubCard && (
                    it.resolvedSurfaceScope() == BrandCardConfig.SURFACE_SERIES ||
                        it.contentType.equals(BrandCardConfig.CONTENT_TYPE_SERIES, ignoreCase = true)
                    )
            }
            .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
            .toList()

    fun cardsForSurface(surface: String): List<BrandCardConfig> = when (surface.trim().lowercase()) {
        BrandCardConfig.SURFACE_HOME -> homeBrandCards()
        BrandCardConfig.SURFACE_LIVE -> liveBrandCards()
        BrandCardConfig.SURFACE_MOVIES, BrandCardConfig.CONTENT_TYPE_VOD -> moviesBrandCards()
        BrandCardConfig.SURFACE_SERIES -> seriesBrandCards()
        else -> emptyList()
    }

    /**
     * Maps Cloudflare update rules into [AppUpdateConfig] when a valid newer version or
     * minimum-supported version gate applies and a safe HTTPS APK URL is configured.
     */
    fun toAppUpdateConfigOrNull(currentVersionCode: Int): AppUpdateConfig? {
        val safeApkUrl = update.apkUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) } ?: return null
        val isBelowMin = update.minVersionCode > currentVersionCode
        val hasNewer = update.latestVersionCode > currentVersionCode
        if (!hasNewer && !isBelowMin) return null

        val targetCode = maxOf(update.latestVersionCode, update.minVersionCode)
        return AppUpdateConfig(
            version_code = targetCode,
            latest_version_code = targetCode,
            version_name = "v$targetCode",
            latest_version_name = "v$targetCode",
            download_url = safeApkUrl,
            apk_url = safeApkUrl,
            force_update = update.forceUpdate || isBelowMin,
            release_notes = "",
            min_supported_version_code = update.minVersionCode
        )
    }

    companion object {
        const val DEFAULT_BRAND_ID = "meem_tv"
        const val DEFAULT_APP_NAME = "MeeM TV"
        const val DEFAULT_LIVE_STREAM_FORMAT = "hls"
        val DEFAULT_HOSTS = listOf(ControlPlaneConfig.DEFAULT_STREAM_BASE_URL)

        @Volatile
        var currentAppName: String = DEFAULT_APP_NAME

        fun defaultFor(brandId: String): BrandConfig = when (brandId.trim().lowercase()) {
            "arena_live" -> BrandConfig(
                brandId = "arena_live",
                appName = "Arena Live",
                theme = BrandThemeConfig.VELVET_ROSE,
                hosts = DEFAULT_HOSTS
            )
            else -> BrandConfig(
                brandId = brandId.trim().ifBlank { DEFAULT_BRAND_ID },
                appName = DEFAULT_APP_NAME,
                theme = BrandThemeConfig.MEEM_CLASSIC,
                hosts = DEFAULT_HOSTS
            )
        }

        /**
         * Combines the installed app's visual/identity config ([appConfig]) with a connected
         * partner IPTV host's catalog/package config ([partnerConfig]).
         *
         * - App Identity (name, logo, theme, UI, intro, hero, announcements, support, updates,
         *   maintenance, TMDB, ByeDPI, commentary studio) ALWAYS stays on [appConfig].
         * - Server/Catalog settings (hosts, proxyHosts, liveStreamFormat, kidsProfile package IDs,
         *   featuredEvent channel ID) come from [partnerConfig].
         * - Brand Cards keep [appConfig]'s artwork, titles, surfaces, and order, showing ONLY
         *   cards explicitly marked `cross_host_enabled` (on either brand) that match an enabled
         *   partner card with valid `category_ids` (or surviving matched sub-cards), with
         *   `category_ids` and `item_order` mapped from [partnerConfig].
         */
        fun mergeWithPartnerCatalog(
            appConfig: BrandConfig,
            partnerConfig: BrandConfig
        ): BrandConfig {
            val cleanAppId = appConfig.brandId.trim().lowercase()
            val cleanPartnerId = partnerConfig.brandId.trim().lowercase()
            if (cleanPartnerId.isBlank() || cleanPartnerId == cleanAppId) {
                return appConfig.copy(activeCatalogBrandId = appConfig.brandId)
            }

            val partnerIdToAppCardId = HashMap<Long, Long>()
            val mergedCards = mergeCrossHostBrandCards(
                appCards = appConfig.brandCards,
                partnerCards = partnerConfig.brandCards,
                partnerIdToAppCardId = partnerIdToAppCardId
            )

            val remappedKidsCardIds = partnerConfig.kidsProfile.normalizedBrandCardIds()
                .mapNotNull { partnerCardId -> partnerIdToAppCardId[partnerCardId] }
                .distinct()

            val mergedKidsProfile = partnerConfig.kidsProfile.sanitized().copy(
                brandCardIds = remappedKidsCardIds
            )

            return appConfig.copy(
                activeCatalogBrandId = partnerConfig.brandId,
                hosts = partnerConfig.resolvedHosts().ifEmpty { appConfig.hosts },
                proxyHosts = partnerConfig.resolvedProxyHosts(),
                liveStreamFormat = partnerConfig.resolvedLiveStreamFormat().wireValue,
                featuredEvent = partnerConfig.featuredEvent.sanitized(),
                kidsProfile = mergedKidsProfile,
                brandCards = mergedCards
            )
        }

        internal fun mergeCrossHostBrandCards(
            appCards: List<BrandCardConfig>,
            partnerCards: List<BrandCardConfig>,
            partnerIdToAppCardId: MutableMap<Long, Long> = HashMap()
        ): List<BrandCardConfig> {
            val enabledPartnerCards = partnerCards
                .filter { it.enabled && it.title.isNotBlank() }
                .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })

            if (enabledPartnerCards.isEmpty()) return emptyList()

            val partnerMainsByKey = LinkedHashMap<String, BrandCardConfig>()
            val partnerAllByKey = LinkedHashMap<String, BrandCardConfig>()
            val partnerSubsByParentId = LinkedHashMap<Long, MutableList<BrandCardConfig>>()

            for (pCard in enabledPartnerCards) {
                val key = pCard.resolvedCrossHostMatchKey()
                if (key.isNotBlank()) {
                    partnerAllByKey.putIfAbsent(key, pCard)
                    if (!pCard.isSubCard) {
                        partnerMainsByKey.putIfAbsent(key, pCard)
                    }
                }
                val pid = pCard.parentCardId
                if (pid != null && pid > 0L) {
                    partnerSubsByParentId.getOrPut(pid) { mutableListOf() }.add(pCard)
                }
            }

            val enabledAppMains = appCards
                .filter { it.enabled && !it.isSubCard && it.title.isNotBlank() }
                .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })

            val enabledAppSubsByParent = appCards
                .filter { it.enabled && it.isSubCard && it.title.isNotBlank() }
                .sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
                .groupBy { it.parentCardId ?: 0L }

            val merged = mutableListOf<BrandCardConfig>()

            for (appMain in enabledAppMains) {
                val mainKey = appMain.resolvedCrossHostMatchKey()
                val partnerMain = if (mainKey.isNotBlank()) {
                    partnerMainsByKey[mainKey] ?: partnerAllByKey[mainKey]
                } else {
                    null
                }
                val partnerSubsForMain = partnerMain?.let { partnerSubsByParentId[it.id] }.orEmpty()

                val survivingSubs = mutableListOf<BrandCardConfig>()
                for (appSub in enabledAppSubsByParent[appMain.id].orEmpty()) {
                    val subKey = appSub.resolvedCrossHostMatchKey()
                    if (subKey.isBlank()) continue
                    val partnerSub = partnerSubsForMain.firstOrNull {
                        it.resolvedCrossHostMatchKey() == subKey
                    } ?: partnerAllByKey[subKey]

                    if (partnerSub == null) continue
                    val isApproved = appSub.crossHostEnabled || appMain.crossHostEnabled || partnerSub.crossHostEnabled
                    if (!isApproved) continue
                    if (partnerSub.categoryIds.isEmpty()) continue

                    survivingSubs.add(
                        appSub.copy(
                            categoryIds = partnerSub.categoryIds,
                            itemOrder = partnerSub.itemOrder
                        )
                    )
                    if (partnerSub.id > 0L && appSub.id > 0L) {
                        partnerIdToAppCardId[partnerSub.id] = appSub.id
                    }
                }

                val mainApproved = partnerMain != null && (appMain.crossHostEnabled || partnerMain.crossHostEnabled)
                val mainHasPartnerCategories = mainApproved && partnerMain!!.categoryIds.isNotEmpty()

                if (mainHasPartnerCategories || survivingSubs.isNotEmpty()) {
                    merged.add(
                        appMain.copy(
                            categoryIds = if (mainHasPartnerCategories) partnerMain!!.categoryIds else emptyList(),
                            itemOrder = if (mainHasPartnerCategories) partnerMain!!.itemOrder else emptyList()
                        )
                    )
                    if (partnerMain != null && partnerMain.id > 0L && appMain.id > 0L) {
                        partnerIdToAppCardId[partnerMain.id] = appMain.id
                    }
                    merged.addAll(survivingSubs)
                }
            }

            return merged.sortedWith(compareBy<BrandCardConfig> { it.sortOrder }.thenBy { it.id })
        }
    }
}

@Serializable
data class BrandPartnerConfig(
    @SerialName("brand_id")
    val brandId: String = "",
    val hosts: List<String> = emptyList(),
    @SerialName("proxy_hosts")
    val proxyHosts: List<String> = emptyList()
) {
    fun resolvedHosts(): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in hosts) {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank() || trimmed.contains('@') || trimmed.any { it.isWhitespace() }) continue
            val normalized = if (
                trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
            if (!ControlPlaneConfig.isSafeHttpUrl(normalized)) continue
            if (seen.add(normalized.lowercase())) {
                result.add(normalized)
            }
        }
        return result
    }

    fun resolvedProxyHosts(): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (raw in proxyHosts) {
            val cleaned = raw.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore('/')
                .substringBefore(':')
                .trim()
                .lowercase()
            if (cleaned.isBlank() || cleaned.contains('@') || cleaned.any { it.isWhitespace() }) continue
            if (seen.add(cleaned)) result.add(cleaned)
        }
        return result
    }
}

@Serializable
data class BrandSupportConfig(
    val whatsapp: String = "",
    val telegram: String = "",
    val website: String = "",
    val message: String = ""
) {
    fun sanitized(): BrandSupportConfig = copy(
        whatsapp = whatsapp.trim().take(64),
        telegram = telegram.trim().take(256),
        website = website.trim().take(256),
        message = message.trim().take(300)
    )
}

@Serializable
data class BrandThemeConfig(
    @SerialName("primary_hex")
    val primaryHex: String = "#00D2C4",
    @SerialName("secondary_hex")
    val secondaryHex: String = "#00E5FF",
    @SerialName("background_hex")
    val backgroundHex: String = "#0B0E14",
    @SerialName("surface_hex")
    val surfaceHex: String = "#1A202C",
    @SerialName("default_preset")
    val defaultPreset: String = PRESET_MEEM_CLASSIC,
    @SerialName("custom_theme_name")
    val customThemeName: String = ""
) {
    fun primaryArgb(): Long = ControlPlaneConfig.parseHexColorArgbOrNull(primaryHex) ?: 0xFF00D2C4L
    fun secondaryArgb(): Long = ControlPlaneConfig.parseHexColorArgbOrNull(secondaryHex) ?: 0xFF00E5FFL
    fun backgroundArgb(): Long = ControlPlaneConfig.parseHexColorArgbOrNull(backgroundHex) ?: 0xFF0B0E14L
    fun surfaceArgb(): Long = ControlPlaneConfig.parseHexColorArgbOrNull(surfaceHex) ?: 0xFF1A202CL

    fun isCustomThemeConfigured(): Boolean {
        if (defaultPreset.equals(PRESET_CUSTOM, ignoreCase = true)) return true
        val builtIns = listOf(MEEM_CLASSIC, MIDNIGHT_NAVY, VELVET_ROSE)
        return builtIns.none { preset ->
            preset.backgroundHex.equals(backgroundHex, ignoreCase = true) &&
                preset.surfaceHex.equals(surfaceHex, ignoreCase = true) &&
                preset.primaryHex.equals(primaryHex, ignoreCase = true) &&
                preset.secondaryHex.equals(secondaryHex, ignoreCase = true)
        }
    }

    fun sanitized(fallback: BrandThemeConfig = MEEM_CLASSIC): BrandThemeConfig {
        val normalizedPreset = when (defaultPreset.trim().lowercase()) {
            PRESET_MEEM_CLASSIC -> PRESET_MEEM_CLASSIC
            PRESET_MIDNIGHT_NAVY -> PRESET_MIDNIGHT_NAVY
            PRESET_VELVET_ROSE -> PRESET_VELVET_ROSE
            PRESET_CUSTOM -> PRESET_CUSTOM
            else -> fallback.defaultPreset
        }
        return copy(
            primaryHex = primaryHex.takeIf { ControlPlaneConfig.parseHexColorArgbOrNull(it) != null } ?: fallback.primaryHex,
            secondaryHex = secondaryHex.takeIf { ControlPlaneConfig.parseHexColorArgbOrNull(it) != null } ?: fallback.secondaryHex,
            backgroundHex = backgroundHex.takeIf { ControlPlaneConfig.parseHexColorArgbOrNull(it) != null } ?: fallback.backgroundHex,
            surfaceHex = surfaceHex.takeIf { ControlPlaneConfig.parseHexColorArgbOrNull(it) != null } ?: fallback.surfaceHex,
            defaultPreset = normalizedPreset,
            customThemeName = customThemeName.trim().take(60)
        )
    }

    companion object {
        const val PRESET_MEEM_CLASSIC = "meem_classic"
        const val PRESET_MIDNIGHT_NAVY = "midnight_navy"
        const val PRESET_VELVET_ROSE = "velvet_rose"
        const val PRESET_CUSTOM = "custom"

        val MEEM_CLASSIC = BrandThemeConfig(
            primaryHex = "#00D2C4",
            secondaryHex = "#00E5FF",
            backgroundHex = "#0B0E14",
            surfaceHex = "#1A202C",
            defaultPreset = PRESET_MEEM_CLASSIC
        )

        val MIDNIGHT_NAVY = BrandThemeConfig(
            primaryHex = "#38BDF8",
            secondaryHex = "#F59E0B",
            backgroundHex = "#090E1A",
            surfaceHex = "#111A2E",
            defaultPreset = PRESET_MIDNIGHT_NAVY
        )

        val VELVET_ROSE = BrandThemeConfig(
            primaryHex = "#E879A9",
            secondaryHex = "#E6C29F",
            backgroundHex = "#140B14",
            surfaceHex = "#221322",
            defaultPreset = PRESET_VELVET_ROSE
        )
    }
}

/**
 * Opening splash intro configuration (Image or Video) fetched from the Cloudflare Control Panel.
 * Strictly capped at [MAX_DURATION_SEC] (5 seconds) so app startup stays snappy.
 */
@Serializable
data class BrandIntroConfig(
    val enabled: Boolean = false,
    @SerialName("media_type")
    val mediaType: String = MEDIA_TYPE_NONE,
    @SerialName("media_url")
    val mediaUrl: String = "",
    @SerialName("duration_sec")
    val durationSec: Int = DEFAULT_DURATION_SEC
) {
    fun resolvedMediaType(): String = when (mediaType.trim().lowercase()) {
        MEDIA_TYPE_IMAGE -> MEDIA_TYPE_IMAGE
        MEDIA_TYPE_VIDEO -> MEDIA_TYPE_VIDEO
        else -> MEDIA_TYPE_NONE
    }

    fun resolvedMediaUrl(): String? =
        mediaUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }

    fun resolvedDurationSec(): Int = durationSec.coerceIn(1, MAX_DURATION_SEC)

    fun resolvedDurationMs(): Long = resolvedDurationSec() * 1000L

    fun isPlayable(): Boolean =
        enabled && resolvedMediaType() != MEDIA_TYPE_NONE && resolvedMediaUrl() != null

    fun sanitized(): BrandIntroConfig = copy(
        mediaType = resolvedMediaType(),
        mediaUrl = mediaUrl.trim(),
        durationSec = resolvedDurationSec()
    )

    companion object {
        const val MEDIA_TYPE_NONE = "none"
        const val MEDIA_TYPE_IMAGE = "image"
        const val MEDIA_TYPE_VIDEO = "video"
        const val DEFAULT_DURATION_SEC = 3
        const val MAX_DURATION_SEC = 15
    }
}

/**
 * Custom Home Hero Banner (image + optional badge, title, and readable message)
 * managed per brand from the Cloudflare Control Panel.
 */
@Serializable
data class BrandHeroBannerConfig(
    val enabled: Boolean = false,
    @SerialName("image_url")
    val imageUrl: String = "",
    val badge: String = "",
    val title: String = "",
    val message: String = ""
) {
    fun resolvedImageUrl(): String? =
        imageUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }

    fun hasTextContent(): Boolean = title.isNotBlank() || message.isNotBlank()

    fun isActive(): Boolean =
        enabled && (resolvedImageUrl() != null || hasTextContent())

    fun sanitized(): BrandHeroBannerConfig {
        val cleanImage = imageUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }.orEmpty()
        val cleanBadge = badge.trim().take(MAX_BADGE_LENGTH)
        val cleanTitle = title.trim().take(MAX_TITLE_LENGTH)
        val cleanMessage = message.trim().take(MAX_MESSAGE_LENGTH)
        val cleanEnabled = enabled && (cleanImage.isNotEmpty() || cleanTitle.isNotEmpty() || cleanMessage.isNotEmpty())
        return copy(
            enabled = cleanEnabled,
            imageUrl = cleanImage,
            badge = cleanBadge,
            title = cleanTitle,
            message = cleanMessage
        )
    }

    companion object {
        const val MAX_BADGE_LENGTH = 40
        const val MAX_TITLE_LENGTH = 120
        const val MAX_MESSAGE_LENGTH = 400
    }
}

/**
 * Featured Match / Event Strip pinned at the top of Home, manageable from the Cloudflare Panel.
 * Launches the target live channel in 1 tap (hidden automatically in Kids Profiles).
 */
@Serializable
data class BrandFeaturedEventConfig(
    val enabled: Boolean = false,
    val badge: String = "",
    val title: String = "",
    val subtitle: String = "",
    @SerialName("channel_id")
    val channelId: String = "",
    @SerialName("channel_name")
    val channelName: String = "",
    @SerialName("image_url")
    val imageUrl: String = "",
    @SerialName("cta_label")
    val ctaLabel: String = ""
) {
    fun resolvedImageUrl(): String? =
        imageUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }

    fun resolvedChannelIdLong(): Long? =
        channelId.trim().toLongOrNull()?.takeIf { it > 0L }

    fun resolvedBadge(fallback: String = "LIVE NOW"): String =
        badge.trim().ifBlank { fallback }

    fun resolvedCtaLabel(fallback: String = "Watch Live"): String =
        ctaLabel.trim().ifBlank { fallback }

    fun isActive(): Boolean =
        enabled && title.isNotBlank() && (resolvedChannelIdLong() != null || channelName.isNotBlank())

    fun sanitized(): BrandFeaturedEventConfig {
        val cleanBadge = badge.trim().take(40)
        val cleanTitle = title.trim().take(120)
        val cleanSubtitle = subtitle.trim().take(160)
        val cleanChannelId = channelId.trim().take(40)
        val cleanChannelName = channelName.trim().take(100)
        val cleanImage = imageUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }.orEmpty()
        val cleanCta = ctaLabel.trim().take(40)
        val cleanEnabled = enabled && cleanTitle.isNotEmpty() && (cleanChannelId.isNotEmpty() || cleanChannelName.isNotEmpty())
        return copy(
            enabled = cleanEnabled,
            badge = cleanBadge,
            title = cleanTitle,
            subtitle = cleanSubtitle,
            channelId = cleanChannelId,
            channelName = cleanChannelName,
            imageUrl = cleanImage,
            ctaLabel = cleanCta
        )
    }
}

/**
 * Cloudflare-managed Kids Profile catalog allowlist per brand.
 * Controls which Live TV categories, Movie categories, Series categories, and Brand Cards
 * are visible whenever a Kids Profile is active.
 */
@Serializable
data class BrandKidsProfileConfig(
    val enabled: Boolean = true,
    @SerialName("home_live_category_id")
    val homeLiveCategoryId: String = "",
    @SerialName("live_category_ids")
    val liveCategoryIds: List<String> = emptyList(),
    @SerialName("vod_category_ids")
    val vodCategoryIds: List<String> = emptyList(),
    @SerialName("series_category_ids")
    val seriesCategoryIds: List<String> = emptyList(),
    @SerialName("brand_card_ids")
    val brandCardIds: List<Long> = emptyList()
) {
    fun normalizedHomeLiveCategoryId(): String = homeLiveCategoryId.trim()

    fun normalizedLiveCategoryIds(): Set<String> =
        liveCategoryIds.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun normalizedVodCategoryIds(): Set<String> =
        vodCategoryIds.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun normalizedSeriesCategoryIds(): Set<String> =
        seriesCategoryIds.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun normalizedBrandCardIds(): Set<Long> =
        brandCardIds.asSequence().filter { it > 0L }.toSet()

    fun hasAnyExplicitRules(): Boolean =
        normalizedHomeLiveCategoryId().isNotEmpty() ||
            normalizedLiveCategoryIds().isNotEmpty() ||
            normalizedVodCategoryIds().isNotEmpty() ||
            normalizedSeriesCategoryIds().isNotEmpty() ||
            normalizedBrandCardIds().isNotEmpty()

    fun sanitized(): BrandKidsProfileConfig = copy(
        homeLiveCategoryId = normalizedHomeLiveCategoryId(),
        liveCategoryIds = normalizedLiveCategoryIds().toList(),
        vodCategoryIds = normalizedVodCategoryIds().toList(),
        seriesCategoryIds = normalizedSeriesCategoryIds().toList(),
        brandCardIds = normalizedBrandCardIds().toList()
    )
}

/**
 * Arabic Commentary Studio configuration managed per brand from the Cloudflare Control Panel.
 */
@Serializable
data class BrandCommentaryStudioConfig(
    val enabled: Boolean = true,
    val title: String = "",
    @SerialName("button_label")
    val buttonLabel: String = "",
    @SerialName("welcome_description")
    val welcomeDescription: String = "",
    @SerialName("show_welcome_dialog")
    val showWelcomeDialog: Boolean = true,
    @SerialName("auto_sync_enabled")
    val autoSyncEnabled: Boolean = true,
    @SerialName("periodic_resync_minutes")
    val periodicResyncMinutes: Int = DEFAULT_PERIODIC_RESYNC_MINUTES,
    @SerialName("drift_threshold_ms")
    val driftThresholdMs: Int = DEFAULT_DRIFT_THRESHOLD_MS,
    @SerialName("default_delay_step_ms")
    val defaultDelayStepMs: Int = DEFAULT_DELAY_STEP_MS,
    @SerialName("auto_prompt_foreign_channels")
    val autoPromptForeignChannels: Boolean = false,
    val channels: List<BrandCommentaryChannelConfig> = emptyList()
) {
    fun enabledChannels(): List<BrandCommentaryChannelConfig> =
        if (!enabled) {
            emptyList()
        } else {
            channels
                .asSequence()
                .filter { it.enabled && it.name.isNotBlank() && it.resolvedStreamUrl() != null }
                .sortedWith(compareBy<BrandCommentaryChannelConfig> { it.sortOrder }.thenBy { it.id })
                .toList()
        }

    fun isAvailableInApp(): Boolean = enabled && enabledChannels().isNotEmpty()

    fun resolvedTitle(fallback: String): String =
        title.trim().ifBlank { fallback }

    fun resolvedButtonLabel(fallback: String): String =
        buttonLabel.trim().ifBlank {
            title.trim().take(MAX_BUTTON_LABEL_LENGTH).ifBlank { fallback }
        }

    fun resolvedWelcomeDescription(fallback: String): String =
        welcomeDescription.trim().ifBlank { fallback }

    fun sanitized(): BrandCommentaryStudioConfig = copy(
        title = title.trim().take(MAX_TITLE_LENGTH),
        buttonLabel = buttonLabel.trim().take(MAX_BUTTON_LABEL_LENGTH),
        welcomeDescription = welcomeDescription.trim().take(MAX_WELCOME_DESC_LENGTH),
        periodicResyncMinutes = periodicResyncMinutes.coerceIn(0, MAX_PERIODIC_RESYNC_MINUTES),
        driftThresholdMs = driftThresholdMs.coerceIn(MIN_DRIFT_THRESHOLD_MS, MAX_DRIFT_THRESHOLD_MS),
        defaultDelayStepMs = defaultDelayStepMs.coerceIn(MIN_DELAY_STEP_MS, MAX_DELAY_STEP_MS),
        channels = channels
            .asSequence()
            .map { it.sanitized() }
            .filter { it.name.isNotBlank() && it.resolvedStreamUrl() != null }
            .sortedWith(compareBy<BrandCommentaryChannelConfig> { it.sortOrder }.thenBy { it.id })
            .toList()
    )

    companion object {
        const val MAX_TITLE_LENGTH = 80
        const val MAX_BUTTON_LABEL_LENGTH = 24
        const val MAX_WELCOME_DESC_LENGTH = 300
        const val DEFAULT_PERIODIC_RESYNC_MINUTES = 5
        const val MAX_PERIODIC_RESYNC_MINUTES = 30
        const val DEFAULT_DRIFT_THRESHOLD_MS = 400
        const val MIN_DRIFT_THRESHOLD_MS = 150
        const val MAX_DRIFT_THRESHOLD_MS = 2000
        const val DEFAULT_DELAY_STEP_MS = 500
        const val MIN_DELAY_STEP_MS = 100
        const val MAX_DELAY_STEP_MS = 2000
    }
}

@Serializable
data class BrandCommentaryChannelConfig(
    val id: Int = 0,
    val name: String = "",
    @SerialName("short_label")
    val shortLabel: String = "",
    @SerialName("stream_url")
    val streamUrl: String = "",
    @SerialName("sort_order")
    val sortOrder: Int = 0,
    val enabled: Boolean = true
) {
    fun resolvedStreamUrl(): String? =
        streamUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpUrl(it) }

    fun sanitized(): BrandCommentaryChannelConfig = copy(
        name = name.trim().take(80),
        shortLabel = shortLabel.trim().take(20),
        streamUrl = resolvedStreamUrl().orEmpty(),
        sortOrder = sortOrder.coerceAtLeast(0)
    )
}

enum class BrandButtonShape(val wireValue: String) {
    PILL("pill"),
    ROUNDED("rounded"),
    SHARP("sharp");

    companion object {
        fun fromWire(raw: String?): BrandButtonShape = when (raw?.trim()?.lowercase()) {
            "rounded" -> ROUNDED
            "sharp" -> SHARP
            else -> PILL
        }
    }
}

enum class HeroImageFit(val wireValue: String) {
    FIT_16_9("fit_16_9"),
    FULL_BLEED("full_bleed");

    companion object {
        fun fromWire(raw: String?): HeroImageFit = when (raw?.trim()?.lowercase()) {
            "full_bleed" -> FULL_BLEED
            else -> FIT_16_9
        }
    }
}

@Serializable
data class BrandUiConfig(
    @SerialName("button_shape")
    val buttonShape: String = BrandButtonShape.PILL.wireValue,
    @SerialName("card_radius_dp")
    val cardRadiusDp: Int = DEFAULT_CARD_RADIUS_DP,
    @SerialName("hero_logo_enabled")
    val heroLogoEnabled: Boolean = true,
    @SerialName("hero_image_fit")
    val heroImageFit: String = HeroImageFit.FIT_16_9.wireValue,
    @SerialName("hero_image_top_crop_pct")
    val heroImageTopCropPct: Int = DEFAULT_HERO_IMAGE_TOP_CROP_PCT,
    @SerialName("hero_image_zoom_pct")
    val heroImageZoomPct: Int = DEFAULT_HERO_IMAGE_ZOOM_PCT,
    @SerialName("navbar_show_labels")
    val navbarShowLabels: Boolean = true,
    @SerialName("allow_user_theme_switch")
    val allowUserThemeSwitch: Boolean = true,
    @SerialName("home_row_order")
    val homeRowOrder: List<String> = DEFAULT_HOME_ROW_ORDER
) {
    fun resolvedButtonShape(): BrandButtonShape = BrandButtonShape.fromWire(buttonShape)

    fun resolvedCardRadiusDp(): Int = cardRadiusDp.coerceIn(0, 32)

    fun resolvedHeroImageFit(): HeroImageFit = HeroImageFit.fromWire(heroImageFit)

    fun resolvedHeroImageTopCropPct(): Int = heroImageTopCropPct.coerceIn(0, 55)

    fun resolvedHeroImageZoomPct(): Int = heroImageZoomPct.coerceIn(100, 160)

    fun sanitized(): BrandUiConfig {
        val cleanedOrder = homeRowOrder
            .asSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && it.matches(ROW_KEY_REGEX) }
            .distinct()
            .toList()
            .ifEmpty { DEFAULT_HOME_ROW_ORDER }
        return copy(
            buttonShape = resolvedButtonShape().wireValue,
            cardRadiusDp = resolvedCardRadiusDp(),
            heroImageFit = resolvedHeroImageFit().wireValue,
            heroImageTopCropPct = resolvedHeroImageTopCropPct(),
            heroImageZoomPct = resolvedHeroImageZoomPct(),
            homeRowOrder = cleanedOrder
        )
    }

    companion object {
        const val DEFAULT_CARD_RADIUS_DP = 12
        const val DEFAULT_HERO_IMAGE_TOP_CROP_PCT = 30
        const val DEFAULT_HERO_IMAGE_ZOOM_PCT = 100
        private val ROW_KEY_REGEX = Regex("^[a-z0-9_]{2,40}$")

        const val ROW_BRAND_CARDS = "brand_cards"
        const val ROW_TOP_MATCHES = "top_matches"
        const val ROW_TRENDING_NOW = "trending_now"
        const val ROW_CONTINUE_WATCHING = "continue_watching"
        const val ROW_TRENDING_TURKISH = "trending_turkish"
        const val ROW_ARABIC_DRAMA = "arabic_drama"
        const val ROW_BECAUSE_YOU_WATCHED = "because_you_watched"
        const val ROW_MOVIES = "movies"

        val DEFAULT_HOME_ROW_ORDER = listOf(
            ROW_BRAND_CARDS,
            ROW_TOP_MATCHES,
            ROW_TRENDING_NOW,
            ROW_CONTINUE_WATCHING,
            ROW_TRENDING_TURKISH,
            ROW_ARABIC_DRAMA,
            ROW_BECAUSE_YOU_WATCHED,
            ROW_MOVIES
        )
    }
}

@Serializable
data class BrandUpdateConfig(
    @SerialName("latest_version_code")
    val latestVersionCode: Int = 1,
    @SerialName("min_version_code")
    val minVersionCode: Int = 1,
    @SerialName("apk_url")
    val apkUrl: String = "",
    @SerialName("force_update")
    val forceUpdate: Boolean = false
)

@Serializable
data class BrandMaintenanceConfig(
    val enabled: Boolean = false,
    val message: String = ""
)

@Serializable
data class BrandCardConfig(
    val id: Long = 0L,
    @SerialName("brand_id")
    val brandId: String = BrandConfig.DEFAULT_BRAND_ID,
    @SerialName("parent_card_id")
    val parentCardId: Long? = null,
    val title: String = "",
    @SerialName("image_url")
    val imageUrl: String = "",
    @SerialName("content_type")
    val contentType: String = CONTENT_TYPE_LIVE,
    @SerialName("surface_scope")
    val surfaceScope: String = "",
    @SerialName("show_on_home")
    val showOnHome: Boolean = false,
    @SerialName("category_ids")
    val categoryIds: List<String> = emptyList(),
    @SerialName("item_order")
    val itemOrder: List<String> = emptyList(),
    @SerialName("sort_order")
    val sortOrder: Int = 0,
    val enabled: Boolean = true,
    @SerialName("cross_host_enabled")
    val crossHostEnabled: Boolean = false,
    @SerialName("cross_host_key")
    val crossHostKey: String = ""
) {
    val isSubCard: Boolean
        get() = parentCardId != null && parentCardId > 0L

    fun resolvedCrossHostMatchKey(): String {
        val explicitKey = crossHostKey.trim().lowercase()
        val normalizedBase = if (explicitKey.isNotEmpty()) {
            explicitKey
        } else {
            title.trim().replace(Regex("\\s+"), " ").lowercase()
        }
        if (normalizedBase.isBlank()) return ""
        val type = contentType.trim().lowercase().ifBlank { CONTENT_TYPE_LIVE }
        return "$normalizedBase|$type"
    }

    fun resolvedImageUrl(): String? =
        imageUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }

    fun normalizedItemOrder(): List<String> =
        itemOrder.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()

    fun <T> sortItemsByAdminOrder(items: List<T>, idSelector: (T) -> String): List<T> =
        applyBrandCardItemOrder(items, itemOrder, idSelector)

    fun resolvedSurfaceScope(): String = when (surfaceScope.trim().lowercase()) {
        SURFACE_HOME -> SURFACE_HOME
        SURFACE_LIVE -> SURFACE_LIVE
        SURFACE_MOVIES, CONTENT_TYPE_VOD -> SURFACE_MOVIES
        SURFACE_SERIES -> SURFACE_SERIES
        else -> when (contentType.trim().lowercase()) {
            CONTENT_TYPE_VOD -> SURFACE_MOVIES
            CONTENT_TYPE_SERIES -> SURFACE_SERIES
            else -> SURFACE_LIVE
        }
    }

    fun isPinnedToHome(): Boolean =
        enabled && !isSubCard && (showOnHome || resolvedSurfaceScope() == SURFACE_HOME)

    companion object {
        const val CONTENT_TYPE_LIVE = "live"
        const val CONTENT_TYPE_VOD = "vod"
        const val CONTENT_TYPE_SERIES = "series"

        const val SURFACE_HOME = "home"
        const val SURFACE_LIVE = "live"
        const val SURFACE_MOVIES = "movies"
        const val SURFACE_SERIES = "series"

        /**
         * Stably sorts [items] so IDs present in [orderedIds] appear first in exact admin order,
         * followed by any remaining unranked items in their original relative order.
         */
        fun <T> applyBrandCardItemOrder(
            items: List<T>,
            orderedIds: List<String>,
            idSelector: (T) -> String
        ): List<T> {
            if (items.size <= 1 || orderedIds.isEmpty()) return items
            val rankById = HashMap<String, Int>(orderedIds.size)
            var rank = 0
            for (raw in orderedIds) {
                val clean = raw.trim()
                if (clean.isNotEmpty() && !rankById.containsKey(clean)) {
                    rankById[clean] = rank++
                }
            }
            if (rankById.isEmpty()) return items
            return items
                .withIndex()
                .sortedWith(
                    compareBy<IndexedValue<T>> { rankById[idSelector(it.value).trim()] ?: Int.MAX_VALUE }
                        .thenBy { it.index }
                )
                .map { it.value }
        }
    }
}

@Serializable
data class BrandProfileAvatar(
    val id: Long = 0L,
    @SerialName("brand_id")
    val brandId: String = BrandConfig.DEFAULT_BRAND_ID,
    @SerialName("avatar_key")
    val avatarKey: String = "",
    val label: String = "",
    @SerialName("image_url")
    val imageUrl: String = "",
    @SerialName("is_kids")
    val isKids: Boolean = false,
    @SerialName("is_default_main")
    val isDefaultMain: Boolean = false,
    @SerialName("is_default_kids")
    val isDefaultKids: Boolean = false,
    @SerialName("sort_order")
    val sortOrder: Int = 0,
    val enabled: Boolean = true
) {
    fun normalizedKey(): String = avatarKey.trim().lowercase()

    fun resolvedImageUrl(): String? =
        imageUrl.trim().takeIf { ControlPlaneConfig.isSafeHttpsUrl(it) }
}
