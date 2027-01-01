package com.eliteprime.app.data.personalization

import com.eliteprime.app.data.local.entity.TasteProfileEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure, JVM-testable local personalization & taste scoring engine.
 *
 * Ranks items inside shelves (`Continue Watching`, `Because You Watched`, Turkish/Khaliji/Arabic drama,
 * and Movies) using per-profile ObjectBox signals plus onboarding & dynamic TMDB `/recommendations`
 * matches, while NEVER overriding Cloudflare's `home_row_order_json` or `brand_cards` ordering.
 *
 * Hardening properties:
 * - Language-aware TMDB genre mapping (prevents English Drama `18` from inflating Turkish/Arabic buckets).
 * - Deduplicated TMDB match boost (`max(idBoost, titleBoost)` — no `tmdbId + title` double-counting).
 * - Sublinear log-damped genre & brand affinity weights with caps (prevents runaway domination).
 * - Normalized multi-genre scoring (`1 / sqrt(n)`) so genre-stuffed titles don't unfairly outrank focused hits.
 * - Bayesian confidence-weighted rating tie-breaker (`vote_average` + `vote_count`).
 * - Normalized-title deduplication & per-primary-genre diversity cap in `selectBecauseYouWatched`.
 */
object TasteScoringEngine {

    // ---- Signal types & thresholds ----
    const val SIGNAL_ONBOARDING_SEED = "onboarding_seed"
    const val SIGNAL_WATCH_3M = "watch_3m"
    const val SIGNAL_COMPLETED = "completed"
    const val SIGNAL_FAVORITE = "favorite"
    const val SIGNAL_SKIP = "skip"

    // ---- TMDB Cache source types ----
    const val SOURCE_DYNAMIC_RECOMMENDATIONS = "dynamic_recommendations"
    const val SOURCE_DYNAMIC_SIMILAR = "dynamic_similar"
    const val SOURCE_RECOMMENDATIONS = "recommendations"
    const val SOURCE_SIMILAR = "similar"
    const val SOURCE_DISCOVER = "discover"

    /** Strict `> 3 min` threshold for implicit watch-duration taste signals. */
    const val WATCH_SIGNAL_MIN_DURATION_MS = 3L * 60L * 1000L // 180,000 ms
    const val COMPLETION_RATIO_THRESHOLD = 0.85

    const val WEIGHT_ONBOARDING_SEED = 4.0
    const val WEIGHT_FAVORITE = 3.5
    const val WEIGHT_COMPLETED = 3.0
    const val WEIGHT_WATCH_3M = 2.0
    const val WEIGHT_SKIP = -3.5

    private const val DECAY_HALF_LIFE_DAYS = 30.0
    private const val DYNAMIC_REC_HALF_LIFE_DAYS = 45.0
    private const val DIRECT_SKIP_PENALTY = -50.0
    private const val MAX_DAMPED_GENRE_WEIGHT = 9.0
    private const val MAX_DAMPED_BRAND_WEIGHT = 8.0
    private const val BAYESIAN_PRIOR_MEAN = 6.5
    private const val BAYESIAN_MIN_VOTES = 25.0
    private const val DEFAULT_MAX_PER_GENRE_DIVERSITY = 6

    data class TasteOption(
        val key: String,
        val labelEn: String,
        val labelAr: String,
        val tmdbMovieGenreId: Int? = null,
        val tmdbTvGenreId: Int? = null,
        val originalLanguage: String? = null,
        val keywords: List<String> = emptyList()
    )

