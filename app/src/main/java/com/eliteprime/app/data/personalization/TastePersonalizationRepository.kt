package com.eliteprime.app.data.personalization

import android.util.Log
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.TasteProfileEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity_
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.TmdbTrendingResult
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.SimilarTitlesRepository
import com.eliteprime.app.domain.model.UserProfile
import com.google.gson.Gson
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class TasteProfileState(
    val profileId: String = UserProfile.DEFAULT_MAIN_ID,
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
    val profileId: String,
    val profile: TasteProfileEntity?,
    val signals: List<TasteSignalEntity>,
    val prewarmItems: List<TmdbPrewarmItemEntity>,
    val affinityProfile: TasteScoringEngine.AffinityProfile
)

/**
 * Local ObjectBox-backed personalization & TMDB recommendation repository, scoped per household profile.
 *
 * Capabilities:
 * - Per-profile isolated [TasteProfileEntity], [TasteSignalEntity], and TMDB cache rows (legacy rows
 *   without `profileId` transparently belong to `"main"`).
 * - One-shot TMDB pre-warming after onboarding (`/recommendations`, `/similar`, `/discover`).
 * - Background TMDB genre & original-language enrichment for watched/favorited/skipped titles whose
 *   IPTV metadata lacks genres or `tmdbId` (writing resolved metadata back to local Movie/Series too).
 * - Dynamic background TMDB `/recommendations` + `/similar` refresh triggered when the user watches
 *   (`> 3 min`), completes (`>= 85%`), or favorites a title, with per-seed 24h cooldown and cache caps.
 */
