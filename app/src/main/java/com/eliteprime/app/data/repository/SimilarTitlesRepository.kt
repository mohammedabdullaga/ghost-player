package com.eliteprime.app.data.repository

import android.util.Log
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity_
import com.eliteprime.app.data.personalization.TasteScoringEngine
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.TmdbTrendingResult
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves "More Like This" titles for Movie & Series Details screens:
 * 1. Reuses TMDB `/recommendations` and `/similar` endpoints with local ObjectBox caching
 *    inside [TmdbPrewarmItemEntity] (isolated via [DETAIL_SIMILAR_PREFIX]) so revisiting a title
 *    never re-fetches TMDB.
 * 2. Matches TMDB candidates against the local IPTV ObjectBox catalog so ONLY playable titles
 *    available on the user's server are returned.
 * 3. Falls back to same-genre (and same-category) local IPTV items whenever TMDB returns no or
 *    too few playable matches, or when offline / no TMDB key is configured.
 */
@Singleton
class SimilarTitlesRepository @Inject constructor(
    private val boxStore: BoxStore,
    private val tmdbApiService: TmdbApiService,
    private val configRepository: ConfigRepository
) {
    companion object {
        private const val TAG = "SimilarTitlesRepo"
        const val DETAIL_SIMILAR_PREFIX = "detail_similar:"
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days
        private const val MAX_TMDB_CANDIDATES_PER_SEED = 30
        private const val MAX_DETAIL_CACHE_ROWS = 900
        const val DEFAULT_LIMIT = 12

        internal fun cacheKeyForTmdb(mediaType: String, tmdbId: Int): String =
            "$DETAIL_SIMILAR_PREFIX${mediaType.lowercase(Locale.ROOT)}:$tmdbId"

        internal fun cacheKeyForLocalFallback(mediaType: String, localId: Long): String =
            "$DETAIL_SIMILAR_PREFIX${mediaType.lowercase(Locale.ROOT)}:local_$localId"

        internal fun isDetailCacheSource(sourceType: String?): Boolean =
            sourceType?.startsWith(DETAIL_SIMILAR_PREFIX) == true

        internal fun extractGenreTokens(rawGenre: String?, categoryName: String?, title: String): Set<String> {
            val tokens = LinkedHashSet<String>()
            rawGenre
                ?.split(',', '/', '|', '&', '•', '·', ';')
                ?.map { it.trim().lowercase(Locale.ROOT) }
                ?.filter { it.length >= 3 }
                ?.forEach { tokens.add(it) }
            tokens.addAll(
                TasteScoringEngine.inferGenres(
                    title = title,
                    categoryName = categoryName.orEmpty(),
                    rawGenre = rawGenre.orEmpty()
                )
            )
            return tokens
        }

        internal fun extractRawGenreQueries(rawGenre: String?): List<String> =
            rawGenre
                ?.split(',', '/', '|', '&', '•', '·', ';')
                ?.map { it.trim() }
                ?.filter { it.length >= 3 }
                ?.distinctBy { it.lowercase(Locale.ROOT) }
                ?.take(3)
                ?: emptyList()

        internal fun extractYear(releaseDate: String?): Int? {
            if (releaseDate.isNullOrBlank()) return null
            val match = Regex("(19|20)\\d{2}").find(releaseDate) ?: return null
            return match.value.toIntOrNull()
        }

        /**
         * Pure merge + ranking helper for TMDB `/recommendations` + `/similar` responses.
         */
        internal fun mergeTmdbCandidates(
            recommendations: List<TmdbTrendingResult>,
            similar: List<TmdbTrendingResult>,
            seedTmdbId: Int,
            mediaType: String,
            sourceKey: String,
            nowMs: Long = System.currentTimeMillis()
        ): List<TmdbPrewarmItemEntity> {
            val merged = LinkedHashMap<Int, TmdbPrewarmItemEntity>()

            fun absorb(item: TmdbTrendingResult, baseWeight: Double, rankIndex: Int) {
                if (item.id <= 0 || item.id == seedTmdbId) return
                val displayTitle = (item.title ?: item.name ?: item.original_title ?: item.original_name)
                    ?.trim()
                    .orEmpty()
                val originalTitle = (item.original_title ?: item.original_name)?.trim().orEmpty()
                val normalized = TasteScoringEngine.normalizeTitle(displayTitle)
                    .ifBlank { TasteScoringEngine.normalizeTitle(originalTitle) }
                if (normalized.isBlank()) return

                val rankDecay = (1.0 - (rankIndex * 0.025)).coerceAtLeast(0.45)
                val weightedRating = TasteScoringEngine.bayesianRating(item.vote_average, item.vote_count)
                val ratingBoost = (weightedRating / 10.0).coerceIn(0.0, 1.0) * 0.35
                val contribution = (baseWeight * rankDecay) + ratingBoost

                val existing = merged[item.id]
                if (existing != null) {
                    existing.relevanceScore += (contribution * 0.55)
                    if (existing.originalLanguage.isBlank() && !item.original_language.isNullOrBlank()) {
                        existing.originalLanguage = item.original_language.trim().lowercase(Locale.ROOT)
                    }
                    if (item.vote_count > existing.voteCount) {
                        existing.voteCount = item.vote_count
                    }
                } else {
                    merged[item.id] = TmdbPrewarmItemEntity(
                        profileId = "shared",
                        tmdbId = item.id,
                        mediaType = mediaType,
                        sourceType = sourceKey,
                        normalizedTitle = normalized,
                        title = displayTitle,
                        originalTitle = originalTitle,
                        originalLanguage = item.original_language?.trim()?.lowercase(Locale.ROOT).orEmpty(),
                        posterPath = item.poster_path.orEmpty(),
                        backdropPath = item.backdrop_path.orEmpty(),
                        genreIdsCsv = item.genre_ids.joinToString(","),
                        voteAverage = item.vote_average,
                        voteCount = item.vote_count,
                        relevanceScore = contribution,
                        cachedAtMs = nowMs
                    )
                }
            }

            recommendations.take(20).forEachIndexed { idx, item -> absorb(item, baseWeight = 1.35, rankIndex = idx) }
            similar.take(20).forEachIndexed { idx, item -> absorb(item, baseWeight = 1.0, rankIndex = idx) }

            return merged.values
                .sortedByDescending { it.relevanceScore }
                .take(MAX_TMDB_CANDIDATES_PER_SEED)
        }

        /**
         * Pure local catalog matching + same-genre fallback selector for Movies.
         */
        internal fun selectPlayableMovies(
            seed: Movie,
            seedCategoryName: String?,
            tmdbCandidates: List<TmdbPrewarmItemEntity>,
            candidateLookup: (TmdbPrewarmItemEntity) -> List<Movie>,
            fallbackPool: List<Movie>,
            limit: Int = DEFAULT_LIMIT
        ): List<Movie> {
            val seedNorm = TasteScoringEngine.normalizeTitle(seed.name)
            val chosen = ArrayList<Movie>(limit)
            val seenIds = HashSet<Long>().apply { add(seed.id) }
            val seenNormTitles = HashSet<String>().apply { if (seedNorm.isNotBlank()) add(seedNorm) }

            // 1. TMDB-matched local playable movies (highest relevance first)
            for (cand in tmdbCandidates.sortedByDescending { it.relevanceScore }) {
                if (chosen.size >= limit) break
                if (cand.tmdbId <= 0 && cand.normalizedTitle.isBlank()) continue
                val candNorms = buildSet {
                    if (cand.normalizedTitle.isNotBlank()) add(cand.normalizedTitle)
                    TasteScoringEngine.normalizeTitle(cand.title).takeIf { it.isNotBlank() }?.let(::add)
                    TasteScoringEngine.normalizeTitle(cand.originalTitle).takeIf { it.isNotBlank() }?.let(::add)
                }
                val bestMatch = candidateLookup(cand)
                    .asSequence()
                    .filter { it.id !in seenIds }
                    .filter { local ->
                        val localNorm = TasteScoringEngine.normalizeTitle(local.name)
                        if (localNorm in seenNormTitles) return@filter false
                        (cand.tmdbId > 0 && local.tmdbId == cand.tmdbId.toLong()) ||
                            (localNorm.isNotBlank() && localNorm in candNorms)
                    }
                    .sortedWith(
                        compareByDescending<Movie> { cand.tmdbId > 0 && it.tmdbId == cand.tmdbId.toLong() }
                            .thenByDescending { !it.streamIcon.isNullOrBlank() }
                            .thenByDescending { it.rating }
                    )
                    .firstOrNull()

                if (bestMatch != null) {
                    chosen.add(bestMatch)
                    seenIds.add(bestMatch.id)
                    TasteScoringEngine.normalizeTitle(bestMatch.name).takeIf { it.isNotBlank() }?.let(seenNormTitles::add)
                }
            }

            // 2. Fallback to same-genre (then same-category) local playable movies
            if (chosen.size < limit) {
                val seedGenres = extractGenreTokens(seed.genre, seedCategoryName, seed.name)
                val rankedFallback = fallbackPool
                    .asSequence()
                    .filter { it.id !in seenIds }
                    .mapNotNull { candidate ->
                        val norm = TasteScoringEngine.normalizeTitle(candidate.name)
                        if (norm.isNotBlank() && norm in seenNormTitles) return@mapNotNull null
                        val candGenres = extractGenreTokens(candidate.genre, null, candidate.name)
                        val overlap = if (seedGenres.isEmpty()) 0 else seedGenres.count { it in candGenres }
                        val sameCat = !seed.remoteCategoryId.isNullOrBlank() &&
                            seed.remoteCategoryId.equals(candidate.remoteCategoryId, ignoreCase = true)
                        val score = (overlap * 10.0) +
                            (if (sameCat) 3.0 else 0.0) +
                            (candidate.rating.coerceIn(0.0, 10.0) * 0.2) +
                            (if (!candidate.streamIcon.isNullOrBlank()) 0.5 else 0.0)
                        Triple(candidate, norm, score)
                    }
                    .sortedByDescending { it.third }

                for ((candidate, norm, _) in rankedFallback) {
                    if (chosen.size >= limit) break
                    if (candidate.id in seenIds) continue
                    if (norm.isNotBlank() && norm in seenNormTitles) continue
                    chosen.add(candidate)
                    seenIds.add(candidate.id)
                    if (norm.isNotBlank()) seenNormTitles.add(norm)
                }
            }

            return chosen
        }

        /**
         * Pure local catalog matching + same-genre fallback selector for Series.
         */
        internal fun selectPlayableSeries(
            seed: Series,
            seedCategoryName: String?,
            tmdbCandidates: List<TmdbPrewarmItemEntity>,
            candidateLookup: (TmdbPrewarmItemEntity) -> List<Series>,
            fallbackPool: List<Series>,
            limit: Int = DEFAULT_LIMIT
        ): List<Series> {
            val seedNorm = TasteScoringEngine.normalizeTitle(seed.name)
            val chosen = ArrayList<Series>(limit)
            val seenIds = HashSet<Long>().apply { add(seed.id) }
            val seenNormTitles = HashSet<String>().apply { if (seedNorm.isNotBlank()) add(seedNorm) }

            for (cand in tmdbCandidates.sortedByDescending { it.relevanceScore }) {
                if (chosen.size >= limit) break
                if (cand.tmdbId <= 0 && cand.normalizedTitle.isBlank()) continue
                val candNorms = buildSet {
                    if (cand.normalizedTitle.isNotBlank()) add(cand.normalizedTitle)
                    TasteScoringEngine.normalizeTitle(cand.title).takeIf { it.isNotBlank() }?.let(::add)
                    TasteScoringEngine.normalizeTitle(cand.originalTitle).takeIf { it.isNotBlank() }?.let(::add)
                }
                val bestMatch = candidateLookup(cand)
                    .asSequence()
                    .filter { it.id !in seenIds }
                    .filter { local ->
                        val localNorm = TasteScoringEngine.normalizeTitle(local.name)
                        if (localNorm in seenNormTitles) return@filter false
                        (cand.tmdbId > 0 && local.tmdbId == cand.tmdbId.toLong()) ||
                            (localNorm.isNotBlank() && localNorm in candNorms)
                    }
                    .sortedWith(
                        compareByDescending<Series> { cand.tmdbId > 0 && it.tmdbId == cand.tmdbId.toLong() }
                            .thenByDescending { !it.cover.isNullOrBlank() }
                            .thenByDescending { it.rating }
                    )
                    .firstOrNull()

                if (bestMatch != null) {
                    chosen.add(bestMatch)
                    seenIds.add(bestMatch.id)
                    TasteScoringEngine.normalizeTitle(bestMatch.name).takeIf { it.isNotBlank() }?.let(seenNormTitles::add)
                }
            }

            if (chosen.size < limit) {
                val seedGenres = extractGenreTokens(seed.genre, seedCategoryName, seed.name)
                val rankedFallback = fallbackPool
                    .asSequence()
                    .filter { it.id !in seenIds }
                    .mapNotNull { candidate ->
                        val norm = TasteScoringEngine.normalizeTitle(candidate.name)
                        if (norm.isNotBlank() && norm in seenNormTitles) return@mapNotNull null
                        val candGenres = extractGenreTokens(candidate.genre, null, candidate.name)
                        val overlap = if (seedGenres.isEmpty()) 0 else seedGenres.count { it in candGenres }
                        val sameCat = !seed.remoteCategoryId.isNullOrBlank() &&
                            seed.remoteCategoryId.equals(candidate.remoteCategoryId, ignoreCase = true)
                        val score = (overlap * 10.0) +
                            (if (sameCat) 3.0 else 0.0) +
                            (candidate.rating.coerceIn(0.0, 10.0) * 0.2) +
                            (if (!candidate.cover.isNullOrBlank()) 0.5 else 0.0)
                        Triple(candidate, norm, score)
                    }
                    .sortedByDescending { it.third }

                for ((candidate, norm, _) in rankedFallback) {
                    if (chosen.size >= limit) break
                    if (candidate.id in seenIds) continue
                    if (norm.isNotBlank() && norm in seenNormTitles) continue
                    chosen.add(candidate)
                    seenIds.add(candidate.id)
                    if (norm.isNotBlank()) seenNormTitles.add(norm)
                }
            }

            return chosen
        }
    }

    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val prewarmBox = boxStore.boxFor(TmdbPrewarmItemEntity::class.java)

    /**
     * Emits playable local Movies similar to [movie].
     * - Cache hit in ObjectBox: emits immediately with zero TMDB network calls.
     * - Cache miss: emits local same-genre/category fallback immediately, then fetches TMDB
     *   `/recommendations` + `/similar`, caches them into [TmdbPrewarmItemEntity], matches against
     *   local ObjectBox movies, and emits the upgraded result.
     */
    fun observeSimilarMovies(movie: Movie, limit: Int = DEFAULT_LIMIT): Flow<List<Movie>> = flow {
        val seedCategoryName = runCatching { movie.category.target?.categoryName }.getOrNull()
        val fallbackPool = loadMovieFallbackPool(movie)

        val cached = readFreshCacheForMovie(movie)
        if (cached != null) {
            emit(
                selectPlayableMovies(
                    seed = movie,
                    seedCategoryName = seedCategoryName,
                    tmdbCandidates = cached,
                    candidateLookup = ::lookupLocalMoviesForCandidate,
                    fallbackPool = fallbackPool,
                    limit = limit
                )
            )
            return@flow
        }

        // Fast immediate fallback while TMDB fetch runs in the background
        val initialFallback = selectPlayableMovies(
            seed = movie,
            seedCategoryName = seedCategoryName,
            tmdbCandidates = emptyList(),
            candidateLookup = ::lookupLocalMoviesForCandidate,
            fallbackPool = fallbackPool,
            limit = limit
        )
        if (initialFallback.isNotEmpty()) {
            emit(initialFallback)
        }

        val fetched = fetchAndCacheSimilarForMovie(movie)
        if (fetched != null) {
            val upgraded = selectPlayableMovies(
                seed = movie,
                seedCategoryName = seedCategoryName,
                tmdbCandidates = fetched,
                candidateLookup = ::lookupLocalMoviesForCandidate,
                fallbackPool = fallbackPool,
                limit = limit
            )
            if (upgraded.map { it.id } != initialFallback.map { it.id }) {
                emit(upgraded)
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Emits playable local Series similar to [series].
     */
    fun observeSimilarSeries(series: Series, limit: Int = DEFAULT_LIMIT): Flow<List<Series>> = flow {
        val seedCategoryName = runCatching { series.category.target?.categoryName }.getOrNull()
        val fallbackPool = loadSeriesFallbackPool(series)

        val cached = readFreshCacheForSeries(series)
        if (cached != null) {
            emit(
                selectPlayableSeries(
                    seed = series,
                    seedCategoryName = seedCategoryName,
                    tmdbCandidates = cached,
                    candidateLookup = ::lookupLocalSeriesForCandidate,
                    fallbackPool = fallbackPool,
                    limit = limit
                )
            )
            return@flow
        }

        val initialFallback = selectPlayableSeries(
            seed = series,
            seedCategoryName = seedCategoryName,
            tmdbCandidates = emptyList(),
            candidateLookup = ::lookupLocalSeriesForCandidate,
            fallbackPool = fallbackPool,
            limit = limit
        )
        if (initialFallback.isNotEmpty()) {
            emit(initialFallback)
        }

        val fetched = fetchAndCacheSimilarForSeries(series)
        if (fetched != null) {
            val upgraded = selectPlayableSeries(
                seed = series,
                seedCategoryName = seedCategoryName,
                tmdbCandidates = fetched,
                candidateLookup = ::lookupLocalSeriesForCandidate,
                fallbackPool = fallbackPool,
                limit = limit
            )
            if (upgraded.map { it.id } != initialFallback.map { it.id }) {
                emit(upgraded)
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun readFreshCacheForMovie(movie: Movie): List<TmdbPrewarmItemEntity>? {
        if (movie.tmdbId > 0L) {
            readFreshCacheByKey(cacheKeyForTmdb("movie", movie.tmdbId.toInt()))?.let { return it }
        }
        return readFreshCacheByKey(cacheKeyForLocalFallback("movie", movie.id))
    }

    private fun readFreshCacheForSeries(series: Series): List<TmdbPrewarmItemEntity>? {
        if (series.tmdbId > 0L) {
            readFreshCacheByKey(cacheKeyForTmdb("tv", series.tmdbId.toInt()))?.let { return it }
        }
        return readFreshCacheByKey(cacheKeyForLocalFallback("tv", series.id))
    }

    private fun readFreshCacheByKey(sourceKey: String): List<TmdbPrewarmItemEntity>? {
        val now = System.currentTimeMillis()
        val rows = runCatching {
            prewarmBox.query()
                .equal(TmdbPrewarmItemEntity_.sourceType, sourceKey, StringOrder.CASE_SENSITIVE)
                .build()
                .use { it.find() }
        }.getOrDefault(emptyList())

        if (rows.isEmpty()) return null
        val newestMs = rows.maxOfOrNull { it.cachedAtMs } ?: 0L
        if (now - newestMs > CACHE_TTL_MS) {
            runCatching { prewarmBox.remove(rows) }
            return null
        }
        // Filter out sentinel rows (tmdbId == 0 && normalizedTitle.isBlank()) while preserving cache-hit status
        return rows.filter { it.tmdbId > 0 || it.normalizedTitle.isNotBlank() }
    }

    private suspend fun fetchAndCacheSimilarForMovie(movie: Movie): List<TmdbPrewarmItemEntity>? =
        withContext(Dispatchers.IO) {
            val apiKey = configRepository.ensureTmdbApiKey()
            if (apiKey.isNullOrBlank()) return@withContext null

            try {
                var resolvedTmdbId = movie.tmdbId.toInt()
                if (resolvedTmdbId <= 0) {
                    val cleanQuery = TasteScoringEngine.normalizeTitle(movie.name).ifBlank { movie.name.trim() }
                    if (cleanQuery.isNotBlank()) {
                        val hit = runCatching {
                            tmdbApiService.searchMovie(
                                apiKey = apiKey,
                                query = cleanQuery,
                                year = extractYear(movie.releaseDate)
                            ).results.firstOrNull()
                                ?: tmdbApiService.searchMovie(apiKey = apiKey, query = cleanQuery).results.firstOrNull()
                        }.getOrNull()
                        if (hit != null && hit.id > 0) {
                            resolvedTmdbId = hit.id
                            runCatching {
                                movieBox.get(movie.id)?.let { current ->
                                    if (current.tmdbId <= 0L) {
                                        current.tmdbId = resolvedTmdbId.toLong()
                                        movieBox.put(current)
                                    }
                                }
                            }
                        }
                    }
                }

                if (resolvedTmdbId <= 0) {
                    persistCacheRows(
                        sourceKey = cacheKeyForLocalFallback("movie", movie.id),
                        mediaType = "movie",
                        rows = emptyList()
                    )
                    return@withContext emptyList()
                }

                val sourceKey = cacheKeyForTmdb("movie", resolvedTmdbId)
                readFreshCacheByKey(sourceKey)?.let { return@withContext it }

                val (recommendations, similar) = coroutineScope {
                    val recDeferred = async {
                        runCatching {
                            tmdbApiService.getMovieRecommendations(resolvedTmdbId, apiKey).results
                        }.getOrDefault(emptyList())
                    }
                    val simDeferred = async {
                        runCatching {
                            tmdbApiService.getSimilarMovies(resolvedTmdbId, apiKey).results
                        }.getOrDefault(emptyList())
                    }
                    recDeferred.await() to simDeferred.await()
                }

                val entities = mergeTmdbCandidates(
                    recommendations = recommendations,
                    similar = similar,
                    seedTmdbId = resolvedTmdbId,
                    mediaType = "movie",
                    sourceKey = sourceKey
                )
                persistCacheRows(sourceKey = sourceKey, mediaType = "movie", rows = entities)
                Log.d(TAG, "Cached ${entities.size} similar TMDB movies for seed tmdbId=$resolvedTmdbId")
                entities
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Similar TMDB fetch failed for movie '${movie.name}': ${e.message}")
                null
            }
        }

    private suspend fun fetchAndCacheSimilarForSeries(series: Series): List<TmdbPrewarmItemEntity>? =
        withContext(Dispatchers.IO) {
            val apiKey = configRepository.ensureTmdbApiKey()
            if (apiKey.isNullOrBlank()) return@withContext null

            try {
                var resolvedTmdbId = series.tmdbId.toInt()
                if (resolvedTmdbId <= 0) {
                    val cleanQuery = TasteScoringEngine.normalizeTitle(series.name).ifBlank { series.name.trim() }
                    if (cleanQuery.isNotBlank()) {
                        val hit = runCatching {
                            tmdbApiService.searchTv(
                                apiKey = apiKey,
                                query = cleanQuery,
                                firstAirDateYear = extractYear(series.releaseDate)
                            ).results.firstOrNull()
                                ?: tmdbApiService.searchTv(apiKey = apiKey, query = cleanQuery).results.firstOrNull()
                        }.getOrNull()
                        if (hit != null && hit.id > 0) {
                            resolvedTmdbId = hit.id
                            runCatching {
                                seriesBox.get(series.id)?.let { current ->
                                    if (current.tmdbId <= 0L) {
                                        current.tmdbId = resolvedTmdbId.toLong()
                                        seriesBox.put(current)
                                    }
                                }
                            }
                        }
                    }
                }

                if (resolvedTmdbId <= 0) {
                    persistCacheRows(
                        sourceKey = cacheKeyForLocalFallback("tv", series.id),
                        mediaType = "tv",
                        rows = emptyList()
                    )
                    return@withContext emptyList()
                }

                val sourceKey = cacheKeyForTmdb("tv", resolvedTmdbId)
                readFreshCacheByKey(sourceKey)?.let { return@withContext it }

                val (recommendations, similar) = coroutineScope {
                    val recDeferred = async {
                        runCatching {
                            tmdbApiService.getTvRecommendations(resolvedTmdbId, apiKey).results
                        }.getOrDefault(emptyList())
                    }
                    val simDeferred = async {
                        runCatching {
                            tmdbApiService.getSimilarTv(resolvedTmdbId, apiKey).results
                        }.getOrDefault(emptyList())
                    }
                    recDeferred.await() to simDeferred.await()
                }

                val entities = mergeTmdbCandidates(
                    recommendations = recommendations,
                    similar = similar,
                    seedTmdbId = resolvedTmdbId,
                    mediaType = "tv",
                    sourceKey = sourceKey
                )
                persistCacheRows(sourceKey = sourceKey, mediaType = "tv", rows = entities)
                Log.d(TAG, "Cached ${entities.size} similar TMDB series for seed tmdbId=$resolvedTmdbId")
                entities
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Similar TMDB fetch failed for series '${series.name}': ${e.message}")
                null
            }
        }

    private fun persistCacheRows(
        sourceKey: String,
        mediaType: String,
        rows: List<TmdbPrewarmItemEntity>
    ) {
        runCatching {
            val existing = prewarmBox.query()
                .equal(TmdbPrewarmItemEntity_.sourceType, sourceKey, StringOrder.CASE_SENSITIVE)
                .build()
                .use { it.find() }
            if (existing.isNotEmpty()) {
                prewarmBox.remove(existing)
            }

            if (rows.isNotEmpty()) {
                prewarmBox.put(rows)
            } else {
                // Store a lightweight sentinel so revisiting an empty-result title does not re-fetch TMDB
                prewarmBox.put(
                    TmdbPrewarmItemEntity(
                        tmdbId = 0,
                        mediaType = mediaType,
                        sourceType = sourceKey,
                        normalizedTitle = "",
                        title = "",
                        cachedAtMs = System.currentTimeMillis()
                    )
                )
            }

            pruneDetailCacheIfOversized()
        }
    }

    private fun pruneDetailCacheIfOversized() {
        val allDetailRows = prewarmBox.query()
            .startsWith(TmdbPrewarmItemEntity_.sourceType, DETAIL_SIMILAR_PREFIX, StringOrder.CASE_SENSITIVE)
            .build()
            .use { it.find() }
        if (allDetailRows.size <= MAX_DETAIL_CACHE_ROWS) return
        val excess = allDetailRows.size - MAX_DETAIL_CACHE_ROWS
        val oldest = allDetailRows.sortedBy { it.cachedAtMs }.take(excess)
        prewarmBox.remove(oldest)
    }

    private fun lookupLocalMoviesForCandidate(cand: TmdbPrewarmItemEntity): List<Movie> {
        val results = LinkedHashMap<Long, Movie>()
        if (cand.tmdbId > 0) {
            runCatching {
                movieBox.query()
                    .equal(Movie_.tmdbId, cand.tmdbId.toLong())
                    .build()
                    .use { it.find(0, 6) }
            }.getOrDefault(emptyList()).forEach { results[it.id] = it }
        }

        val terms = buildList {
            cand.title.trim().takeIf { it.length >= 2 }?.let(::add)
            cand.originalTitle.trim().takeIf { it.length >= 2 && !it.equals(cand.title.trim(), ignoreCase = true) }?.let(::add)
            cand.normalizedTitle.takeIf { it.length >= 3 && none { existing -> existing.equals(it, ignoreCase = true) } }?.let(::add)
        }
        for (term in terms) {
            runCatching {
                movieBox.query()
                    .contains(Movie_.name, term, StringOrder.CASE_INSENSITIVE)
                    .build()
                    .use { it.find(0, 12) }
            }.getOrDefault(emptyList()).forEach { results[it.id] = it }
        }
        return results.values.toList()
    }

    private fun lookupLocalSeriesForCandidate(cand: TmdbPrewarmItemEntity): List<Series> {
        val results = LinkedHashMap<Long, Series>()
        if (cand.tmdbId > 0) {
            runCatching {
                seriesBox.query()
                    .equal(Series_.tmdbId, cand.tmdbId.toLong())
                    .build()
                    .use { it.find(0, 6) }
            }.getOrDefault(emptyList()).forEach { results[it.id] = it }
        }

        val terms = buildList {
            cand.title.trim().takeIf { it.length >= 2 }?.let(::add)
            cand.originalTitle.trim().takeIf { it.length >= 2 && !it.equals(cand.title.trim(), ignoreCase = true) }?.let(::add)
            cand.normalizedTitle.takeIf { it.length >= 3 && none { existing -> existing.equals(it, ignoreCase = true) } }?.let(::add)
        }
        for (term in terms) {
            runCatching {
                seriesBox.query()
                    .contains(Series_.name, term, StringOrder.CASE_INSENSITIVE)
                    .build()
                    .use { it.find(0, 12) }
            }.getOrDefault(emptyList()).forEach { results[it.id] = it }
        }
        return results.values.toList()
    }

    private fun loadMovieFallbackPool(movie: Movie): List<Movie> {
        val pool = LinkedHashMap<Long, Movie>()
        // 1. Same-genre local movies across the entire server catalog
        for (genreTerm in extractRawGenreQueries(movie.genre)) {
            runCatching {
                movieBox.query()
                    .contains(Movie_.genre, genreTerm, StringOrder.CASE_INSENSITIVE)
                    .notEqual(Movie_.id, movie.id)
                    .build()
                    .use { it.find(0, 60) }
            }.getOrDefault(emptyList()).forEach { pool[it.id] = it }
        }
        // 2. Same category local movies
        val catId = movie.remoteCategoryId.orEmpty()
        if (catId.isNotBlank()) {
            runCatching {
                movieBox.query()
                    .equal(Movie_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                    .notEqual(Movie_.id, movie.id)
                    .build()
                    .use { it.find(0, 80) }
            }.getOrDefault(emptyList()).forEach { pool[it.id] = it }
        }
        // 3. Broad fallback only if pool is still empty
        if (pool.isEmpty()) {
            runCatching {
                movieBox.query()
                    .notEqual(Movie_.id, movie.id)
                    .build()
                    .use { it.find(0, 40) }
            }.getOrDefault(emptyList()).forEach { pool[it.id] = it }
        }
        return pool.values.toList()
    }

    private fun loadSeriesFallbackPool(series: Series): List<Series> {
        val pool = LinkedHashMap<Long, Series>()
        for (genreTerm in extractRawGenreQueries(series.genre)) {
            runCatching {
                seriesBox.query()
                    .contains(Series_.genre, genreTerm, StringOrder.CASE_INSENSITIVE)
                    .notEqual(Series_.id, series.id)
                    .build()
                    .use { it.find(0, 60) }
            }.getOrDefault(emptyList()).forEach { pool[it.id] = it }
        }
        val catId = series.remoteCategoryId.orEmpty()
        if (catId.isNotBlank()) {
            runCatching {
                seriesBox.query()
                    .equal(Series_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                    .notEqual(Series_.id, series.id)
                    .build()
                    .use { it.find(0, 80) }
            }.getOrDefault(emptyList()).forEach { pool[it.id] = it }
        }
        if (pool.isEmpty()) {
            runCatching {
                seriesBox.query()
                    .notEqual(Series_.id, series.id)
                    .build()
                    .use { it.find(0, 40) }
            }.getOrDefault(emptyList()).forEach { pool[it.id] = it }
        }
        return pool.values.toList()
    }
}