    val GENRE_OPTIONS: List<TasteOption> = listOf(
        TasteOption(
            key = "turkish_drama",
            labelEn = "Turkish Drama",
            labelAr = "دراما تركية",
            tmdbMovieGenreId = 18,
            tmdbTvGenreId = 18,
            originalLanguage = "tr",
            keywords = listOf("turkish", "turk", "تركي", "تركية", "تركى", "قصة عشق", "osman", "kurulus", "ertugrul")
        ),
        TasteOption(
            key = "arabic_khaliji",
            labelEn = "Arabic & Khaliji",
            labelAr = "عربي وخليجي",
            tmdbMovieGenreId = 18,
            tmdbTvGenreId = 18,
            originalLanguage = "ar",
            keywords = listOf("arabic", "khaliji", "khaleeji", "egyptian", "syrian", "ramadan", "عربي", "عربية", "خليجي", "خليجية", "مصري", "سوري", "رمضان", "مسلسلات عربية")
        ),
        TasteOption(
            key = "action",
            labelEn = "Action",
            labelAr = "أكشن",
            tmdbMovieGenreId = 28,
            tmdbTvGenreId = 10759,
            keywords = listOf("action", "أكشن", "اكشن", "adventure", "مغامرة")
        ),
        TasteOption(
            key = "drama",
            labelEn = "Drama",
            labelAr = "دراما",
            tmdbMovieGenreId = 18,
            tmdbTvGenreId = 18,
            keywords = listOf("drama", "دراما")
        ),
        TasteOption(
            key = "comedy",
            labelEn = "Comedy",
            labelAr = "كوميديا",
            tmdbMovieGenreId = 35,
            tmdbTvGenreId = 35,
            keywords = listOf("comedy", "كوميد", "كوميدي")
        ),
        TasteOption(
            key = "crime",
            labelEn = "Crime & Mystery",
            labelAr = "جريمة وغموض",
            tmdbMovieGenreId = 80,
            tmdbTvGenreId = 80,
            keywords = listOf("crime", "mystery", "جريمة", "غموض", "detective")
        ),
        TasteOption(
            key = "thriller",
            labelEn = "Thriller & Horror",
            labelAr = "إثارة ورعب",
            tmdbMovieGenreId = 53,
            tmdbTvGenreId = 9648,
            keywords = listOf("thriller", "horror", "إثارة", "اثارة", "رعب")
        ),
        TasteOption(
            key = "scifi",
            labelEn = "Sci-Fi & Fantasy",
            labelAr = "خيال علمي",
            tmdbMovieGenreId = 878,
            tmdbTvGenreId = 10765,
            keywords = listOf("sci-fi", "scifi", "science fiction", "fantasy", "خيال", "فانتازيا")
        ),
        TasteOption(
            key = "romance",
            labelEn = "Romance",
            labelAr = "رومانسي",
            tmdbMovieGenreId = 10749,
            tmdbTvGenreId = 10749,
            keywords = listOf("romance", "romantic", "رومانسي", "رومانسية", "حب")
        ),
        TasteOption(
            key = "family",
            labelEn = "Family & Kids",
            labelAr = "عائلي وأطفال",
            tmdbMovieGenreId = 10751,
            tmdbTvGenreId = 10751,
            keywords = listOf("family", "animation", "kids", "anime", "عائلي", "أطفال", "اطفال", "أنمي", "انمي", "كرتون")
        )
    )

    val BRAND_OPTIONS: List<TasteOption> = listOf(
        TasteOption("netflix", "Netflix", "نتفليكس", keywords = listOf("netflix", "نتفليكس", "نتفلكس")),
        TasteOption("shahid", "Shahid VIP", "شاهد VIP", keywords = listOf("shahid", "شاهد", "mbc")),
        TasteOption("osn", "OSN+", "OSN+", keywords = listOf("osn")),
        TasteOption("disney", "Disney+", "ديزني+", keywords = listOf("disney", "ديزني", "pixar", "marvel")),
        TasteOption("apple_tv", "Apple TV+", "آبل TV+", keywords = listOf("apple", "apple tv", "appletv")),
        TasteOption("amazon", "Prime Video", "أمازون برايم", keywords = listOf("amazon", "prime", "أمازون")),
        TasteOption("hbo", "HBO / Max", "HBO / Max", keywords = listOf("hbo", "max")),
        TasteOption("turkish_ott", "Turkish VIP", "تركي VIP", keywords = listOf("turkish", "turk", "تركي", "قصة عشق", "atv", "trt", "show tv")),
        TasteOption("bein", "beIN", "بي إن", keywords = listOf("bein", "be in", "بي ان")),
        TasteOption("tod", "TOD", "TOD", keywords = listOf("tod"))
    )