@Singleton
class TastePersonalizationRepository @Inject constructor(
    private val boxStore: BoxStore,
    private val tmdbApiService: TmdbApiService,
    private val configRepository: ConfigRepository,
    private val profileRepository: ProfileRepository
) {
    companion object {
        private const val TAG = "TastePersonalization"
        private const val MAIN_PROFILE_ENTITY_ID = 1L
        private const val MAX_SIGNALS_PER_PROFILE = 400
        private const val MAX_PREWARM_ITEMS_PER_PROFILE = 160
        private const val DYNAMIC_REC_SEED_COOLDOWN_MS = 24L * 60L * 60L * 1000L // 24 hours
        private const val DYNAMIC_REC_MIN_INTERVAL_MS = 8_000L // polite rate throttle
        private const val MAX_DYNAMIC_RECS_PER_SEED = 18

        /**
         * Deterministic positive ObjectBox `@Id(assignable = true)` for a household profile.
         * `"main"` always maps to `1L` so existing single-profile installs migrate with zero data loss.
         */
        internal fun profileEntityIdFor(profileId: String): Long {
            val clean = normalizeProfileId(profileId)
            if (clean == UserProfile.DEFAULT_MAIN_ID) return MAIN_PROFILE_ENTITY_ID
            var hash = 1125899906842597L
            for (ch in clean) {
                hash = 31L * hash + ch.code.toLong()
            }
            val positive = abs(hash and 0x7FFF_FFFF_FFFF_FFFFL)
            return if (positive <= MAIN_PROFILE_ENTITY_ID) positive + 100L else positive
        }

        internal fun normalizeProfileId(profileId: String?): String {
            val trimmed = profileId?.trim().orEmpty()
            return if (trimmed.isBlank() || trimmed.equals("main", ignoreCase = true)) {
                UserProfile.DEFAULT_MAIN_ID
            } else {
                trimmed
            }
        }

        /**
         * Legacy ObjectBox rows written before multi-profile scoping have blank `profileId` and
         * transparently belong to the `"main"` profile.
         */
        internal fun matchesProfile(storedProfileId: String?, targetProfileId: String): Boolean {
            val normalizedTarget = normalizeProfileId(targetProfileId)
            val normalizedStored = normalizeProfileId(storedProfileId)
            return normalizedStored.equals(normalizedTarget, ignoreCase = true)
        }

        /**
         * Pure helper that merges TMDB `/recommendations` and `/similar` results for a watched,
         * completed, or favorited seed into ranked, language/voteCount-enriched [TmdbPrewarmItemEntity] rows.
         */
        internal fun buildDynamicTmdbEntities(
            profileId: String,
            seedContentKey: String,
            seedTmdbId: Int,
            mediaType: String,
            signalMultiplier: Double,
            recommendations: List<TmdbTrendingResult>,
            similar: List<TmdbTrendingResult>,
            nowMs: Long = System.currentTimeMillis()
        ): List<TmdbPrewarmItemEntity> {
            val cleanProfile = normalizeProfileId(profileId)
            val collected = LinkedHashMap<Int, TmdbPrewarmItemEntity>()

            fun absorb(res: TmdbTrendingResult, sourceType: String, baseWeight: Double, rankIdx: Int) {
                if (res.id <= 0 || res.id == seedTmdbId) return
                val rawTitle = (res.title ?: res.name ?: res.original_title ?: res.original_name)
                    .orEmpty()
                    .trim()
                if (rawTitle.isBlank()) return
                val normTitle = TasteScoringEngine.normalizeTitle(rawTitle)
                if (normTitle.isBlank()) return

                val rankDecay = (1.0 - (rankIdx * 0.025)).coerceAtLeast(0.45)
                val weightedRating = TasteScoringEngine.bayesianRating(res.vote_average, res.vote_count)
                val ratingBoost = (weightedRating / 10.0).coerceIn(0.0, 1.0) * 0.30
                val contribution = ((baseWeight * rankDecay) + ratingBoost) * signalMultiplier

                val lang = res.original_language?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val existing = collected[res.id]
                if (existing != null) {
                    existing.relevanceScore = (existing.relevanceScore + contribution * 0.45).coerceAtMost(3.0)
                    if (sourceType == TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS) {
                        existing.sourceType = sourceType
                    }
                    if (existing.originalLanguage.isBlank() && lang.isNotBlank()) {
                        existing.originalLanguage = lang
                    }
                    if (res.vote_count > existing.voteCount) {
                        existing.voteCount = res.vote_count
                    }
                } else {
                    collected[res.id] = TmdbPrewarmItemEntity(
                        profileId = cleanProfile,
                        tmdbId = res.id,
                        mediaType = mediaType,
                        sourceType = sourceType,
                        seedContentKey = seedContentKey,
                        normalizedTitle = normTitle,
                        title = rawTitle,
                        originalTitle = (res.original_title ?: res.original_name ?: rawTitle).trim(),
                        originalLanguage = lang,
                        posterPath = res.poster_path.orEmpty(),
                        backdropPath = res.backdrop_path.orEmpty(),
                        genreIdsCsv = res.genre_ids.joinToString(","),
                        voteAverage = res.vote_average,
                        voteCount = res.vote_count,
                        relevanceScore = contribution.coerceAtMost(3.0),
                        cachedAtMs = nowMs
                    )
                }
            }

            recommendations.take(16).forEachIndexed { idx, res ->
                absorb(res, TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS, baseWeight = 1.35, rankIdx = idx)
            }
            similar.take(12).forEachIndexed { idx, res ->
                absorb(res, TasteScoringEngine.SOURCE_DYNAMIC_SIMILAR, baseWeight = 0.95, rankIdx = idx)
            }

            return collected.values
                .sortedByDescending { it.relevanceScore }
                .take(MAX_DYNAMIC_RECS_PER_SEED)
        }
    }

    private data class ResolvedTmdbMeta(
        val tmdbId: Int,
        val genreIds: List<Int>,
        val genreNames: List<String>,
        val originalLanguage: String
    )

    private val profileBox = boxStore.boxFor(TasteProfileEntity::class.java)
    private val signalBox = boxStore.boxFor(TasteSignalEntity::class.java)
    private val prewarmBox = boxStore.boxFor(TmdbPrewarmItemEntity::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val gson = Gson()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val inFlightEnrichmentKeys = Collections.synchronizedSet(mutableSetOf<String>())
    private val inFlightDynamicRecSeeds = Collections.synchronizedSet(mutableSetOf<String>())
    private val lastDynamicSeedRefreshMs = ConcurrentHashMap<String, Long>()
    private val lastDynamicProfileRefreshMs = ConcurrentHashMap<String, Long>()

    private val _profileState = MutableStateFlow(readStateSync(activeProfileId()))
    val profileState: StateFlow<TasteProfileState> = _profileState.asStateFlow()

    private val _tasteVersion = MutableStateFlow(0L)
    val tasteVersion: StateFlow<Long> = _tasteVersion.asStateFlow()

    init {
        // React immediately whenever the user switches household profiles (Main / Adult / Kids)
        repoScope.launch {
            profileRepository.activeProfile
                .map { normalizeProfileId(it.id) }
                .distinctUntilChanged()
                .collect { profileId ->
                    publishState(profileId = profileId, prewarmInProgress = false, bumpVersion = true)
                }
        }
    }

    private fun activeProfileId(): String =
        normalizeProfileId(profileRepository.activeProfile.value.id)

    fun isOnboardingResolved(): Boolean = _profileState.value.isOnboardingResolved

    private fun findProfileEntity(profileId: String): TasteProfileEntity? {
        val cleanId = normalizeProfileId(profileId)
        val expectedEntityId = profileEntityIdFor(cleanId)
        val byEntityId = runCatching { profileBox.get(expectedEntityId) }.getOrNull()
        if (byEntityId != null && matchesProfile(byEntityId.profileId, cleanId)) {
            return byEntityId
        }
        return runCatching {
            profileBox.all.firstOrNull { matchesProfile(it.profileId, cleanId) }
        }.getOrNull()
    }

    private fun findSignalsForProfile(profileId: String): List<TasteSignalEntity> {
        val cleanId = normalizeProfileId(profileId)
        return runCatching {
            signalBox.all.filter { matchesProfile(it.profileId, cleanId) }
        }.getOrDefault(emptyList())
    }

    private fun findPrewarmForProfile(profileId: String): List<TmdbPrewarmItemEntity> {
        val cleanId = normalizeProfileId(profileId)
        return runCatching {
            prewarmBox.all.filter {
                !SimilarTitlesRepository.isDetailCacheSource(it.sourceType) &&
                    matchesProfile(it.profileId, cleanId)
            }
        }.getOrDefault(emptyList())
    }

    private fun readStateSync(
        profileId: String = activeProfileId(),
        prewarmInProgress: Boolean = false
    ): TasteProfileState {
        val cleanId = normalizeProfileId(profileId)
        val entity = findProfileEntity(cleanId)
        val signalCount = findSignalsForProfile(cleanId).size
        val prewarmCount = findPrewarmForProfile(cleanId).size
        return TasteProfileState(
            profileId = cleanId,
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

    private fun publishState(
        profileId: String = activeProfileId(),
        prewarmInProgress: Boolean = _profileState.value.prewarmInProgress,
        bumpVersion: Boolean = true
    ) {
        val currentActive = activeProfileId()
        if (!normalizeProfileId(profileId).equals(currentActive, ignoreCase = true)) {
            return
        }
        _profileState.value = readStateSync(profileId = currentActive, prewarmInProgress = prewarmInProgress)
        if (bumpVersion) {
            _tasteVersion.value = System.currentTimeMillis()
        }
    }

    suspend fun getScoringSnapshot(profileId: String = activeProfileId()): TasteScoringSnapshot =
        withContext(Dispatchers.IO) {
            val cleanId = normalizeProfileId(profileId)
            val profile = findProfileEntity(cleanId)
            val signals = findSignalsForProfile(cleanId)
            val prewarm = findPrewarmForProfile(cleanId)
            val affinity = TasteScoringEngine.buildAffinityProfile(
                profile = profile,
                signals = signals,
                prewarmItems = prewarm
            )
            TasteScoringSnapshot(
                profileId = cleanId,
                profile = profile,
                signals = signals,
                prewarmItems = prewarm,
                affinityProfile = affinity
            )
        }

    /**
     * Completes onboarding for the active household profile, persists chosen genres/brands/seed titles,
     * and launches a non-blocking one-shot TMDB pre-warming pass (`recommendations`, `similar`, `discover`).
     */
    suspend fun completeOnboarding(
        selectedGenres: List<String>,
        selectedBrands: List<String>,
        seedTitles: List<TasteScoringEngine.OnboardingSeedTitle>
    ) = withContext(Dispatchers.IO) {
        val profileId = activeProfileId()
        val entityId = profileEntityIdFor(profileId)
        val now = System.currentTimeMillis()
        val existing = findProfileEntity(profileId)
        val updated = (existing ?: TasteProfileEntity(id = entityId, profileId = profileId)).copy(
            id = existing?.id ?: entityId,
            profileId = profileId,
            onboardingCompleted = true,
            onboardingSkipped = false,
            selectedGenresCsv = selectedGenres.distinct().joinToString(","),
            selectedBrandsCsv = selectedBrands.distinct().joinToString(","),
            selectedSeedTitlesJson = runCatching { gson.toJson(seedTitles) }.getOrDefault("[]"),
            updatedAtMs = now
        )
        profileBox.put(updated)

        // Replace previous onboarding_seed signals for THIS profile while preserving watch/favorite history
        runCatching {
            val oldSeeds = signalBox.query()
                .equal(
                    TasteSignalEntity_.signalType,
                    TasteScoringEngine.SIGNAL_ONBOARDING_SEED,
                    QueryBuilder.StringOrder.CASE_INSENSITIVE
                )
                .build().use { it.find() }
                .filter { matchesProfile(it.profileId, profileId) }
            if (oldSeeds.isNotEmpty()) signalBox.remove(oldSeeds)
        }

        seedTitles.take(5).forEach { seed ->
            val inferred = TasteScoringEngine.inferGenres(seed.title, seed.categoryName, seed.genresCsv)
            val brand = TasteScoringEngine.extractBrandKey(seed.title, seed.categoryName)
            signalBox.put(
                TasteSignalEntity(
                    profileId = profileId,
                    contentKey = "seed:${TasteScoringEngine.normalizeTitle(seed.title)}",
                    contentType = if (seed.mediaType == "tv") "series" else "movie",
                    title = seed.title,
                    categoryName = seed.categoryName,
                    genresCsv = (inferred + seed.genresCsv.split(",").map { it.trim() }.filter { it.isNotBlank() })
                        .distinct().joinToString(","),
                    brandKey = brand,
                    tmdbId = seed.tmdbId,
                    signalType = TasteScoringEngine.SIGNAL_ONBOARDING_SEED,
                    weight = TasteScoringEngine.WEIGHT_ONBOARDING_SEED,
                    createdAtMs = now
                )
            )
        }

        publishState(profileId = profileId, prewarmInProgress = true, bumpVersion = true)

        // Fire one-shot TMDB pre-warming asynchronously so user enters Home immediately
        repoScope.launch {
            runOneShotTmdbPrewarm(profileId, selectedGenres, seedTitles)
        }
    }

    suspend fun skipOnboarding() = withContext(Dispatchers.IO) {
        val profileId = activeProfileId()
        val entityId = profileEntityIdFor(profileId)
        val now = System.currentTimeMillis()
        val existing = findProfileEntity(profileId)
        val updated = (existing ?: TasteProfileEntity(id = entityId, profileId = profileId)).copy(
            id = existing?.id ?: entityId,
            profileId = profileId,
            onboardingSkipped = true,
            updatedAtMs = now
        )
        profileBox.put(updated)
        publishState(profileId = profileId, prewarmInProgress = false, bumpVersion = false)
    }

    /**
     * Allows re-running onboarding from Settings for the active profile while keeping watch/favorite history intact.
     */
    suspend fun resetOnboardingForRerun() = withContext(Dispatchers.IO) {
        val profileId = activeProfileId()
        val entityId = profileEntityIdFor(profileId)
        val now = System.currentTimeMillis()
        val existing = findProfileEntity(profileId)
        val updated = (existing ?: TasteProfileEntity(id = entityId, profileId = profileId)).copy(
            id = existing?.id ?: entityId,
            profileId = profileId,
            onboardingCompleted = false,
            onboardingSkipped = false,
            updatedAtMs = now
        )
        profileBox.put(updated)
        publishState(profileId = profileId, prewarmInProgress = false, bumpVersion = true)
    }

    /**
     * Records implicit watch-duration (`> 3 min`) and completion (`>= 85%`) taste signals for the
     * active profile, enriches missing genres via TMDB in the background, and triggers dynamic
     * TMDB `/recommendations` + `/similar` updates for this anchor title.
     */
    fun recordWatchSignalAsync(
        streamId: Long,
        contentType: String,
        title: String,
        categoryName: String = "",
        rawGenre: String = "",
        watchDurationMs: Long,
        totalDurationMs: Long,
        tmdbId: Int = 0
    ) {
        if (contentType == "live" || contentType == "catchup") return
        val qualifiesWatch = TasteScoringEngine.qualifiesForWatchSignal(watchDurationMs)
        val qualifiesComplete = TasteScoringEngine.qualifiesForCompletionSignal(watchDurationMs, totalDurationMs)
        if (!qualifiesWatch && !qualifiesComplete) return

        val profileId = activeProfileId()
        repoScope.launch {
            val key = TasteScoringEngine.contentKey(contentType, streamId)
            val inferredGenres = TasteScoringEngine.inferGenres(title, categoryName, rawGenre)
            val brand = TasteScoringEngine.extractBrandKey(title, categoryName)
            var changed = false

            if (qualifiesWatch) {
                changed = upsertSignal(
                    profileId = profileId,
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    categoryName = categoryName,
                    genresCsv = inferredGenres.joinToString(","),
                    brandKey = brand,
                    tmdbId = tmdbId,
                    signalType = TasteScoringEngine.SIGNAL_WATCH_3M,
                    weight = TasteScoringEngine.WEIGHT_WATCH_3M,
                    watchDurationMs = watchDurationMs
                ) || changed
            }
            if (qualifiesComplete) {
                changed = upsertSignal(
                    profileId = profileId,
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    categoryName = categoryName,
                    genresCsv = inferredGenres.joinToString(","),
                    brandKey = brand,
                    tmdbId = tmdbId,
                    signalType = TasteScoringEngine.SIGNAL_COMPLETED,
                    weight = TasteScoringEngine.WEIGHT_COMPLETED,
                    watchDurationMs = watchDurationMs
                ) || changed
            }

            if (changed) {
                trimSignalHistoryIfNeeded(profileId)
                publishState(profileId = profileId, bumpVersion = true)
            }

            val multiplier = if (qualifiesComplete) 1.45 else 1.20
            enrichAndRefreshDynamicRecommendationsAsync(
                profileId = profileId,
                streamId = streamId,
                contentKey = key,
                contentType = contentType,
                title = title,
                rawGenre = rawGenre,
                knownTmdbId = tmdbId,
                inferredGenres = inferredGenres,
                triggerDynamicRecs = true,
                signalMultiplier = multiplier,
                bypassMinInterval = qualifiesComplete
            )
        }
    }

    /**
     * Records explicit favorite / unfavorite signal for the active profile, enriches missing genres
     * via TMDB, and triggers background TMDB `/recommendations` + `/similar` when favorited.
     */
    fun recordFavoriteSignalAsync(
        streamId: Long,
        contentType: String,
        title: String,
        categoryName: String = "",
        rawGenre: String = "",
        isFavorite: Boolean,
        tmdbId: Int = 0
    ) {
        if (contentType == "live" || contentType == "catchup") return
        val profileId = activeProfileId()
        repoScope.launch {
            val key = TasteScoringEngine.contentKey(contentType, streamId)
            val inferredGenres = TasteScoringEngine.inferGenres(title, categoryName, rawGenre)
            if (isFavorite) {
                val brand = TasteScoringEngine.extractBrandKey(title, categoryName)
                upsertSignal(
                    profileId = profileId,
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    categoryName = categoryName,
                    genresCsv = inferredGenres.joinToString(","),
                    brandKey = brand,
                    tmdbId = tmdbId,
                    signalType = TasteScoringEngine.SIGNAL_FAVORITE,
                    weight = TasteScoringEngine.WEIGHT_FAVORITE,
                    watchDurationMs = 0L
                )
            } else {
                removeSignal(profileId, key, TasteScoringEngine.SIGNAL_FAVORITE)
            }
            trimSignalHistoryIfNeeded(profileId)
            publishState(profileId = profileId, bumpVersion = true)

            if (isFavorite) {
                enrichAndRefreshDynamicRecommendationsAsync(
                    profileId = profileId,
                    streamId = streamId,
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    rawGenre = rawGenre,
                    knownTmdbId = tmdbId,
                    inferredGenres = inferredGenres,
                    triggerDynamicRecs = true,
                    signalMultiplier = 1.40,
                    bypassMinInterval = true
                )
            }
        }
    }

    /**
     * Records explicit skip / dismiss negative signal for the active profile so the item is demoted
     * or hidden from recommendations, and enriches missing genre metadata so negative genre preference
     * is accurately captured.
     */
    fun recordSkipOrDismissAsync(
        streamId: Long,
        contentType: String,
        title: String,
        categoryName: String = "",
        rawGenre: String = "",
        tmdbId: Int = 0
    ) {
        if (contentType == "live" || contentType == "catchup") return
        val profileId = activeProfileId()
        repoScope.launch {
            val key = TasteScoringEngine.contentKey(contentType, streamId)
            val inferredGenres = TasteScoringEngine.inferGenres(title, categoryName, rawGenre)
            val brand = TasteScoringEngine.extractBrandKey(title, categoryName)
            upsertSignal(
                profileId = profileId,
                contentKey = key,
                contentType = contentType,
                title = title,
                categoryName = categoryName,
                genresCsv = inferredGenres.joinToString(","),
                brandKey = brand,
                tmdbId = tmdbId,
                signalType = TasteScoringEngine.SIGNAL_SKIP,
                weight = TasteScoringEngine.WEIGHT_SKIP,
                watchDurationMs = 0L
            )
            trimSignalHistoryIfNeeded(profileId)
            publishState(profileId = profileId, bumpVersion = true)

            // Enrich missing genre metadata on skip so negative genre affinity stays accurate (no rec fetch)
            if (inferredGenres.isEmpty()) {
                enrichAndRefreshDynamicRecommendationsAsync(
                    profileId = profileId,
                    streamId = streamId,
                    contentKey = key,
                    contentType = contentType,
                    title = title,
                    rawGenre = rawGenre,
                    knownTmdbId = tmdbId,
                    inferredGenres = inferredGenres,
                    triggerDynamicRecs = false,
                    signalMultiplier = 1.0,
                    bypassMinInterval = false
                )
            }
        }
    }

    private fun upsertSignal(
        profileId: String,
        contentKey: String,
        contentType: String,
        title: String,
        categoryName: String,
        genresCsv: String,
        brandKey: String,
        tmdbId: Int,
        signalType: String,
        weight: Double,
        watchDurationMs: Long
    ): Boolean {
        val cleanProfile = normalizeProfileId(profileId)
        val existing = runCatching {
            signalBox.query()
                .equal(TasteSignalEntity_.contentKey, contentKey, QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .equal(TasteSignalEntity_.signalType, signalType, QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .build().use { it.find() }
                .firstOrNull { matchesProfile(it.profileId, cleanProfile) }
        }.getOrNull()

        val now = System.currentTimeMillis()
        if (existing != null) {
            if (signalType == TasteScoringEngine.SIGNAL_WATCH_3M &&
                now - existing.createdAtMs < 60_000L &&
                existing.watchDurationMs >= watchDurationMs
            ) {
                return false
            }
            existing.profileId = cleanProfile
            existing.title = title.ifBlank { existing.title }
            existing.categoryName = categoryName.ifBlank { existing.categoryName }
            if (genresCsv.isNotBlank()) {
                val mergedGenres = (
                    existing.genresCsv.split(",") + genresCsv.split(",")
                    ).map { it.trim().lowercase(Locale.ROOT) }
                    .filter { it.isNotBlank() }
                    .distinct()
                existing.genresCsv = mergedGenres.joinToString(",")
            }
            existing.brandKey = brandKey.ifBlank { existing.brandKey }
            if (tmdbId > 0) existing.tmdbId = tmdbId
            existing.weight = weight
            existing.watchDurationMs = maxOf(existing.watchDurationMs, watchDurationMs)
            existing.createdAtMs = now
            signalBox.put(existing)
            return true
        }

        signalBox.put(
            TasteSignalEntity(
                profileId = cleanProfile,
                contentKey = contentKey,
                contentType = contentType,
                title = title,
                categoryName = categoryName,
                genresCsv = genresCsv,
                brandKey = brandKey,
                tmdbId = tmdbId,
                signalType = signalType,
                weight = weight,
                watchDurationMs = watchDurationMs,
                createdAtMs = now
            )
        )
        return true
    }

    private fun removeSignal(profileId: String, contentKey: String, signalType: String) {
        val cleanProfile = normalizeProfileId(profileId)
        runCatching {
            val matches = signalBox.query()
                .equal(TasteSignalEntity_.contentKey, contentKey, QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .equal(TasteSignalEntity_.signalType, signalType, QueryBuilder.StringOrder.CASE_INSENSITIVE)
                .build().use { it.find() }
                .filter { matchesProfile(it.profileId, cleanProfile) }
            if (matches.isNotEmpty()) signalBox.remove(matches)
        }
    }

    private fun trimSignalHistoryIfNeeded(profileId: String) {
        val cleanProfile = normalizeProfileId(profileId)
        runCatching {
            val profileSignals = findSignalsForProfile(cleanProfile)
            if (profileSignals.size > MAX_SIGNALS_PER_PROFILE) {
                val excess = profileSignals.size - MAX_SIGNALS_PER_PROFILE
                val oldest = profileSignals.sortedBy { it.createdAtMs }.take(excess)
                if (oldest.isNotEmpty()) signalBox.remove(oldest)
            }
        }
    }

    private fun trimPrewarmCacheIfNeeded(profileId: String) {
        val cleanProfile = normalizeProfileId(profileId)
        runCatching {
            val rows = findPrewarmForProfile(cleanProfile)
            if (rows.size > MAX_PREWARM_ITEMS_PER_PROFILE) {
                val now = System.currentTimeMillis()
                val sortedToKeep = rows.sortedByDescending { row ->
                    val sourceBonus = when (row.sourceType) {
                        TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS -> 1.3
                        TasteScoringEngine.SOURCE_RECOMMENDATIONS -> 1.15
                        TasteScoringEngine.SOURCE_DYNAMIC_SIMILAR -> 1.0
                        else -> 0.85
                    }
                    val ageDays = ((now - row.cachedAtMs).coerceAtLeast(0L)).toDouble() / (24.0 * 60.0 * 60.0 * 1000.0)
                    (row.relevanceScore * sourceBonus) / (1.0 + ageDays * 0.03)
                }
                val toRemove = sortedToKeep.drop(MAX_PREWARM_ITEMS_PER_PROFILE)
                if (toRemove.isNotEmpty()) prewarmBox.remove(toRemove)
            }
        }
    }

    /**
     * Coalesced background pass triggered by watched/completed/favorited/skipped titles:
     * 1. Resolves missing TMDB ID, real TMDB `genre_ids`, and `original_language` (updating both
     *    the persisted [TasteSignalEntity] and local ObjectBox [Movie]/[Series] if missing).
     * 2. For positive signals (`watch_3m`, `completed`, `favorite`), calls TMDB `/recommendations`
     *    and `/similar` (with 24h per-seed cooldown) to continuously evolve Home recommendations.
     */
    private fun enrichAndRefreshDynamicRecommendationsAsync(
        profileId: String,
        streamId: Long,
        contentKey: String,
        contentType: String,
        title: String,
        rawGenre: String,
        knownTmdbId: Int,
        inferredGenres: Set<String>,
        triggerDynamicRecs: Boolean,
        signalMultiplier: Double,
        bypassMinInterval: Boolean
    ) {
        val cleanProfile = normalizeProfileId(profileId)
        val isSeries = contentType.equals("series", ignoreCase = true) ||
            contentType.equals("series_episode", ignoreCase = true) ||
            contentType.equals("tv", ignoreCase = true)
        val mediaType = if (isSeries) "tv" else "movie"
        val enrichGateKey = "$cleanProfile|$contentKey"
        val now = System.currentTimeMillis()

        val needsDynamicRecs = triggerDynamicRecs && shouldRefreshDynamicSeed(
            profileId = cleanProfile,
            seedContentKey = contentKey,
            nowMs = now,
            bypassMinInterval = bypassMinInterval
        )
        val needsGenreEnrichment = inferredGenres.isEmpty() || knownTmdbId <= 0 || rawGenre.isBlank()

        if (!needsDynamicRecs && !needsGenreEnrichment) return
        if (!inFlightEnrichmentKeys.add(enrichGateKey)) return

        repoScope.launch {
            try {
                val apiKey = resolveTmdbApiKey()
                if (apiKey.isBlank()) return@launch

                val meta = resolveTmdbMetaForItem(
                    apiKey = apiKey,
                    isSeries = isSeries,
                    title = title,
                    knownTmdbId = knownTmdbId
                ) ?: return@launch

                var stateChanged = false

                // 1. Update persisted TasteSignalEntity rows with language-aware TMDB genres + tmdbId
                val tmdbGenreKeys = TasteScoringEngine.tmdbGenresToKeys(meta.genreIds, meta.originalLanguage)
                val mergedGenreKeys = (inferredGenres + tmdbGenreKeys).distinct()
                if (mergedGenreKeys.isNotEmpty() || meta.tmdbId > 0 || meta.originalLanguage.isNotBlank()) {
                    val updatedSignals = runCatching {
                        signalBox.query()
                            .equal(TasteSignalEntity_.contentKey, contentKey, QueryBuilder.StringOrder.CASE_INSENSITIVE)
                            .build().use { it.find() }
                            .filter { matchesProfile(it.profileId, cleanProfile) }
                    }.getOrDefault(emptyList())

                    if (updatedSignals.isNotEmpty()) {
                        updatedSignals.forEach { sig ->
                            val merged = (
                                sig.genresCsv.split(",")
                                    .map { it.trim().lowercase(Locale.ROOT) }
                                    .filter { it.isNotBlank() } + mergedGenreKeys
                                ).distinct()
                            sig.genresCsv = merged.joinToString(",")
                            if (meta.tmdbId > 0) sig.tmdbId = meta.tmdbId
                            if (meta.originalLanguage.isNotBlank()) sig.originalLanguage = meta.originalLanguage
                        }
                        signalBox.put(updatedSignals)
                        stateChanged = true
                    }
                }

                // 2. Write back resolved tmdbId + genre names onto local Movie/Series entity if missing
                writeBackTmdbMetadataToCatalog(
                    streamId = streamId,
                    isSeries = isSeries,
                    meta = meta
                )

                // 3. Dynamically pull TMDB /recommendations + /similar for this anchor title
                if (needsDynamicRecs && meta.tmdbId > 0) {
                    val seedGateKey = "$cleanProfile|$contentKey"
                    if (inFlightDynamicRecSeeds.add(seedGateKey)) {
                        try {
                            val (recs, sims) = coroutineScope {
                                val recsDef = async {
                                    runCatching {
                                        if (isSeries) {
                                            tmdbApiService.getTvRecommendations(meta.tmdbId, apiKey).results
                                        } else {
                                            tmdbApiService.getMovieRecommendations(meta.tmdbId, apiKey).results
                                        }
                                    }.getOrDefault(emptyList())
                                }
                                val simsDef = async {
                                    runCatching {
                                        if (isSeries) {
                                            tmdbApiService.getSimilarTv(meta.tmdbId, apiKey).results
                                        } else {
                                            tmdbApiService.getSimilarMovies(meta.tmdbId, apiKey).results
                                        }
                                    }.getOrDefault(emptyList())
                                }
                                recsDef.await() to simsDef.await()
                            }

                            val freshEntities = buildDynamicTmdbEntities(
                                profileId = cleanProfile,
                                seedContentKey = contentKey,
                                seedTmdbId = meta.tmdbId,
                                mediaType = mediaType,
                                signalMultiplier = signalMultiplier,
                                recommendations = recs,
                                similar = sims,
                                nowMs = System.currentTimeMillis()
                            )

                            if (freshEntities.isNotEmpty()) {
                                upsertDynamicPrewarmEntities(cleanProfile, contentKey, freshEntities)
                                trimPrewarmCacheIfNeeded(cleanProfile)
                                stateChanged = true
                                Log.d(
                                    TAG,
                                    "Dynamic TMDB refresh cached ${freshEntities.size} recs for profile=$cleanProfile seed=$contentKey (tmdbId=${meta.tmdbId})"
                                )
                            }

                            val finishedAt = System.currentTimeMillis()
                            lastDynamicSeedRefreshMs[seedGateKey] = finishedAt
                            lastDynamicProfileRefreshMs[cleanProfile] = finishedAt
                        } finally {
                            inFlightDynamicRecSeeds.remove(seedGateKey)
                        }
                    }
                }

                if (stateChanged) {
                    publishState(profileId = cleanProfile, bumpVersion = true)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Background TMDB enrichment/recs failed gracefully for '$title': ${e.message}")
            } finally {
                inFlightEnrichmentKeys.remove(enrichGateKey)
            }
        }
    }

    private fun shouldRefreshDynamicSeed(
        profileId: String,
        seedContentKey: String,
        nowMs: Long,
        bypassMinInterval: Boolean
    ): Boolean {
        val seedGateKey = "$profileId|$seedContentKey"
        val lastSeedMs = lastDynamicSeedRefreshMs[seedGateKey]
        if (lastSeedMs != null && (nowMs - lastSeedMs) < DYNAMIC_REC_SEED_COOLDOWN_MS) {
            return false
        }
        if (!bypassMinInterval) {
            val lastProfileMs = lastDynamicProfileRefreshMs[profileId]
            if (lastProfileMs != null && (nowMs - lastProfileMs) < DYNAMIC_REC_MIN_INTERVAL_MS) {
                return false
            }
        }
        // Check persisted ObjectBox cache so app restarts respect the 24h per-seed cooldown
        val cachedRecent = runCatching {
            findPrewarmForProfile(profileId).any {
                it.seedContentKey.equals(seedContentKey, ignoreCase = true) &&
                    (nowMs - it.cachedAtMs) < DYNAMIC_REC_SEED_COOLDOWN_MS
            }
        }.getOrDefault(false)
        if (cachedRecent) {
            lastDynamicSeedRefreshMs[seedGateKey] = nowMs
            return false
        }
        return true
    }

    private suspend fun resolveTmdbMetaForItem(
        apiKey: String,
        isSeries: Boolean,
        title: String,
        knownTmdbId: Int
    ): ResolvedTmdbMeta? {
        // Prefer direct TMDB details lookup when tmdbId is already known
        if (knownTmdbId > 0) {
            val details = runCatching {
                if (isSeries) {
                    tmdbApiService.getTvDetails(knownTmdbId, apiKey)
                } else {
                    tmdbApiService.getMovieDetails(knownTmdbId, apiKey)
                }
            }.getOrNull()
            if (details != null && details.id > 0) {
                return ResolvedTmdbMeta(
                    tmdbId = details.id,
                    genreIds = details.genres.map { it.id },
                    genreNames = details.genres.map { it.name }.filter { it.isNotBlank() },
                    originalLanguage = details.original_language?.trim()?.lowercase(Locale.ROOT).orEmpty()
                )
            }
        }

        // Fall back to search by normalized title
        val cleanQuery = TasteScoringEngine.normalizeTitle(title).ifBlank { title.trim() }
        if (cleanQuery.length < 2) return null
        val hit = runCatching {
            if (isSeries) {
                tmdbApiService.searchTv(apiKey, cleanQuery).results.firstOrNull()
            } else {
                tmdbApiService.searchMovie(apiKey, cleanQuery).results.firstOrNull()
            }
        }.getOrNull() ?: return null

        if (hit.id <= 0) return null
        return ResolvedTmdbMeta(
            tmdbId = hit.id,
            genreIds = hit.genre_ids,
            genreNames = emptyList(),
            originalLanguage = hit.original_language?.trim()?.lowercase(Locale.ROOT).orEmpty()
        )
    }

    private fun writeBackTmdbMetadataToCatalog(
        streamId: Long,
        isSeries: Boolean,
        meta: ResolvedTmdbMeta
    ) {
        if (streamId <= 0L) return
        val formattedGenre = meta.genreNames
            .takeIf { it.isNotEmpty() }
            ?.joinToString(", ")
            ?: TasteScoringEngine.tmdbGenresToKeys(meta.genreIds, meta.originalLanguage)
                .mapNotNull { key -> TasteScoringEngine.GENRE_OPTIONS.firstOrNull { it.key == key }?.labelEn }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")

        runCatching {
            if (isSeries) {
                val series = seriesBox.get(streamId) ?: return@runCatching
                var dirty = false
                if (series.tmdbId <= 0L && meta.tmdbId > 0) {
                    series.tmdbId = meta.tmdbId.toLong()
                    dirty = true
                }
                if (series.genre.isNullOrBlank() && !formattedGenre.isNullOrBlank()) {
                    series.genre = formattedGenre
                    dirty = true
                }
                if (dirty) seriesBox.put(series)
            } else {
                val movie = movieBox.get(streamId) ?: return@runCatching
                var dirty = false
                if (movie.tmdbId <= 0L && meta.tmdbId > 0) {
                    movie.tmdbId = meta.tmdbId.toLong()
                    dirty = true
                }
                if (movie.genre.isNullOrBlank() && !formattedGenre.isNullOrBlank()) {
                    movie.genre = formattedGenre
                    dirty = true
                }
                if (dirty) movieBox.put(movie)
            }
        }
    }

    private fun upsertDynamicPrewarmEntities(
        profileId: String,
        seedContentKey: String,
        freshEntities: List<TmdbPrewarmItemEntity>
    ) {
        val cleanProfile = normalizeProfileId(profileId)
        val existingRows = findPrewarmForProfile(cleanProfile)

        // Remove stale rows produced by this exact seed before inserting refreshed ones
        val staleSeedRows = existingRows.filter {
            it.seedContentKey.equals(seedContentKey, ignoreCase = true)
        }
        if (staleSeedRows.isNotEmpty()) {
            prewarmBox.remove(staleSeedRows)
        }

        val remainingByKey = existingRows
            .filterNot { it.seedContentKey.equals(seedContentKey, ignoreCase = true) }
            .associateBy { "${it.mediaType}_${it.tmdbId}" }

        val toPut = ArrayList<TmdbPrewarmItemEntity>(freshEntities.size)
        for (fresh in freshEntities) {
            val lookupKey = "${fresh.mediaType}_${fresh.tmdbId}"
            val prev = remainingByKey[lookupKey]
            if (prev != null) {
                // Boost consensus when multiple watched seeds recommend the same TMDB title!
                prev.profileId = cleanProfile
                prev.sourceType = TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS
                prev.seedContentKey = seedContentKey
                prev.relevanceScore = (maxOf(prev.relevanceScore, fresh.relevanceScore) + 0.35).coerceAtMost(3.0)
                if (prev.originalLanguage.isBlank() && fresh.originalLanguage.isNotBlank()) {
                    prev.originalLanguage = fresh.originalLanguage
                }
                if (fresh.voteCount > prev.voteCount) {
                    prev.voteCount = fresh.voteCount
                }
                if (fresh.genreIdsCsv.isNotBlank() && prev.genreIdsCsv.isBlank()) {
                    prev.genreIdsCsv = fresh.genreIdsCsv
                }
                prev.cachedAtMs = fresh.cachedAtMs
                toPut.add(prev)
            } else {
                toPut.add(fresh)
            }
        }
        if (toPut.isNotEmpty()) {
            prewarmBox.put(toPut)
        }
    }

    /**
     * One-shot TMDB pre-warming pass executed once after onboarding finishes for [profileId]:
     * 1. Resolves picked seed titles to TMDB IDs (if not already populated).
     * 2. Calls `/recommendations` and `/similar` for each resolved seed title.
     * 3. Calls `/discover/movie` and `/discover/tv` for selected genres / regional languages (`tr`, `ar`).
     * 4. Deduplicates and persists results into ObjectBox [TmdbPrewarmItemEntity] scoped to [profileId].
     */
    suspend fun runOneShotTmdbPrewarm(
        profileId: String = activeProfileId(),
        selectedGenres: List<String>,
        seedTitles: List<TasteScoringEngine.OnboardingSeedTitle>
    ) = withContext(Dispatchers.IO) {
        val cleanProfile = normalizeProfileId(profileId)
        val apiKey = resolveTmdbApiKey()
        if (apiKey.isBlank()) {
            publishState(profileId = cleanProfile, prewarmInProgress = false, bumpVersion = false)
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
                val weightedRating = TasteScoringEngine.bayesianRating(res.vote_average, res.vote_count)
                val ratingBonus = (weightedRating / 10.0).coerceIn(0.0, 1.0) * 0.25
                val lang = res.original_language?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val boostedRelevance = if (existing != null) {
                    existing.relevanceScore + (relevance + ratingBonus) * 0.5
                } else {
                    relevance + ratingBonus
                }
                collected[key] = TmdbPrewarmItemEntity(
                    profileId = cleanProfile,
                    tmdbId = res.id,
                    mediaType = mediaType,
                    sourceType = existing?.sourceType ?: sourceType,
                    seedContentKey = existing?.seedContentKey.orEmpty(),
                    normalizedTitle = TasteScoringEngine.normalizeTitle(rawTitle),
                    title = rawTitle,
                    originalTitle = (res.original_title ?: res.original_name ?: rawTitle).trim(),
                    originalLanguage = existing?.originalLanguage?.takeIf { it.isNotBlank() } ?: lang,
                    posterPath = res.poster_path.orEmpty(),
                    backdropPath = res.backdrop_path.orEmpty(),
                    genreIdsCsv = res.genre_ids.joinToString(","),
                    voteAverage = res.vote_average,
                    voteCount = maxOf(existing?.voteCount ?: 0, res.vote_count),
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
                                rec.results.take(12).forEach {
                                    recordResult(it, seed.mediaType, TasteScoringEngine.SOURCE_RECOMMENDATIONS, 1.3)
                                }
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
                                sim.results.take(10).forEach {
                                    recordResult(it, seed.mediaType, TasteScoringEngine.SOURCE_SIMILAR, 1.0)
                                }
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
                                resp.results.take(20).forEach {
                                    recordResult(it, "movie", TasteScoringEngine.SOURCE_DISCOVER, 0.9)
                                }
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
                                resp.results.take(20).forEach {
                                    recordResult(it, "tv", TasteScoringEngine.SOURCE_DISCOVER, 0.9)
                                }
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
                                resp.results.take(15).forEach {
                                    recordResult(it, "tv", TasteScoringEngine.SOURCE_DISCOVER, 1.1)
                                }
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
                                resp.results.take(15).forEach {
                                    recordResult(it, "tv", TasteScoringEngine.SOURCE_DISCOVER, 1.1)
                                }
                            }
                        }
                    }
                }
            }

            // Step 4: Replace ONLY onboarding pre-warm rows for THIS profile (preserve dynamic recs & other profiles)
            val topItems = collected.values
                .sortedByDescending { it.relevanceScore }
                .take(MAX_PREWARM_ITEMS_PER_PROFILE)

            if (topItems.isNotEmpty()) {
                val existingOnboardingRows = findPrewarmForProfile(cleanProfile).filter {
                    it.sourceType != TasteScoringEngine.SOURCE_DYNAMIC_RECOMMENDATIONS &&
                        it.sourceType != TasteScoringEngine.SOURCE_DYNAMIC_SIMILAR
                }
                if (existingOnboardingRows.isNotEmpty()) {
                    prewarmBox.remove(existingOnboardingRows)
                }
                prewarmBox.put(topItems)
                trimPrewarmCacheIfNeeded(cleanProfile)
            }

            val existingProfile = findProfileEntity(cleanProfile)
            if (existingProfile != null) {
                existingProfile.prewarmCompletedAtMs = now
                existingProfile.updatedAtMs = now
                profileBox.put(existingProfile)
            }
            Log.d(TAG, "One-shot TMDB pre-warming cached ${topItems.size} items for profile=$cleanProfile")
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "One-shot TMDB pre-warming failed gracefully: ${e.message}")
        } finally {
            publishState(profileId = cleanProfile, prewarmInProgress = false, bumpVersion = true)
        }
    }

    private suspend fun resolveTmdbApiKey(): String {
        return runCatching { configRepository.ensureTmdbApiKey() }.getOrNull()?.trim().orEmpty()
    }
}
