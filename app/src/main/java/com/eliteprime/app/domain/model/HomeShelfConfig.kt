package com.eliteprime.app.domain.model

/**
 * Identifiers for configurable shelves on the Home screen.
 * Declaration order defines the default Home layout order:
 * Hero Stage -> Explore by Brand -> Top Matches -> Trending Now -> Continue Watching -> Recently Added,
 * followed by opt-in extra shelves that users can enable and reorder to any position.
 */
enum class HomeShelfId(
    val key: String,
    val defaultEnabled: Boolean
) {
    HERO_STAGE("hero_stage", defaultEnabled = true),
    EXPLORE_BY_BRAND("explore_by_brand", defaultEnabled = true),
    TOP_MATCHES("top_matches", defaultEnabled = true),
    TRENDING_NOW("trending_now", defaultEnabled = true),
    CONTINUE_WATCHING("continue_watching", defaultEnabled = true),
    RECENTLY_ADDED("recently_added", defaultEnabled = true),

    // Optional shelves users can add to Home and reorder freely
    FAVORITE_CHANNELS("favorite_channels", defaultEnabled = false),
    FAVORITE_VOD("favorite_vod", defaultEnabled = false),
    TOP_RATED_MOVIES("top_rated_movies", defaultEnabled = false),
    TOP_RATED_SERIES("top_rated_series", defaultEnabled = false),
    RECENTLY_ADDED_MOVIES("recently_added_movies", defaultEnabled = false),
    RECENTLY_ADDED_SERIES("recently_added_series", defaultEnabled = false);

    companion object {
        fun fromKey(key: String): HomeShelfId? = entries.firstOrNull { it.key == key }
    }
}

data class HomeShelfItemConfig(
    val id: HomeShelfId,
    val enabled: Boolean
)

/**
 * Pure-Kotlin serializer and list mutator for Home screen shelf customization.
 * Forward-compatible: unknown keys are ignored and newly introduced shelves are appended
 * with their default enabled state.
 */
object HomeShelfConfigManager {

    fun defaultShelves(): List<HomeShelfItemConfig> =
        HomeShelfId.entries.map { HomeShelfItemConfig(id = it, enabled = it.defaultEnabled) }

    fun serialize(shelves: List<HomeShelfItemConfig>): String =
        shelves.joinToString(separator = ",") { item ->
            "${item.id.key}:${if (item.enabled) "1" else "0"}"
        }

    fun deserialize(raw: String?): List<HomeShelfItemConfig> {
        if (raw.isNullOrBlank()) return defaultShelves()

        val parsed = LinkedHashMap<HomeShelfId, Boolean>()
        raw.split(",").forEach { token ->
            val trimmed = token.trim()
            if (trimmed.isEmpty()) return@forEach
            val parts = trimmed.split(":")
            val id = HomeShelfId.fromKey(parts[0].trim()) ?: return@forEach
            if (!parsed.containsKey(id)) {
                val enabled = when (parts.getOrNull(1)?.trim()) {
                    "1", "true" -> true
                    "0", "false" -> false
                    else -> id.defaultEnabled
                }
                parsed[id] = enabled
            }
        }

        if (parsed.isEmpty()) return defaultShelves()

        // Append any new shelves added in later app updates that were not yet persisted
        HomeShelfId.entries.forEach { id ->
            if (!parsed.containsKey(id)) {
                parsed[id] = id.defaultEnabled
            }
        }

        val result = parsed.entries.map { (id, enabled) -> HomeShelfItemConfig(id, enabled) }
        // Safeguard: guarantee at least one shelf remains enabled so Home is never blank
        return if (result.any { it.enabled }) result else defaultShelves()
    }

    /**
     * Toggles [id] ON/OFF while preventing the user from disabling the last remaining enabled shelf.
     */
    fun toggle(shelves: List<HomeShelfItemConfig>, id: HomeShelfId): List<HomeShelfItemConfig> {
        val target = shelves.firstOrNull { it.id == id } ?: return shelves
        if (target.enabled && shelves.count { it.enabled } <= 1) {
            return shelves
        }
        return shelves.map { item ->
            if (item.id == id) item.copy(enabled = !item.enabled) else item
        }
    }

    fun moveUp(shelves: List<HomeShelfItemConfig>, id: HomeShelfId): List<HomeShelfItemConfig> {
        val index = shelves.indexOfFirst { it.id == id }
        if (index <= 0) return shelves
        val mutable = shelves.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(index - 1, moved)
        return mutable
    }

    fun moveDown(shelves: List<HomeShelfItemConfig>, id: HomeShelfId): List<HomeShelfItemConfig> {
        val index = shelves.indexOfFirst { it.id == id }
        if (index < 0 || index >= shelves.lastIndex) return shelves
        val mutable = shelves.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(index + 1, moved)
        return mutable
    }
}
