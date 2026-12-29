package com.eliteprime.app.data.radar

import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.CachedMatchedChannelGroup
import com.eliteprime.app.data.model.ChannelMatchTier
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.toSmallSportsDbImage
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Strict API-Only LiveStream channel matcher:
 *  - Matches EXCLUSIVELY against the official TV broadcasters present on each fixture
 *    (`match.tvChannels` from the centralized Firestore Sports Radar cache).
 *  - Zero Tier 2 league-network guessing or fallback injection: if `tvChannels` is empty
 *    or none of the official broadcasters exist in the user's playlist, returns emptyList().
 *  - Enforces exact brand + qualifier + channel number + country alignment so unrelated
 *    regional or numbered feeds never false-match.
 *  - Uses an in-memory inverted token index cached per playlist for <1ms lookup speed.
 *  - Deduplicates identical / time-shifted (+6H) copies and prioritizes 4K / RAW / FHD over SD / LQ.
 */
@Singleton
class SportsChannelMatcher @Inject constructor() {

    companion object {
        private val NOISE_WORDS = setOf(
            "hd", "fhd", "uhd", "4k", "8k", "sd", "lq", "hq", "hevc", "h265", "h264", "raw",
            "vip", "ch", "channel", "live", "backup", "bak", "bk", "low", "high", "mobile",
            "50fps", "60fps", "fps", "3840p", "2160p", "1080p", "720p", "480p", "360p",
            "full", "quality", "stream", "direct", "timeshift", "multi", "audio",
            "east", "west", "amz", "sat", "web", "src", "dolby", "atmos", "hdr", "sdr"
        )

        // Optional connector prepositions stripped only when comparing multi-word Spanish/French/English titles
        private val FILLER_PREPOSITIONS = setOf("de", "del")

        private val COUNTRY_PREFIX_REGEX = Regex(
            """^\s*(?:(?:ex[\-\s]?yu|[a-z]{2,3})\s*[:|\-/•]\s*|(?:[a-z]|[0-9]{1,2}k|◉)\s*:\s*|\[[^\]]+]\s*|\([^)]+\)\s*)+""",
            RegexOption.IGNORE_CASE
        )

        private val PROVIDER_QUALITY_PREFIX_REGEX = Regex(
            """^\s*(?:[0-9]{1,2}k|uhd|fhd|hd|sd|raw|vip|◉)\s*:\s*""",
            RegexOption.IGNORE_CASE
        )

        private val LEADING_REGION_CODE_REGEX = Regex(
            """^\s*(ex[\-\s]?yu|[a-z]{2,3})\s*[:|\-/•]""",
            RegexOption.IGNORE_CASE
        )

        private val BRACKET_REGION_CODE_REGEX = Regex(
            """^\s*[\[(]\s*(ex[\-\s]?yu|[a-z]{2,3})\s*[\])]""",
            RegexOption.IGNORE_CASE
        )

        private val TIME_SHIFT_REGEX = Regex(
            """(?:^|\s)[+\-]\s*\d{1,2}\s*h(?:\b|$)|\btimeshift\b""",
            RegexOption.IGNORE_CASE
        )

        private val SOURCE_TAG_PAREN_REGEX = Regex(
            """[(\[]\s*(?:stc|stz|bk|back[\-\s]?up|sat|web(?:\s+\d+p)?|low\s*bit|feed|sp|multi[\-\s]?audio|und)\s*[)\]]""",
            RegexOption.IGNORE_CASE
        )

        private val DISPLAY_NOISE_TAG_REGEX = Regex(
            """\b(?:hevc|h\.?265|h\.?264|50\s*fps|60\s*fps|fps|3840p?|2160p?|1080p?|720p?|480p?|360p?|fhd|uhd|4k|8k|hd|sd|lq|hq|raw|vip|backup|bak|bk|amz|sat|web|dolby|atmos|hdr|low\s*quality|low|mobile|direct|stream|timeshift)\b""",
            RegexOption.IGNORE_CASE
        )

        private val SOCCER_SPORTS_REGEX = Regex("""(sp)⚽\uFE0F?(rts?)""", RegexOption.IGNORE_CASE)
        private val DISPLAY_DECORATION_REGEX = Regex("""[#*_=~•|◉]+""")
        private val EMPTY_BRACKETS_REGEX = Regex("""\(\s*\)|\[\s*]""")
        private val MULTI_SPACE_REGEX = Regex("""\s+""")
        private val NUMBER_REGEX = Regex("""\b(\d{1,3})\b""")
        private val DIACRITICS_REGEX = Regex("""\p{InCombiningDiacriticalMarks}+""")
        private val ALPHA_DIGIT_BOUNDARY_REGEX = Regex("""([a-z])(\d)""")
        private val DIGIT_ALPHA_BOUNDARY_REGEX = Regex("""(\d)([a-z])""")

        // Brand alias normalizers applied BEFORE punctuation stripping
        private val MOVISTAR_PLUS_REGEX = Regex("""\bm\s*\+\s*""", RegexOption.IGNORE_CASE)
        private val MOVISTAR_DOT_REGEX = Regex("""\bm\.\s*(?=(?:liga|laliga|la\s+liga|vamos|deportes|futbol))""", RegexOption.IGNORE_CASE)
        private val MOVISTAR_WORD_PLUS_REGEX = Regex("""\bmovistar\s*\+""", RegexOption.IGNORE_CASE)
        private val CANAL_PLUS_REGEX = Regex("""\bcanal\s*\+""", RegexOption.IGNORE_CASE)
        private val PARAMOUNT_PLUS_REGEX = Regex("""\bparamount\s*\+""", RegexOption.IGNORE_CASE)
        private val ESPN_PLUS_REGEX = Regex("""\bespn\s*\+""", RegexOption.IGNORE_CASE)
        private val STAR_PLUS_REGEX = Regex("""\bstar\s*\+""", RegexOption.IGNORE_CASE)
        private val LA_LIGA_REGEX = Regex("""\bla\s+liga\b""", RegexOption.IGNORE_CASE)

        // Quality detection patterns (checked on folded channel name after stripping provider prefix)
        private val Q_4K_UHD_REGEX = Regex("""\b(8k|4k|uhd|2160p?|3840p?)\b""", RegexOption.IGNORE_CASE)
        private val Q_RAW_REGEX = Regex("""\b(raw|original|src)\b""", RegexOption.IGNORE_CASE)
        private val Q_FHD_REGEX = Regex("""\b(fhd|full\s*hd|1080p?|hevc|h\.?265|50fps|60fps)\b""", RegexOption.IGNORE_CASE)
        private val Q_HD_REGEX = Regex("""\b(hd|720p?|hq)\b""", RegexOption.IGNORE_CASE)
        private val Q_LOW_REGEX = Regex("""\b(sd|lq|low|low\s*quality|480p?|360p?|mobile|backup|bak|slow)\b""", RegexOption.IGNORE_CASE)

        // Strong non-Arabic region/language markers (pre-compiled into a single fast regex for beIN Arabic detection)
        private val NON_ARABIC_MARKERS = listOf(
            "uk", "us", "usa", "en", "eng", "english", "fr", "fra", "france",
            "es", "esp", "spain", "de", "ger", "germany", "it", "ita", "italy",
            "tr", "tur", "turkey", "pt", "por", "nl", "pl", "ru", "br", "lat",
            "au", "aus", "nz", "ca", "deportes", "espanol", "espana",
            "tnt", "sky sport", "movistar", "dazn", "canal+", "canal plus",
            "espn", "fox", "nbc", "peacock", "paramount", "cbs", "premier sports",
            "bt sport", "viaplay", "eurosport", "nova sport", "setanta", "supersport",
            "max", "xtra", "asia"
        )
        private val NON_ARABIC_MARKERS_REGEX = Regex(
            """\b(?:${NON_ARABIC_MARKERS.joinToString("|") { Regex.escape(it) }})\b""",
            RegexOption.IGNORE_CASE
        )

        private val ARABIC_PREFIX_REGEX = Regex(
            """(^|[\s|\[\](:/\-])(ar|ara|arabic|mena|ksa|uae|qatar|egy|beinar|bein\s*ar)([\s|\[\]):/\-]|$)""",
            RegexOption.IGNORE_CASE
        )

        private val ARABIC_SHORT_NETWORK_REGEX = Regex("""\bssc\b""", RegexOption.IGNORE_CASE)
        private val ARABIC_LONG_NETWORK_KEYWORDS = listOf(
            "thmanyah", "thamanyah", "ad sport", "abu dhabi", "alkass",
            "al kass", "kass", "starzplay", "riyadiya", "on time",
            "ontime", "dubai sport", "sharjah sport", "kuwait sport", "oman sport",
            "بي ان", "السعودية الرياضية", "الكاس", "الكأس", "أبوظبي", "ابوظبي", "ثمانية", "الرياضية"
        )

        private val ARABIC_SCRIPT_REGEX = Regex("""[\u0600-\u06FF]""")

        // Group all quality/source variants of the exact same logical channel into a dropdown (best quality first)
        private const val MAX_VARIANTS_PER_LOGICAL_CHANNEL = 12
        private const val MAX_CHANNELS_PER_BROADCASTER = 3

        // Country aliases mapped to canonical 2-letter ISO codes (lowercase)
        private val COUNTRY_ALIASES = mapOf(
            "uk" to "gb", "united kingdom" to "gb", "gb" to "gb", "gbr" to "gb", "england" to "gb", "eng" to "gb",
            "ie" to "ie", "irl" to "ie", "ireland" to "ie",
            "us" to "us", "usa" to "us", "united states" to "us",
            "es" to "es", "esp" to "es", "spain" to "es", "espana" to "es",
            "de" to "de", "ger" to "de", "deu" to "de", "germany" to "de",
            "at" to "at", "aut" to "at", "austria" to "at",
            "ch" to "ch", "che" to "ch", "switzerland" to "ch",
            "fr" to "fr", "fra" to "fr", "france" to "fr",
            "it" to "it", "ita" to "it", "italy" to "it",
            "pt" to "pt", "por" to "pt", "prt" to "pt", "portugal" to "pt",
            "nl" to "nl", "ned" to "nl", "nld" to "nl", "netherlands" to "nl",
            "be" to "be", "bel" to "be", "belgium" to "be",
            "pl" to "pl", "pol" to "pl", "poland" to "pl",
            "tr" to "tr", "tur" to "tr", "turkey" to "tr",
            "au" to "au", "aus" to "au", "australia" to "au",
            "nz" to "nz", "nzl" to "nz", "new zealand" to "nz",
            "ca" to "ca", "can" to "ca", "canada" to "ca",
            "si" to "si", "slo" to "si", "svn" to "si", "slovenia" to "si",
            "hr" to "hr", "cro" to "hr", "hrv" to "hr", "croatia" to "hr",
            "rs" to "rs", "srb" to "rs", "serbia" to "rs",
            "ba" to "ba", "bih" to "ba", "bosnia" to "ba",
            "ex-yu" to "balkan", "exyu" to "balkan", "ex yu" to "balkan", "yu" to "balkan",
            "cz" to "cz", "cze" to "cz", "czechia" to "cz", "czech republic" to "cz",
            "sk" to "sk", "svk" to "sk", "slovakia" to "sk",
            "lv" to "lv", "lva" to "lv", "latvia" to "lv",
            "lt" to "lt", "ltu" to "lt", "lithuania" to "lt",
            "ee" to "ee", "est" to "ee", "estonia" to "ee",
            "is" to "is", "isl" to "is", "iceland" to "is",
            "fi" to "fi", "fin" to "fi", "finland" to "fi",
            "se" to "se", "swe" to "se", "sweden" to "se",
            "no" to "no", "nor" to "no", "norway" to "no",
            "dk" to "dk", "den" to "dk", "dnk" to "dk", "denmark" to "dk",
            "gr" to "gr", "gre" to "gr", "grc" to "gr", "greece" to "gr",
            "ro" to "ro", "rou" to "ro", "romania" to "ro",
            "bg" to "bg", "bgr" to "bg", "bulgaria" to "bg",
            "hu" to "hu", "hun" to "hu", "hungary" to "hu",
            "ua" to "ua", "ukr" to "ua", "ukraine" to "ua",
            "ru" to "ru", "rus" to "ru", "russia" to "ru",
            "in" to "in", "ind" to "in", "india" to "in",
            "br" to "br", "bra" to "br", "brazil" to "br",
            "mx" to "mx", "mex" to "mx", "mexico" to "mx",
            "ar" to "ar", "ara" to "ar", "mena" to "ar", "arabic" to "ar",
            "qa" to "qa", "qat" to "qa", "qatar" to "qa",
            "sa" to "sa", "ksa" to "sa", "saudi arabia" to "sa",
            "ae" to "ae", "uae" to "ae", "united arab emirates" to "ae",
            "eg" to "eg", "egy" to "eg", "egypt" to "eg",
            "kw" to "kw", "kuwait" to "kw",
            "bh" to "bh", "bahrain" to "bh",
            "om" to "om", "oman" to "om",
            "ma" to "ma", "mar" to "ma", "morocco" to "ma"
        )

        // Pre-compiled country hint regexes (for regional brand matching like "DAZN Spain")
        private val COUNTRY_NAME_HINT_REGEXES: Map<String, Regex> = mapOf(
            "es" to listOf("spain", "espana", "espanol"),
            "de" to listOf("germany", "deutsch"),
            "it" to listOf("italy", "italia"),
            "fr" to listOf("france"),
            "gb" to listOf("uk", "england"),
            "pt" to listOf("portugal"),
            "ca" to listOf("canada"),
            "us" to listOf("usa", "united states"),
            "au" to listOf("australia"),
            "nz" to listOf("new zealand"),
            "pl" to listOf("poland", "polska"),
            "nl" to listOf("netherlands", "nederland")
        ).mapValues { (_, hints) ->
            Regex("""\b(?:${hints.joinToString("|") { Regex.escape(it) }})\b""")
        }

        private val ARAB_ISO_CODES = setOf("ar", "qa", "sa", "ae", "eg", "kw", "bh", "om", "ma")
        private val BALKAN_ISO_CODES = setOf("si", "hr", "rs", "ba", "me", "mk")

        // Decorative category separator patterns commonly embedded in live playlists
        private val SEPARATOR_PATTERN_REGEX = Regex("""(###|---|===|\*\*\*|~~~|•••|━━━|───|═══|▪▪▪|◆◆◆|▬▬▬|___|\+\+\+|<<<|>>>)""")

        /**
         * Converts a 2-letter ISO country code (e.g., "GB", "ES", "SA", "AE") into its
         * Unicode flag emoji (🇬🇧, 🇪🇸, 🇸🇦, 🇦🇪). Returns "" for pan-Arab "AR" or unknown codes.
         */
        fun countryCodeToFlag(code: String): String {
            val upper = code.trim().uppercase(Locale.US)
            if (upper.length != 2 || upper == "AR") return ""
            if (upper[0] !in 'A'..'Z' || upper[1] !in 'A'..'Z') return ""
            val first = Character.toChars(0x1F1E6 + (upper[0] - 'A'))
            val second = Character.toChars(0x1F1E6 + (upper[1] - 'A'))
            return String(first) + String(second)
        }
    }

