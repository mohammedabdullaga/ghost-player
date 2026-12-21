package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.remote.TheIntroDbApiService
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.player.intro.IntroSkipEngine
import com.eliteprime.app.player.intro.ProcessedMediaSegments
import io.objectbox.BoxStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves TMDB IDs (using local ObjectBox metadata first, with cached TMDB search fallback)
 * and fetches normalized TheIntroDB v4 media segments for movies and TV episodes.
 */
@Singleton
class TheIntroDbRepository @Inject constructor(
    private val theIntroDbApi: TheIntroDbApiService,
    private val tmdbApi: TmdbApiService,
    private val configRepository: ConfigRepository,
    private val boxStore: BoxStore
) {
    companion object {
        private const val TAG = "TheIntroDbRepo"
        private const val FALLBACK_TMDB_API_KEY = "77db3c693088e47469e0df1feebb4a4c"
        private const val MAX_CACHE_ENTRIES = 128

        private val PREFIX_TAG_REGEX = Regex(
            """^\s*(?:[\[(][^])]+[])]\s*|(?:EN|AR|US|UK|FR|DE|ES|IT|TR|NL|PT|RU|IN|KR|JP|NF|HBO|AMZ|DIS|ATV|VOD|TOP|NEW|VIP|MULTI|SUB|DUB|4K|UHD|FHD|HD|SD|HEVC|RAW)\s*[-:|/]\s*)+""",
            RegexOption.IGNORE_CASE
        )
        private val BRACKETED_TAG_REGEX = Regex("""[\[(][^])]*[])]""")
        private val QUALITY_TAG_REGEX = Regex(
            """\b(4k|uhd|fhd|hd|sd|hevc|h264|h265|x264|x265|1080p|720p|2160p|webrip|web-dl|bluray|hdr|multi|dubbed|subbed)\b""",
            RegexOption.IGNORE_CASE
        )
        private val SEASON_EP_REGEX = Regex("""\b(?:S\d{1,2}\s*E\d{1,3}|\d{1,2}x\d{1,3}|Season\s*\d{1,2}\b).*$""", RegexOption.IGNORE_CASE)
        private val YEAR_REGEX = Regex("""\b(19[2-9]\d|20[0-3]\d)\b""")
        private val WHITESPACE_REGEX = Regex("""\s+""")

        /**
         * Strips common IPTV prefixes/tags (e.g. "EN - Fight Club (1999) [4K]") and extracts
         * an optional release year for accurate TMDB lookup.
         */
        fun cleanTitleForTmdbSearch(rawTitle: String): Pair<String, Int?> {
            if (rawTitle.isBlank()) return "" to null
            val safeTitle = if (rawTitle.length > 2048) rawTitle.take(2048) else rawTitle

            return runCatching {
                var working = safeTitle.trim()
                val year = YEAR_REGEX.find(working)?.groupValues?.getOrNull(1)?.toIntOrNull()

                working = PREFIX_TAG_REGEX.replace(working, "")
                working = SEASON_EP_REGEX.replace(working, "")
                working = BRACKETED_TAG_REGEX.replace(working, " ")
                working = YEAR_REGEX.replace(working, " ")
                working = QUALITY_TAG_REGEX.replace(working, " ")
                working = working
                    .replace('|', ' ')
                    .replace('_', ' ')
                    .replace(WHITESPACE_REGEX, " ")
                    .trim(' ', '-', ':', '.', '/')

                if (working.isBlank()) {
                    working = safeTitle.trim()
                }

                working to year
            }.getOrElse {
                safeTitle.trim() to null
            }
        }
    }

    private data class SegmentCacheKey(
        val tmdbId: Int,
        val season: Int?,
        val episode: Int?,
        val durationBucketSec: Long
    )

    private sealed class CacheEntry {
        data class Found(val segments: ProcessedMediaSegments) : CacheEntry()
        data object Missing : CacheEntry()
    }

    private val cache = ConcurrentHashMap<SegmentCacheKey, CacheEntry>()

    suspend fun fetchMovieSegments(
        movieStreamId: Long,
        fallbackTitle: String,
        durationMs: Long
    ): ProcessedMediaSegments? = withContext(Dispatchers.IO) {
        if (durationMs <= 0L) {
            Log.d(TAG, "Skipping movie lookup: durationMs=$durationMs")
            return@withContext null
        }
        val tmdbId = resolveMovieTmdbId(movieStreamId, fallbackTitle)
        if (tmdbId == null) {
            Log.w(TAG, "Movie TMDB ID could not be resolved for streamId=$movieStreamId title='$fallbackTitle'")
            return@withContext null
        }
        fetchMediaSegmentsInternal(
            tmdbId = tmdbId,
            season = null,
            episode = null,
            durationMs = durationMs
        )
    }

    suspend fun fetchEpisodeSegments(
        seriesId: Long,
        fallbackSeriesTitle: String,
        season: Int,
        episode: Int,
        durationMs: Long
    ): ProcessedMediaSegments? = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || season <= 0 || episode <= 0) {
            Log.w(
                TAG,
                "Skipping episode lookup due to invalid params: seriesId=$seriesId title='$fallbackSeriesTitle' " +
                    "S${season}E${episode} dur=${durationMs}ms"
            )
            return@withContext null
        }
        val tmdbId = resolveSeriesTmdbId(seriesId, fallbackSeriesTitle)
        if (tmdbId == null) {
            Log.w(TAG, "Series TMDB ID could not be resolved for seriesId=$seriesId title='$fallbackSeriesTitle' S${season}E${episode}")
            return@withContext null
        }
        fetchMediaSegmentsInternal(
            tmdbId = tmdbId,
            season = season,
            episode = episode,
            durationMs = durationMs
        )
    }

    private suspend fun fetchMediaSegmentsInternal(
        tmdbId: Int,
        season: Int?,
        episode: Int?,
        durationMs: Long
    ): ProcessedMediaSegments? {
        val isTvEpisode = season != null && episode != null
        val key = SegmentCacheKey(
            tmdbId = tmdbId,
            season = season,
            episode = episode,
            durationBucketSec = durationMs / 10_000L
        )

        cache[key]?.let { existing ->
            return when (existing) {
                is CacheEntry.Found -> {
                    Log.d(TAG, "Cache hit for tmdb=$tmdbId S${season ?: "-"}E${episode ?: "-"}")
                    existing.segments
                }
                CacheEntry.Missing -> {
                    Log.d(TAG, "Cache hit (missing) for tmdb=$tmdbId S${season ?: "-"}E${episode ?: "-"}")
                    null
                }
            }
        }

        return try {
            val response = theIntroDbApi.getMediaSegments(
                tmdbId = tmdbId,
                season = season,
                episode = episode,
                durationMs = durationMs
            )

            if (cache.size >= MAX_CACHE_ENTRIES) {
                cache.clear()
            }

            if (response.isSuccessful) {
                val body = response.body()
                if (body != null) {
                    val processed = IntroSkipEngine.processResponse(
                        response = body,
                        playerDurationMs = durationMs,
                        isTvEpisode = isTvEpisode
                    )
                    cache[key] = CacheEntry.Found(processed)
                    Log.i(
                        TAG,
                        "Loaded TheIntroDB v4 for tmdb=$tmdbId S${season ?: "-"}E${episode ?: "-"} dur=${durationMs}ms -> " +
                            "intros=${processed.intros.map { "${it.startMs}..${it.endMs}" }}, " +
                            "recaps=${processed.recaps.map { "${it.startMs}..${it.endMs}" }}, " +
                            "credits=${processed.credits.map { "${it.startMs}..${it.endMs}" }}, " +
                            "nextTrigger=${processed.tvNextEpisodeTriggerMs}, drift=${processed.isDriftDetected}"
                    )
                    processed
                } else {
                    cache[key] = CacheEntry.Missing
                    Log.d(TAG, "TheIntroDB v4 empty body for tmdb=$tmdbId S${season ?: "-"}E${episode ?: "-"}")
                    null
                }
            } else {
                if (response.code() == 404) {
                    cache[key] = CacheEntry.Missing
                }
                Log.i(TAG, "TheIntroDB v4 HTTP ${response.code()} for tmdb=$tmdbId S${season ?: "-"}E${episode ?: "-"}")
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "TheIntroDB v4 request failed for tmdb=$tmdbId: ${e.message}")
            null
        }
    }

    suspend fun resolveMovieTmdbId(movieStreamId: Long, fallbackTitle: String): Int? = withContext(Dispatchers.IO) {
        try {
            val movieBox = boxStore.boxFor(Movie::class.java)
            val movie = runCatching { movieBox.get(movieStreamId) }.getOrNull()
            if (movie != null && movie.tmdbId > 0L) {
                return@withContext movie.tmdbId.toInt()
            }

            val rawTitle = movie?.name?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val (cleanedTitle, yearFromTitle) = cleanTitleForTmdbSearch(rawTitle)
            if (cleanedTitle.isBlank()) return@withContext null

            val yearFromMetadata = movie?.releaseDate?.take(4)?.toIntOrNull()
            val year = yearFromMetadata ?: yearFromTitle
            val apiKey = configRepository.getTmdbApiKey() ?: FALLBACK_TMDB_API_KEY

            Log.d(TAG, "Searching TMDB movie for '$rawTitle' -> '$cleanedTitle' (year=$year)")
            val firstResult = safeSearch {
                tmdbApi.searchMovie(apiKey = apiKey, query = cleanedTitle, year = year).results.firstOrNull()
            } ?: if (year != null) {
                safeSearch {
                    tmdbApi.searchMovie(apiKey = apiKey, query = cleanedTitle, year = null).results.firstOrNull()
                }
            } else null

            val resolvedId = firstResult?.id?.takeIf { it > 0 } ?: return@withContext null
            Log.i(TAG, "Resolved TMDB movie id=$resolvedId for '$cleanedTitle'")
            if (movie != null) {
                runCatching {
                    movie.tmdbId = resolvedId.toLong()
                    movieBox.put(movie)
                }
            }
            resolvedId
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    suspend fun resolveSeriesTmdbId(seriesId: Long, fallbackSeriesTitle: String): Int? = withContext(Dispatchers.IO) {
        try {
            val seriesBox = boxStore.boxFor(Series::class.java)
            val series = if (seriesId > 0L) runCatching { seriesBox.get(seriesId) }.getOrNull() else null
            if (series != null && series.tmdbId > 0L) {
                return@withContext series.tmdbId.toInt()
            }

            val rawTitle = series?.name?.takeIf { it.isNotBlank() } ?: fallbackSeriesTitle
            val (cleanedTitle, yearFromTitle) = cleanTitleForTmdbSearch(rawTitle)
            if (cleanedTitle.isBlank()) return@withContext null

            val yearFromMetadata = series?.releaseDate?.take(4)?.toIntOrNull()
            val year = yearFromMetadata ?: yearFromTitle
            val apiKey = configRepository.getTmdbApiKey() ?: FALLBACK_TMDB_API_KEY

            Log.d(TAG, "Searching TMDB TV for '$rawTitle' -> '$cleanedTitle' (year=$year)")
            val firstResult = safeSearch {
                tmdbApi.searchTv(apiKey = apiKey, query = cleanedTitle, firstAirDateYear = year).results.firstOrNull()
            } ?: if (year != null) {
                safeSearch {
                    tmdbApi.searchTv(apiKey = apiKey, query = cleanedTitle, firstAirDateYear = null).results.firstOrNull()
                }
            } else null

            val resolvedId = firstResult?.id?.takeIf { it > 0 } ?: return@withContext null
            Log.i(TAG, "Resolved TMDB series id=$resolvedId for '$cleanedTitle'")
            if (series != null) {
                runCatching {
                    series.tmdbId = resolvedId.toLong()
                    seriesBox.put(series)
                }
            }
            resolvedId
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    private inline fun <T> safeSearch(block: () -> T): T? {
        return try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.d(TAG, "TMDB search fallback failed: ${e.message}")
            null
        }
    }
}
