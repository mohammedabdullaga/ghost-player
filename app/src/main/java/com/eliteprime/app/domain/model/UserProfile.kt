package com.eliteprime.app.domain.model

import com.eliteprime.app.data.local.entity.PlaybackHistory
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * Serializable per-profile playback history entry so every profile maintains its own
 * Continue Watching shelf and resume positions without requiring ObjectBox schema migrations.
 */
@Serializable
data class ProfileHistoryRecord(
    @SerialName("stream_id")
    val streamId: Long = 0L,
    val type: String = "movie",
    @SerialName("provider_id")
    val providerId: Long = 0L,
    val name: String = "",
    @SerialName("poster_url")
    val posterUrl: String? = null,
    @SerialName("backdrop_url")
    val backdropUrl: String? = null,
    @SerialName("last_position_ms")
    val lastPositionMs: Long = 0L,
    @SerialName("duration_ms")
    val durationMs: Long = 0L,
    @SerialName("last_played_at")
    val lastPlayedAt: Long = 0L,
    @SerialName("series_id")
    val seriesId: Long? = null,
    @SerialName("season_number")
    val seasonNumber: Int? = null,
    @SerialName("episode_number")
    val episodeNumber: Int? = null
) {
    fun toPlaybackHistory(): PlaybackHistory {
        // Derive a stable, non-zero synthetic ID so Compose LazyRow/LazyColumn keys or
        // diff checks that inspect PlaybackHistory.id never collide at 0L for non-main profiles.
        var hash = 1125899906842597L
        hash = 31L * hash + providerId
        hash = 31L * hash + type.hashCode().toLong()
        hash = 31L * hash + streamId
        hash = 31L * hash + (seriesId ?: 0L)
        val syntheticId = (hash and Long.MAX_VALUE).let { if (it == 0L) 1L else it }
        return PlaybackHistory(
            id = syntheticId,
            streamId = streamId,
            type = type,
            providerId = providerId,
            name = name,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            lastPositionMs = lastPositionMs,
            durationMs = durationMs,
            lastPlayedAt = lastPlayedAt,
            seriesId = seriesId,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber
        )
    }

    companion object {
        fun fromPlaybackHistory(h: PlaybackHistory): ProfileHistoryRecord = ProfileHistoryRecord(
            streamId = h.streamId,
            type = h.type,
            providerId = h.providerId,
            name = h.name,
            posterUrl = h.posterUrl,
            backdropUrl = h.backdropUrl,
            lastPositionMs = h.lastPositionMs,
            durationMs = h.durationMs,
            lastPlayedAt = h.lastPlayedAt,
            seriesId = h.seriesId,
            seasonNumber = h.seasonNumber,
            episodeNumber = h.episodeNumber
        )
    }
}

/**
 * Netflix-style local household profile with isolated Watchlist, Watch History,
 * Theme preference, optional 4-digit PIN lock, and Kids Mode flag.
 */