    data class StreamQuality(
        val rank: Int,
        val label: String
    )

    private data class PlaylistFingerprint(
        val size: Int,
        val firstId: Long,
        val middleId: Long,
        val lastId: Long,
        val firstName: String,
        val lastName: String
    )

    private data class CachedChannelIndex(
        val fingerprint: PlaylistFingerprint,
        val tokenIndex: Map<String, List<NormalizedStream>>,
        val canonicalLookup: Map<Long, String>,
        val timeShiftLookup: Map<Long, Boolean>
    )

    @Volatile
    private var cachedIndex: CachedChannelIndex? = null

    private val matchedResultCache = ConcurrentHashMap<String, List<MatchedRadarChannel>>()
    private val hydratedEventResultCache = ConcurrentHashMap<String, List<MatchedRadarChannel>>()

    val indexedPlaylistSize: Int
        get() = cachedIndex?.fingerprint?.size ?: -1

    fun isIndexWarm(): Boolean = cachedIndex != null

    fun invalidateCache() {
        cachedIndex = null
        matchedResultCache.clear()
        hydratedEventResultCache.clear()
    }

    fun clearMatchResultCache() {
        matchedResultCache.clear()
        hydratedEventResultCache.clear()
    }

    fun getCachedMatchResult(match: RadarMatch, maxResults: Int = 18): List<MatchedRadarChannel>? {
        if (match.idEvent.isNotBlank()) {
            hydratedEventResultCache[match.idEvent]?.let { return it.take(maxResults) }
        }
        if (cachedIndex == null) return null
        return matchedResultCache[buildMatchCacheKey(match, maxResults)]
    }

