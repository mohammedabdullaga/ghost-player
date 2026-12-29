package com.eliteprime.app.data.repository

import com.eliteprime.app.data.config.ControlPlaneRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserCloudSyncRepositoryTest {

    private val firestoreUsernameRuleRegex = Regex("^[a-z0-9][a-z0-9._-]{0,63}$")

    @Test
    fun `sanitizeUsernameKey keeps clean alphanumeric usernames readable and rule-compliant`() {
        assertNull(UserCloudSyncRepository.sanitizeUsernameKey(null))
        assertNull(UserCloudSyncRepository.sanitizeUsernameKey("   "))
        assertEquals("ahmed_tv", UserCloudSyncRepository.sanitizeUsernameKey("  Ahmed_TV  "))
        assertEquals("user.123-vip", UserCloudSyncRepository.sanitizeUsernameKey("USER.123-VIP"))
    }

    @Test
    fun `sanitizeUsernameKey handles unicode and special chars without collisions`() {
        val arabicA = UserCloudSyncRepository.sanitizeUsernameKey("أحمد ١")
        val arabicB = UserCloudSyncRepository.sanitizeUsernameKey("أحمد ٢")
        val leadingDot = UserCloudSyncRepository.sanitizeUsernameKey(".hidden/user")

        assertNotNull(arabicA)
        assertNotNull(arabicB)
        assertNotNull(leadingDot)
        assertNotEquals(arabicA, arabicB)
        assertTrue(firestoreUsernameRuleRegex.matches(arabicA!!))
        assertTrue(firestoreUsernameRuleRegex.matches(arabicB!!))
        assertTrue(firestoreUsernameRuleRegex.matches(leadingDot!!))
    }

    @Test
    fun `encodeIdCsv and decodeIdCsv roundtrip and enforce caps`() {
        val encoded = UserCloudSyncRepository.encodeIdCsv(listOf(30L, 10L, 10L, -5L, 0L, 20L), maxCount = 500, maxChars = 8000)
        assertEquals("10,20,30", encoded)
        assertEquals(setOf(10L, 20L, 30L), UserCloudSyncRepository.decodeIdCsv(encoded))

        val capped = UserCloudSyncRepository.encodeIdCsv((1L..1000L).toList(), maxCount = 500, maxChars = 50)
        assertTrue(capped.length <= 50)
        assertTrue(Regex("^[0-9]+(,[0-9]+)*$").matches(capped))
    }

    @Test
    fun `mergeFavorites restores on fresh device and propagates removals and re-adds`() {
        // 1. Fresh device B logs in: empty local, remote has {10, 20}
        val freshRestore = UserCloudSyncRepository.mergeFavorites(
            localFavs = emptySet(),
            remoteFavs = setOf(10L, 20L),
            localAdded = emptySet(),
            localRemoved = emptySet(),
            remoteRemoved = emptySet()
        )
        assertEquals(setOf(10L, 20L), freshRestore.mergedFavorites)
        assertTrue(freshRestore.mergedRemoved.isEmpty())

        // 2. Device A removes 20
        val afterRemovalOnA = UserCloudSyncRepository.mergeFavorites(
            localFavs = setOf(10L),
            remoteFavs = setOf(10L, 20L),
            localAdded = emptySet(),
            localRemoved = setOf(20L),
            remoteRemoved = emptySet()
        )
        assertEquals(setOf(10L), afterRemovalOnA.mergedFavorites)
        assertEquals(setOf(20L), afterRemovalOnA.mergedRemoved)

        // 3. Device B pulls after A removed 20
        val afterPullOnB = UserCloudSyncRepository.mergeFavorites(
            localFavs = setOf(10L, 20L),
            remoteFavs = afterRemovalOnA.mergedFavorites,
            localAdded = emptySet(),
            localRemoved = emptySet(),
            remoteRemoved = afterRemovalOnA.mergedRemoved
        )
        assertEquals(setOf(10L), afterPullOnB.mergedFavorites)

        // 4. User re-adds 20 on Device A later
        val afterReAddOnA = UserCloudSyncRepository.mergeFavorites(
            localFavs = setOf(10L, 20L),
            remoteFavs = setOf(10L),
            localAdded = setOf(20L),
            localRemoved = emptySet(),
            remoteRemoved = setOf(20L)
        )
        assertEquals(setOf(10L, 20L), afterReAddOnA.mergedFavorites)
        assertFalse(afterReAddOnA.mergedRemoved.contains(20L))
    }

    @Test
    fun `mergeHistory keeps newest timestamp, respects delete tombstones, and restores re-watched items`() {
        val olderMovie = CloudHistoryEntry(streamId = 100L, type = "movie", name = "Dune", lastPositionMs = 120_000L, durationMs = 7_200_000L, lastPlayedAt = 1_000L)
        val newerMovie = olderMovie.copy(lastPositionMs = 450_000L, lastPlayedAt = 2_000L)
        val deletedSeries = CloudHistoryEntry(streamId = 200L, type = "series_episode", name = "Ep 1", lastPositionMs = 50_000L, durationMs = 3_000_000L, lastPlayedAt = 1_500L, seriesId = 55L, seasonNumber = 1, episodeNumber = 1)
        val liveIgnored = CloudHistoryEntry(streamId = 300L, type = "live", name = "beIN 1", lastPlayedAt = 9_999L)

        val merged = UserCloudSyncRepository.mergeHistory(
            localItems = listOf(olderMovie, deletedSeries, liveIgnored),
            remoteItems = listOf(newerMovie),
            localDeletedKeys = emptyMap(),
            remoteDeletedKeys = mapOf("series_episode_200" to 1_800L)
        )

        assertEquals(1, merged.items.size)
        assertEquals(100L, merged.items.first().streamId)
        assertEquals(450_000L, merged.items.first().lastPositionMs)
        assertTrue(merged.deletedKeys.containsKey("series_episode_200"))

        // Re-watching deleted series at a newer timestamp brings it back
        val reWatched = deletedSeries.copy(lastPlayedAt = 5_000L, lastPositionMs = 10_000L)
        val mergedAfterReWatch = UserCloudSyncRepository.mergeHistory(
            localItems = listOf(reWatched),
            remoteItems = merged.items,
            localDeletedKeys = emptyMap(),
            remoteDeletedKeys = merged.deletedKeys
        )
        assertEquals(2, mergedAfterReWatch.items.size)
        assertEquals(200L, mergedAfterReWatch.items.first().streamId)
        assertFalse(mergedAfterReWatch.deletedKeys.containsKey("series_episode_200"))
    }

    @Test
    fun `encodeHistoryPayloadBounded stays safely under Firestore 32KB limit`() {
        val hugeItems = (1L..60L).map { idx ->
            CloudHistoryEntry(
                streamId = idx,
                type = "movie",
                name = "Long Movie Title #$idx " + "X".repeat(140),
                lastPositionMs = idx * 1000L,
                durationMs = 7_200_000L,
                lastPlayedAt = 10_000L + idx,
                posterUrl = "https://cdn.example.com/posters/" + "a".repeat(350) + "/$idx.jpg",
                backdropUrl = "https://cdn.example.com/backdrops/" + "b".repeat(350) + "/$idx.jpg"
            )
        }
        val encoded = UserCloudSyncRepository.encodeHistoryPayloadBounded(CloudHistoryPayload(items = hugeItems))
        assertTrue("Encoded history JSON (${encoded.length} chars) exceeded 32KB cap", encoded.length <= 32_000)
        val decoded = UserCloudSyncRepository.decodeHistoryPayload(encoded)
        assertTrue(decoded.items.isNotEmpty())
        assertEquals(1L, decoded.items.first().streamId)
    }

    @Test
    fun `mergeHistory preserves series metadata and containerExtension across devices`() {
        val deviceAEntry = CloudHistoryEntry(
            streamId = 763516L,
            type = "series",
            name = "Episode 1",
            lastPositionMs = 120_000L,
            durationMs = 2_700_000L,
            lastPlayedAt = 1_000L,
            seriesId = 17737L,
            seasonNumber = 1,
            episodeNumber = 1,
            containerExtension = "mkv"
        )
        // Device B starts playback before local episodes hydrate, producing a newer timestamp missing metadata/extension
        val deviceBEntry = CloudHistoryEntry(
            streamId = 763516L,
            type = "series",
            name = "Episode 1",
            lastPositionMs = 180_000L,
            durationMs = 2_700_000L,
            lastPlayedAt = 2_000L,
            seriesId = null,
            seasonNumber = null,
            episodeNumber = null,
            containerExtension = null
        )

        val merged = UserCloudSyncRepository.mergeHistory(
            localItems = listOf(deviceBEntry),
            remoteItems = listOf(deviceAEntry),
            localDeletedKeys = emptyMap(),
            remoteDeletedKeys = emptyMap()
        )

        assertEquals(1, merged.items.size)
        val item = merged.items.first()
        assertEquals(180_000L, item.lastPositionMs)
        assertEquals(17737L, item.seriesId)
        assertEquals(1, item.seasonNumber)
        assertEquals(1, item.episodeNumber)
        assertEquals("mkv", item.containerExtension)
    }

    @Test
    fun `decodeHistoryPayload handles legacy JSON without containerExtension and roundtrips new field`() {
        val legacyJson = """{"items":[{"streamId":763516,"type":"series","name":"Ep 1","lastPositionMs":60000,"durationMs":1800000,"lastPlayedAt":1000,"seriesId":17737,"seasonNumber":1,"episodeNumber":1}],"deletedKeys":{}}"""
        val decodedLegacy = UserCloudSyncRepository.decodeHistoryPayload(legacyJson)
        assertEquals(1, decodedLegacy.items.size)
        assertEquals(763516L, decodedLegacy.items.first().streamId)
        assertEquals(17737L, decodedLegacy.items.first().seriesId)
        assertNull(decodedLegacy.items.first().containerExtension)

        val withExt = CloudHistoryPayload(
            items = listOf(decodedLegacy.items.first().copy(containerExtension = "mkv"))
        )
        val roundTripped = UserCloudSyncRepository.decodeHistoryPayload(
            UserCloudSyncRepository.encodeHistoryPayloadBounded(withExt)
        )
        assertEquals("mkv", roundTripped.items.first().containerExtension)
    }

    @Test
    fun `ControlPlaneRepository parses cloudUserSyncEnabled kill switch`() {
        val defaultParsed = ControlPlaneRepository.parseFromMap(emptyMap())
        assertTrue(defaultParsed.cloudUserSyncEnabled)

        val disabled = ControlPlaneRepository.parseFromMap(mapOf("cloudUserSyncEnabled" to false))
        assertFalse(disabled.cloudUserSyncEnabled)
    }
}
