package com.eliteprime.app.data.personalization

import android.util.Log
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.TasteProfileEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity_
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import com.eliteprime.app.data.repository.SimilarTitlesRepository
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.TmdbTrendingResult
import com.google.gson.Gson
import io.objectbox.BoxStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class TasteProfileState(
    val onboardingCompleted: Boolean = false,
    val onboardingSkipped: Boolean = false,
    val selectedGenres: List<String> = emptyList(),
    val selectedBrands: List<String> = emptyList(),
    val signalCount: Int = 0,
    val prewarmCount: Int = 0,
    val prewarmInProgress: Boolean = false,
    val lastPrewarmAtMs: Long = 0L
) {
    val isOnboardingResolved: Boolean
        get() = onboardingCompleted || onboardingSkipped
}

data class TasteScoringSnapshot(
    val profile: TasteProfileEntity?,
    val signals: List<TasteSignalEntity>,
    val prewarmItems: List<TmdbPrewarmItemEntity>,
    val affinityProfile: TasteScoringEngine.AffinityProfile
)

/**
 * Local ObjectBox-backed personalization & TMDB one-shot pre-warming repository.
 *
 * - Persists onboarding profile, implicit/explicit signals (`> 3 min` watch, completion,
 *   favorites, skips/dismissals), and one-shot TMDB pre-warmed items strictly in ObjectBox.
 * - Zero extra backend reads on cold start or Home re-renders.
 */