    fun putHydratedEventResult(eventId: String, channels: List<MatchedRadarChannel>) {
        if (eventId.isNotBlank() && channels.isNotEmpty()) {
            hydratedEventResultCache[eventId] = channels
        }
    }

    /**
     * Converts computed [MatchedRadarChannel] groups into compact PII-free ID records
     * suitable for shared Cloud Firestore (`sports_radar_channels/{eventId}`) caching.
     */
    fun toCachedChannelGroups(
        channels: List<MatchedRadarChannel>,
        maxGroups: Int = 25
    ): List<CachedMatchedChannelGroup> {
        return channels.take(maxGroups).map { ch ->
            val variantIds = if (ch.variants.isNotEmpty()) {
                ch.variants.map { it.stream.id }.distinct().take(MAX_VARIANTS_PER_LOGICAL_CHANNEL)
            } else {
                listOf(ch.stream.id)
            }
            CachedMatchedChannelGroup(
                primaryStreamId = ch.stream.id,
                variantStreamIds = variantIds,
                matchedLabel = ch.matchedLabel,
                displayName = ch.displayName.ifBlank { cleanDisplayName(ch.stream.name) },
                isArabicChannel = ch.isArabicChannel,
                score = ch.score,
                broadcasterLogoUrl = ch.broadcasterLogoUrl,
                countryCode = ch.countryCode
            )
        }
    }

