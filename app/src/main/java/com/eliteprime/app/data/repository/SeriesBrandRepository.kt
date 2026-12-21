package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.eliteprime.app.data.model.SeriesBrandConfig
import com.eliteprime.app.data.model.SeriesBrandFilterEngine
import com.eliteprime.app.data.model.SeriesBrandItem
import com.eliteprime.app.data.model.SeriesBrandRegistry
import io.objectbox.Box
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Series brand repository backed directly by ObjectBox [Series] records synced from
 * Xtream Codes (`player_api.php` / `get_series`).
 * Keeps `series_id`, `category_id`, season/episode fetching, playback URL resolution,
 * and Firebase/Cloudflare proxy & cache layers untouched.
 * Loads all categories for a brand in a single indexed query so switching tabs, sorting,
 * filtering, or searching executes purely in memory with zero duplicate API or DB calls.
 */
@Singleton
class SeriesBrandRepository @Inject constructor(
    private val boxStore: BoxStore
) {

    suspend fun getBrandSeriesCounts(): Map<String, Int> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<String, Int>(SeriesBrandRegistry.BRANDS.size)
        try {
            val seriesBox = boxStore.boxFor(Series::class.java)
            for (brand in SeriesBrandRegistry.BRANDS) {
                counts[brand.id] = countSeriesInCategories(seriesBox, brand.allCategoryIds)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed computing Series brand counts from ObjectBox", e)
            for (brand in SeriesBrandRegistry.BRANDS) {
                counts.putIfAbsent(brand.id, 0)
            }
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
        counts
    }

    suspend fun getSeriesForBrand(brand: SeriesBrandConfig): List<SeriesBrandItem> =
        withContext(Dispatchers.IO) {
            try {
                val seriesBox = boxStore.boxFor(Series::class.java)
                val cids = brand.allCategoryIds
                if (cids.isEmpty()) return@withContext emptyList()

                val rawSeries = runCatching {
                    seriesBox.query()
                        .`in`(Series_.remoteCategoryId, cids.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                        .build()
                        .use { it.find() }
                }.getOrDefault(emptyList())

                if (rawSeries.isEmpty()) return@withContext emptyList()

                val byId = LinkedHashMap<Long, SeriesBrandItem>(rawSeries.size)
                for (series in rawSeries) {
                    if (!byId.containsKey(series.id)) {
                        byId[series.id] = SeriesBrandFilterEngine.toBrandSeriesItem(series)
                    }
                }
                byId.values.toList()
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading series for brand=${brand.id}", e)
                emptyList()
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }

    private fun countSeriesInCategories(
        seriesBox: Box<Series>,
        categoryIds: List<String>
    ): Int {
        if (categoryIds.isEmpty()) return 0
        return runCatching {
            seriesBox.query()
                .`in`(Series_.remoteCategoryId, categoryIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.count().toInt() }
        }.getOrDefault(0)
    }

    companion object {
        private const val TAG = "SeriesBrandRepo"
    }
}