    data class OnboardingSeedTitle(
        val title: String,
        val mediaType: String = "movie", // "movie" | "tv"
        val tmdbId: Int = 0,
        val posterUrl: String = "",
        val categoryName: String = "",
        val genresCsv: String = ""
    )

    /** Curated fallback seed titles shown if the user's IPTV catalog is still syncing. */
    val FALLBACK_SEED_TITLES: List<OnboardingSeedTitle> = listOf(
        OnboardingSeedTitle("Kurulus Osman", "tv", 95479, genresCsv = "turkish_drama,action,drama"),
        OnboardingSeedTitle("Al Hayba", "tv", 72637, genresCsv = "arabic_khaliji,drama,crime"),
        OnboardingSeedTitle("Money Heist", "tv", 71446, genresCsv = "crime,thriller,drama", categoryName = "Netflix"),
        OnboardingSeedTitle("Breaking Bad", "tv", 1396, genresCsv = "crime,drama,thriller"),
        OnboardingSeedTitle("Stranger Things", "tv", 66732, genresCsv = "scifi,thriller,drama", categoryName = "Netflix"),
        OnboardingSeedTitle("The Godfather", "movie", 238, genresCsv = "crime,drama"),
        OnboardingSeedTitle("Interstellar", "movie", 157336, genresCsv = "scifi,drama"),
        OnboardingSeedTitle("Inception", "movie", 27205, genresCsv = "action,scifi,thriller"),
        OnboardingSeedTitle("John Wick", "movie", 245891, genresCsv = "action,thriller"),
        OnboardingSeedTitle("Yali Capkini", "tv", 210757, genresCsv = "turkish_drama,romance,drama"),
        OnboardingSeedTitle("Squid Game", "tv", 93405, genresCsv = "thriller,drama", categoryName = "Netflix"),
        OnboardingSeedTitle("Inside Out", "movie", 150540, genresCsv = "family,comedy", categoryName = "Disney+")
    )

    data class CandidateDescriptor(
        val contentKey: String,
        val contentType: String, // "movie" | "series"
        val title: String,
        val categoryName: String = "",
        val genreText: String = "",
        val tmdbId: Int = 0,
        val rating: Double = 0.0,
        val tmdbGenreIds: List<Int> = emptyList(),
        val originalLanguage: String = "",
        val voteCount: Int = 0
    )

    data class AffinityProfile(
        val genreWeights: Map<String, Double>,
        val brandWeights: Map<String, Double>,
        val prewarmByTmdbId: Map<Int, Double>,
        val prewarmByNormalizedTitle: Map<String, Double>,
        val skippedKeys: Set<String>,
        val positiveSeedTitles: List<String>,
        val anchorTitle: String?,
        val hasPersonalizationData: Boolean,
        val prewarmGenresByTmdbId: Map<Int, Set<String>> = emptyMap(),
        val prewarmGenresByTitle: Map<String, Set<String>> = emptyMap(),
        val prewarmVoteMetaByTmdbId: Map<Int, Pair<Double, Int>> = emptyMap(),
        val prewarmVoteMetaByTitle: Map<String, Pair<Double, Int>> = emptyMap(),
        val completedKeys: Set<String> = emptySet()
    )

    fun contentKey(contentType: String, streamId: Long): String {
        val normalizedType = when (contentType.lowercase()) {
            "series", "series_episode", "tv" -> "series"
            else -> "movie"
        }
        return "$normalizedType:$streamId"
    }

    fun qualifiesForWatchSignal(watchDurationMs: Long): Boolean =
        watchDurationMs > WATCH_SIGNAL_MIN_DURATION_MS

    fun qualifiesForCompletionSignal(watchDurationMs: Long, totalDurationMs: Long): Boolean {
        if (totalDurationMs <= 0L || watchDurationMs <= 0L) return false
        return (watchDurationMs.toDouble() / totalDurationMs.toDouble()) >= COMPLETION_RATIO_THRESHOLD
    }