    /**
     * Instantly hydrates shared Firestore cached channel IDs against the user's local
     * ObjectBox streams (`streamById` fetched via fast PK lookup `liveBox.get(ids)`).
     * Filters out hidden/locked/missing streams and preserves best-quality variant ordering.
     */
    fun hydrateCachedChannelGroups(
        groups: List<CachedMatchedChannelGroup>,
        streamById: Map<Long, LiveStream>,
        maxResults: Int = 18
    ): List<MatchedRadarChannel> {
        if (groups.isEmpty() || streamById.isEmpty()) return emptyList()
        val hydrated = ArrayList<MatchedRadarChannel>(groups.size)

        for (group in groups) {
            val orderedIds = buildList {
                add(group.primaryStreamId)
                group.variantStreamIds.forEach { id ->
                    if (id != group.primaryStreamId) add(id)
                }
            }.take(MAX_VARIANTS_PER_LOGICAL_CHANNEL)

            val resolvedVariants = orderedIds.mapNotNull { streamId ->
                val stream = streamById[streamId] ?: return@mapNotNull null
                if (stream.isHidden || stream.isLocked || stream.name.isBlank()) return@mapNotNull null
                val quality = detectQuality(stream.name)
                val cleanName = group.displayName.ifBlank { cleanDisplayName(stream.name) }
                MatchedRadarChannel(
                    stream = stream,
                    tier = ChannelMatchTier.TIER_1_BROADCASTER,
                    matchedLabel = group.matchedLabel,
                    isArabicChannel = group.isArabicChannel,
                    score = group.score,
                    qualityRank = quality.rank,
                    qualityLabel = quality.label,
                    broadcasterLogoUrl = group.broadcasterLogoUrl.toSmallSportsDbImage(),
                    countryCode = group.countryCode,
                    displayName = cleanName
                )
            }
            if (resolvedVariants.isEmpty()) continue

            val sortedVariants = resolvedVariants.sortedWith(
                compareBy<MatchedRadarChannel> { TIME_SHIFT_REGEX.containsMatchIn(it.stream.name) }
                    .thenByDescending { it.qualityRank }
                    .thenBy { it.stream.name.length }
            )
            val primary = sortedVariants.first()
            hydrated.add(
                if (sortedVariants.size > 1) primary.copy(variants = sortedVariants) else primary
            )
        }

        return hydrated
            .sortedWith(
                compareByDescending<MatchedRadarChannel> { it.isArabicChannel }
                    .thenByDescending { it.qualityRank }
                    .thenByDescending { it.score }
                    .thenBy { it.displayName.lowercase(Locale.US) }
            )
            .take(maxResults)
    }

    /**
     * Pre-builds and caches an in-memory inverted token index of all active non-separator
     * LiveStreams once per playlist so per-match API broadcaster matching runs in <1ms.
     */
    fun warmSportsIndex(liveStreams: List<LiveStream>) {
        if (liveStreams.isEmpty()) {
            invalidateCache()
            return
        }
        ensureIndex(liveStreams)
    }

    fun matchChannelsUsingWarmIndex(
        match: RadarMatch,
        maxResults: Int = 18
    ): List<MatchedRadarChannel>? {
        val index = cachedIndex ?: return null
        if (match.tvChannels.isEmpty()) return emptyList()
        val cacheKey = buildMatchCacheKey(match, maxResults)
        matchedResultCache[cacheKey]?.let { return it }

        val computed = matchAgainstIndex(match, index, maxResults)
        matchedResultCache[cacheKey] = computed
        return computed
    }

    fun matchChannels(
        match: RadarMatch,
        liveStreams: List<LiveStream>,
        maxResults: Int = 18
    ): List<MatchedRadarChannel> {
        // Strict API-only matching: zero Tier 2 fallback when API returned no broadcasters
        if (liveStreams.isEmpty() || match.tvChannels.isEmpty()) return emptyList()

        val index = ensureIndex(liveStreams)
        val cacheKey = buildMatchCacheKey(match, maxResults)
        matchedResultCache[cacheKey]?.let { return it }

        val computed = matchAgainstIndex(match, index, maxResults)
        matchedResultCache[cacheKey] = computed
        return computed
    }

    private fun buildMatchCacheKey(match: RadarMatch, maxResults: Int): String {
        val tvHash = match.tvChannels.joinToString(",") { "${it.channelName}|${it.country}" }.hashCode()
        return "${match.idEvent}|$tvHash|$maxResults"
    }

    private fun computeFingerprint(liveStreams: List<LiveStream>): PlaylistFingerprint {
        val size = liveStreams.size
        val first = liveStreams.first()
        val middle = liveStreams[size / 2]
        val last = liveStreams.last()
        return PlaylistFingerprint(
            size = size,
            firstId = first.id,
            middleId = middle.id,
            lastId = last.id,
            firstName = first.name,
            lastName = last.name
        )
    }

    private fun ensureIndex(liveStreams: List<LiveStream>): CachedChannelIndex {
        val fp = computeFingerprint(liveStreams)
        val existing = cachedIndex
        if (existing != null && existing.fingerprint == fp) {
            return existing
        }

        val tokenMap = HashMap<String, MutableList<NormalizedStream>>(minOf(liveStreams.size, 4096))
        val canonicalLookup = HashMap<Long, String>(liveStreams.size)
        val timeShiftLookup = HashMap<Long, Boolean>(liveStreams.size)

        for (stream in liveStreams) {
            if (stream.isHidden || stream.isLocked) continue
            val rawName = stream.name
            if (rawName.isBlank() || isSeparatorLine(rawName)) continue

            val isArabic = detectArabicChannel(rawName)
            val explicitCountry = extractExplicitCountry(rawName, isArabic)
            val isTimeShifted = TIME_SHIFT_REGEX.containsMatchIn(rawName)
            val normFull = normalizeName(rawName)
            if (normFull.isEmpty()) continue

            val tokens = tokenizeFromNormalized(normFull)
            if (tokens.isEmpty()) continue
            val alphaTokens = extractAlphaTokens(tokens)
            val numbers = extractNumbersFromNormalized(normFull)
            val countryBucket = explicitCountry ?: if (isArabic) "ar" else "intl"
            val canonicalKey = "$countryBucket|$normFull"

            // Defer expensive cleanDisplayName / detectQuality / resolveDisplayCountryCode
            // out of the 25k-channel indexing loop — compute only for matched candidates (<30)!
            val normalized = NormalizedStream(
                stream = stream,
                rawLower = stripAccents(rawName.lowercase(Locale.US)),
                normalizedFull = normFull,
                canonicalKey = canonicalKey,
                explicitCountry = explicitCountry,
                alphaTokens = alphaTokens,
                numbers = numbers,
                isArabic = isArabic
            )

            for (alpha in alphaTokens) {
                if (alpha.length >= 2) {
                    tokenMap.getOrPut(alpha) { ArrayList(8) }.add(normalized)
                }
            }
            canonicalLookup[stream.id] = canonicalKey
            timeShiftLookup[stream.id] = isTimeShifted
        }

        val fresh = CachedChannelIndex(
            fingerprint = fp,
            tokenIndex = tokenMap,
            canonicalLookup = canonicalLookup,
            timeShiftLookup = timeShiftLookup
        )
        cachedIndex = fresh
        matchedResultCache.clear()
        return fresh
    }

    internal fun isSeparatorLine(channelName: String): Boolean {
        val trimmed = channelName.trim()
        if (trimmed.length < 2) return true
        if (SEPARATOR_PATTERN_REGEX.containsMatchIn(trimmed)) return true
        var alnumCount = 0
        for (i in trimmed.indices) {
            if (Character.isLetterOrDigit(trimmed[i])) {
                alnumCount++
                if (alnumCount >= 2) return false
            }
        }
        return true
    }

