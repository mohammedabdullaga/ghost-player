package com.eliteprime.app.data.repository

import android.content.Context
import android.util.Log
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.TmdbImageLogo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fetches and caches TMDB title logos (`/3/movie/{id}/images` and `/3/tv/{id}/images`)
 * for both Hero overlays and In-Player controls overlays.
 *
 * Caching strategy:
 * - Level 1: In-memory [ConcurrentHashMap] keyed by `"movie:<tmdbId>"` or `"tv:<tmdbId>"`
 * - Level 2: [SharedPreferences] (`tmdb_logo_cache_v1`) with a 14-day TTL so episodes of the
 *   same series and repeated Home renders never re-request TMDB.
 */
@Singleton
class TmdbLogoRepository @Inject constructor(
    private val tmdbApi: TmdbApiService,
    private val configRepository: ConfigRepository,
    private val theIntroDbRepository: TheIntroDbRepository,
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "TmdbLogoRepo"
        private const val PREFS_NAME = "tmdb_logo_cache_v1"
        private const val TMDB_LOGO_BASE_URL = "https://image.tmdb.org/t/p/w500"
        private const val CACHE_TTL_MS = 14L * 24L * 60L * 60L * 1000L
        private const val NEGATIVE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val MISSING_SENTINEL = "__NONE__"

        /**
         * Selects the best logo from TMDB `images.logos`:
         * 1. English (`iso_639_1 == "en"`)
         * 2. Language-neutral (`iso_639_1 == null` or blank)
         * 3. Any available logo
         *
         * Within each priority tier, prefers higher `vote_average`, then wider assets,
         * and prefers raster formats (`.png` / `.webp`) over `.svg` for Coil compatibility.
         */
        fun selectBestLogoUrl(logos: List<TmdbImageLogo>): String? {
            val valid = logos.filter { !it.file_path.isNullOrBlank() }
            if (valid.isEmpty()) return null

            val ranked = valid.sortedWith(
                compareBy<TmdbImageLogo> { logo ->
                    val lang = logo.iso_639_1?.trim()?.lowercase()
                    when {
                        lang == "en" -> 0
                        lang.isNullOrEmpty() -> 1
                        else -> 2
                    }
                }.thenBy { logo ->
                    val path = logo.file_path.orEmpty().lowercase()
                    if (path.endsWith(".svg")) 1 else 0
                }.thenByDescending { it.vote_average }
                    .thenByDescending { it.width }
            )

            val bestPath = ranked.firstOrNull()?.file_path?.trim()?.takeIf { it.isNotBlank() } ?: return null
            return if (bestPath.startsWith("http://") || bestPath.startsWith("https://")) {
                bestPath
            } else {
                val normalized = if (bestPath.startsWith("/")) bestPath else "/$bestPath"
                "$TMDB_LOGO_BASE_URL$normalized"
            }
        }
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val memoryCache = ConcurrentHashMap<String, String>()

    /**
     * Resolves a TMDB title logo URL from either a known [knownTmdbId] or by resolving the
     * IPTV movie/series against ObjectBox + TMDB search first.
     */
    suspend fun resolveLogoForMedia(
        streamId: Long,
        rawTitle: String,
        isSeries: Boolean,
        knownTmdbId: Int? = null
    ): String? = withContext(Dispatchers.IO) {
        val resolvedTmdbId = knownTmdbId?.takeIf { it > 0 } ?: run {
            if (isSeries) {
                theIntroDbRepository.resolveSeriesTmdbId(streamId, rawTitle)
            } else {
                theIntroDbRepository.resolveMovieTmdbId(streamId, rawTitle)
            }
        } ?: return@withContext null

        getLogoUrl(tmdbId = resolvedTmdbId, isSeries = isSeries)
    }

    /**
     * Returns the cached or freshly fetched TMDB title logo URL for a movie or TV series.
     */
    suspend fun getLogoUrl(tmdbId: Int, isSeries: Boolean): String? = withContext(Dispatchers.IO) {
        if (tmdbId <= 0) return@withContext null
        val key = if (isSeries) "tv:$tmdbId" else "movie:$tmdbId"

        memoryCache[key]?.let { cached ->
            return@withContext cached.takeIf { it != MISSING_SENTINEL && it.isNotBlank() }
        }

        readDiskCache(key)?.let { cached ->
            memoryCache[key] = cached
            return@withContext cached.takeIf { it != MISSING_SENTINEL && it.isNotBlank() }
        }

        val apiKey = configRepository.ensureTmdbApiKey() ?: return@withContext null
        try {
            val response = if (isSeries) {
                tmdbApi.getTvImages(seriesId = tmdbId, apiKey = apiKey)
            } else {
                tmdbApi.getMovieImages(movieId = tmdbId, apiKey = apiKey)
            }
            val selectedUrl = selectBestLogoUrl(response.logos)
            val cacheValue = selectedUrl ?: MISSING_SENTINEL
            memoryCache[key] = cacheValue
            writeDiskCache(key, cacheValue)
            selectedUrl
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.d(TAG, "TMDB logo fetch failed for $key: ${e.message}")
            null
        }
    }

    private fun readDiskCache(key: String): String? {
        return runCatching {
            val raw = prefs.getString("val_$key", null) ?: return@runCatching null
            val ts = prefs.getLong("ts_$key", 0L)
            val age = System.currentTimeMillis() - ts
            val ttl = if (raw == MISSING_SENTINEL) NEGATIVE_TTL_MS else CACHE_TTL_MS
            if (ts > 0L && age in 0L..ttl) raw else null
        }.getOrNull()
    }

    private fun writeDiskCache(key: String, value: String) {
        runCatching {
            prefs.edit()
                .putString("val_$key", value)
                .putLong("ts_$key", System.currentTimeMillis())
                .apply()
        }
    }
}
