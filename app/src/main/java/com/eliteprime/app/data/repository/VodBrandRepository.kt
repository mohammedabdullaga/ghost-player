package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.model.VodBrandConfig
import com.eliteprime.app.data.model.VodBrandFilterEngine
import com.eliteprime.app.data.model.VodBrandMovieItem
import com.eliteprime.app.data.model.VodBrandRegistry
import io.objectbox.Box
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * VOD brand repository backed directly by ObjectBox [Movie] records synced from
 * Xtream Codes (`player_api.php` / `get_vod_streams`).
 * Keeps `stream_id`, `category_id`, playback URL resolution, and proxy/cache layers untouched,
 * and loads all categories for a brand in a single indexed query so switching sub-category tabs,
 * filtering, sorting, or searching performs zero duplicate API or database calls.
 */
@Singleton
class VodBrandRepository @Inject constructor(
    private val boxStore: BoxStore,
    private val profileRepository: ProfileRepository
) {

    suspend fun getBrandMovieCounts(): Map<String, Int> = withContext(Dispatchers.IO) {
        val counts = LinkedHashMap<String, Int>(VodBrandRegistry.BRANDS.size)
        try {
            val movieBox = boxStore.boxFor(Movie::class.java)
            for (brand in VodBrandRegistry.BRANDS) {
                counts[brand.id] = countMoviesInCategories(movieBox, brand.allCategoryIds)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed computing VOD brand counts from ObjectBox", e)
            for (brand in VodBrandRegistry.BRANDS) {
                counts.putIfAbsent(brand.id, 0)
            }
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
        counts
    }

    suspend fun getMoviesForBrand(brand: VodBrandConfig): List<VodBrandMovieItem> =
        withContext(Dispatchers.IO) {
            try {
                val movieBox = boxStore.boxFor(Movie::class.java)
                val cids = brand.allCategoryIds
                if (cids.isEmpty()) return@withContext emptyList()

                val rawMovies = runCatching {
                    movieBox.query()
                        .`in`(Movie_.remoteCategoryId, cids.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                        .build()
                        .use { it.find() }
                }.getOrDefault(emptyList())

                if (rawMovies.isEmpty()) return@withContext emptyList()

                // Deduplicate by stream_id while preserving deterministic newest-added ordering
                val byId = LinkedHashMap<Long, VodBrandMovieItem>(rawMovies.size)
                for (movie in rawMovies) {
                    if (!byId.containsKey(movie.id)) {
                        byId[movie.id] = VodBrandFilterEngine.toBrandMovieItem(movie)
                    }
                }
                byId.values.toList()
            } catch (e: Exception) {
                Log.w(TAG, "Failed loading movies for brand=${brand.id}", e)
                emptyList()
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }

    suspend fun toggleMovieFavorite(streamId: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val movieBox = boxStore.boxFor(Movie::class.java)
            val movie = movieBox.get(streamId) ?: return@withContext false
            movie.isFavorite = !movie.isFavorite
            movieBox.put(movie)
            profileRepository.recordFavoriteChange(ProfileRepository.TYPE_MOVIE, movie.id, movie.isFavorite)
            movie.isFavorite
        } catch (e: Exception) {
            Log.w(TAG, "Failed toggling favorite for movie streamId=$streamId", e)
            false
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    private fun countMoviesInCategories(
        movieBox: Box<Movie>,
        categoryIds: List<String>
    ): Int {
        if (categoryIds.isEmpty()) return 0
        return runCatching {
            movieBox.query()
                .`in`(Movie_.remoteCategoryId, categoryIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                .build()
                .use { it.count().toInt() }
        }.getOrDefault(0)
    }

    companion object {
        private const val TAG = "VodBrandRepo"
    }
}