    /**
     * Produces a clean, single-line StreamFC-style display name by stripping noisy tags
     * (`+6H`, `HEVC`, `50FPS`, `AR:`, `UK |`, `###`, `SD`, `HD`, `FHD`, `4K`, `RAW`, `VIP`,
     * and Unicode superscripts like `ᴴᴰ`, `ᴿᴬᵂ`, `⁴ᴷ`, `ᵃᵐᶻ`).
     */
    fun cleanDisplayName(rawName: String): String {
        var cleaned = foldUnicodeCompatibility(rawName.trim())
        if (cleaned.isEmpty()) return ""
        cleaned = COUNTRY_PREFIX_REGEX.replace(cleaned, " ")
        cleaned = SOURCE_TAG_PAREN_REGEX.replace(cleaned, " ")
        cleaned = TIME_SHIFT_REGEX.replace(cleaned, " ")
        cleaned = DISPLAY_DECORATION_REGEX.replace(cleaned, " ")
        cleaned = DISPLAY_NOISE_TAG_REGEX.replace(cleaned, " ")
        cleaned = EMPTY_BRACKETS_REGEX.replace(cleaned, " ")
        cleaned = MULTI_SPACE_REGEX.replace(cleaned, " ").trim(' ', '-', ':', '/', '•', '|')
        return cleaned.ifBlank { rawName.trim() }
    }

    private fun matchAgainstIndex(
        match: RadarMatch,
        index: CachedChannelIndex,
        maxResults: Int
    ): List<MatchedRadarChannel> {
        if (match.tvChannels.isEmpty()) return emptyList()

        val rawResults = ArrayList<MatchedRadarChannel>()

        for (broadcaster in match.tvChannels) {
            val targetName = broadcaster.channelName.trim()
            if (targetName.length < 2) continue

            val (cleanedTarget, targetCountry) = stripBroadcasterCountrySuffix(targetName, broadcaster.country)
            val targetNorm = normalizeName(cleanedTarget)
            val targetTokens = tokenizeFromNormalized(targetNorm)
            val targetAlpha = extractAlphaTokens(targetTokens)
            if (targetAlpha.isEmpty()) continue
            val targetNumbers = extractNumbersFromNormalized(targetNorm)

            // Lookup candidates via the rarest alpha token in our inverted index (<1ms)
            val rarestBucket = targetAlpha
                .filter { it.length >= 2 }
                .map { index.tokenIndex[it] ?: return@map emptyList() }
                .minByOrNull { it.size }
                ?: continue
            if (rarestBucket.isEmpty()) continue

            val isRegionalBrandOnly = targetAlpha.size == 1 &&
                targetNumbers.isEmpty() &&
                targetCountry != null
            val logoUrl = broadcaster.logoUrl.toSmallSportsDbImage()

            for (candidate in rarestBucket) {
                val score = scoreStrictBroadcasterMatch(
                    targetAlpha = targetAlpha,
                    targetNumbers = targetNumbers,
                    targetCountry = targetCountry,
                    isRegionalBrandOnly = isRegionalBrandOnly,
                    candidate = candidate
                )
                if (score > 0) {
                    val quality = detectQuality(candidate.stream.name)
                    val displayCountry = resolveDisplayCountryCode(
                        rawChannelName = candidate.stream.name,
                        explicitCountry = candidate.explicitCountry,
                        broadcasterCountry = broadcaster.country,
                        isArabic = candidate.isArabic
                    )
                    rawResults.add(
                        MatchedRadarChannel(
                            stream = candidate.stream,
                            tier = ChannelMatchTier.TIER_1_BROADCASTER,
                            matchedLabel = targetName,
                            isArabicChannel = candidate.isArabic,
                            score = score,
                            qualityRank = quality.rank,
                            qualityLabel = quality.label,
                            broadcasterLogoUrl = logoUrl,
                            countryCode = displayCountry,
                            displayName = cleanDisplayName(candidate.stream.name)
                        )
                    )
                }
            }
        }

        if (rawResults.isEmpty()) return emptyList()

        // 1. Deduplicate by LiveStream.id (keeping highest score)
        val uniqueById = rawResults
            .groupBy { it.stream.id }
            .values
            .map { group -> group.maxBy { it.score } }

        // 2. Group all streams of the exact same logical channel (name + region) into one row
        //    so when 2+ feeds exist (e.g. 4K, UHD, RAW, FHD, HD, SD), the UI shows a clean dropdown
        //    for the user to choose their preferred feed, sorted best-quality first.
        //    Timeshift (+6H) copies are dropped whenever at least one live feed exists.
        val canonicalLookup = index.canonicalLookup
        val timeShiftLookup = index.timeShiftLookup
        val collapsed = uniqueById
            .groupBy { matched ->
                val normKey = canonicalLookup[matched.stream.id]?.substringAfter("|")
                    ?: matched.displayName.lowercase(Locale.US)
                val regionBucket = if (matched.isArabicChannel) {
                    "ar"
                } else {
                    matched.countryCode.lowercase(Locale.US)
                }
                "$regionBucket|$normKey"
            }
            .values
            .map { variants ->
                val liveOnly = variants.filter { timeShiftLookup[it.stream.id] != true }
                val pool = if (liveOnly.isNotEmpty()) liveOnly else variants
                val sorted = pool.sortedWith(
                    compareBy<MatchedRadarChannel> { timeShiftLookup[it.stream.id] == true }
                        .thenByDescending { it.qualityRank }
                        .thenByDescending { it.score }
                        .thenBy { it.stream.name.length }
                ).take(MAX_VARIANTS_PER_LOGICAL_CHANNEL)

                val primary = sorted.first()
                if (sorted.size > 1) {
                    primary.copy(variants = sorted)
                } else {
                    primary
                }
            }

        // 3. Cap per broadcaster (max 3) so regional brands like "DAZN Spain" stay concise
        val capped = collapsed
            .groupBy { "${it.isArabicChannel}|${it.matchedLabel.lowercase(Locale.US)}" }
            .values
            .flatMap { group ->
                group.sortedWith(
                    compareByDescending<MatchedRadarChannel> { it.qualityRank }
                        .thenByDescending { it.score }
                        .thenBy { it.displayName.lowercase(Locale.US) }
                ).take(MAX_CHANNELS_PER_BROADCASTER)
            }

        // 4. Final sort: Arabic first -> Highest quality (4K/RAW/FHD) -> Score -> Name
        return capped
            .sortedWith(
                compareByDescending<MatchedRadarChannel> { it.isArabicChannel }
                    .thenByDescending { it.qualityRank }
                    .thenByDescending { it.score }
                    .thenBy { it.displayName.lowercase(Locale.US) }
            )
            .take(maxResults)
    }