@Singleton
class TastePersonalizationRepository @Inject constructor(
    private val boxStore: BoxStore,
    private val tmdbApiService: TmdbApiService,
    private val configRepository: ConfigRepository
) {
    companion object {
        private const val TAG = "TastePersonalization"
        private const val PROFILE_SINGLETON_ID = 1L
        private const val MAX_SIGNALS_STORED = 400
        private const val MAX_PREWARM_ITEMS = 120
    }

    private val profileBox = boxStore.boxFor(TasteProfileEntity::class.java)
    private val signalBox = boxStore.boxFor(TasteSignalEntity::class.java)
    private val prewarmBox = boxStore.boxFor(TmdbPrewarmItemEntity::class.java)
    private val gson = Gson()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _profileState = MutableStateFlow(readStateSync())
    val profileState: StateFlow<TasteProfileState> = _profileState.asStateFlow()

    private val _tasteVersion = MutableStateFlow(0L)
    val tasteVersion: StateFlow<Long> = _tasteVersion.asStateFlow()

    fun isOnboardingResolved(): Boolean = _profileState.value.isOnboardingResolved

    private fun readStateSync(prewarmInProgress: Boolean = false): TasteProfileState {
        val entity = runCatching { profileBox.get(PROFILE_SINGLETON_ID) }.getOrNull()
        val signalCount = runCatching { signalBox.count().toInt() }.getOrDefault(0)
        val prewarmCount = runCatching {
            prewarmBox.all.count { !SimilarTitlesRepository.isDetailCacheSource(it.sourceType) }
        }.getOrDefault(0)
        return TasteProfileState(
            onboardingCompleted = entity?.onboardingCompleted == true,
            onboardingSkipped = entity?.onboardingSkipped == true,
            selectedGenres = entity?.selectedGenresCsv
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?: emptyList(),
            selectedBrands = entity?.selectedBrandsCsv
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?: emptyList(),
            signalCount = signalCount,
            prewarmCount = prewarmCount,
            prewarmInProgress = prewarmInProgress,
            lastPrewarmAtMs = entity?.prewarmCompletedAtMs ?: 0L
        )
    }

    private fun publishState(prewarmInProgress: Boolean = _profileState.value.prewarmInProgress, bumpVersion: Boolean = true) {
        _profileState.value = readStateSync(prewarmInProgress = prewarmInProgress)
        if (bumpVersion) {
            _tasteVersion.value = System.currentTimeMillis()
        }
    }

    suspend fun getScoringSnapshot(): TasteScoringSnapshot = withContext(Dispatchers.IO) {
        val profile = runCatching { profileBox.get(PROFILE_SINGLETON_ID) }.getOrNull()
        val signals = runCatching { signalBox.all }.getOrDefault(emptyList())
        val prewarm = runCatching {
            prewarmBox.all.filterNot { SimilarTitlesRepository.isDetailCacheSource(it.sourceType) }
        }.getOrDefault(emptyList())
        val affinity = TasteScoringEngine.buildAffinityProfile(
            profile = profile,
            signals = signals,
            prewarmItems = prewarm
        )
        TasteScoringSnapshot(
            profile = profile,
            signals = signals,
            prewarmItems = prewarm,
            affinityProfile = affinity
        )
    }

    /**
     * Completes onboarding, persists chosen genres/brands/seed titles to ObjectBox,
     * and launches a non-blocking one-shot TMDB pre-warming pass (`recommendations`, `similar`, `discover`).
     */
    suspend fun completeOnboarding(
        selectedGenres: List<String>,
        selectedBrands: List<String>,
        seedTitles: List<TasteScoringEngine.OnboardingSeedTitle>
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = runCatching { profileBox.get(PROFILE_SINGLETON_ID) }.getOrNull()
        val updated = (existing ?: TasteProfileEntity(id = PROFILE_SINGLETON_ID)).copy(
            id = PROFILE_SINGLETON_ID,
            onboardingCompleted = true,
            onboardingSkipped = false,
            selectedGenresCsv = selectedGenres.distinct().joinToString(","),
            selectedBrandsCsv = selectedBrands.distinct().joinToString(","),
            selectedSeedTitlesJson = runCatching { gson.toJson(seedTitles) }.getOrDefault("[]"),
            updatedAtMs = now
        )
        profileBox.put(updated)

        // Replace previous onboarding_seed signals cleanly while preserving watch/favorite history
        runCatching {
            val oldSeeds = signalBox.query()
                .equal(TasteSignalEntity_.signalType, TasteScoringEngine.SIGNAL_ONBOARDING_SEED, io.objectbox.query.QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .build().use { it.find() }
            if (oldSeeds.isNotEmpty()) signalBox.remove(oldSeeds)
        }

        seedTitles.take(5).forEach { seed ->
            val inferred = TasteScoringEngine.inferGenres(seed.title, seed.categoryName, seed.genresCsv)
            val brand = TasteScoringEngine.extractBrandKey(seed.title, seed.categoryName)
            signalBox.put(
                TasteSignalEntity(
                    contentKey = "seed:${TasteScoringEngine.normalizeTitle(seed.title)}",
                    contentType = if (seed.mediaType == "tv") "series" else "movie",
                    title = seed.title,
                    categoryName = seed.categoryName,
                    genresCsv = (inferred + seed.genresCsv.split(",").map { it.trim() }.filter { it.isNotBlank() })
                        .distinct().joinToString(","),
                    brandKey = brand,
                    signalType = TasteScoringEngine.SIGNAL_ONBOARDING_SEED,
                    weight = TasteScoringEngine.WEIGHT_ONBOARDING_SEED,
                    createdAtMs = now
                )
            )
        }

        publishState(prewarmInProgress = true, bumpVersion = true)

        // Fire one-shot TMDB pre-warming asynchronously so user enters Home immediately
        repoScope.launch {
            runOneShotTmdbPrewarm(selectedGenres, seedTitles)
        }
    }

    suspend fun skipOnboarding() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = runCatching { profileBox.get(PROFILE_SINGLETON_ID) }.getOrNull()
        val updated = (existing ?: TasteProfileEntity(id = PROFILE_SINGLETON_ID)).copy(
            id = PROFILE_SINGLETON_ID,
            onboardingSkipped = true,
            updatedAtMs = now
        )
        profileBox.put(updated)
        publishState(prewarmInProgress = false, bumpVersion = false)
    }

    /**
     * Allows re-running onboarding from Settings while keeping existing watch/favorite signals intact.
     */
    suspend fun resetOnboardingForRerun() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existing = runCatching { profileBox.get(PROFILE_SINGLETON_ID) }.getOrNull()
        val updated = (existing ?: TasteProfileEntity(id = PROFILE_SINGLETON_ID)).copy(
            id = PROFILE_SINGLETON_ID,
            onboardingCompleted = false,
            onboardingSkipped = false,
            updatedAtMs = now
        )
        profileBox.put(updated)
        publishState(prewarmInProgress = false, bumpVersion = true)
    }

    /**
     * Records implicit watch-duration (`> 3 min`) and completion (`>= 85%`) taste signals locally.
     * Deduplicated per `(contentKey, signalType)` so periodic playback progress flushes are cheap.
     */
    fun recordWatchSignalAsync(
        streamId: Long,
        contentType: String,
        title: String,
        categoryName: String = "",
        rawGenre: String = "",
        watchDurationMs: Long,
        totalDurationMs: Long
    ) {
        if (contentType == "live" || contentType == "catchup") return
        val qualifiesWatch = TasteScoringEngine.qualifiesForWatchSignal(watchDurationMs)
        val qualifiesComplete = TasteScoringEngine.qualifiesForCompletionSignal(watchDurationMs, totalDurationMs)
        if (!qualifiesWatch && !qualifiesComplete) return

        repoScope.launch {
            val key = TasteScoringEngine.contentKey(contentType, streamId)
            val inferredGenres = TasteScoringEngine.inferGenres(title, categoryName, rawGenre)
            val brand = TasteScoringEngine.extractBrandKey(title, categoryName)
            var changed = false

            if (qualifiesWatch) {
                changed = upsertSignal(
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    categoryName = categoryName,
                    genresCsv = inferredGenres.joinToString(","),
                    brandKey = brand,
                    signalType = TasteScoringEngine.SIGNAL_WATCH_3M,
                    weight = TasteScoringEngine.WEIGHT_WATCH_3M,
                    watchDurationMs = watchDurationMs
                ) || changed
            }
            if (qualifiesComplete) {
                changed = upsertSignal(
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    categoryName = categoryName,
                    genresCsv = inferredGenres.joinToString(","),
                    brandKey = brand,
                    signalType = TasteScoringEngine.SIGNAL_COMPLETED,
                    weight = TasteScoringEngine.WEIGHT_COMPLETED,
                    watchDurationMs = watchDurationMs
                ) || changed
            }

            if (changed) {
                trimSignalHistoryIfNeeded()
                publishState(bumpVersion = true)
            }
        }
    }

    /**
     * Records explicit favorite / unfavorite signal locally in ObjectBox.
     */
    fun recordFavoriteSignalAsync(
        streamId: Long,
        contentType: String,
        title: String,
        categoryName: String = "",
        rawGenre: String = "",
        isFavorite: Boolean
    ) {
        if (contentType == "live" || contentType == "catchup") return
        repoScope.launch {
            val key = TasteScoringEngine.contentKey(contentType, streamId)
            if (isFavorite) {
                val inferredGenres = TasteScoringEngine.inferGenres(title, categoryName, rawGenre)
                val brand = TasteScoringEngine.extractBrandKey(title, categoryName)
                upsertSignal(
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    categoryName = categoryName,
                    genresCsv = inferredGenres.joinToString(","),
                    brandKey = brand,
                    signalType = TasteScoringEngine.SIGNAL_FAVORITE,
                    weight = TasteScoringEngine.WEIGHT_FAVORITE,
                    watchDurationMs = 0L
                )
            } else {
                removeSignal(key, TasteScoringEngine.SIGNAL_FAVORITE)
            }
            trimSignalHistoryIfNeeded()
            publishState(bumpVersion = true)
        }
    }

    /**
     * Records explicit skip / dismiss negative signal so the item is demoted or hidden from recommendations.
     */
    fun recordSkipOrDismissAsync(
        streamId: Long,
        contentType: String,
        title: String,
        categoryName: String = "",
        rawGenre: String = ""
    ) {
        if (contentType == "live" || contentType == "catchup") return
        repoScope.launch {
            val key = TasteScoringEngine.contentKey(contentType, streamId)
            val inferredGenres = TasteScoringEngine.inferGenres(title, categoryName, rawGenre)
            val brand = TasteScoringEngine.extractBrandKey(title, categoryName)
            upsertSignal(
                contentKey = key,
                contentType = contentType,
                title = title,
                categoryName = categoryName,
                genresCsv = inferredGenres.joinToString(","),
                brandKey = brand,
                signalType = TasteScoringEngine.SIGNAL_SKIP,
                weight = TasteScoringEngine.WEIGHT_SKIP,
                watchDurationMs = 0L
            )
            trimSignalHistoryIfNeeded()
            publishState(bumpVersion = true)
        }
    }

    private fun upsertSignal(
        contentKey: String,
        contentType: String,
        title: String,
        categoryName: String,
        genresCsv: String,
        brandKey: String,
        signalType: String,
        weight: Double,
        watchDurationMs: Long
    ): Boolean {
        val now = System.currentTimeMillis()
        val existing = runCatching {
            signalBox.query()
                .equal(TasteSignalEntity_.contentKey, contentKey, io.objectbox.query.QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .equal(TasteSignalEntity_.signalType, signalType, io.objectbox.query.QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .build().use { it.findFirst() }
        }.getOrNull()

        if (existing != null) {
            // Avoid redundant writes within 10 minutes for watch_3m unless duration grew significantly
            if (signalType == TasteScoringEngine.SIGNAL_WATCH_3M &&
                now - existing.createdAtMs < 10L * 60L * 1000L &&
                watchDurationMs <= existing.watchDurationMs + 60_000L
            ) {
                return false
            }
            existing.title = title.ifBlank { existing.title }
            existing.categoryName = categoryName.ifBlank { existing.categoryName }
            existing.genresCsv = genresCsv.ifBlank { existing.genresCsv }
            existing.brandKey = brandKey.ifBlank { existing.brandKey }
            existing.watchDurationMs = maxOf(existing.watchDurationMs, watchDurationMs)
            existing.weight = weight
            existing.createdAtMs = now
            signalBox.put(existing)
            return true
        }

        signalBox.put(
            TasteSignalEntity(
                contentKey = contentKey,
                contentType = contentType,
                title = title,
                categoryName = categoryName,
                genresCsv = genresCsv,
                brandKey = brandKey,
                signalType = signalType,
                weight = weight,
                watchDurationMs = watchDurationMs,
                createdAtMs = now
            )
        )
        return true
    }

    private fun removeSignal(contentKey: String, signalType: String) {
        runCatching {
            val matches = signalBox.query()
                .equal(TasteSignalEntity_.contentKey, contentKey, io.objectbox.query.QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .equal(TasteSignalEntity_.signalType, signalType, io.objectbox.query.QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .build().use { it.find() }
            if (matches.isNotEmpty()) signalBox.remove(matches)
        }
    }

    private fun trimSignalHistoryIfNeeded() {
        runCatching {
            val total = signalBox.count()
            if (total > MAX_SIGNALS_STORED) {
                val excess = (total - MAX_SIGNALS_STORED).toInt()
                val oldest = signalBox.query()
                    .order(TasteSignalEntity_.createdAtMs)
                    .build().use { it.find(0, excess.toLong()) }
                if (oldest.isNotEmpty()) signalBox.remove(oldest)
            }
        }
    }

    /**
     * One-shot TMDB pre-warming pass executed once after onboarding finishes:
     * 1. Resolves picked seed titles to TMDB IDs (if not already populated).
     * 2. Calls `/recommendations` and `/similar` for each resolved seed title.
     * 3. Calls `/discover/movie` and `/discover/tv` for selected genres / regional languages (`tr`, `ar`).
     * 4. Deduplicates and persists results into ObjectBox `TmdbPrewarmItemEntity`.
     */
    suspend fun runOneShotTmdbPrewarm(
        selectedGenres: List<String>,
        seedTitles: List<TasteScoringEngine.OnboardingSeedTitle>
    ) = withContext(Dispatchers.IO) {
        val apiKey = resolveTmdbApiKey()
        if (apiKey.isBlank()) {
            publishState(prewarmInProgress = false, bumpVersion = false)
            return@withContext
        }

        try {
            val collected = LinkedHashMap<String, TmdbPrewarmItemEntity>()
            val now = System.currentTimeMillis()

            fun recordResult(res: TmdbTrendingResult, mediaType: String, sourceType: String, relevance: Double) {
                if (res.id <= 0) return
                val rawTitle = (res.title ?: res.name ?: res.original_title ?: res.original_name).orEmpty().trim()
                if (rawTitle.isBlank()) return
                val key = "${mediaType}_${res.id}"
                val existing = collected[key]
                val boostedRelevance = if (existing != null) existing.relevanceScore + relevance * 0.5 else relevance
                collected[key] = TmdbPrewarmItemEntity(
                    tmdbId = res.id,
                    mediaType = mediaType,
                    sourceType = existing?.sourceType ?: sourceType,
                    normalizedTitle = TasteScoringEngine.normalizeTitle(rawTitle),
                    title = rawTitle,
                    originalTitle = (res.original_title ?: res.original_name ?: rawTitle).trim(),
                    posterPath = res.poster_path.orEmpty(),
                    backdropPath = res.backdrop_path.orEmpty(),
                    genreIdsCsv = res.genre_ids.joinToString(","),
                    voteAverage = res.vote_average,
                    relevanceScore = boostedRelevance.coerceAtMost(3.0),
                    cachedAtMs = now
                )
            }

            // Step 1 & 2: Resolve seed titles -> recommendations & similar
            val resolvedSeeds = coroutineScope {
                seedTitles.take(5).map { seed ->
                    async {
                        if (seed.tmdbId > 0) {
                            seed
                        } else {
                            val cleanQuery = TasteScoringEngine.normalizeTitle(seed.title).ifBlank { seed.title }
                            val hit = runCatching {
                                if (seed.mediaType == "tv") {
                                    tmdbApiService.searchTv(apiKey, cleanQuery).results.firstOrNull()
                                } else {
                                    tmdbApiService.searchMovie(apiKey, cleanQuery).results.firstOrNull()
                                }
                            }.getOrNull()
                            if (hit != null && hit.id > 0) seed.copy(tmdbId = hit.id) else seed
                        }
                    }
                }.awaitAll()
            }

            coroutineScope {
                resolvedSeeds.filter { it.tmdbId > 0 }.forEach { seed ->
                    launch {
                        runCatching {
                            val rec = if (seed.mediaType == "tv") {
                                tmdbApiService.getTvRecommendations(seed.tmdbId, apiKey)
                            } else {
                                tmdbApiService.getMovieRecommendations(seed.tmdbId, apiKey)
                            }
                            synchronized(collected) {
                                rec.results.take(12).forEach { recordResult(it, seed.mediaType, "recommendations", 1.3) }
                            }
                        }
                    }
                    launch {
                        runCatching {
                            val sim = if (seed.mediaType == "tv") {
                                tmdbApiService.getSimilarTv(seed.tmdbId, apiKey)
                            } else {
                                tmdbApiService.getSimilarMovies(seed.tmdbId, apiKey)
                            }
                            synchronized(collected) {
                                sim.results.take(10).forEach { recordResult(it, seed.mediaType, "similar", 1.0) }
                            }
                        }
                    }
                }
            }

            // Step 3: Discover pass for selected genres and regional languages (Turkish / Arabic)
            val chosenOptions = TasteScoringEngine.GENRE_OPTIONS.filter { it.key in selectedGenres }
            val movieGenreIds = chosenOptions.mapNotNull { it.tmdbMovieGenreId }.distinct().take(3)
            val tvGenreIds = chosenOptions.mapNotNull { it.tmdbTvGenreId }.distinct().take(3)

            coroutineScope {
                if (movieGenreIds.isNotEmpty()) {
                    launch {
                        runCatching {
                            val resp = tmdbApiService.discoverMovies(
                                apiKey = apiKey,
                                withGenres = movieGenreIds.joinToString("|")
                            )
                            synchronized(collected) {
                                resp.results.take(20).forEach { recordResult(it, "movie", "discover", 0.9) }
                            }
                        }
                    }
                }
                if (tvGenreIds.isNotEmpty()) {
                    launch {
                        runCatching {
                            val resp = tmdbApiService.discoverTv(
                                apiKey = apiKey,
                                withGenres = tvGenreIds.joinToString("|")
                            )
                            synchronized(collected) {
                                resp.results.take(20).forEach { recordResult(it, "tv", "discover", 0.9) }
                            }
                        }
                    }
                }
                if ("turkish_drama" in selectedGenres) {
                    launch {
                        runCatching {
                            val resp = tmdbApiService.discoverTv(
                                apiKey = apiKey,
                                withOriginalLanguage = "tr"
                            )
                            synchronized(collected) {
                                resp.results.take(15).forEach { recordResult(it, "tv", "discover", 1.1) }
                            }
                        }
                    }
                }
                if ("arabic_khaliji" in selectedGenres) {
                    launch {
                        runCatching {
                            val resp = tmdbApiService.discoverTv(
                                apiKey = apiKey,
                                withOriginalLanguage = "ar"
                            )
                            synchronized(collected) {
                                resp.results.take(15).forEach { recordResult(it, "tv", "discover", 1.1) }
                            }
                        }
                    }
                }
            }

            // Step 4: Persist deduplicated pre-warmed items in ObjectBox
            val topItems = collected.values
                .sortedByDescending { it.relevanceScore }
                .take(MAX_PREWARM_ITEMS)

            if (topItems.isNotEmpty()) {
                val existingOnboardingRows = prewarmBox.all.filterNot {
                    SimilarTitlesRepository.isDetailCacheSource(it.sourceType)
                }
                if (existingOnboardingRows.isNotEmpty()) {
                    prewarmBox.remove(existingOnboardingRows)
                }
                prewarmBox.put(topItems)
            }

            val existingProfile = runCatching { profileBox.get(PROFILE_SINGLETON_ID) }.getOrNull()
            if (existingProfile != null) {
                existingProfile.prewarmCompletedAtMs = now
                existingProfile.updatedAtMs = now
                profileBox.put(existingProfile)
            }
            Log.d(TAG, "One-shot TMDB pre-warming cached ${topItems.size} items into ObjectBox")
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "One-shot TMDB pre-warming failed gracefully: ${e.message}")
        } finally {
            publishState(prewarmInProgress = false, bumpVersion = true)
        }
    }

    private suspend fun resolveTmdbApiKey(): String {
        return runCatching { configRepository.ensureTmdbApiKey() }.getOrNull()?.trim().orEmpty()
    }
}
