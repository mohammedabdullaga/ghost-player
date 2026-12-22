package com.eliteprime.app.data.repository

import android.content.Context
import android.util.Log
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.eliteprime.app.data.model.LocalTrendingMedia
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.TrendingMediaItem
import com.eliteprime.app.util.SearchTextNormalizer
import com.eliteprime.app.di.LegacyMediaAuth
import com.eliteprime.app.di.LegacyMediaFirestore
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import dagger.hilt.android.qualifiers.ApplicationContext
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Singleton
class TrendingMediaRepository @Inject constructor(
    @param:LegacyMediaFirestore private val firestore: FirebaseFirestore,
    @param:LegacyMediaAuth private val firebaseAuth: FirebaseAuth,
    private val boxStore: BoxStore,
    @param:ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "TrendingMediaRepo"
        private const val COLLECTION_TRENDING = "trending_media"
        private const val PREFS_NAME = "trending_media_dedupe_prefs"
        private const val KEY_PREFIX = "last_logged_"

        const val DEDUPE_WINDOW_MS = 24L * 60L * 60L * 1000L       // 24 hours per device
        const val WEEKLY_ACTIVE_WINDOW_MS = 7L * 24L * 60L * 60L * 1000L // 7-day rolling window
        const val MEMORY_CACHE_TTL_MS = 15L * 60L * 1000L          // 15 minutes shared cache
        const val CONTINUOUS_WATCH_THRESHOLD_SECONDS = 180         // 3 minutes
        const val MIN_UNIQUE_VIEWERS_FOR_TRENDING = 3              // At least 3 different people must watch
        const val MAX_TRACKED_VIEWER_UIDS = 200
        private const val FIRESTORE_FETCH_LIMIT = 100L
        private const val FIRESTORE_TIMEOUT_MS = 15_000L
        private const val FIRESTORE_CACHE_TIMEOUT_MS = 1_500L
        private const val LOCAL_HOME_SNAPSHOT_KEY = "home_local_trending_snapshot_v1"
        private const val LOCAL_HOME_SNAPSHOT_TS_KEY = "home_local_trending_snapshot_ts_v1"
        private const val LOCAL_SNAPSHOT_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        private val GENERIC_TOKEN_STOP_WORDS = setOf(
            "the", "and", "for", "with", "from", "this", "that", "into", "over", "under",
            "movie", "film", "series", "season", "part", "episode", "show", "story", "love",
            "dark", "dead", "last", "night", "life", "world", "house", "king", "man", "war",
            "فيلم", "مسلسل", "الحلقه", "الموسم", "الجزء", "حكايه", "قصه", "ليله", "ايام", "عالم"
        )

        /**
         * Returns true if [lastWatchedAtMs] is within the active rolling 7-day window.
         * Items not watched for over 7 days automatically drop off the weekly trending chart.
         */
        fun isWithinWeeklyWindow(
            lastWatchedAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            if (lastWatchedAtMs <= 0L) return false
            return (nowMs - lastWatchedAtMs) < WEEKLY_ACTIVE_WINDOW_MS
        }

        /**
         * A title only counts as Trending when:
         *  1. At least [MIN_UNIQUE_VIEWERS_FOR_TRENDING] (3) different users watched it, AND
         *  2. It was watched within the active 7-day rolling window.
         */
        fun qualifiesAsTrending(
            uniqueViewersCount: Int,
            lastWatchedAtMs: Long,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            return uniqueViewersCount >= MIN_UNIQUE_VIEWERS_FOR_TRENDING &&
                isWithinWeeklyWindow(lastWatchedAtMs, nowMs)
        }

        private val EXTRA_PROVIDER_PREFIX_REGEX = Regex(
            """^\s*(?:[A-Z](?:\s+[-–—]\s+|\s*[:|/]\s*)|(?:SHAHID|NETFLIX|OSN|WATCHIT|WATCH\s*IT|STARZPLAY|STARZ|APPLE\s*TV|APPLE|PRIME|DISNEY\+?|MBC|ROTANA|ARABIC|TURKISH|INDIAN|KOREAN|ANIME|KIDS|RAMADAN|EGYPT|EGYPTIAN|GULF|SYRIAN|LEBANESE|ENG|ARA|TRK|IND|TOP\s*\d+|BEST|NEW\s*RELEASE|رمضان(?:\s*\d{4})?)\s*[-–—:|/]\s*)+""",
            RegexOption.IGNORE_CASE
        )
        private val PARENTHETICAL_ALIAS_REGEX = Regex("""[\[(]([^\[\]()]{3,60})[])]""")
        private val BILINGUAL_SPLIT_REGEX = Regex("""\s*(?:\||/|\s[-–—:]\s)\s*""")
        private val PURE_NOISE_BRACKET_REGEX = Regex(
            """^(?:19\d\d|20\d\d|4k|uhd|fhd|hd|sd|hevc|h264|h265|x264|x265|1080p|720p|2160p|webrip|web-dl|bluray|hdr|cam|ts|multi|sub|dub|dubbed|subbed|ar|en|tr|fr|es|de|in|kr|jp|us|uk|vip|new|top|raw|مترجم|مدبلج|حصري|كامل|جديد|عربي|تركي|هندي|اجنبي|أجنبي)$""",
            RegexOption.IGNORE_CASE
        )
        private val ARABIC_SEASON_TAG_REGEX = Regex("""(?:^|\s)(?:الموسم|موسم)\s*\d{1,2}(?=\s|$)""")
        private val ARABIC_RAMADAN_YEAR_REGEX = Regex("""(?:^|\s)(?:موسم\s+)?رمضان\s*(?:19\d\d|20\d\d)(?=\s|$)""")
        private val NUMBER_TOKEN_REGEX = Regex("""\d+""")

        private val normalizeCache = java.util.Collections.synchronizedMap(
            object : LinkedHashMap<String, String>(256, 0.75f, true) {
                override fun removeEldestEntry(eldest: Map.Entry<String, String>): Boolean {
                    return size > 2048
                }
            }
        )

        // Wrapper words that different IPTV servers prepend or append around identical titles
        private val WRAPPER_EDGE_WORDS = setOf(
            "مسلسل", "فيلم", "فلم", "انمي", "كرتون", "برنامج",
            "مترجم", "مدبلج", "حصري", "حصريا", "كامل", "جديد",
            "عربي", "تركي", "هندي", "اجنبي", "خليجي", "مصري", "سوري", "لبناني",
            "arabic", "turkish", "indian", "korean", "subbed", "dubbed", "multi", "cam", "ts"
        )

        /**
         * Normalizes Arabic orthographic variants (`أ إ آ ٱ` -> `ا`, `ة` -> `ه`, `ى ئ ی` -> `ي`,
         * `ؤ` -> `و`, `ک` -> `ك`), removes Arabic diacritics/tashkeel & tatweel, folds Turkish
         * `ı`/`İ` -> `i`, converts Arabic-Indic numerals (`٠-٩`, `۰-۹`) to ASCII digits, and folds
         * Latin accents via [SearchTextNormalizer].
         */
        internal fun normalizeArabicAndLatinText(input: String): String =
            SearchTextNormalizer.normalize(input)

        private fun trimWrapperEdgeWords(tokens: List<String>): String {
            if (tokens.isEmpty()) return ""
            val trimmed = tokens.toMutableList()
            while (trimmed.size > 1 && trimmed.first() in WRAPPER_EDGE_WORDS) {
                trimmed.removeAt(0)
            }
            while (trimmed.size > 1 && trimmed.last() in WRAPPER_EDGE_WORDS) {
                trimmed.removeAt(trimmed.lastIndex)
            }
            return trimmed.joinToString(" ")
        }

        internal fun normalizeTitleKey(rawTitle: String): String {
            if (rawTitle.isBlank()) return ""
            normalizeCache[rawTitle]?.let { return it }
            val strippedPrefix = EXTRA_PROVIDER_PREFIX_REGEX.replace(rawTitle.trim(), "")
            val (cleaned, _) = TheIntroDbRepository.cleanTitleForTmdbSearch(strippedPrefix)
            var normalized = normalizeArabicAndLatinText(cleaned)
            normalized = ARABIC_RAMADAN_YEAR_REGEX.replace(normalized, " ")
            normalized = ARABIC_SEASON_TAG_REGEX.replace(normalized, " ")
            val sb = StringBuilder(normalized.length)
            var lastWasSpace = false
            normalized.codePoints().forEach { codePoint ->
                if (Character.isLetterOrDigit(codePoint)) {
                    sb.appendCodePoint(codePoint)
                    lastWasSpace = false
                } else if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            }
            normalized = sb.toString().trim()
            val result = if (normalized.isEmpty()) {
                ""
            } else {
                val tokens = normalized.split(' ').filter { it.isNotEmpty() }
                trimWrapperEdgeWords(tokens)
            }
            normalizeCache[rawTitle] = result
            return result
        }

        /**
         * When a normalized title mixes Arabic and Latin words without a separator
         * (e.g. `"yeralti تحت الارض"` from `"S - Yeralti تحت الارض"`), splits out the
         * Arabic-only and Latin-only sub-titles as independent candidates.
         */
        private fun extractMixedScriptCandidates(normalized: String): List<String> {
            val hasArabic = normalized.any { it in '\u0600'..'\u06FF' }
            val hasLatin = normalized.any { it in 'a'..'z' }
            if (!hasArabic || !hasLatin) return emptyList()

            val tokens = normalized.split(' ').filter { it.isNotEmpty() }
            val arabicTokens = ArrayList<String>(tokens.size)
            val latinTokens = ArrayList<String>(tokens.size)
            var lastScript = 0 // 1 = arabic, 2 = latin

            for (tok in tokens) {
                val tokArabic = tok.any { it in '\u0600'..'\u06FF' }
                val tokLatin = tok.any { it in 'a'..'z' }
                val tokDigitOnly = tok.all { it.isDigit() }
                when {
                    tokArabic && !tokLatin -> {
                        arabicTokens.add(tok)
                        lastScript = 1
                    }
                    tokLatin && !tokArabic -> {
                        latinTokens.add(tok)
                        lastScript = 2
                    }
                    tokDigitOnly -> {
                        if (lastScript == 1) arabicTokens.add(tok)
                        else if (lastScript == 2) latinTokens.add(tok)
                    }
                    else -> {
                        if (tokArabic) arabicTokens.add(tok)
                        if (tokLatin) latinTokens.add(tok)
                    }
                }
            }

            val out = ArrayList<String>(2)
            val arabicKey = trimWrapperEdgeWords(arabicTokens)
            if (arabicKey.length >= 3 && arabicKey != normalized) {
                out.add(arabicKey)
            }
            val latinKey = trimWrapperEdgeWords(latinTokens)
            if (latinKey.length >= 3 && latinKey != normalized) {
                out.add(latinKey)
            }
            return out
        }

        /**
         * Extracts normalized candidate keys from a raw IPTV title, including the full cleaned
         * title, mixed-script Arabic/Latin splits (e.g. `"S - Yeralti تحت الارض"` -> `"تحت الارض"`
         * and `"yeralti"`), bilingual delimited segments (e.g. `"Breaking Bad | اختلال ضال"`),
         * and meaningful parenthetical aliases (e.g. `"الحفرة (Çukur)"`).
         */
        internal fun extractTitleCandidates(rawTitle: String): List<String> {
            if (rawTitle.isBlank()) return emptyList()
            val results = LinkedHashSet<String>()

            fun addWithMixedScriptSplits(key: String) {
                if (key.length < 2) return
                results.add(key)
                for (splitKey in extractMixedScriptCandidates(key)) {
                    results.add(splitKey)
                }
            }

            addWithMixedScriptSplits(normalizeTitleKey(rawTitle))

            // Capture non-noise parenthetical aliases before bracket stripping (e.g., "الحفرة (Çukur)")
            PARENTHETICAL_ALIAS_REGEX.findAll(rawTitle).forEach { match ->
                val inner = match.groupValues.getOrNull(1)?.trim().orEmpty()
                if (inner.length >= 3 && !PURE_NOISE_BRACKET_REGEX.matches(inner)) {
                    addWithMixedScriptSplits(normalizeTitleKey(inner))
                }
            }

            // Split bilingual or multi-segment titles (e.g. "AR - الارض الطيبة | The Good Earth")
            val withoutLeadingTags = EXTRA_PROVIDER_PREFIX_REGEX.replace(rawTitle.trim(), "")
            val segments = BILINGUAL_SPLIT_REGEX.split(withoutLeadingTags)
            if (segments.size > 1) {
                for (segment in segments) {
                    addWithMixedScriptSplits(normalizeTitleKey(segment))
                }
            }

            return results.toList()
        }

        private fun compactKey(normalized: String): String = normalized.replace(" ", "")

        private fun stripArabicDefiniteArticles(normalized: String): String {
            if (normalized.none { it in '\u0600'..'\u06FF' }) return ""
            val stripped = normalized.split(' ')
                .filter { it.isNotEmpty() }
                .joinToString(" ") { word ->
                    if (word.startsWith("ال") && word.length >= 4) word.substring(2) else word
                }
            return if (stripped.length >= 3 && stripped != normalized) stripped else ""
        }

        private fun extractNumberSignature(normalized: String): List<String> =
            NUMBER_TOKEN_REGEX.findAll(normalized).map { it.value }.toList()

        private fun levenshteinDistanceBounded(a: String, b: String, maxAllowed: Int): Int {
            val lenA = a.length
            val lenB = b.length
            if (abs(lenA - lenB) > maxAllowed) return maxAllowed + 1
            if (a == b) return 0

            var prev = IntArray(lenB + 1) { it }
            var curr = IntArray(lenB + 1)

            for (i in 1..lenA) {
                curr[0] = i
                var rowMin = curr[0]
                val ca = a[i - 1]
                for (j in 1..lenB) {
                    val cost = if (ca == b[j - 1]) 0 else 1
                    val value = min(
                        min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost
                    )
                    curr[j] = value
                    if (value < rowMin) rowMin = value
                }
                if (rowMin > maxAllowed) return maxAllowed + 1
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return prev[lenB]
        }

        private val TRANSLATED_OR_DUBBED_REGEX = Regex(
            """مترجم|مترجمه|مدبلج|مدبلجه|ترجمه|دبلجه|\b(?:sub|subbed|subtitled|dub|dubbed)\b""",
            RegexOption.IGNORE_CASE
        )
        private val TURKISH_ORIGIN_REGEX = Regex(
            """ترك|\bturk(?:ish|ey)?\b|^\s*tr\s*[-–—:|/]""",
            RegexOption.IGNORE_CASE
        )
        private val TURKISH_RAW_CHARS_REGEX = Regex("""[ğĞşŞıİ]""")
        private val KOREAN_ASIAN_ORIGIN_REGEX = Regex(
            """كوري|اسيوي|صيني|ياباني|\b(?:korean|korea|kdrama|k-drama|asian|chinese|japanese|thai)\b|^\s*(?:kr|jp|cn)\s*[-–—:|/]""",
            RegexOption.IGNORE_CASE
        )
        private val INDIAN_ORIGIN_REGEX = Regex(
            """هندي|بوليود|\b(?:indian|india|bollywood|hindi)\b|^\s*(?:in|ind)\s*[-–—:|/]""",
            RegexOption.IGNORE_CASE
        )
        private val ANIME_ORIGIN_REGEX = Regex(
            """انمي|كرتون|اطفال|\b(?:anime|animation|cartoon|kids)\b""",
            RegexOption.IGNORE_CASE
        )
        private val WESTERN_FOREIGN_ORIGIN_REGEX = Regex(
            """اجنبي|امريكي|انجليزي|غربي|اسباني|فرنسي|الماني|ايطالي|روسي|\b(?:english|foreign|western|american|british|spanish|french|german|italian|russian|netflix|hbo|disney|apple\s*tv|prime\s*video|osn)\b|^\s*(?:en|eng|us|uk|fr|es|de|it|ru)\s*[-–—:|/]""",
            RegexOption.IGNORE_CASE
        )
        private val ARABIC_NATIVE_ORIGIN_REGEX = Regex(
            """مصري|عربي|خليجي|سوري|لبناني|اردني|عراقي|مغربي|تونسي|كويتي|سعودي|رمضان|شاهد|\b(?:arabic|egypt|egyptian|gulf|syrian|lebanese|ramadan|shahid|mbc|rotana|watch\s*it|watchit)\b|^\s*(?:ar|ara|eg|sa|kw|sy|lb)\s*[-–—:|/]""",
            RegexOption.IGNORE_CASE
        )
        private val YEAR_4DIGIT_REGEX = Regex("""\b(19\d\d|20\d\d)\b""")

        private enum class TitleOrigin {
            UNKNOWN,
            TURKISH,
            ARABIC_NATIVE,
            KOREAN_ASIAN,
            INDIAN,
            ANIME,
            WESTERN_FOREIGN
        }

        private data class TitleContext(
            val origin: TitleOrigin,
            val isTranslatedOrDubbed: Boolean,
            val isMixedLatinArabic: Boolean,
            val isPureLatin: Boolean,
            val year: Int?
        ) {
            val isForeignOrTranslated: Boolean
                get() = isMixedLatinArabic ||
                    isPureLatin ||
                    isTranslatedOrDubbed ||
                    (origin != TitleOrigin.UNKNOWN && origin != TitleOrigin.ARABIC_NATIVE)
        }

        private fun extractTitleContext(
            rawTitle: String,
            categoryName: String? = null,
            releaseDate: String? = null
        ): TitleContext {
            val strippedPrefix = EXTRA_PROVIDER_PREFIX_REGEX.replace(rawTitle.trim(), "")
            val (cleaned, titleYear) = TheIntroDbRepository.cleanTitleForTmdbSearch(strippedPrefix)
            val normCleaned = normalizeArabicAndLatinText(cleaned)
            val hasArabic = normCleaned.any { it in '\u0600'..'\u06FF' }
            val hasLatin = normCleaned.any { it in 'a'..'z' }
            val isMixed = hasArabic && hasLatin
            val isPureLatin = hasLatin && !hasArabic

            val normRawTitle = normalizeArabicAndLatinText(rawTitle)
            val normCategory = categoryName?.let { normalizeArabicAndLatinText(it) }.orEmpty()
            val combined = if (normCategory.isNotEmpty()) "$normRawTitle $normCategory" else normRawTitle

            val isTranslatedOrDubbed = TRANSLATED_OR_DUBBED_REGEX.containsMatchIn(combined)

            val origin = when {
                TURKISH_ORIGIN_REGEX.containsMatchIn(combined) ||
                    TURKISH_RAW_CHARS_REGEX.containsMatchIn(cleaned) -> TitleOrigin.TURKISH
                KOREAN_ASIAN_ORIGIN_REGEX.containsMatchIn(combined) -> TitleOrigin.KOREAN_ASIAN
                INDIAN_ORIGIN_REGEX.containsMatchIn(combined) -> TitleOrigin.INDIAN
                ANIME_ORIGIN_REGEX.containsMatchIn(combined) -> TitleOrigin.ANIME
                WESTERN_FOREIGN_ORIGIN_REGEX.containsMatchIn(combined) -> TitleOrigin.WESTERN_FOREIGN
                !isTranslatedOrDubbed && !isMixed && !isPureLatin &&
                    ARABIC_NATIVE_ORIGIN_REGEX.containsMatchIn(combined) -> TitleOrigin.ARABIC_NATIVE
                else -> TitleOrigin.UNKNOWN
            }

            val releaseYear = titleYear ?: releaseDate?.let {
                YEAR_4DIGIT_REGEX.find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }

            return TitleContext(
                origin = origin,
                isTranslatedOrDubbed = isTranslatedOrDubbed,
                isMixedLatinArabic = isMixed,
                isPureLatin = isPureLatin,
                year = releaseYear
            )
        }

        private fun qualityPreferenceScore(rawName: String, posterUrl: String?): Int {
            var score = 0
            if (!posterUrl.isNullOrBlank()) score += 5
            val upper = rawName.uppercase(Locale.ROOT)
            score += when {
                "4K" in upper || "UHD" in upper || "2160" in upper -> 8
                "FHD" in upper || "1080" in upper -> 6
                "HD" in upper || "720" in upper -> 4
                "CAM" in upper || "HDTS" in upper || "HDCAM" in upper -> -6
                else -> 2
            }
            return score
        }

        private class IndexedCatalogEntry<T>(
            val item: T,
            val tmdbId: Long,
            val primaryKey: String,
            val compactPrimaryKey: String,
            val tokens: Set<String>,
            val numberSignature: List<String>,
            val context: TitleContext,
            val recencyEpochSec: Long,
            val qualityScore: Int
        )

        /**
         * Fast multi-tier local catalog matcher built once per trending resolution pass:
         *  1. Exact TMDB ID (O(1))
         *  2. Exact normalized title / mixed-script / bilingual segment / parenthetical alias (O(1))
         *  3. Compact space-insensitive key (O(1), e.g. `"ابو جبل"` == `"أبوجبل"`)
         *  4. Arabic `ال`-stripped key (O(1), e.g. `"الأرض"` == `"ارض"`)
         *  5. Controlled fuzzy similarity fallback (Levenshtein >= 0.84 or token Jaccard >= 0.80,
         *     requiring identical sequel/part numbers so `"ولاد رزق 3"` never matches `"ولاد رزق 2"`).
         *
         * When multiple local entries share the same normalized title (e.g. Turkish `"تحت الأرض - مترجم"`
         * vs Egyptian `"تحت الأرض"`), all colliding entries are retained and disambiguated per query
         * using TMDB conflict guards, foreign/translated/category origin cues, release year, and recency.
         */
        private class CatalogMatcher<T>(
            entries: List<T>,
            tmdbIdOf: (T) -> Long,
            nameOf: (T) -> String,
            posterOf: (T) -> String?,
            categoryNameOf: (T) -> String? = { null },
            releaseDateOf: (T) -> String? = { null },
            recencyEpochSecOf: (T) -> Long = { 0L }
        ) {
            private val byTmdb = HashMap<Long, IndexedCatalogEntry<T>>(entries.size)
            private val byNormalized = HashMap<String, MutableList<IndexedCatalogEntry<T>>>(entries.size * 2)
            private val byCompact = HashMap<String, MutableList<IndexedCatalogEntry<T>>>(entries.size * 2)
            private val byNoAl = HashMap<String, MutableList<IndexedCatalogEntry<T>>>(entries.size)
            private val tokenIndex = HashMap<String, MutableList<IndexedCatalogEntry<T>>>()
            private val singleWordByFirstChar = HashMap<Char, MutableList<IndexedCatalogEntry<T>>>()

            init {
                for (entry in entries) {
                    val tmdb = tmdbIdOf(entry)
                    val name = nameOf(entry)
                    val quality = qualityPreferenceScore(name, posterOf(entry))
                    val context = extractTitleContext(
                        rawTitle = name,
                        categoryName = categoryNameOf(entry),
                        releaseDate = releaseDateOf(entry)
                    )
                    val recency = recencyEpochSecOf(entry)

                    val candidates = extractTitleCandidates(name)
                    val primaryKey = candidates.firstOrNull().orEmpty()
                    val indexed = IndexedCatalogEntry(
                        item = entry,
                        tmdbId = tmdb,
                        primaryKey = primaryKey,
                        compactPrimaryKey = compactKey(primaryKey),
                        tokens = if (primaryKey.isNotEmpty()) primaryKey.split(' ').filter { it.length >= 2 }.toSet() else emptySet(),
                        numberSignature = extractNumberSignature(primaryKey),
                        context = context,
                        recencyEpochSec = recency,
                        qualityScore = quality
                    )

                    if (tmdb > 0L) {
                        val existing = byTmdb[tmdb]
                        if (existing == null || indexed.qualityScore > existing.qualityScore) {
                            byTmdb[tmdb] = indexed
                        }
                    }

                    if (candidates.isEmpty()) continue

                    for (key in candidates) {
                        addToBucket(byNormalized, key, indexed)

                        val compact = compactKey(key)
                        if (compact.length >= 4) {
                            addToBucket(byCompact, compact, indexed)
                        }

                        val noAl = stripArabicDefiniteArticles(key)
                        if (noAl.isNotEmpty()) {
                            addToBucket(byNoAl, noAl, indexed)
                            val noAlCompact = compactKey(noAl)
                            if (noAlCompact.length >= 4) {
                                addToBucket(byNoAl, noAlCompact, indexed)
                            }
                        }
                    }

                    if (indexed.tokens.size == 1 && indexed.primaryKey.length >= 4) {
                        singleWordByFirstChar
                            .getOrPut(indexed.primaryKey.first()) { ArrayList() }
                            .add(indexed)
                    } else {
                        for (token in indexed.tokens) {
                            if (token.length >= 3) {
                                tokenIndex.getOrPut(token) { ArrayList() }.add(indexed)
                            }
                        }
                    }
                }
            }

            private fun addToBucket(
                map: MutableMap<String, MutableList<IndexedCatalogEntry<T>>>,
                key: String,
                candidate: IndexedCatalogEntry<T>
            ) {
                val list = map.getOrPut(key) { ArrayList(2) }
                if (list.none { it === candidate }) {
                    list.add(candidate)
                }
            }

            private fun disambiguationScore(
                item: TrendingMediaItem,
                itemContext: TitleContext,
                candidate: IndexedCatalogEntry<T>,
                matchedKeyCount: Int,
                matchedLatinKey: Boolean
            ): Int {
                var score = candidate.qualityScore

                // Never allow a provably different TMDB entity to outrank a non-conflicting match
                val itemTmdb = item.tmdbId.toLong()
                if (itemTmdb > 0L && candidate.tmdbId > 0L) {
                    score += if (candidate.tmdbId == itemTmdb) 300 else -300
                }

                // Multi-key / Latin script hit specificity
                if (matchedKeyCount >= 2) score += 180
                if (matchedLatinKey && (itemContext.isMixedLatinArabic || itemContext.isPureLatin)) {
                    score += 100
                }

                val candCtx = candidate.context

                // Specific region/origin agreement or conflict
                if (itemContext.origin != TitleOrigin.UNKNOWN && candCtx.origin != TitleOrigin.UNKNOWN) {
                    score += if (itemContext.origin == candCtx.origin) 120 else -100
                }

                // Foreign / bilingual / subtitled vs native Arabic disambiguation
                // (e.g. Arena Live "S - Yeralti تحت الارض" -> GHOST TV Turkish "تحت الأرض - مترجم"
                // rather than Egyptian "تحت الأرض")
                val itemExpectsForeign = itemContext.isForeignOrTranslated
                val candIsNativeArabic = candCtx.origin == TitleOrigin.ARABIC_NATIVE && !candCtx.isTranslatedOrDubbed

                if (itemExpectsForeign) {
                    if (candCtx.isTranslatedOrDubbed) score += 90
                    if (candCtx.isForeignOrTranslated) score += 60
                    if (candIsNativeArabic) score -= 90
                } else {
                    if (candIsNativeArabic) score += 70
                    if (candCtx.isTranslatedOrDubbed || candCtx.isForeignOrTranslated) score -= 70
                }

                // Release year alignment & gentle recency tie-breaker for Trending Now
                val itemYear = itemContext.year
                val candYear = candCtx.year
                if (itemYear != null && candYear != null) {
                    val diff = abs(itemYear - candYear)
                    score += when {
                        diff == 0 -> 80
                        diff == 1 -> 25
                        diff >= 3 -> -80
                        else -> 0
                    }
                } else if (candYear != null) {
                    score += when {
                        candYear >= 2024 -> 20
                        candYear >= 2021 -> 10
                        candYear <= 2018 -> -10
                        else -> 0
                    }
                }

                return score
            }

            private fun selectBestFromHits(
                item: TrendingMediaItem,
                itemContext: TitleContext,
                hits: Map<IndexedCatalogEntry<T>, Pair<Int, Boolean>>
            ): T? {
                if (hits.isEmpty()) return null
                if (hits.size == 1) return hits.keys.first().item

                var bestEntry: IndexedCatalogEntry<T>? = null
                var bestScore = Int.MIN_VALUE
                for ((entry, meta) in hits) {
                    val (keyCount, matchedLatin) = meta
                    val score = disambiguationScore(item, itemContext, entry, keyCount, matchedLatin)
                    if (bestEntry == null ||
                        score > bestScore ||
                        (score == bestScore && entry.recencyEpochSec > bestEntry.recencyEpochSec)
                    ) {
                        bestScore = score
                        bestEntry = entry
                    }
                }
                return bestEntry?.item
            }

            private fun collectBucketHits(
                bucketMap: Map<String, List<IndexedCatalogEntry<T>>>,
                keys: List<String>
            ): Map<IndexedCatalogEntry<T>, Pair<Int, Boolean>> {
                val hits = LinkedHashMap<IndexedCatalogEntry<T>, Pair<Int, Boolean>>()
                for (k in keys) {
                    val entries = bucketMap[k] ?: continue
                    val isLatinKey = k.any { it in 'a'..'z' }
                    for (entry in entries) {
                        val prev = hits[entry]
                        hits[entry] = if (prev == null) {
                            1 to isLatinKey
                        } else {
                            (prev.first + 1) to (prev.second || isLatinKey)
                        }
                    }
                }
                return hits
            }

            fun findMatch(item: TrendingMediaItem): T? {
                // Tier 1: Authoritative TMDB ID match
                val tmdbId = item.tmdbId.toLong()
                if (tmdbId > 0L) {
                    byTmdb[tmdbId]?.let { return it.item }
                }

                val queryCandidates = extractTitleCandidates(item.title)
                if (queryCandidates.isEmpty()) return null
                val itemContext = extractTitleContext(item.title)

                // Tier 2: Exact normalized title / mixed-script / bilingual / parenthetical match
                val tier2Hits = collectBucketHits(byNormalized, queryCandidates)
                if (tier2Hits.isNotEmpty()) {
                    return selectBestFromHits(item, itemContext, tier2Hits)
                }

                // Tier 3: Compact (space-insensitive) match (e.g. "ابو جبل" == "أبوجبل")
                val compactKeys = queryCandidates.map(::compactKey).filter { it.length >= 4 }.distinct()
                val tier3Hits = collectBucketHits(byCompact, compactKeys)
                if (tier3Hits.isNotEmpty()) {
                    return selectBestFromHits(item, itemContext, tier3Hits)
                }

                // Tier 4a: Arabic definite-article ("ال") stripped exact match (e.g. "الأرض" == "ارض")
                val noAlKeys = LinkedHashSet<String>()
                for (q in queryCandidates) {
                    val noAl = stripArabicDefiniteArticles(q)
                    if (noAl.isNotEmpty()) {
                        noAlKeys.add(noAl)
                        val noAlCompact = compactKey(noAl)
                        if (noAlCompact.length >= 4) noAlKeys.add(noAlCompact)
                    }
                    if (q.length >= 3 && q.any { it in '\u0600'..'\u06FF' }) {
                        noAlKeys.add(q)
                        val qCompact = compactKey(q)
                        if (qCompact.length >= 4) noAlKeys.add(qCompact)
                    }
                }
                val tier4aHits = collectBucketHits(byNoAl, noAlKeys.toList())
                if (tier4aHits.isNotEmpty()) {
                    return selectBestFromHits(item, itemContext, tier4aHits)
                }

                // Tier 4b: Controlled fuzzy similarity fallback (typos / minor transliteration diffs)
                var bestMatch: IndexedCatalogEntry<T>? = null
                var bestSim = 0.0
                var bestDisambScore = Int.MIN_VALUE

                for (q in queryCandidates) {
                    val qCompact = compactKey(q)
                    if (qCompact.length < 5) continue
                    val qNumbers = extractNumberSignature(q)
                    val qTokens = q.split(' ').filter { it.length >= 2 }.toSet()
                    val qIsLatin = q.any { it in 'a'..'z' }

                    val pool = LinkedHashSet<IndexedCatalogEntry<T>>()
                    if (qTokens.size == 1) {
                        singleWordByFirstChar[q.first()]?.let { pool.addAll(it) }
                    } else {
                        for (tok in qTokens) {
                            if (tok.length >= 3) {
                                tokenIndex[tok]?.let { list ->
                                    if (list.size <= 250) pool.addAll(list)
                                }
                            }
                        }
                    }

                    for (candidate in pool) {
                        if (candidate.numberSignature != qNumbers) continue

                        val maxLen = max(qCompact.length, candidate.compactPrimaryKey.length)
                        val maxDist = if (maxLen >= 8) 2 else 1
                        val dist = levenshteinDistanceBounded(qCompact, candidate.compactPrimaryKey, maxDist)
                        val editSim = if (dist <= maxDist) 1.0 - (dist.toDouble() / maxLen.toDouble()) else 0.0

                        val tokenSim = if (qTokens.size >= 2 && candidate.tokens.size >= 2) {
                            val intersection = qTokens.count { it in candidate.tokens }
                            val union = qTokens.size + candidate.tokens.size - intersection
                            if (union > 0) intersection.toDouble() / union.toDouble() else 0.0
                        } else 0.0

                        val sim = max(editSim, tokenSim)
                        val qualifies = (editSim >= 0.84) || (tokenSim >= 0.80)
                        if (!qualifies) continue

                        val disamb = disambiguationScore(item, itemContext, candidate, 1, qIsLatin)
                        val isBetter = bestMatch == null ||
                            sim > bestSim + 0.03 ||
                            (abs(sim - bestSim) <= 0.03 && (disamb > bestDisambScore ||
                                (disamb == bestDisambScore && candidate.recencyEpochSec > bestMatch.recencyEpochSec)))
                        if (isBetter) {
                            bestSim = sim
                            bestDisambScore = disamb
                            bestMatch = candidate
                        }
                    }
                }

                return bestMatch?.item
            }
        }

        private fun createMovieMatcher(
            movies: List<Movie>,
            categoryNamesById: Map<String, String> = emptyMap()
        ): CatalogMatcher<Movie> = CatalogMatcher(
            entries = movies,
            tmdbIdOf = { it.tmdbId },
            nameOf = { it.name },
            posterOf = { it.streamIcon },
            categoryNameOf = { it.remoteCategoryId?.let(categoryNamesById::get) },
            releaseDateOf = { it.releaseDate },
            recencyEpochSecOf = { it.added?.toLongOrNull() ?: 0L }
        )

        private fun createSeriesMatcher(
            seriesList: List<Series>,
            categoryNamesById: Map<String, String> = emptyMap()
        ): CatalogMatcher<Series> = CatalogMatcher(
            entries = seriesList,
            tmdbIdOf = { it.tmdbId },
            nameOf = { it.name },
            posterOf = { it.cover },
            categoryNameOf = { it.remoteCategoryId?.let(categoryNamesById::get) },
            releaseDateOf = { it.releaseDate },
            recencyEpochSecOf = { it.lastModified?.toLongOrNull() ?: 0L }
        )

        internal fun resolveLocalMoviesFromList(
            items: List<TrendingMediaItem>,
            movies: List<Movie>,
            movieCategoryNames: Map<String, String> = emptyMap()
        ): List<LocalTrendingMedia<Movie>> {
            val movieItems = items.filter { it.isMovie }
            if (movieItems.isEmpty() || movies.isEmpty()) return emptyList()
            val matcher = createMovieMatcher(movies, movieCategoryNames)
            val seenIds = HashSet<Long>()
            return movieItems.mapNotNull { item ->
                val matched = matcher.findMatch(item)
                if (matched != null && seenIds.add(matched.id)) {
                    LocalTrendingMedia(
                        media = matched,
                        viewsCount = item.viewsCount,
                        uniqueViewersCount = item.uniqueViewersCount
                    )
                } else null
            }
        }

        internal fun resolveLocalSeriesFromList(
            items: List<TrendingMediaItem>,
            seriesList: List<Series>,
            seriesCategoryNames: Map<String, String> = emptyMap()
        ): List<LocalTrendingMedia<Series>> {
            val seriesItems = items.filter { !it.isMovie }
            if (seriesItems.isEmpty() || seriesList.isEmpty()) return emptyList()
            val matcher = createSeriesMatcher(seriesList, seriesCategoryNames)
            val seenIds = HashSet<Long>()
            return seriesItems.mapNotNull { item ->
                val matched = matcher.findMatch(item)
                if (matched != null && seenIds.add(matched.id)) {
                    LocalTrendingMedia(
                        media = matched,
                        viewsCount = item.viewsCount,
                        uniqueViewersCount = item.uniqueViewersCount
                    )
                } else null
            }
        }

        internal fun resolveLocalHomeItemsFromLists(
            items: List<TrendingMediaItem>,
            movies: List<Movie>,
            seriesList: List<Series>,
            movieCategoryNames: Map<String, String> = emptyMap(),
            seriesCategoryNames: Map<String, String> = emptyMap()
        ): List<LocalTrendingMedia<Any>> {
            if (items.isEmpty()) return emptyList()
            val movieMatcher by lazy { createMovieMatcher(movies, movieCategoryNames) }
            val seriesMatcher by lazy { createSeriesMatcher(seriesList, seriesCategoryNames) }
            val seenMovieIds = HashSet<Long>()
            val seenSeriesIds = HashSet<Long>()

            return items.mapNotNull { item ->
                if (item.isMovie) {
                    val matched = movieMatcher.findMatch(item)
                    if (matched != null && seenMovieIds.add(matched.id)) {
                        LocalTrendingMedia<Any>(
                            media = matched,
                            viewsCount = item.viewsCount,
                            uniqueViewersCount = item.uniqueViewersCount
                        )
                    } else null
                } else {
                    val matched = seriesMatcher.findMatch(item)
                    if (matched != null && seenSeriesIds.add(matched.id)) {
                        LocalTrendingMedia<Any>(
                            media = matched,
                            viewsCount = item.viewsCount,
                            uniqueViewersCount = item.uniqueViewersCount
                        )
                    } else null
                }
            }
        }

        internal fun resolveAgainstLists(
            items: List<TrendingMediaItem>,
            movies: List<Movie>,
            seriesList: List<Series>,
            movieCategoryNames: Map<String, String> = emptyMap(),
            seriesCategoryNames: Map<String, String> = emptyMap()
        ): List<ResolvedTrendingMedia> {
            val movieMatcher by lazy { createMovieMatcher(movies, movieCategoryNames) }
            val seriesMatcher by lazy { createSeriesMatcher(seriesList, seriesCategoryNames) }

            return items.map { item ->
                if (item.isMovie) {
                    val matched = movieMatcher.findMatch(item)
                    ResolvedTrendingMedia(
                        item = item,
                        localMovieId = matched?.id,
                        localTitle = matched?.name,
                        localPosterUrl = matched?.streamIcon
                    )
                } else {
                    val matched = seriesMatcher.findMatch(item)
                    ResolvedTrendingMedia(
                        item = item,
                        localSeriesId = matched?.id,
                        localTitle = matched?.name,
                        localPosterUrl = matched?.cover
                    )
                }
            }
        }
    }

    private val dedupePrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    // Shared in-memory caches (reused across Home, Movies, Series & Radar so revisiting tabs is 0ms)
    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightWeeklyFetchLock = Any()
    @Volatile
    private var inFlightWeeklyFetch: Deferred<List<TrendingMediaItem>>? = null

    @Volatile
    private var cachedWeeklyRawItems: List<TrendingMediaItem>? = null

    @Volatile
    private var cachedWeeklyFetchedAtMs: Long = 0L

    @Volatile
    private var cachedLocalHomeItems: List<LocalTrendingMedia<Any>>? = null
    @Volatile
    private var cachedLocalHomeAtMs: Long = 0L

    @Volatile
    private var cachedLocalMovies: List<LocalTrendingMedia<Movie>>? = null
    @Volatile
    private var cachedLocalMoviesAtMs: Long = 0L

    @Volatile
    private var cachedLocalSeries: List<LocalTrendingMedia<Series>>? = null
    @Volatile
    private var cachedLocalSeriesAtMs: Long = 0L

    fun buildMediaId(type: String, tmdbId: Int): String = "${type}_$tmdbId"

    internal fun shouldLogWatchView(mediaId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val lastLogged = dedupePrefs.getLong(KEY_PREFIX + mediaId, 0L)
        if (lastLogged <= 0L) return true
        return (nowMs - lastLogged) >= DEDUPE_WINDOW_MS
    }

    internal fun markWatchViewLogged(mediaId: String, nowMs: Long = System.currentTimeMillis()) {
        dedupePrefs.edit().putLong(KEY_PREFIX + mediaId, nowMs).apply()
    }

    fun invalidateMemoryCache(clearPersistedSnapshot: Boolean = false) {
        synchronized(inFlightWeeklyFetchLock) {
            inFlightWeeklyFetch = null
        }
        cachedWeeklyRawItems = null
        cachedWeeklyFetchedAtMs = 0L
        cachedLocalHomeItems = null
        cachedLocalHomeAtMs = 0L
        cachedLocalMovies = null
        cachedLocalMoviesAtMs = 0L
        cachedLocalSeries = null
        cachedLocalSeriesAtMs = 0L
        if (clearPersistedSnapshot) {
            dedupePrefs.edit()
                .remove(LOCAL_HOME_SNAPSHOT_KEY)
                .remove(LOCAL_HOME_SNAPSHOT_TS_KEY)
                .apply()
        }
    }

    /**
     * Atomically records a watch view on `trending_media/{type}_{tmdbId}` after >3 continuous minutes
     * of playback:
     * - If the doc doesn't exist: creates it with `views_count = 1`.
     * - If active (watched within last 7 days): increments `views_count` by `+1` and refreshes `last_watched_at`.
     * - If inactive for >7 days: resets `views_count = 1` and refreshes `last_watched_at` so stale titles
     *   restart cleanly in the current weekly window.
     * Locally deduplicated to at most once per mediaId per 24 hours per device.
     */
    suspend fun recordWatchView(
        tmdbId: Int,
        type: String, // "movie" or "tv"
        title: String,
        posterPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (tmdbId <= 0 || type !in setOf("movie", "tv")) {
            Log.d(TAG, "Ignoring watch view: invalid tmdbId=$tmdbId or type=$type")
            return@withContext false
        }

        val cleanTitle = title.trim().take(200)
        if (cleanTitle.isEmpty()) return@withContext false
        val cleanPoster = posterPath.trim().take(500)

        val mediaId = buildMediaId(type, tmdbId)
        val nowMs = System.currentTimeMillis()
        if (!shouldLogWatchView(mediaId, nowMs)) {
            Log.d(TAG, "Skipping trending increment for $mediaId (already logged within 24h)")
            return@withContext false
        }

        try {
            // Ensure silent Anonymous Auth is active before writing (required by firestore.rules)
            if (firebaseAuth.currentUser == null) {
                firebaseAuth.signInAnonymously().await()
            }
            val currentUid = firebaseAuth.currentUser?.uid?.takeIf { it.isNotBlank() }
                ?: return@withContext false

            val docRef = firestore.collection(COLLECTION_TRENDING).document(mediaId)
            firestore.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    val createPayload = hashMapOf(
                        "tmdb_id" to tmdbId,
                        "type" to type,
                        "title" to cleanTitle,
                        "poster_path" to cleanPoster,
                        "views_count" to 1,
                        "unique_viewers_count" to 1,
                        "viewer_uids" to listOf(currentUid),
                        "last_watched_at" to FieldValue.serverTimestamp()
                    )
                    transaction.set(docRef, createPayload)
                } else {
                    val existingLastWatchedMs = when (val rawTs = snapshot.get("last_watched_at")) {
                        is Timestamp -> rawTs.toDate().time
                        is Number -> rawTs.toLong()
                        else -> 0L
                    }
                    if (isWithinWeeklyWindow(existingLastWatchedMs, nowMs)) {
                        @Suppress("UNCHECKED_CAST")
                        val existingUids = (snapshot.get("viewer_uids") as? List<*>)
                            ?.mapNotNull { it as? String }
                            ?.filter { it.isNotBlank() }
                            .orEmpty()
                        val updatedUids = if (currentUid !in existingUids && existingUids.size < MAX_TRACKED_VIEWER_UIDS) {
                            existingUids + currentUid
                        } else {
                            existingUids
                        }
                        transaction.update(
                            docRef,
                            mapOf(
                                "views_count" to FieldValue.increment(1),
                                "unique_viewers_count" to updatedUids.size,
                                "viewer_uids" to updatedUids,
                                "last_watched_at" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        // Inactive for 7+ days -> reset weekly counters and distinct viewer set
                        transaction.update(
                            docRef,
                            mapOf(
                                "views_count" to 1,
                                "unique_viewers_count" to 1,
                                "viewer_uids" to listOf(currentUid),
                                "last_watched_at" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }.await()

            markWatchViewLogged(mediaId, nowMs)
            invalidateMemoryCache()
            Log.i(TAG, "Recorded weekly trending watch view for $mediaId ('$cleanTitle', uid=${currentUid.take(6)}…)")
            true
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Failed to record trending watch view for $mediaId: ${e.message}")
            false
        }
    }

    private fun parseTrendingSnapshot(
        snapshot: com.google.firebase.firestore.QuerySnapshot,
        nowMs: Long
    ): List<TrendingMediaItem> {
        return snapshot.documents.mapNotNull { doc ->
            val tmdbId = (doc.getLong("tmdb_id") ?: 0L).toInt()
            val type = doc.getString("type").orEmpty()
            val title = doc.getString("title").orEmpty()
            if (tmdbId <= 0 || title.isBlank() || type !in setOf("movie", "tv")) {
                return@mapNotNull null
            }
            val posterPath = doc.getString("poster_path").orEmpty()
            val viewsCount = doc.getLong("views_count") ?: 0L
            val viewerUidsSize = (doc.get("viewer_uids") as? List<*>)?.size ?: 0
            val uniqueViewers = maxOf(
                (doc.getLong("unique_viewers_count") ?: 0L).toInt(),
                viewerUidsSize
            )
            val lastWatchedMs = when (val rawTs = doc.get("last_watched_at")) {
                is Timestamp -> rawTs.toDate().time
                is Number -> rawTs.toLong()
                else -> 0L
            }
            if (!qualifiesAsTrending(uniqueViewers, lastWatchedMs, nowMs)) {
                return@mapNotNull null
            }
            TrendingMediaItem(
                mediaId = doc.id,
                tmdbId = tmdbId,
                type = type,
                title = title,
                posterPath = posterPath,
                viewsCount = viewsCount,
                lastWatchedAtMs = lastWatchedMs,
                uniqueViewersCount = uniqueViewers
            )
        }.sortedWith(
            compareByDescending<TrendingMediaItem> { it.uniqueViewersCount }
                .thenByDescending { it.viewsCount }
                .thenByDescending { it.lastWatchedAtMs }
        )
    }

    /**
     * Fetches active weekly trending items from Cloud Firestore (`last_watched_at >= now - 7 days`),
     * sorted by `unique_viewers_count` & `views_count` descending (then `last_watched_at` descending).
     * Shared across Home, Movies, Series, and Radar via a 15-minute in-memory cache.
     */
    private suspend fun fetchActiveWeeklyRawItems(forceRefresh: Boolean = false): List<TrendingMediaItem> =
        withContext(Dispatchers.IO) {
            val nowMs = System.currentTimeMillis()
            val existing = cachedWeeklyRawItems
            if (!forceRefresh && !existing.isNullOrEmpty() && (nowMs - cachedWeeklyFetchedAtMs) < MEMORY_CACHE_TTL_MS) {
                return@withContext existing.filter {
                    qualifiesAsTrending(it.uniqueViewersCount, it.lastWatchedAtMs, nowMs)
                }
            }

            // Coalesce concurrent callers into a single in-flight Firestore query so simultaneous
            // Home, Radar, Movies, and Series loads never trigger duplicate network reads.
            val deferred: Deferred<List<TrendingMediaItem>> = synchronized(inFlightWeeklyFetchLock) {
                val active = inFlightWeeklyFetch
                if (!forceRefresh && active != null && active.isActive) {
                    active
                } else {
                    val launched = fetchScope.async {
                        fetchActiveWeeklyRawItemsFromNetwork(
                            forceRefresh = forceRefresh,
                            fallbackExisting = existing
                        )
                    }
                    inFlightWeeklyFetch = launched
                    launched.invokeOnCompletion {
                        synchronized(inFlightWeeklyFetchLock) {
                            if (inFlightWeeklyFetch === launched) {
                                inFlightWeeklyFetch = null
                            }
                        }
                    }
                    launched
                }
            }

            deferred.await()
        }

    private suspend fun fetchActiveWeeklyRawItemsFromNetwork(
        forceRefresh: Boolean,
        fallbackExisting: List<TrendingMediaItem>?
    ): List<TrendingMediaItem> {
        val nowMs = System.currentTimeMillis()
        val cutoffTimestamp = Timestamp(Date(nowMs - WEEKLY_ACTIVE_WINDOW_MS))
        val startMs = System.currentTimeMillis()
        val freshItems = try {
            val query = firestore.collection(COLLECTION_TRENDING)
                .whereGreaterThanOrEqualTo("last_watched_at", cutoffTimestamp)
                .orderBy("last_watched_at", Query.Direction.DESCENDING)
                .limit(FIRESTORE_FETCH_LIMIT)
            var fromCacheFallback = false
            var snapshot = withTimeoutOrNull(FIRESTORE_TIMEOUT_MS) {
                if (forceRefresh) {
                    try {
                        query.get(Source.SERVER).await()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        query.get().await()
                    }
                } else {
                    query.get().await()
                }
            }
            if (snapshot == null) {
                Log.w(TAG, "Firestore trending_media timed out after ${FIRESTORE_TIMEOUT_MS}ms; trying Firestore local cache")
                fromCacheFallback = true
                snapshot = withTimeoutOrNull(FIRESTORE_CACHE_TIMEOUT_MS) {
                    try {
                        query.get(Source.CACHE).await()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            if (snapshot == null) {
                return fallbackExisting.orEmpty()
            }

            val parsed = parseTrendingSnapshot(snapshot, nowMs)
            val elapsedMs = System.currentTimeMillis() - startMs
            Log.d(
                TAG,
                "Fetched weekly trending_media in ${elapsedMs}ms (cacheFallback=$fromCacheFallback): rawDocs=${snapshot.size()}, qualified=${parsed.size}"
            )
            parsed
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch weekly trending_media from Firestore: ${e.message}")
            return fallbackExisting.orEmpty()
        }

        // Never pin an empty list for 15 minutes — allows immediate retry if Firestore was transient
        if (freshItems.isNotEmpty()) {
            cachedWeeklyRawItems = freshItems
            cachedWeeklyFetchedAtMs = nowMs
        }
        return freshItems
    }

    /**
     * Fetches the top weekly trending movies & series ordered by `views_count` descending
     * and resolves each item against the user's loaded ObjectBox catalog.
     */
    suspend fun getTopTrending(
        limit: Int = 40,
        forceRefresh: Boolean = false
    ): List<ResolvedTrendingMedia> = withContext(Dispatchers.IO) {
        val items = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh).take(limit)
        if (items.isEmpty()) return@withContext emptyList()
        resolveAgainstLocalCatalog(items)
    }

    private fun loadCategoryNamesByType(): Pair<Map<String, String>, Map<String, String>> {
        val allCategories = runCatching { boxStore.boxFor(Category::class.java).all }.getOrDefault(emptyList())
        val movieCats = HashMap<String, String>()
        val seriesCats = HashMap<String, String>()
        for (cat in allCategories) {
            if (cat.isVirtual || cat.categoryId.isBlank() || cat.categoryName.isBlank()) continue
            when {
                cat.type.equals("movie", ignoreCase = true) -> movieCats[cat.categoryId] = cat.categoryName
                cat.type.equals("series", ignoreCase = true) -> seriesCats[cat.categoryId] = cat.categoryName
            }
        }
        return movieCats to seriesCats
    }

    /**
     * Stage-2 full-title probes (cleaned raw title + primary normalized/bilingual candidates).
     * High precision so a single batched `OR` ObjectBox scan pulls almost exclusively true matches.
     */
    private fun extractFullTitleProbes(rawTitle: String): List<String> {
        val probes = LinkedHashSet<String>()
        val stripped = EXTRA_PROVIDER_PREFIX_REGEX.replace(rawTitle.trim(), "")
        val (cleaned, _) = TheIntroDbRepository.cleanTitleForTmdbSearch(stripped)
        if (cleaned.length >= 3) {
            probes.add(cleaned)
        }
        for (cand in extractTitleCandidates(rawTitle)) {
            if (cand.length >= 3) {
                probes.add(cand)
            }
            if (probes.size >= 3) break
        }
        return probes.toList()
    }

    /**
     * Stage-3 distinctive token stems used ONLY for items that did not match Stage 1 (`tmdbId`)
     * or Stage 2 (full title), catching Arabic hamza/tashkeel or minor spelling variations.
     */
    private fun extractDistinctiveTokenProbes(rawTitle: String): List<String> {
        val probes = LinkedHashSet<String>()
        for (cand in extractTitleCandidates(rawTitle)) {
            val tokens = cand.split(' ')
                .filter { it.length >= 4 && it !in WRAPPER_EDGE_WORDS && it !in GENERIC_TOKEN_STOP_WORDS }
                .sortedByDescending { it.length }
            for (tok in tokens.take(2)) {
                val stem = if (tok.startsWith("ال") && tok.length >= 6) tok.substring(2) else tok
                if (stem.length >= 4 && stem !in GENERIC_TOKEN_STOP_WORDS) {
                    probes.add(stem)
                }
            }
            if (probes.size >= 2) break
        }
        return probes.toList()
    }

    /**
     * Runs a batched `OR` ObjectBox `contains` query on [Movie_.name] so 20+ title probes are
     * evaluated in ONE native C++ table pass instead of 80+ separate full-table scans.
     */
    private fun queryMoviesByBatchedProbes(
        movieBox: io.objectbox.Box<Movie>,
        probes: List<String>,
        maxPerChunk: Long = 450L
    ): List<Movie> {
        if (probes.isEmpty()) return emptyList()
        val out = LinkedHashMap<Long, Movie>()
        for (chunk in probes.distinct().chunked(24)) {
            val found = runCatching {
                val qb = movieBox.query()
                chunk.forEachIndexed { idx, probe ->
                    qb.contains(Movie_.name, probe, StringOrder.CASE_INSENSITIVE)
                    if (idx < chunk.lastIndex) qb.or()
                }
                qb.build().use { it.find(0, maxPerChunk) }
            }.getOrDefault(emptyList())
            for (m in found) out[m.id] = m
        }
        return out.values.toList()
    }

    /**
     * Runs a batched `OR` ObjectBox `contains` query on [Series_.name] so 20+ title probes are
     * evaluated in ONE native C++ table pass instead of 80+ separate full-table scans.
     */
    private fun querySeriesByBatchedProbes(
        seriesBox: io.objectbox.Box<Series>,
        probes: List<String>,
        maxPerChunk: Long = 350L
    ): List<Series> {
        if (probes.isEmpty()) return emptyList()
        val out = LinkedHashMap<Long, Series>()
        for (chunk in probes.distinct().chunked(24)) {
            val found = runCatching {
                val qb = seriesBox.query()
                chunk.forEachIndexed { idx, probe ->
                    qb.contains(Series_.name, probe, StringOrder.CASE_INSENSITIVE)
                    if (idx < chunk.lastIndex) qb.or()
                }
                qb.build().use { it.find(0, maxPerChunk) }
            }.getOrDefault(emptyList())
            for (s in found) out[s.id] = s
        }
        return out.values.toList()
    }

    /**
     * 3-stage low-RAM, single-pass candidate fetcher for local [Movie] rows:
     *  1. Single `in(tmdbId)` scan
     *  2. Single batched `OR` scan of full cleaned titles for remaining items
     *  3. Optional single batched `OR` scan of distinctive tokens ONLY for items still unmatched
     */
    private fun fetchCandidateMoviesForTrending(
        movieItems: List<TrendingMediaItem>,
        movieCats: Map<String, String>
    ): List<Movie> {
        if (movieItems.isEmpty()) return emptyList()
        val movieBox = boxStore.boxFor(Movie::class.java)
        val candidatesById = LinkedHashMap<Long, Movie>()
        val matchedTmdbIds = HashSet<Long>()

        // Stage 1: Exact tmdbId match
        val tmdbIds = movieItems.mapNotNull { it.tmdbId.takeIf { id -> id > 0 }?.toLong() }.distinct().toLongArray()
        if (tmdbIds.isNotEmpty()) {
            runCatching {
                movieBox.query().`in`(Movie_.tmdbId, tmdbIds).build().use { it.find() }
            }.getOrDefault(emptyList()).forEach { movie ->
                candidatesById[movie.id] = movie
                if (movie.tmdbId > 0L) matchedTmdbIds.add(movie.tmdbId)
            }
        }

        // Stage 2: Single batched OR scan of full cleaned titles
        val remainingAfterTmdb = movieItems.filter { it.tmdbId <= 0 || it.tmdbId.toLong() !in matchedTmdbIds }
        if (remainingAfterTmdb.isNotEmpty()) {
            val fullProbes = remainingAfterTmdb.flatMap { extractFullTitleProbes(it.title) }
            for (m in queryMoviesByBatchedProbes(movieBox, fullProbes, maxPerChunk = 450L)) {
                candidatesById[m.id] = m
            }

            // Stage 3: Token fallback ONLY for items still unmatched after Stage 1 + Stage 2
            val quickMatcher = createMovieMatcher(candidatesById.values.toList(), movieCats)
            val stillUnmatched = remainingAfterTmdb.filter { quickMatcher.findMatch(it) == null }
            if (stillUnmatched.isNotEmpty()) {
                val tokenProbes = stillUnmatched.flatMap { extractDistinctiveTokenProbes(it.title) }
                for (m in queryMoviesByBatchedProbes(movieBox, tokenProbes, maxPerChunk = 300L)) {
                    candidatesById[m.id] = m
                }
            }
        }

        return candidatesById.values.toList()
    }

    /**
     * 3-stage low-RAM, single-pass candidate fetcher for local [Series] rows.
     */
    private fun fetchCandidateSeriesForTrending(
        seriesItems: List<TrendingMediaItem>,
        seriesCats: Map<String, String>
    ): List<Series> {
        if (seriesItems.isEmpty()) return emptyList()
        val seriesBox = boxStore.boxFor(Series::class.java)
        val candidatesById = LinkedHashMap<Long, Series>()
        val matchedTmdbIds = HashSet<Long>()

        // Stage 1: Exact tmdbId match
        val tmdbIds = seriesItems.mapNotNull { it.tmdbId.takeIf { id -> id > 0 }?.toLong() }.distinct().toLongArray()
        if (tmdbIds.isNotEmpty()) {
            runCatching {
                seriesBox.query().`in`(Series_.tmdbId, tmdbIds).build().use { it.find() }
            }.getOrDefault(emptyList()).forEach { s ->
                candidatesById[s.id] = s
                if (s.tmdbId > 0L) matchedTmdbIds.add(s.tmdbId)
            }
        }

        // Stage 2: Single batched OR scan of full cleaned titles
        val remainingAfterTmdb = seriesItems.filter { it.tmdbId <= 0 || it.tmdbId.toLong() !in matchedTmdbIds }
        if (remainingAfterTmdb.isNotEmpty()) {
            val fullProbes = remainingAfterTmdb.flatMap { extractFullTitleProbes(it.title) }
            for (s in querySeriesByBatchedProbes(seriesBox, fullProbes, maxPerChunk = 350L)) {
                candidatesById[s.id] = s
            }

            // Stage 3: Token fallback ONLY for items still unmatched after Stage 1 + Stage 2
            val quickMatcher = createSeriesMatcher(candidatesById.values.toList(), seriesCats)
            val stillUnmatched = remainingAfterTmdb.filter { quickMatcher.findMatch(it) == null }
            if (stillUnmatched.isNotEmpty()) {
                val tokenProbes = stillUnmatched.flatMap { extractDistinctiveTokenProbes(it.title) }
                for (s in querySeriesByBatchedProbes(seriesBox, tokenProbes, maxPerChunk = 250L)) {
                    candidatesById[s.id] = s
                }
            }
        }

        return candidatesById.values.toList()
    }

    private fun saveHomeLocalSnapshot(items: List<LocalTrendingMedia<Any>>) {
        if (items.isEmpty()) return
        val encoded = items.mapNotNull { entry ->
            when (val media = entry.media) {
                is Movie -> "m:${media.id}:${entry.viewsCount}:${entry.uniqueViewersCount}"
                is Series -> "s:${media.id}:${entry.viewsCount}:${entry.uniqueViewersCount}"
                else -> null
            }
        }.joinToString("\n")
        if (encoded.isNotBlank()) {
            dedupePrefs.edit()
                .putString(LOCAL_HOME_SNAPSHOT_KEY, encoded)
                .putLong(LOCAL_HOME_SNAPSHOT_TS_KEY, System.currentTimeMillis())
                .apply()
        }
    }

    /**
     * Instant (<15ms) local Home trending hydration from persisted ObjectBox primary keys.
     * Lets Home render "Trending This Week" immediately on cold boot without waiting for Firestore.
     */
    suspend fun getCachedLocalHomeItems(limit: Int = 20): List<LocalTrendingMedia<Any>> =
        withContext(Dispatchers.IO) {
            cachedLocalHomeItems?.takeIf { it.isNotEmpty() }?.let { return@withContext it.take(limit) }

            val ts = dedupePrefs.getLong(LOCAL_HOME_SNAPSHOT_TS_KEY, 0L)
            val raw = dedupePrefs.getString(LOCAL_HOME_SNAPSHOT_KEY, null)
            if (raw.isNullOrBlank() || ts <= 0L || (System.currentTimeMillis() - ts) > LOCAL_SNAPSHOT_MAX_AGE_MS) {
                return@withContext emptyList()
            }

            data class SnapRow(val kind: String, val id: Long, val views: Long, val unique: Int)
            val rows = raw.lineSequence().mapNotNull { line ->
                val parts = line.split(':')
                if (parts.size < 4) return@mapNotNull null
                val kind = parts[0]
                val id = parts[1].toLongOrNull() ?: return@mapNotNull null
                val views = parts[2].toLongOrNull() ?: 0L
                val unique = parts[3].toIntOrNull() ?: 0
                SnapRow(kind, id, views, unique)
            }.take(limit).toList()

            if (rows.isEmpty()) return@withContext emptyList()

            try {
                val movieIds = rows.filter { it.kind == "m" }.map { it.id }
                val seriesIds = rows.filter { it.kind == "s" }.map { it.id }
                val movieById = if (movieIds.isNotEmpty()) {
                    runCatching {
                        boxStore.boxFor(Movie::class.java).get(movieIds).filterNotNull().associateBy { it.id }
                    }.getOrDefault(emptyMap())
                } else emptyMap()
                val seriesById = if (seriesIds.isNotEmpty()) {
                    runCatching {
                        boxStore.boxFor(Series::class.java).get(seriesIds).filterNotNull().associateBy { it.id }
                    }.getOrDefault(emptyMap())
                } else emptyMap()

                rows.mapNotNull { r ->
                    val media: Any? = if (r.kind == "m") movieById[r.id] else seriesById[r.id]
                    if (media != null) {
                        LocalTrendingMedia(
                            media = media,
                            viewsCount = r.views,
                            uniqueViewersCount = r.unique
                        )
                    } else null
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }

    /**
     * Returns weekly trending Movies resolved directly to local [Movie] entities
     * paired with their view counts for the Movies page row.
     */
    suspend fun getTopTrendingLocalMovies(
        limit: Int = 20,
        forceRefresh: Boolean = false
    ): List<LocalTrendingMedia<Movie>> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val cached = cachedLocalMovies
        if (!forceRefresh && !cached.isNullOrEmpty() && (nowMs - cachedLocalMoviesAtMs) < MEMORY_CACHE_TTL_MS) {
            return@withContext cached.take(limit)
        }

        val movieItems = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh)
            .filter { it.isMovie }
            .take(limit * 2)
        if (movieItems.isEmpty()) return@withContext emptyList()

        try {
            val startMs = System.currentTimeMillis()
            val (movieCats, _) = loadCategoryNamesByType()
            val candidateMovies = fetchCandidateMoviesForTrending(movieItems, movieCats)
            val resolved = resolveLocalMoviesFromList(movieItems, candidateMovies, movieCats)
            Log.d(
                TAG,
                "Resolved local trending movies in ${System.currentTimeMillis() - startMs}ms: input=${movieItems.size}, candidates=${candidateMovies.size}, matched=${resolved.size}"
            )
            if (resolved.isNotEmpty()) {
                cachedLocalMovies = resolved
                cachedLocalMoviesAtMs = System.currentTimeMillis()
            }
            resolved.take(limit)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    /**
     * Returns weekly trending Series resolved directly to local [Series] entities
     * paired with their view counts for the Series page row.
     */
    suspend fun getTopTrendingLocalSeries(
        limit: Int = 20,
        forceRefresh: Boolean = false
    ): List<LocalTrendingMedia<Series>> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val cached = cachedLocalSeries
        if (!forceRefresh && !cached.isNullOrEmpty() && (nowMs - cachedLocalSeriesAtMs) < MEMORY_CACHE_TTL_MS) {
            return@withContext cached.take(limit)
        }

        val seriesItems = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh)
            .filter { !it.isMovie }
            .take(limit * 2)
        if (seriesItems.isEmpty()) return@withContext emptyList()

        try {
            val startMs = System.currentTimeMillis()
            val (_, seriesCats) = loadCategoryNamesByType()
            val candidateSeries = fetchCandidateSeriesForTrending(seriesItems, seriesCats)
            val resolved = resolveLocalSeriesFromList(seriesItems, candidateSeries, seriesCats)
            Log.d(
                TAG,
                "Resolved local trending series in ${System.currentTimeMillis() - startMs}ms: input=${seriesItems.size}, candidates=${candidateSeries.size}, matched=${resolved.size}"
            )
            if (resolved.isNotEmpty()) {
                cachedLocalSeries = resolved
                cachedLocalSeriesAtMs = System.currentTimeMillis()
            }
            resolved.take(limit)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    /**
     * Returns combined weekly trending Movies & Series resolved to local [Movie] / [Series]
     * entities paired with their view counts for the Home screen quick-access row.
     */
    suspend fun getTopTrendingLocalHomeItems(
        limit: Int = 20,
        forceRefresh: Boolean = false
    ): List<LocalTrendingMedia<Any>> = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val cached = cachedLocalHomeItems
        if (!forceRefresh && !cached.isNullOrEmpty() && (nowMs - cachedLocalHomeAtMs) < MEMORY_CACHE_TTL_MS) {
            return@withContext cached.take(limit)
        }

        val items = fetchActiveWeeklyRawItems(forceRefresh = forceRefresh).take(limit * 2)
        if (items.isEmpty()) return@withContext emptyList()

        try {
            val startMs = System.currentTimeMillis()
            val movieItems = items.filter { it.isMovie }
            val seriesItems = items.filter { !it.isMovie }
            val (movieCats, seriesCats) = loadCategoryNamesByType()
            val candidateMovies = fetchCandidateMoviesForTrending(movieItems, movieCats)
            val candidateSeries = fetchCandidateSeriesForTrending(seriesItems, seriesCats)
            val resolved = resolveLocalHomeItemsFromLists(items, candidateMovies, candidateSeries, movieCats, seriesCats)
            Log.d(
                TAG,
                "Resolved local trending home items in ${System.currentTimeMillis() - startMs}ms: input=${items.size}, candM=${candidateMovies.size}, candS=${candidateSeries.size}, matched=${resolved.size}"
            )
            if (resolved.isNotEmpty()) {
                cachedLocalHomeItems = resolved
                cachedLocalHomeAtMs = System.currentTimeMillis()
                saveHomeLocalSnapshot(resolved.take(limit))
            }
            resolved.take(limit)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    internal fun resolveAgainstLocalCatalog(items: List<TrendingMediaItem>): List<ResolvedTrendingMedia> {
        return try {
            val movieItems = items.filter { it.isMovie }
            val seriesItems = items.filter { !it.isMovie }
            val (movieCats, seriesCats) = loadCategoryNamesByType()
            val candidateMovies = fetchCandidateMoviesForTrending(movieItems, movieCats)
            val candidateSeries = fetchCandidateSeriesForTrending(seriesItems, seriesCats)
            resolveAgainstLists(items, candidateMovies, candidateSeries, movieCats, seriesCats)
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }
}
