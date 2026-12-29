package com.eliteprime.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeShelfConfigTest {

    @Test
    fun `default order places Continue Watching right after Trending and keeps Recently Added at the bottom of defaults`() {
        val defaults = HomeShelfConfigManager.defaultShelves()
        val enabledIds = defaults.filter { it.enabled }.map { it.id }

        assertEquals(
            listOf(
                HomeShelfId.HERO_STAGE,
                HomeShelfId.EXPLORE_BY_BRAND,
                HomeShelfId.TOP_MATCHES,
                HomeShelfId.TRENDING_NOW,
                HomeShelfId.CONTINUE_WATCHING,
                HomeShelfId.RECENTLY_ADDED
            ),
            enabledIds
        )

        val disabledIds = defaults.filterNot { it.enabled }.map { it.id }
        assertEquals(
            listOf(
                HomeShelfId.FAVORITE_CHANNELS,
                HomeShelfId.FAVORITE_VOD,
                HomeShelfId.TOP_RATED_MOVIES,
                HomeShelfId.TOP_RATED_SERIES,
                HomeShelfId.RECENTLY_ADDED_MOVIES,
                HomeShelfId.RECENTLY_ADDED_SERIES
            ),
            disabledIds
        )
    }

    @Test
    fun `toggle enables opt-in shelves and prevents disabling last remaining enabled shelf`() {
        var shelves = HomeShelfConfigManager.defaultShelves()
        shelves = HomeShelfConfigManager.toggle(shelves, HomeShelfId.FAVORITE_CHANNELS)
        assertTrue(shelves.first { it.id == HomeShelfId.FAVORITE_CHANNELS }.enabled)

        // Disable every shelf except CONTINUE_WATCHING
        HomeShelfId.entries.filter { it != HomeShelfId.CONTINUE_WATCHING }.forEach { id ->
            if (shelves.first { it.id == id }.enabled) {
                shelves = HomeShelfConfigManager.toggle(shelves, id)
            }
        }
        assertEquals(1, shelves.count { it.enabled })
        assertTrue(shelves.first { it.id == HomeShelfId.CONTINUE_WATCHING }.enabled)

        // Attempting to disable the last enabled shelf must be a no-op
        val afterBlockedToggle = HomeShelfConfigManager.toggle(shelves, HomeShelfId.CONTINUE_WATCHING)
        assertTrue(afterBlockedToggle.first { it.id == HomeShelfId.CONTINUE_WATCHING }.enabled)
        assertEquals(1, afterBlockedToggle.count { it.enabled })
    }

    @Test
    fun `moveUp and moveDown reorder shelves and respect boundaries`() {
        val defaults = HomeShelfConfigManager.defaultShelves()

        // Moving index 0 up is a no-op
        assertEquals(defaults, HomeShelfConfigManager.moveUp(defaults, defaults.first().id))

        // Moving last index down is a no-op
        assertEquals(defaults, HomeShelfConfigManager.moveDown(defaults, defaults.last().id))

        // Move CONTINUE_WATCHING up above TRENDING_NOW
        val movedUp = HomeShelfConfigManager.moveUp(defaults, HomeShelfId.CONTINUE_WATCHING)
        assertEquals(HomeShelfId.CONTINUE_WATCHING, movedUp[3].id)
        assertEquals(HomeShelfId.TRENDING_NOW, movedUp[4].id)

        // Move CONTINUE_WATCHING back down
        val movedBack = HomeShelfConfigManager.moveDown(movedUp, HomeShelfId.CONTINUE_WATCHING)
        assertEquals(defaults, movedBack)
    }

    @Test
    fun `serialize and deserialize round trip preserves custom order and flags`() {
        var custom = HomeShelfConfigManager.defaultShelves()
        custom = HomeShelfConfigManager.toggle(custom, HomeShelfId.TOP_RATED_MOVIES)
        custom = HomeShelfConfigManager.toggle(custom, HomeShelfId.HERO_STAGE)
        custom = HomeShelfConfigManager.moveUp(custom, HomeShelfId.TOP_RATED_MOVIES)

        val encoded = HomeShelfConfigManager.serialize(custom)
        val decoded = HomeShelfConfigManager.deserialize(encoded)

        assertEquals(custom, decoded)
        assertFalse(decoded.first { it.id == HomeShelfId.HERO_STAGE }.enabled)
        assertTrue(decoded.first { it.id == HomeShelfId.TOP_RATED_MOVIES }.enabled)
    }

    @Test
    fun `deserialize handles legacy partial strings, unknown keys, and all-disabled safeguard`() {
        val partial = HomeShelfConfigManager.deserialize(
            "continue_watching:1,unknown_future_shelf:1,trending_now:0,continue_watching:0"
        )
        assertEquals(HomeShelfId.entries.size, partial.size)
        assertEquals(HomeShelfId.CONTINUE_WATCHING, partial[0].id)
        assertTrue(partial[0].enabled) // first occurrence wins, duplicates ignored
        assertEquals(HomeShelfId.TRENDING_NOW, partial[1].id)
        assertFalse(partial[1].enabled)
        // Missing shelves appended with defaults
        assertTrue(partial.first { it.id == HomeShelfId.RECENTLY_ADDED }.enabled)
        assertFalse(partial.first { it.id == HomeShelfId.FAVORITE_CHANNELS }.enabled)

        // All-disabled corrupted string falls back to defaults
        val allDisabled = HomeShelfId.entries.joinToString(",") { "${it.key}:0" }
        assertEquals(HomeShelfConfigManager.defaultShelves(), HomeShelfConfigManager.deserialize(allDisabled))

        // Blank/null returns defaults
        assertEquals(HomeShelfConfigManager.defaultShelves(), HomeShelfConfigManager.deserialize(null))
        assertEquals(HomeShelfConfigManager.defaultShelves(), HomeShelfConfigManager.deserialize("   "))
    }
}
