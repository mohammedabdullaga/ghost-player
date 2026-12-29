package com.eliteprime.app.data.personalization

import com.eliteprime.app.data.local.entity.TasteProfileEntity
import com.eliteprime.app.data.local.entity.TasteSignalEntity
import com.eliteprime.app.data.local.entity.TmdbPrewarmItemEntity
import kotlin.math.exp
import kotlin.math.max

/**
 * Pure, JVM-testable local personalization & taste scoring engine.
 *
 * Ranks items inside shelves (`Continue Watching`, `Because You Watched`, Turkish/Khaliji/Arabic drama,
 * and Movies) using local ObjectBox signals and one-shot TMDB pre-warmed matches, while NEVER overriding
 * Cloudflare's `home_row_order_json` or `brand_cards` ordering.
 */
object TasteScoringEngine {

    // ---- Signal types & thresholds ----
    const val SIGNAL_ONBOARDING_SEED = "onboarding_seed"
    const val SIGNAL_WATCH_3M = "watch_3m"
    const val SIGNAL_COMPLETED = "completed"
    const val SIGNAL_FAVORITE = "favorite"
    const val SIGNAL_SKIP = "skip"

    /** Strict `> 3 min` threshold for implicit watch-duration taste signals. */
    const val WATCH_SIGNAL_MIN_DURATION_MS = 3L * 60L * 1000L // 180,000 ms
    const val COMPLETION_RATIO_THRESHOLD = 0.85

    const val WEIGHT_ONBOARDING_SEED = 4.0
    const val WEIGHT_FAVORITE = 3.5
    const val WEIGHT_COMPLETED = 3.0
    const val WEIGHT_WATCH_3M = 2.0
    const val WEIGHT_SKIP = -3.5