@Serializable
data class UserProfile(
    val id: String = DEFAULT_MAIN_ID,
    val name: String = "Main",
    @SerialName("avatar_key")
    val avatarKey: String = ProfileAvatarPresets.AVATAR_MAIN_DEFAULT,
    @SerialName("avatar_color_hex")
    val avatarColorHex: String = "#3B82F6",
    @SerialName("is_kids")
    val isKids: Boolean = false,
    @SerialName("pin_hash")
    val pinHash: String = "",
    @SerialName("theme_preset")
    val themePreset: String? = null,
    @SerialName("favorite_live_ids")
    val favoriteLiveIds: List<Long> = emptyList(),
    @SerialName("favorite_movie_ids")
    val favoriteMovieIds: List<Long> = emptyList(),
    @SerialName("favorite_series_ids")
    val favoriteSeriesIds: List<Long> = emptyList(),
    @SerialName("history_records")
    val historyRecords: List<ProfileHistoryRecord> = emptyList(),
    @SerialName("created_at_ms")
    val createdAtMs: Long = 0L
) {
    fun isDefaultMain(): Boolean = id == DEFAULT_MAIN_ID

    fun hasPin(): Boolean = pinHash.isNotBlank()

    fun verifyPin(rawPin: String): Boolean {
        if (!hasPin()) return true
        val cleaned = rawPin.trim()
        if (cleaned.length != 4 || cleaned.any { !it.isDigit() }) return false
        return hashPin(cleaned) == pinHash
    }

    fun normalizedThemePreset(): String? = themePreset
        ?.trim()
        ?.lowercase()
        ?.takeIf {
            it == BrandThemeConfig.PRESET_MEEM_CLASSIC ||
                it == BrandThemeConfig.PRESET_MIDNIGHT_NAVY ||
                it == BrandThemeConfig.PRESET_VELVET_ROSE ||
                it == BrandThemeConfig.PRESET_CUSTOM
        }

    fun sanitized(): UserProfile {
        val safeName = name.trim().take(MAX_NAME_LENGTH).ifBlank { if (isKids) "Kids" else "Profile" }
        val normalizedKey = avatarKey.trim().lowercase()
        val safeAvatar = normalizedKey.takeIf {
            it in ProfileAvatarPresets.ALL_KEYS || AVATAR_KEY_REGEX.matches(it)
        } ?: if (isKids) ProfileAvatarPresets.AVATAR_KIDS_DEFAULT else ProfileAvatarPresets.AVATAR_MAIN_DEFAULT
        val safeColor = avatarColorHex.trim().uppercase().takeIf { HEX_REGEX.matches(it) }
            ?: if (isKids) "#F59E0B" else "#3B82F6"
        return copy(
            id = id.trim().ifBlank { DEFAULT_MAIN_ID },
            name = safeName,
            avatarKey = safeAvatar,
            avatarColorHex = safeColor,
            themePreset = normalizedThemePreset(),
            favoriteLiveIds = favoriteLiveIds.distinct(),
            favoriteMovieIds = favoriteMovieIds.distinct(),
            favoriteSeriesIds = favoriteSeriesIds.distinct(),
            historyRecords = historyRecords
                .sortedByDescending { it.lastPlayedAt }
                .take(MAX_HISTORY_RECORDS)
        )
    }

    companion object {
        const val DEFAULT_MAIN_ID = "profile_main"
        const val DEFAULT_KIDS_ID = "profile_kids"
        const val MAX_PROFILES = 6
        const val MAX_NAME_LENGTH = 24
        const val MAX_HISTORY_RECORDS = 60
        private val HEX_REGEX = Regex("^#[0-9A-F]{6}$")
        private val AVATAR_KEY_REGEX = Regex("^[a-z0-9][a-z0-9_-]{0,39}$")

        fun hashPin(rawPin: String): String {
            val cleaned = rawPin.trim()
            if (cleaned.length != 4 || cleaned.any { !it.isDigit() }) return ""
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("meem_profile_pin_v1:$cleaned".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun defaultMain(
            themePreset: String? = null,
            favoriteLiveIds: List<Long> = emptyList(),
            favoriteMovieIds: List<Long> = emptyList(),
            favoriteSeriesIds: List<Long> = emptyList()
        ): UserProfile = UserProfile(
            id = DEFAULT_MAIN_ID,
            name = "Main",
            avatarKey = ProfileAvatarPresets.AVATAR_MAIN_DEFAULT,
            avatarColorHex = "#3B82F6",
            isKids = false,
            pinHash = "",
            themePreset = themePreset,
            favoriteLiveIds = favoriteLiveIds.distinct(),
            favoriteMovieIds = favoriteMovieIds.distinct(),
            favoriteSeriesIds = favoriteSeriesIds.distinct(),
            createdAtMs = System.currentTimeMillis()
        )

        fun defaultKids(): UserProfile = UserProfile(
            id = DEFAULT_KIDS_ID,
            name = "Kids",
            avatarKey = ProfileAvatarPresets.AVATAR_KIDS_DEFAULT,
            avatarColorHex = "#F59E0B",
            isKids = true,
            pinHash = "",
            themePreset = null,
            createdAtMs = System.currentTimeMillis()
        )
    }
}

object ProfileAvatarPresets {
    const val AVATAR_MAIN_DEFAULT = "man_main"
    const val AVATAR_KIDS_DEFAULT = "kid_main"
    const val AVATAR_CINEMA = "cinema"
    const val AVATAR_KIDS = "kids"
    const val AVATAR_CROWN = "crown"
    const val AVATAR_SPORTS = "sports"
    const val AVATAR_ROCKET = "rocket"
    const val AVATAR_GAMEPAD = "gamepad"
    const val AVATAR_MUSIC = "music"
    const val AVATAR_SPARKLE = "sparkle"

    val ALL_KEYS = listOf(
        AVATAR_CINEMA,
        AVATAR_KIDS,
        AVATAR_CROWN,
        AVATAR_SPORTS,
        AVATAR_ROCKET,
        AVATAR_GAMEPAD,
        AVATAR_MUSIC,
        AVATAR_SPARKLE
    )

    val ACCENT_COLORS = listOf(
        "#3B82F6", // Electric Blue
        "#F59E0B", // Kids Amber
        "#EC4899", // Rose Pink
        "#10B981", // Emerald
        "#8B5CF6", // Royal Violet
        "#EF4444", // Cinema Red
        "#06B6D4", // Cyan
        "#F97316"  // Arena Orange
    )
}

/**
 * Pure filtering rules for Kids Profiles, driven by Cloudflare's [BrandKidsProfileConfig].
 *
 * - If the panel admin has assigned explicit category IDs for a content type (Live / VOD / Series),
 *   strictly those categories are allowed.
 * - If the panel admin has NOT yet assigned IDs for that content type, a safe kids-friendly keyword
 *   filter is used (and adult/18+/horror labels are always blocked) so Kids Profiles remain safe
 *   out of the box.
 */
object KidsCatalogFilter {

    private val BLOCKED_KEYWORDS = listOf(
        "18+", "+18", "xxx", "adult", "porn", "erotic", "nsfw", "sex",
        "horror", "رعب", "للكبار", "كبار فقط"
    )

    private val SAFE_KIDS_KEYWORDS = listOf(
        "kid", "kids", "child", "children", "cartoon", "cartoons",
        "anim", "animation", "anime", "family", "junior", "baby", "toddler",
        "disney", "pixar", "nick", "nickelodeon", "cn ", "cartoon network",
        "boomerang", "spacetoon", "mbc3", "mbc 3", "baraem", "jeem",
        "majid", "toy", "toons", "toon", "cbbc", "cbeebies",
        "أطفال", "اطفال", "الأطفال", "الاطفال", "طفل",
        "كرتون", "كارتون", "انمي", "أنمي", "انيميشن", "أنيميشن",
        "رسوم", "عائلي", "عائلية", "سبيستون", "ديزني", "براعم", "جيم", "ماجد"
    )

    fun isBlockedForKids(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        val lower = text.lowercase()
        return BLOCKED_KEYWORDS.any { lower.contains(it) }
    }

    fun matchesKidsKeyword(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        if (isBlockedForKids(text)) return false
        val lower = text.lowercase()
        return SAFE_KIDS_KEYWORDS.any { lower.contains(it) }
    }

    fun isAllowedLiveCategory(
        categoryId: String?,
        categoryName: String?,
        kidsConfig: BrandKidsProfileConfig
    ): Boolean {
        if (isBlockedForKids(categoryName)) return false
        val allowedIds = kidsConfig.normalizedLiveCategoryIds()
        if (allowedIds.isNotEmpty()) {
            val cleanId = categoryId?.trim().orEmpty()
            return cleanId.isNotEmpty() && cleanId in allowedIds
        }
        return matchesKidsKeyword(categoryName)
    }

    fun isAllowedVodCategory(
        categoryId: String?,
        categoryName: String?,
        kidsConfig: BrandKidsProfileConfig
    ): Boolean {
        if (isBlockedForKids(categoryName)) return false
        val allowedIds = kidsConfig.normalizedVodCategoryIds()
        if (allowedIds.isNotEmpty()) {
            val cleanId = categoryId?.trim().orEmpty()
            return cleanId.isNotEmpty() && cleanId in allowedIds
        }
        return matchesKidsKeyword(categoryName)
    }

    fun isAllowedSeriesCategory(
        categoryId: String?,
        categoryName: String?,
        kidsConfig: BrandKidsProfileConfig
    ): Boolean {
        if (isBlockedForKids(categoryName)) return false
        val allowedIds = kidsConfig.normalizedSeriesCategoryIds()
        if (allowedIds.isNotEmpty()) {
            val cleanId = categoryId?.trim().orEmpty()
            return cleanId.isNotEmpty() && cleanId in allowedIds
        }
        return matchesKidsKeyword(categoryName)
    }

    fun isAllowedBrandCard(
        card: BrandCardConfig,
        kidsConfig: BrandKidsProfileConfig
    ): Boolean {
        if (isBlockedForKids(card.title)) return false
        val allowedCardIds = kidsConfig.normalizedBrandCardIds()
        // Strict opt-in for Kids Profiles: only show Brand Cards explicitly approved by the admin
        // in Cloudflare Panel -> Kids Profile. Never leak generic adult/mainstream brand shelves
        // (Netflix, Apple TV+, etc.) when no Kids Brand Cards are explicitly assigned.
        if (allowedCardIds.isEmpty()) return false
        if (card.id in allowedCardIds) return true
        val parentId = card.parentCardId
        if (parentId != null && parentId in allowedCardIds) return true
        return false
    }

    fun filterBrandCards(
        cards: List<BrandCardConfig>,
        kidsConfig: BrandKidsProfileConfig
    ): List<BrandCardConfig> = cards.filter { isAllowedBrandCard(it, kidsConfig) }
}