    fun normalizeTitle(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("\\[[^]]*]"), " ")
            .replace(Regex("\\((?:19|20)\\d{2}\\)"), " ")
            .replace(Regex("(?i)\\b(?:4k|uhd|fhd|hd|sd|hevc|h265|h264|1080p|720p|2160p|multi|sub|dub|ar|en|tr|vip|top)\\b"), " ")
            .replace(Regex("[|\\-_:•·]+"), " ")
            .lowercase()
            .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun extractBrandKey(title: String, categoryName: String): String {
        val haystack = "$categoryName $title".lowercase()
        for (brand in BRAND_OPTIONS) {
            if (brand.keywords.any { haystack.contains(it.lowercase()) }) {
                return brand.key
            }
        }
        return ""
    }

    fun inferGenres(title: String, categoryName: String, rawGenre: String): Set<String> {
        val haystack = "$rawGenre $categoryName $title".lowercase()
        val matched = LinkedHashSet<String>()
        for (option in GENRE_OPTIONS) {
            if (option.keywords.any { haystack.contains(it.lowercase()) }) {
                matched.add(option.key)
            }
        }
        return matched
    }

    /**
     * Language-aware TMDB genre ID mapping.
     * Regional buckets (`turkish_drama`, `arabic_khaliji`) are only assigned when [originalLanguage]
     * matches `"tr"` or `"ar"`, preventing Hollywood/global Drama (`18`) from polluting regional scores.
     */
    fun tmdbGenreIdToKeys(genreId: Int, originalLanguage: String? = null): List<String> {
        val result = LinkedHashSet<String>()
        when (genreId) {
            28, 12, 10759 -> result.add("action")
            18 -> result.add("drama")
            35 -> result.add("comedy")
            80 -> result.add("crime")
            53, 27 -> result.add("thriller")
            9648 -> {
                result.add("crime")
                result.add("thriller")
            }
            878, 14, 10765 -> result.add("scifi")
            10749 -> result.add("romance")
            10751, 16, 10762 -> result.add("family")
        }
        when (originalLanguage?.trim()?.lowercase()) {
            "tr" -> result.add("turkish_drama")
            "ar" -> result.add("arabic_khaliji")
        }
        return result.toList()
    }

    /**
     * Maps a full TMDB `genre_ids` list + `original_language` into canonical taste genre keys.
     */
    fun tmdbGenresToKeys(genreIds: Collection<Int>, originalLanguage: String? = null): Set<String> {
        val keys = LinkedHashSet<String>()
        genreIds.forEach { gid ->
            keys.addAll(tmdbGenreIdToKeys(gid, originalLanguage = null))
        }
        when (originalLanguage?.trim()?.lowercase()) {
            "tr" -> keys.add("turkish_drama")
            "ar" -> keys.add("arabic_khaliji")
        }
        return keys
    }

    /**
     * Bayesian confidence-weighted rating (prevents a 1-vote `10.0` title from outranking a
     * mainstream `8.2` hit). When [voteCount] is unavailable (`<= 0`), applies gentle shrinkage
     * toward the neutral prior ([priorMean]).
     */
    fun bayesianRating(
        voteAverage: Double,
        voteCount: Int,
        priorMean: Double = BAYESIAN_PRIOR_MEAN,
        minVotes: Double = BAYESIAN_MIN_VOTES
    ): Double {
        if (voteAverage <= 0.0) return 0.0
        val clamped = voteAverage.coerceIn(0.0, 10.0)
        if (voteCount <= 0) {
            return (clamped * 0.65) + (priorMean * 0.35)
        }
        val v = voteCount.toDouble()
        return ((v / (v + minVotes)) * clamped) + ((minVotes / (v + minVotes)) * priorMean)
    }

    /**
     * Smooth sublinear damping curve (`sign * min(cap, ln(1 + |raw|) * 3.0)`) so repeated watches
     * in a single genre increase affinity with diminishing returns instead of exploding unboundedly.
     */
    internal fun dampAffinity(raw: Double, cap: Double): Double {
        if (raw == 0.0) return 0.0
        val sign = if (raw > 0.0) 1.0 else -1.0
        val magnitude = (ln(1.0 + abs(raw)) * 3.0).coerceAtMost(cap)
        return sign * magnitude
    }