    private const val DECAY_HALF_LIFE_DAYS = 30.0
    private const val DIRECT_SKIP_PENALTY = -50.0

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
        val rating: Double = 0.0
    )

    data class AffinityProfile(
        val genreWeights: Map<String, Double>,
        val brandWeights: Map<String, Double>,
        val prewarmByTmdbId: Map<Int, Double>,
        val prewarmByNormalizedTitle: Map<String, Double>,
        val skippedKeys: Set<String>,
        val positiveSeedTitles: List<String>,
        val anchorTitle: String?,
        val hasPersonalizationData: Boolean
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

    fun tmdbGenreIdToKeys(genreId: Int): List<String> {
        return GENRE_OPTIONS
            .filter { it.tmdbMovieGenreId == genreId || it.tmdbTvGenreId == genreId }
            .map { it.key }
    }

    fun buildAffinityProfile(
        profile: TasteProfileEntity?,
        signals: List<TasteSignalEntity>,
        prewarmItems: List<TmdbPrewarmItemEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): AffinityProfile {
        val genreWeights = mutableMapOf<String, Double>()
        val brandWeights = mutableMapOf<String, Double>()
        val skippedKeys = mutableSetOf<String>()
        val positiveSeeds = mutableListOf<Pair<Long, String>>()

        // 1. Explicit onboarding genres & brands
        profile?.selectedGenresCsv
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.forEach { genreKey ->
                genreWeights[genreKey] = (genreWeights[genreKey] ?: 0.0) + 3.0
            }

        profile?.selectedBrandsCsv
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.forEach { brandKey ->
                brandWeights[brandKey] = (brandWeights[brandKey] ?: 0.0) + 3.0
            }

        // 2. Local implicit & explicit signals with gentle recency decay
        signals.forEach { signal ->
            val ageDays = max(0.0, (nowMs - signal.createdAtMs).toDouble() / (24.0 * 60.0 * 60.0 * 1000.0))
            val decay = exp(-ageDays * (0.693147 / DECAY_HALF_LIFE_DAYS))
            val effectiveWeight = signal.weight * decay

            if (signal.signalType == SIGNAL_SKIP) {
                if (signal.contentKey.isNotBlank()) {
                    skippedKeys.add(signal.contentKey)
                }
            } else if (signal.title.isNotBlank() && signal.weight > 0.0) {
                positiveSeeds.add(signal.createdAtMs to signal.title)
            }

            val signalGenres = signal.genresCsv
                .split(",")
                .map { it.trim().lowercase() }
                .filter { it.isNotBlank() }
                .ifEmpty { inferGenres(signal.title, signal.categoryName, "").toList() }

            signalGenres.forEach { g ->
                genreWeights[g] = (genreWeights[g] ?: 0.0) + effectiveWeight
            }

            val bKey = signal.brandKey.trim().lowercase()
                .ifBlank { extractBrandKey(signal.title, signal.categoryName) }
            if (bKey.isNotBlank()) {
                brandWeights[bKey] = (brandWeights[bKey] ?: 0.0) + effectiveWeight
            }
        }

        // 3. One-shot TMDB pre-warmed items cached in ObjectBox
        val prewarmByTmdbId = mutableMapOf<Int, Double>()
        val prewarmByTitle = mutableMapOf<String, Double>()
        prewarmItems.forEach { item ->
            val baseRelevance = when (item.sourceType) {
                "recommendations" -> 1.0
                "similar" -> 0.85
                else -> 0.65
            } * max(0.5, item.relevanceScore)

            if (item.tmdbId > 0) {
                prewarmByTmdbId[item.tmdbId] = max(prewarmByTmdbId[item.tmdbId] ?: 0.0, baseRelevance)
            }
            val normTitle = item.normalizedTitle.ifBlank { normalizeTitle(item.title) }
            if (normTitle.length >= 3) {
                prewarmByTitle[normTitle] = max(prewarmByTitle[normTitle] ?: 0.0, baseRelevance)
            }
            val normOrig = normalizeTitle(item.originalTitle)
            if (normOrig.length >= 3) {
                prewarmByTitle[normOrig] = max(prewarmByTitle[normOrig] ?: 0.0, baseRelevance)
            }
            // Gently reinforce genres discovered during pre-warming
            item.genreIdsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.forEach { gid ->
                tmdbGenreIdToKeys(gid).forEach { gKey ->
                    genreWeights[gKey] = (genreWeights[gKey] ?: 0.0) + 0.15
                }
            }
        }

        val sortedAnchors = positiveSeeds.sortedByDescending { it.first }.map { it.second }.distinct()
        val hasData = genreWeights.isNotEmpty() ||
            brandWeights.isNotEmpty() ||
            prewarmByTmdbId.isNotEmpty() ||
            prewarmByTitle.isNotEmpty() ||
            skippedKeys.isNotEmpty()

        return AffinityProfile(
            genreWeights = genreWeights,
            brandWeights = brandWeights,
            prewarmByTmdbId = prewarmByTmdbId,
            prewarmByNormalizedTitle = prewarmByTitle,
            skippedKeys = skippedKeys,
            positiveSeedTitles = sortedAnchors,
            anchorTitle = sortedAnchors.firstOrNull(),
            hasPersonalizationData = hasData
        )
    }

    fun scoreCandidate(candidate: CandidateDescriptor, profile: AffinityProfile): Double {
        if (!profile.hasPersonalizationData) return 0.0

        if (candidate.contentKey.isNotBlank() && candidate.contentKey in profile.skippedKeys) {
            return DIRECT_SKIP_PENALTY
        }

        var score = 0.0

        // 1. Direct TMDB pre-warm match (strongest cold-start boost)
        if (candidate.tmdbId > 0) {
            profile.prewarmByTmdbId[candidate.tmdbId]?.let { rel ->
                score += 12.0 * rel
            }
        }
        val normTitle = normalizeTitle(candidate.title)
        if (normTitle.length >= 3) {
            val exact = profile.prewarmByNormalizedTitle[normTitle]
            if (exact != null) {
                score += 10.0 * exact
            }
        }

        // 2. Genre & regional bucket affinity
        val genres = inferGenres(candidate.title, candidate.categoryName, candidate.genreText)
        genres.forEach { g ->
            profile.genreWeights[g]?.let { weight ->
                score += weight
            }
        }

        // 3. Brand affinity
        val brandKey = extractBrandKey(candidate.title, candidate.categoryName)
        if (brandKey.isNotBlank()) {
            profile.brandWeights[brandKey]?.let { weight ->
                score += weight * 1.1
            }
        }

        // 4. Subtle rating quality tie-breaker when taste score is positive
        if (score > 0.0 && candidate.rating > 0.0) {
            score += (candidate.rating.coerceIn(0.0, 10.0)) * 0.2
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
     * Selects top personalized items for the "Because You Watched" shelf,
     * excluding dismissed items and already-active Continue Watching items.
     */
    fun <T> selectBecauseYouWatched(
        candidates: List<T>,
        profile: AffinityProfile,
        excludeKeys: Set<String> = emptySet(),
        limit: Int = 20,
        descriptorOf: (T) -> CandidateDescriptor
    ): List<T> {
        if (candidates.isEmpty() || !profile.hasPersonalizationData) return emptyList()

        return candidates
            .asSequence()
            .mapIndexed { idx, item ->
                val desc = descriptorOf(item)
                Triple(item, desc, idx)
            }
            .filter { (_, desc, _) ->
                desc.contentKey !in excludeKeys && desc.contentKey !in profile.skippedKeys
            }
            .map { (item, desc, idx) ->
                Triple(item, scoreCandidate(desc, profile), idx)
            }
            .filter { it.second > 0.5 }
            .sortedWith(compareByDescending<Triple<T, Double, Int>> { it.second }.thenBy { it.third })
            .take(limit)
            .map { it.first }
            .toList()
    }
}