    /**
     * Exact Brand + Qualifier + Channel Number + Country matcher (zero false positives):
     *  - Requires FULL alpha-token equality (e.g., "Sky Sport 8 NZ" matches ONLY "Sky Sport 8",
     *    never "Sky Sport Bundesliga", "Sky Sport Austria", or "Sky Sports News").
     *  - Requires EXACT number equality when the broadcaster specifies channel number(s)
     *    (e.g., "MultiSports 1 FR" -> only "MultiSports 1"; "Arena Sport 4 SI" -> only "Arena Sport 4").
     *  - For regional single-brand broadcasters (e.g., "DAZN Spain"), requires explicit Spanish
     *    country alignment and allows primary feeds "DAZN" / "DAZN 1" / "DAZN 2" only.
     *  - Strictly rejects conflicting explicit countries (e.g., DE/UK DAZN for "DAZN Spain",
     *    or AR beIN for "beIN Sports 2 Australia").
     */
    private fun scoreStrictBroadcasterMatch(
        targetAlpha: Set<String>,
        targetNumbers: Set<String>,
        targetCountry: String?,
        isRegionalBrandOnly: Boolean,
        candidate: NormalizedStream
    ): Int {
        // 1. Exact alpha-token equality (no missing brand words AND no extra unrelated qualifiers)
        if (candidate.alphaTokens != targetAlpha) {
            return 0
        }

        // 2. Country / regional alignment
        if (isRegionalBrandOnly) {
            // Single-brand regional broadcaster (e.g., "DAZN Spain"): MUST belong to that exact country!
            if (!candidateMatchesRegionalCountry(candidate, targetCountry!!)) {
                return 0
            }
            // Allow base brand or primary numbered feeds 1..2 (e.g., "ES | DAZN", "ES | DAZN 1", "ES | DAZN 2")
            val validNumbers = candidate.numbers.isEmpty() ||
                (candidate.numbers.size == 1 && (candidate.numbers.first().toIntOrNull() in 1..2))
            if (!validNumbers) return 0
            return 95
        }

        // Non-regional-brand-only: check country conflict when both sides specify a country
        var countryBonus = 0
        if (targetCountry != null) {
            val candCountry = candidate.explicitCountry
            if (candCountry != null) {
                when {
                    candCountry == targetCountry -> countryBonus = 15
                    areCountriesCompatible(targetCountry, candCountry) -> countryBonus = 8
                    else -> return 0 // Strict reject on conflicting region (e.g., UK vs ES, DE vs NZ, AR vs AU)
                }
            } else if (candidate.isArabic && targetCountry !in ARAB_ISO_CODES) {
                return 0
            }
        }

        // 3. Exact channel number alignment
        if (targetNumbers.isNotEmpty()) {
            if (candidate.numbers != targetNumbers) {
                return 0
            }
            return (90 + countryBonus).coerceAtMost(100)
        } else {
            // Broadcaster has no channel number (e.g., "Sky Sports Main Event", "USA Network", "M+ Liga de Campeones"):
            // Allow exact unnumbered channel OR primary feed "1" for multi-word named channels
            if (candidate.numbers.isEmpty()) {
                return (90 + countryBonus).coerceAtMost(100)
            }
            if (targetAlpha.size >= 2 && candidate.numbers == setOf("1")) {
                return (82 + countryBonus).coerceAtMost(100)
            }
            return 0
        }
    }

    private fun candidateMatchesRegionalCountry(
        candidate: NormalizedStream,
        targetCountry: String
    ): Boolean {
        val candCountry = candidate.explicitCountry
        if (candCountry != null) {
            return candCountry == targetCountry || areCountriesCompatible(targetCountry, candCountry)
        }
        if (targetCountry in ARAB_ISO_CODES && candidate.isArabic) return true
        val hintRegex = COUNTRY_NAME_HINT_REGEXES[targetCountry] ?: return false
        return hintRegex.containsMatchIn(candidate.rawLower)
    }

    private fun areCountriesCompatible(targetCountry: String, candCountry: String): Boolean {
        if (targetCountry == candCountry) return true
        if (targetCountry in ARAB_ISO_CODES && candCountry in ARAB_ISO_CODES) return true
        if ((targetCountry == "gb" && candCountry == "ie") || (targetCountry == "ie" && candCountry == "gb")) return true
        if ((targetCountry == "cz" && candCountry == "sk") || (targetCountry == "sk" && candCountry == "cz")) return true
        if (targetCountry in setOf("lv", "lt", "ee") && candCountry in setOf("lv", "lt", "ee")) return true
        if (targetCountry in BALKAN_ISO_CODES && candCountry == "balkan") return true
        return false
    }

    private fun stripBroadcasterCountrySuffix(
        channelName: String,
        countryField: String
    ): Pair<String, String?> {
        val normCountryField = stripAccents(countryField.trim().lowercase(Locale.US))
        var region: String? = COUNTRY_ALIASES[normCountryField]

        val parts = channelName.trim().split(MULTI_SPACE_REGEX).toMutableList()
        // Check 2-word trailing country names first (e.g., "New Zealand", "United Kingdom", "Saudi Arabia")
        if (parts.size >= 3) {
            val lastTwo = stripAccents("${parts[parts.size - 2]} ${parts.last()}".lowercase(Locale.US))
            val mappedTwo = COUNTRY_ALIASES[lastTwo]
            if (mappedTwo != null) {
                if (region == null) region = mappedTwo
                parts.removeAt(parts.lastIndex)
                parts.removeAt(parts.lastIndex)
                return parts.joinToString(" ") to region
            }
        }
        // Check 1-word trailing country suffix (e.g., "NZ", "FR", "SI", "IE", "Spain", "Australia")
        if (parts.size >= 2) {
            val lastOne = stripAccents(parts.last().lowercase(Locale.US))
            val mappedOne = COUNTRY_ALIASES[lastOne]
            if (mappedOne != null) {
                if (region == null) region = mappedOne
                parts.removeAt(parts.lastIndex)
            }
        }
        return parts.joinToString(" ") to region
    }