    fun buildAffinityProfile(
        profile: TasteProfileEntity?,
        signals: List<TasteSignalEntity>,
        prewarmItems: List<TmdbPrewarmItemEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): AffinityProfile {
        val rawGenreWeights = mutableMapOf<String, Double>()
        val rawBrandWeights = mutableMapOf<String, Double>()
        val skippedKeys = mutableSetOf<String>()
        val completedKeys = mutableSetOf<String>()
        val positiveSeeds = mutableListOf<Pair<Long, String>>()

        // 1. Explicit onboarding genres & brands
        profile?.selectedGenresCsv
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.forEach { genreKey ->
                rawGenreWeights[genreKey] = (rawGenreWeights[genreKey] ?: 0.0) + 3.0
            }

        profile?.selectedBrandsCsv
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.forEach { brandKey ->
                rawBrandWeights[brandKey] = (rawBrandWeights[brandKey] ?: 0.0) + 3.0
            }

        // 2. Local implicit & explicit signals with recency decay
        signals.forEach { signal ->
            val ageDays = max(0.0, (nowMs - signal.createdAtMs).toDouble() / (24.0 * 60.0 * 60.0 * 1000.0))
            val decay = exp(-ageDays * (0.693147 / DECAY_HALF_LIFE_DAYS))
            val effectiveWeight = signal.weight * decay

            if (signal.signalType == SIGNAL_SKIP) {
                if (signal.contentKey.isNotBlank()) {
                    skippedKeys.add(signal.contentKey)
                }
            } else {
                if (signal.signalType == SIGNAL_COMPLETED && signal.contentKey.isNotBlank()) {
                    completedKeys.add(signal.contentKey)
                }
                if (signal.title.isNotBlank() && signal.weight > 0.0) {
                    positiveSeeds.add(signal.createdAtMs to signal.title)
                }
            }

            val signalGenres = buildSet {
                signal.genresCsv
                    .split(",")
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() }
                    .forEach(::add)
                if (isEmpty()) {
                    addAll(inferGenres(signal.title, signal.categoryName, ""))
                }
                when (signal.originalLanguage.trim().lowercase()) {
                    "tr" -> add("turkish_drama")
                    "ar" -> add("arabic_khaliji")
                }
            }

            signalGenres.forEach { g ->
                rawGenreWeights[g] = (rawGenreWeights[g] ?: 0.0) + effectiveWeight
            }

            val bKey = signal.brandKey.trim().lowercase()
                .ifBlank { extractBrandKey(signal.title, signal.categoryName) }
            if (bKey.isNotBlank()) {
                rawBrandWeights[bKey] = (rawBrandWeights[bKey] ?: 0.0) + effectiveWeight
            }
        }

        // 3. Cached TMDB onboarding pre-warm & dynamic watch/favorite recommendations
        val prewarmByTmdbId = mutableMapOf<Int, Double>()
        val prewarmByTitle = mutableMapOf<String, Double>()
        val prewarmGenresByTmdbId = mutableMapOf<Int, MutableSet<String>>()
        val prewarmGenresByTitle = mutableMapOf<String, MutableSet<String>>()
        val prewarmVoteMetaByTmdbId = mutableMapOf<Int, Pair<Double, Int>>()
        val prewarmVoteMetaByTitle = mutableMapOf<String, Pair<Double, Int>>()

