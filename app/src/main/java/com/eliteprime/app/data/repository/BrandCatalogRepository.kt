package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.LiveStream_
import com.eliteprime.app.data.model.BeinShelfCurator
import com.eliteprime.app.data.model.BrandCatalogMatcher
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.data.model.BrandChannelFilterEngine
import com.eliteprime.app.data.model.BrandChannelQualityParser
import com.eliteprime.app.data.model.BrandResolvedChannel
import io.objectbox.Box
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Brand-filtering repository backed directly by ObjectBox [LiveStream] records synced from
 * Xtream Codes (`player_api.php`) using the exact `category_id` overrides in [BrandCatalogRegistry].
 * Keeps Xtream Codes authentication, `stream_id`/`category_id` semantics, playback URL
 * resolution, and proxy/cache layers completely untouched.
 */
@Singleton
class BrandCatalogRepository @Inject constructor(
    private val boxStore: BoxStore,
    private val profileRepository: ProfileRepository
) {

    suspend fun getBrandCounts(): Map<String, Int> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<String, Int>(BrandCatalogRegistry.ALL_DIRECTORY_BRANDS.size)
        try {
            val liveBox = boxStore.boxFor(LiveStream::class.java)
            val totalVisible = runCatching {
                liveBox.query().equal(LiveStream_.isHidden, false).build().use { it.count().toInt() }
            }.getOrDefault(0)

            if (totalVisible == 0) {
                for (spec in BrandCatalogRegistry.ALL_DIRECTORY_BRANDS) {
                    counts[spec.key] = 0
                }
                return@withContext counts
            }

            // Pre-fetch name-matched overrides (`tod` via \btod\b, `spacetoon` via spacetoon/سبيس تون)
            val todNameStreams = queryTodNameStreams(liveBox)
            val todCategoryIds = BrandCatalogRegistry.categoryIdsFor("tod").toSet()
            val beinCategoryIds = BrandCatalogRegistry.queryCategoryIdsFor("bein").toSet()
            val todExtraFromOutside = todNameStreams.count { it.remoteCategoryId?.trim().orEmpty() !in todCategoryIds }
            val todInsideBein = todNameStreams.count { it.remoteCategoryId?.trim().orEmpty() in beinCategoryIds }
            val spacetoonStreams = querySpacetoonStreams(liveBox)

            for (spec in BrandCatalogRegistry.SHOWCASE_BRANDS) {
                val count = when (spec.key) {
                    "tod" -> {
                        val inCats = countStreamsInCategories(liveBox, BrandCatalogRegistry.categoryIdsFor("tod"))
                        inCats + todExtraFromOutside
                    }
                    "bein" -> {
                        val inCats = countStreamsInCategories(liveBox, BrandCatalogRegistry.queryCategoryIdsFor("bein"))
                        (inCats - todInsideBein).coerceAtLeast(0)
                    }
                    "spacetoon" -> spacetoonStreams.size
                    else -> countStreamsInCategories(liveBox, BrandCatalogRegistry.categoryIdsFor(spec.key))
                }
                counts[spec.key] = count
            }

            // `other` count: visible streams outside all showcase brand category overrides and name rules
            val assignedByCategory = countStreamsInCategories(
                liveBox,
                BrandCatalogRegistry.ALL_ASSIGNED_CATEGORY_IDS.toList()
            )
            val extraUnassignedByName = (todNameStreams + spacetoonStreams)
                .distinctBy { it.id }
                .count { it.remoteCategoryId?.trim().orEmpty() !in BrandCatalogRegistry.ALL_ASSIGNED_CATEGORY_IDS }
            counts[BrandCatalogRegistry.KEY_OTHER] =
                (totalVisible - assignedByCategory - extraUnassignedByName).coerceAtLeast(0)
        } catch (e: Exception) {
            Log.w(TAG, "Failed computing live brand counts from ObjectBox", e)
            for (spec in BrandCatalogRegistry.ALL_DIRECTORY_BRANDS) {
                counts.putIfAbsent(spec.key, spec.defaultCount)
            }
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
        counts
    }

    fun getCategoryIdsForBrand(brandKey: String): List<String> =
        BrandCatalogRegistry.categoryIdsFor(brandKey)

    suspend fun getResolvedChannelsForBrand(brandKey: String): List<BrandResolvedChannel> =
        withContext(Dispatchers.IO) {
            val normalized = brandKey.trim().lowercase()
            try {
                val liveBox = boxStore.boxFor(LiveStream::class.java)
                val streams: List<LiveStream> = when (normalized) {
                    "tod" -> {
                        val byId = LinkedHashMap<Long, LiveStream>()
                        for (s in queryStreamsByCategories(liveBox, BrandCatalogRegistry.categoryIdsFor("tod"))) {
                            byId[s.id] = s
                        }
                        for (s in queryTodNameStreams(liveBox)) {
                            byId[s.id] = s
                        }
                        byId.values.toList()
                    }
                    "bein" -> {
                        queryStreamsByCategories(liveBox, BrandCatalogRegistry.queryCategoryIdsFor("bein"))
                            .filterNot { BrandCatalogMatcher.isTodChannelName(it.name) }
                    }
                    "spacetoon" -> {
                        querySpacetoonStreams(liveBox)
                    }
                    BrandCatalogRegistry.KEY_OTHER -> {
                        runCatching {
                            liveBox.query().equal(LiveStream_.isHidden, false).build().use { it.find() }
                        }.getOrDefault(emptyList()).filter { stream ->
                            BrandCatalogMatcher.matchesBrand(
                                BrandCatalogRegistry.KEY_OTHER,
                                stream.remoteCategoryId,
                                stream.name
                            )
                        }
                    }
                    else -> {
                        val cids = BrandCatalogRegistry.categoryIdsFor(normalized)
                        if (cids.isEmpty()) emptyList()
                        else queryStreamsByCategories(liveBox, cids)
                    }
                }

                if (streams.isEmpty()) return@withContext emptyList()

                val resolved = ArrayList<BrandResolvedChannel>(streams.size)
                for (stream in streams) {
                    if (stream.isHidden) continue
                    if (BrandChannelQualityParser.isDividerRow(stream.name)) continue
                    resolved.add(stream.toBrandResolvedChannel(normalized))
                }
                BrandChannelFilterEngine.sortChannels(resolved)
            } catch (e: Exception) {
                Log.w(TAG, "Failed resolving ObjectBox LiveStreams for brand=$normalized", e)
                emptyList()
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }

    suspend fun toggleChannelFavorite(streamId: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val liveBox = boxStore.boxFor(LiveStream::class.java)
            val stream = liveBox.get(streamId) ?: return@withContext false
            stream.isFavorite = !stream.isFavorite
            liveBox.put(stream)
            profileRepository.recordFavoriteChange(ProfileRepository.TYPE_LIVE, stream.id, stream.isFavorite)
            stream.isFavorite
        } catch (e: Exception) {
            Log.w(TAG, "Failed to toggle favorite for streamId=$streamId", e)
            false
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    private fun queryStreamsByCategories(
        liveBox: Box<LiveStream>,
        categoryIds: List<String>
    ): List<LiveStream> {
        if (categoryIds.isEmpty()) return emptyList()
        return runCatching {
            liveBox.query()
                .equal(LiveStream_.isHidden, false)
                .`in`(LiveStream_.remoteCategoryId, categoryIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.find() }
        }.getOrDefault(emptyList())
    }

    private fun countStreamsInCategories(
        liveBox: Box<LiveStream>,
        categoryIds: List<String>
    ): Int {
        if (categoryIds.isEmpty()) return 0
        return runCatching {
            liveBox.query()
                .equal(LiveStream_.isHidden, false)
                .`in`(LiveStream_.remoteCategoryId, categoryIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.count().toInt() }
        }.getOrDefault(0)
    }

    private fun queryTodNameStreams(liveBox: Box<LiveStream>): List<LiveStream> {
        return runCatching {
            liveBox.query()
                .equal(LiveStream_.isHidden, false)
                .contains(LiveStream_.name, "tod", StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.find() }
        }.getOrDefault(emptyList())
            .filter { BrandCatalogMatcher.isTodChannelName(it.name) }
    }

    private fun querySpacetoonStreams(liveBox: Box<LiveStream>): List<LiveStream> {
        val byId = LinkedHashMap<Long, LiveStream>()

        // Explicitly inspect STC carrier categories (428, 923) where `STC: SPACETOON` sits
        for (s in queryStreamsByCategories(liveBox, BrandCatalogRegistry.SPACETOON_PRIORITY_CATEGORY_IDS)) {
            if (BrandCatalogMatcher.isSpacetoonChannelName(s.name)) {
                byId[s.id] = s
            }
        }

        // Also match any Spacetoon / سبيس تون channel across the rest of the provider catalog
        val latinHits = runCatching {
            liveBox.query()
                .equal(LiveStream_.isHidden, false)
                .contains(LiveStream_.name, "spacetoon", StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.find() }
        }.getOrDefault(emptyList())
        for (s in latinHits) {
            if (BrandCatalogMatcher.isSpacetoonChannelName(s.name)) byId[s.id] = s
        }

        val arabicHits = runCatching {
            liveBox.query()
                .equal(LiveStream_.isHidden, false)
                .contains(LiveStream_.name, "سبيس", StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.find() }
        }.getOrDefault(emptyList())
        for (s in arabicHits) {
            if (BrandCatalogMatcher.isSpacetoonChannelName(s.name)) byId[s.id] = s
        }

        return byId.values.toList()
    }

    private fun LiveStream.toBrandResolvedChannel(brandKey: String): BrandResolvedChannel {
        val raw = name.trim()
        val parsedQuality = BrandChannelQualityParser.parse(raw, brandKey)
        val catId = remoteCategoryId?.trim().orEmpty()
        val isCat447 = brandKey == "bein" && catId == BeinShelfCurator.CATEGORY_RAW_8K
        val icon = streamIcon?.takeIf { it.isNotBlank() }
            ?: thumbnail?.takeIf { it.isNotBlank() }
        return BrandResolvedChannel(
            streamId = id,
            categoryId = catId,
            displayName = parsedQuality.displayName.ifBlank { raw.ifBlank { "Channel $id" } },
            rawName = raw,
            primaryQuality = parsedQuality.primaryQuality,
            feedTags = parsedQuality.feedTags,
            rank = parsedQuality.rank,
            isUnverifiedEightKTag = parsedQuality.isUnverifiedEightKTag || isCat447,
            conflict = parsedQuality.conflict,
            brandKey = brandKey,
            streamIcon = icon,
            isFavorite = isFavorite,
            epgChannelId = epgChannelId
        )
    }

    companion object {
        private const val TAG = "BrandCatalogRepo"
    }
}