    fun detectQuality(channelName: String): StreamQuality {
        val trimmed = channelName.trim()
        if (trimmed.isEmpty()) return StreamQuality(rank = 2, label = "")
        val folded = foldUnicodeCompatibility(trimmed)
        // Ignore leading provider/package prefix like "8K: beIN SPORTS 1 SD" or "UHD: beIN Sports 1 sd"
        // so the actual stream quality tag determines the badge & sort order.
        val raw = PROVIDER_QUALITY_PREFIX_REGEX.replace(folded, "").trim().ifEmpty { folded }

        val has4k = Q_4K_UHD_REGEX.containsMatchIn(raw)
        val hasRaw = Q_RAW_REGEX.containsMatchIn(raw)
        val hasFhd = Q_FHD_REGEX.containsMatchIn(raw)
        val hasLow = Q_LOW_REGEX.containsMatchIn(raw)
        val hasHd = Q_HD_REGEX.containsMatchIn(raw)

        val uhdOnly = has4k &&
            raw.contains("uhd", ignoreCase = true) &&
            !raw.contains("4k", ignoreCase = true) &&
            !raw.contains("8k", ignoreCase = true) &&
            !raw.contains("3840", ignoreCase = true)
        val hevcOnly = hasFhd &&
            (raw.contains("hevc", ignoreCase = true) || raw.contains("h265", ignoreCase = true) || raw.contains("h.265", ignoreCase = true)) &&
            !raw.contains("fhd", ignoreCase = true) &&
            !raw.contains("1080", ignoreCase = true)

        return when {
            has4k && hasRaw -> StreamQuality(rank = 6, label = "4K RAW")
            has4k -> StreamQuality(rank = 5, label = if (uhdOnly) "UHD" else "4K")
            hasRaw -> StreamQuality(rank = 4, label = "RAW")
            hasLow -> StreamQuality(rank = 0, label = if (raw.contains("lq", ignoreCase = true)) "LQ" else "SD")
            hasFhd -> StreamQuality(rank = 3, label = if (hevcOnly) "HEVC" else "FHD")
            hasHd -> StreamQuality(rank = 2, label = "HD")
            else -> StreamQuality(rank = 2, label = "")
        }
    }

    private fun extractExplicitCountry(channelName: String, isArabic: Boolean): String? {
        val trimmed = foldUnicodeCompatibility(channelName.trim())
        val rawCode = LEADING_REGION_CODE_REGEX.find(trimmed)?.groupValues?.get(1)
            ?: BRACKET_REGION_CODE_REGEX.find(trimmed)?.groupValues?.get(1)
        if (rawCode != null) {
            val lowerCode = rawCode.lowercase(Locale.US)
            // On Arabic IPTV playlists (e.g. "BE: beIN SP⚽RTS 1", "BE: THMANYAH 1"),
            // "BE:" is a server/source tag (ᴮᴱ), NOT Belgium.
            if (isArabic && lowerCode == "be") {
                return "ar"
            }
            // "WOW:" is Sky Deutschland's streaming package (DE| WOW SPORTS)
            if (lowerCode == "wow") {
                return "de"
            }
            val mapped = COUNTRY_ALIASES[lowerCode]
            if (mapped != null) return mapped
        }
        if (isArabic) return "ar"
        return null
    }

    private fun resolveDisplayCountryCode(
        rawChannelName: String,
        explicitCountry: String?,
        broadcasterCountry: String,
        isArabic: Boolean
    ): String {
        val lower = rawChannelName.trim().lowercase(Locale.US)

        if (isArabic) {
            return when {
                lower.startsWith("ksa") || lower.contains("ssc") || lower.contains("thmanyah") ||
                    lower.contains("thamanyah") || lower.contains("ثمانية") || lower.contains("السعودية") -> "SA"
                lower.startsWith("uae") || lower.contains("ad sport") || lower.contains("abu dhabi") ||
                    lower.contains("dubai sport") || lower.contains("sharjah") || lower.contains("أبوظبي") || lower.contains("ابوظبي") -> "AE"
                lower.startsWith("qat") || lower.contains("alkass") || lower.contains("al kass") ||
                    lower.contains("الكاس") || lower.contains("الكأس") -> "QA"
                lower.startsWith("egy") || lower.contains("ontime") || lower.contains("on time") -> "EG"
                lower.contains("kuwait sport") -> "KW"
                lower.contains("oman sport") -> "OM"
                else -> "AR"
            }
        }

        val normBroadcaster = stripAccents(broadcasterCountry.trim().lowercase(Locale.US))
        val mappedBroadcaster = COUNTRY_ALIASES[normBroadcaster]
        if (mappedBroadcaster != null && mappedBroadcaster.length == 2) {
            return mappedBroadcaster.uppercase(Locale.US)
        }

        if (explicitCountry != null && explicitCountry.length == 2) {
            return explicitCountry.uppercase(Locale.US)
        }
        return ""
    }

    fun detectArabicChannel(channelName: String): Boolean {
        val raw = channelName.trim()
        if (raw.isEmpty()) return false
        val lower = foldUnicodeCompatibility(raw).lowercase(Locale.US)

        if (ARABIC_SCRIPT_REGEX.containsMatchIn(raw)) return true
        if (ARABIC_PREFIX_REGEX.containsMatchIn(lower)) return true
        if (lower.contains("ssc") && ARABIC_SHORT_NETWORK_REGEX.containsMatchIn(lower)) return true

        if (ARABIC_LONG_NETWORK_KEYWORDS.any { lower.contains(it) }) {
            return true
        }

        if (lower.contains("bein")) {
            return !NON_ARABIC_MARKERS_REGEX.containsMatchIn(lower)
        }

        return false
    }