        prewarmItems.forEach { item ->
            val sourceMultiplier = when (item.sourceType) {
                SOURCE_DYNAMIC_RECOMMENDATIONS -> 1.15
                SOURCE_RECOMMENDATIONS -> 1.0
                SOURCE_DYNAMIC_SIMILAR -> 0.95
                SOURCE_SIMILAR -> 0.85
                else -> 0.65
            }
            val recencyDecay = if (
                item.sourceType == SOURCE_DYNAMIC_RECOMMENDATIONS ||
                item.sourceType == SOURCE_DYNAMIC_SIMILAR
            ) {
                val ageDays = max(0.0, (nowMs - item.cachedAtMs).toDouble() / (24.0 * 60.0 * 60.0 * 1000.0))
                exp(-ageDays * (0.693147 / DYNAMIC_REC_HALF_LIFE_DAYS)).coerceAtLeast(0.45)
            } else {
                1.0
            }

            val baseRelevance = (sourceMultiplier * max(0.5, item.relevanceScore) * recencyDecay)
                .coerceAtMost(2.5)

            val parsedGenreIds = item.genreIdsCsv
                .split(",")
                .mapNotNull { it.trim().toIntOrNull() }
            val resolvedGenreKeys = tmdbGenresToKeys(parsedGenreIds, item.originalLanguage)

            if (item.tmdbId > 0) {
                prewarmByTmdbId[item.tmdbId] = max(prewarmByTmdbId[item.tmdbId] ?: 0.0, baseRelevance)
                if (resolvedGenreKeys.isNotEmpty()) {
                    prewarmGenresByTmdbId.getOrPut(item.tmdbId) { LinkedHashSet() }.addAll(resolvedGenreKeys)
                }
                if (item.voteAverage > 0.0) {
                    val prev = prewarmVoteMetaByTmdbId[item.tmdbId]
                    if (prev == null || item.voteCount >= prev.second) {
                        prewarmVoteMetaByTmdbId[item.tmdbId] = item.voteAverage to item.voteCount
                    }
                }
            }

            val normTitle = item.normalizedTitle.ifBlank { normalizeTitle(item.title) }
            val normOrig = normalizeTitle(item.originalTitle)
            listOf(normTitle, normOrig).filter { it.length >= 3 }.distinct().forEach { key ->
                prewarmByTitle[key] = max(prewarmByTitle[key] ?: 0.0, baseRelevance)
                if (resolvedGenreKeys.isNotEmpty()) {
                    prewarmGenresByTitle.getOrPut(key) { LinkedHashSet() }.addAll(resolvedGenreKeys)
                }
                if (item.voteAverage > 0.0) {
                    val prev = prewarmVoteMetaByTitle[key]
                    if (prev == null || item.voteCount >= prev.second) {
                        prewarmVoteMetaByTitle[key] = item.voteAverage to item.voteCount
                    }
                }
            }

            // Gently reinforce genres discovered during TMDB pre-warming (language-aware!)
            resolvedGenreKeys.forEach { gKey ->
                rawGenreWeights[gKey] = (rawGenreWeights[gKey] ?: 0.0) + 0.12
            }
        }

        // Apply sublinear log damping so affinity weights stay balanced and bounded
        val dampedGenres = rawGenreWeights.mapValues { (_, v) ->
            dampAffinity(v, MAX_DAMPED_GENRE_WEIGHT)
        }
        val dampedBrands = rawBrandWeights.mapValues { (_, v) ->
            dampAffinity(v, MAX_DAMPED_BRAND_WEIGHT)
        }

        val sortedAnchors = positiveSeeds.sortedByDescending { it.first }.map { it.second }.distinct()
        val hasData = dampedGenres.isNotEmpty() ||
            dampedBrands.isNotEmpty() ||
            prewarmByTmdbId.isNotEmpty() ||
            prewarmByTitle.isNotEmpty() ||
            skippedKeys.isNotEmpty()