    /**
     * Folds Unicode compatibility characters (superscripts like `ᴴᴰ`, `ᴿᴬᵂ`, `ʰᵉᵛᶜ`, `⁴ᴷ`,
     * `³⁸⁴⁰ᵖ`, `ⱽᴵᴾ`, `ᵁᴴᴰ`, `ˢᵈ`, `ᵃᵐᶻ`, `⁽ᴮᴷ⁾`), small capitals (`ᴅ`), accented Latin
     * characters, and decorative `SP⚽RTS` emoji substitutions into clean ASCII while keeping
     * Arabic/non-Latin scripts intact and taking a zero-allocation fast path for pure ASCII.
     */
    private fun foldUnicodeCompatibility(input: String): String {
        var allAscii = true
        for (i in input.indices) {
            if (input[i].code > 127) {
                allAscii = false
                break
            }
        }
        if (allAscii) return input

        val working = if ('⚽' in input) {
            SOCCER_SPORTS_REGEX.replace(input) { match ->
                val prefix = match.groupValues[1]
                val suffix = match.groupValues[2]
                val oChar = if (prefix.last().isUpperCase()) "O" else "o"
                "$prefix$oChar$suffix"
            }
        } else {
            input
        }

        val decomposed = Normalizer.normalize(working, Normalizer.Form.NFKD)
        val withoutMarks = DIACRITICS_REGEX.replace(decomposed, "")

        val sb = StringBuilder(withoutMarks.length)
        for (i in withoutMarks.indices) {
            val ch = withoutMarks[i]
            val mapped = when (ch) {
                'ð', 'Ð', 'đ', 'Đ', 'ᴅ' -> 'd'
                'ø', 'Ø', 'ᴏ' -> 'o'
                'ł', 'Ł', 'ʟ' -> 'l'
                'ı', 'ɪ', 'ᶦ' -> 'i'
                'ᴀ' -> 'a'
                'ʙ' -> 'b'
                'ᴄ' -> 'c'
                'ᴇ' -> 'e'
                'ꜰ' -> 'f'
                'ɢ' -> 'g'
                'ʜ' -> 'h'
                'ᴊ' -> 'j'
                'ᴋ' -> 'k'
                'ᴍ' -> 'm'
                'ɴ' -> 'n'
                'ᴘ' -> 'p'
                'ʀ' -> 'r'
                'ꜱ' -> 's'
                'ᴛ' -> 't'
                'ᴜ' -> 'u'
                'ᴠ' -> 'v'
                'ᴡ' -> 'w'
                'ʏ' -> 'y'
                'ᴢ' -> 'z'
                '\u00A0' -> ' '
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    private fun stripAccents(input: String): String = foldUnicodeCompatibility(input)

    internal fun normalizeName(raw: String): String {
        val folded = foldUnicodeCompatibility(raw)
        val withoutPrefix = COUNTRY_PREFIX_REGEX.replace(folded, " ")
        val withoutSourceTags = if ('(' in withoutPrefix || '[' in withoutPrefix) {
            SOURCE_TAG_PAREN_REGEX.replace(withoutPrefix, " ")
        } else {
            withoutPrefix
        }
        val withoutTimeShift = if (withoutSourceTags.contains('+') || withoutSourceTags.contains('-') || withoutSourceTags.contains("timeshift", ignoreCase = true)) {
            TIME_SHIFT_REGEX.replace(withoutSourceTags, " ")
        } else {
            withoutSourceTags
        }
        var prepped = withoutTimeShift.lowercase(Locale.US)

        // Normalize branded "+" / "." shortcuts BEFORE stripping punctuation (guarded by cheap char checks)
        if ('+' in prepped) {
            prepped = MOVISTAR_WORD_PLUS_REGEX.replace(prepped, "movistar ")
            prepped = MOVISTAR_PLUS_REGEX.replace(prepped, "movistar ")
            prepped = CANAL_PLUS_REGEX.replace(prepped, "canal plus ")
            prepped = PARAMOUNT_PLUS_REGEX.replace(prepped, "paramount plus ")
            prepped = ESPN_PLUS_REGEX.replace(prepped, "espn plus ")
            prepped = STAR_PLUS_REGEX.replace(prepped, "star plus ")
        }
        if ('.' in prepped) {
            prepped = MOVISTAR_DOT_REGEX.replace(prepped, "movistar ")
        }
        if (prepped.contains("la ")) {
            prepped = LA_LIGA_REGEX.replace(prepped, "laliga")
        }

        val cleaned = replaceNonAlnumWithSpace(prepped)

        // Strip quality/technical noise tokens BEFORE splitting alpha-digits so "4k", "1080p", "3840p", "50fps" don't become numbers
        val withoutTechNoise = MULTI_SPACE_REGEX.split(cleaned.trim())
            .filter { it.isNotBlank() && it !in NOISE_WORDS }
            .joinToString(" ")

        // Split merged brand+number tokens like "espn2", "bein2", "dazn1" -> "espn 2", "bein 2", "dazn 1"
        val splitDigits = if (withoutTechNoise.any(Char::isDigit)) {
            val step1 = ALPHA_DIGIT_BOUNDARY_REGEX.replace(withoutTechNoise, "$1 $2")
            DIGIT_ALPHA_BOUNDARY_REGEX.replace(step1, "$1 $2")
        } else {
            withoutTechNoise
        }

        val normalizedTokens = MULTI_SPACE_REGEX.split(splitDigits.trim())
            .filter { it.isNotBlank() && it !in NOISE_WORDS }
            .map { token ->
                when (token) {
                    "sports" -> "sport"
                    "events" -> "event"
                    "multisports" -> "multisport"
                    "supersports" -> "supersport"
                    "laligatv" -> "laliga"
                    "beinsport", "beinsports" -> "bein sport"
                    "skysport", "skysports" -> "sky sport"
                    "tntsport", "tntsports" -> "tnt sport"
                    "adsport", "adsports" -> "ad sport"
                    else -> token
                }
            }
            .flatMap { it.split(" ") }
            .filter { it.isNotBlank() && it !in NOISE_WORDS }

        val finalTokens = if (normalizedTokens.count { it !in FILLER_PREPOSITIONS && it.any(Char::isLetter) } >= 2) {
            normalizedTokens.filter { it !in FILLER_PREPOSITIONS }
        } else {
            normalizedTokens
        }

        return MULTI_SPACE_REGEX.replace(finalTokens.joinToString(" "), " ").trim()
    }

    private fun tokenizeFromNormalized(norm: String): Set<String> {
        if (norm.isEmpty()) return emptySet()
        return norm.split(" ").filter { it.isNotBlank() }.toSet()
    }

    private fun extractAlphaTokens(tokens: Set<String>): Set<String> {
        return tokens.filter { it.any(Char::isLetter) && it != "tv" }.toSet()
    }

    private fun extractNumbersFromNormalized(norm: String): Set<String> {
        return NUMBER_REGEX.findAll(norm).map { it.groupValues[1] }.toSet()
    }

    private fun replaceNonAlnumWithSpace(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length)
        text.codePoints().forEach { codePoint ->
            if (Character.isLetterOrDigit(codePoint) || Character.isWhitespace(codePoint)) {
                sb.appendCodePoint(codePoint)
            } else {
                sb.append(' ')
            }
        }
        return sb.toString()
    }

    private data class NormalizedStream(
        val stream: LiveStream,
        val rawLower: String,
        val normalizedFull: String,
        val canonicalKey: String,
        val explicitCountry: String?,
        val alphaTokens: Set<String>,
        val numbers: Set<String>,
        val isArabic: Boolean
    )
}