        return AffinityProfile(
            genreWeights = dampedGenres,
            brandWeights = dampedBrands,
            prewarmByTmdbId = prewarmByTmdbId,
            prewarmByNormalizedTitle = prewarmByTitle,
            skippedKeys = skippedKeys,
            positiveSeedTitles = sortedAnchors,
            anchorTitle = sortedAnchors.firstOrNull(),
            hasPersonalizationData = hasData,
            prewarmGenresByTmdbId = prewarmGenresByTmdbId,
            prewarmGenresByTitle = prewarmGenresByTitle,
            prewarmVoteMetaByTmdbId = prewarmVoteMetaByTmdbId,
            prewarmVoteMetaByTitle = prewarmVoteMetaByTitle,
            completedKeys = completedKeys
        )
    }

    /**
     * Resolves all canonical taste genres for a candidate by merging:
     * 1. Explicit TMDB genre IDs + language (if supplied on candidate)
     * 2. Cached TMDB genres matched via `tmdbId` or normalized title (enriches blank IPTV genres)
     * 3. Keyword inference from IPTV `genreText`, `categoryName`, and `title`
     */
    internal fun resolveCandidateGenres(
        candidate: CandidateDescriptor,
        profile: AffinityProfile,
        normalizedTitle: String = normalizeTitle(candidate.title)
    ): Set<String> {
        val merged = LinkedHashSet<String>()
        if (candidate.tmdbGenreIds.isNotEmpty() || candidate.originalLanguage.isNotBlank()) {
            merged.addAll(tmdbGenresToKeys(candidate.tmdbGenreIds, candidate.originalLanguage))
        }
        if (candidate.tmdbId > 0) {
            profile.prewarmGenresByTmdbId[candidate.tmdbId]?.let(merged::addAll)
        }
        if (normalizedTitle.length >= 3) {
            profile.prewarmGenresByTitle[normalizedTitle]?.let(merged::addAll)
        }
        merged.addAll(inferGenres(candidate.title, candidate.categoryName, candidate.genreText))
        return merged
    }

    fun scoreCandidate(candidate: CandidateDescriptor, profile: AffinityProfile): Double {
        if (!profile.hasPersonalizationData) return 0.0

        if (candidate.contentKey.isNotBlank() && candidate.contentKey in profile.skippedKeys) {
            return DIRECT_SKIP_PENALTY
        }

        var score = 0.0
        val normTitle = normalizeTitle(candidate.title)

        // 1. Direct TMDB recommendation match — take max(idBoost, titleBoost) to prevent double-counting
        val idBoost = if (candidate.tmdbId > 0) {
            profile.prewarmByTmdbId[candidate.tmdbId]?.let { 12.0 * it } ?: 0.0
        } else {
            0.0
        }
        val titleBoost = if (normTitle.length >= 3) {
            profile.prewarmByNormalizedTitle[normTitle]?.let { 10.0 * it } ?: 0.0
        } else {
            0.0
        }
        score += max(idBoost, titleBoost)

        // 2. Normalized genre & language-bucket affinity (1 / sqrt(matchedCount) prevents multi-genre inflation)
        val genres = resolveCandidateGenres(candidate, profile, normTitle)
        if (genres.isNotEmpty()) {
            var matchedCount = 0
            var genreSum = 0.0
            genres.forEach { g ->
                profile.genreWeights[g]?.let { weight ->
                    genreSum += weight
                    matchedCount++
                }
            }
            if (matchedCount > 0) {
                score += genreSum / sqrt(matchedCount.toDouble())
            }
        }

        // 3. Brand affinity (damped)
        val brandKey = extractBrandKey(candidate.title, candidate.categoryName)
        if (brandKey.isNotBlank()) {
            profile.brandWeights[brandKey]?.let { weight ->
                score += weight * 0.9
            }
        }

        // 4. Bayesian confidence-weighted rating tie-breaker when taste score is positive
        if (score > 0.0) {
            val cachedMeta = (if (candidate.tmdbId > 0) profile.prewarmVoteMetaByTmdbId[candidate.tmdbId] else null)
                ?: (if (normTitle.length >= 3) profile.prewarmVoteMetaByTitle[normTitle] else null)
            val effectiveRating = when {
                cachedMeta != null && cachedMeta.first > 0.0 -> cachedMeta.first
                else -> candidate.rating
            }
            val effectiveVotes = when {
                candidate.voteCount > 0 -> candidate.voteCount
                cachedMeta != null -> cachedMeta.second
                else -> 0
            }
            val weightedRating = bayesianRating(effectiveRating, effectiveVotes)
            if (weightedRating > 0.0) {
                score += weightedRating * 0.2
            }
        }

        return score
    }

    /**
     * Ranks items within a shelf using local taste scores.
     * - Skipped items are demoted to the end (or filtered out when [filterSkipped] is true).
     * - When no personalization data exists yet, preserves the original catalog ordering untouched.
     */
    fun <T> rankItems(
        items: List<T>,
        profile: AffinityProfile,
        filterSkipped: Boolean = false,
        descriptorOf: (T) -> CandidateDescriptor
    ): List<T> {
        if (items.isEmpty() || !profile.hasPersonalizationData) return items

        val indexed = items.mapIndexed { index, item ->
            val desc = descriptorOf(item)
            val score = scoreCandidate(desc, profile)
            Triple(item, score, index)
        }

        val filtered = if (filterSkipped) {
            indexed.filter { it.second > DIRECT_SKIP_PENALTY / 2.0 }
        } else {
            indexed
        }

        return filtered
            .sortedWith(compareByDescending<Triple<T, Double, Int>> { it.second }.thenBy { it.third })
            .map { it.first }
    }

    /**
     * Selects top personalized items for the "Because You Watched" shelf:
     * - Excludes dismissed/skipped items, already-active Continue Watching items, and completed items.
     * - Deduplicates normalized titles (so `[4K]` and `[FHD]` variants of the same movie don't repeat).
     * - Applies a soft per-primary-genre diversity cap (`maxPerPrimaryGenre`) with graceful backfill
     *   if fewer than [limit] distinct items exist.
     */
    fun <T> selectBecauseYouWatched(
        candidates: List<T>,
        profile: AffinityProfile,
        excludeKeys: Set<String> = emptySet(),
        limit: Int = 20,
        maxPerPrimaryGenre: Int = DEFAULT_MAX_PER_GENRE_DIVERSITY,
        descriptorOf: (T) -> CandidateDescriptor
    ): List<T> {
        if (candidates.isEmpty() || !profile.hasPersonalizationData || limit <= 0) return emptyList()

        data class ScoredRow<T>(
            val item: T,
            val desc: CandidateDescriptor,
            val normTitle: String,
            val primaryGenre: String?,
            val score: Double,
            val originalIndex: Int
        )

        val scored = candidates
            .asSequence()
            .mapIndexed { idx, item ->
                val desc = descriptorOf(item)
                Triple(item, desc, idx)
            }
            .filter { (_, desc, _) ->
                desc.contentKey !in excludeKeys &&
                    desc.contentKey !in profile.skippedKeys &&
                    desc.contentKey !in profile.completedKeys
            }
            .map { (item, desc, idx) ->
                val normTitle = normalizeTitle(desc.title)
                val genres = resolveCandidateGenres(desc, profile, normTitle)
                // Primary genre = highest-weighted genre in user's profile (or first resolved genre)
                val primaryGenre = genres.maxByOrNull { profile.genreWeights[it] ?: 0.0 }
                ScoredRow(
                    item = item,
                    desc = desc,
                    normTitle = normTitle,
                    primaryGenre = primaryGenre,
                    score = scoreCandidate(desc, profile),
                    originalIndex = idx
                )
            }
            .filter { it.score > 0.5 }
            .sortedWith(compareByDescending<ScoredRow<T>> { it.score }.thenBy { it.originalIndex })
            .toList()

        val selected = ArrayList<T>(limit)
        val overflow = ArrayList<ScoredRow<T>>()
        val seenNormTitles = HashSet<String>()
        val genreCounts = HashMap<String, Int>()
        val effectiveCap = maxPerPrimaryGenre.coerceAtLeast(1)

        for (row in scored) {
            if (selected.size >= limit) break
            if (row.normTitle.isNotBlank() && row.normTitle in seenNormTitles) continue

            val g = row.primaryGenre
            val currentCount = if (g != null) (genreCounts[g] ?: 0) else 0
            if (g != null && currentCount >= effectiveCap) {
                overflow.add(row)
                continue
            }

            selected.add(row.item)
            if (row.normTitle.isNotBlank()) seenNormTitles.add(row.normTitle)
            if (g != null) genreCounts[g] = currentCount + 1
        }

        // Graceful backfill if diversity cap left empty slots and valid unique candidates remain
        if (selected.size < limit && overflow.isNotEmpty()) {
            for (row in overflow) {
                if (selected.size >= limit) break
                if (row.normTitle.isNotBlank() && row.normTitle in seenNormTitles) continue
                selected.add(row.item)
                if (row.normTitle.isNotBlank()) seenNormTitles.add(row.normTitle)
            }
        }

        return selected
    }
}
