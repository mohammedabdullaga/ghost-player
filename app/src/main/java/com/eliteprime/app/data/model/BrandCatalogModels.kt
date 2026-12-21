package com.eliteprime.app.data.model

import androidx.annotation.DrawableRes
import com.eliteprime.app.R
import java.text.Normalizer

/**
 * Presentation descriptor for a brand shelf card or full-directory entry.
 */
data class BrandCardSpec(
    val key: String,
    val displayName: String,
    @param:DrawableRes val drawableRes: Int?,
    val defaultCount: Int,
    val isExploreAll: Boolean = false,
    val isOther: Boolean = false
)

/**
 * Normalized provider feed/quality tag extracted from Unicode-folded Xtream channel names.
 *
 * Notes:
 * - [RAW] denotes an untouched/clean source feed (NOT a resolution tier) and can coexist with
 *   resolution tags such as [UHD] or [HD].
 * - [HEVC] denotes H.265/HEVC encoded feeds and replaces legacy `FHD` in the filter bar.
 * - [AUTO] is the fallback when no explicit tag is present, ranked above [SD].
 */
enum class StreamQuality(val label: String) {
    RAW("RAW"),
    UHD("UHD"),
    HEVC("HEVC"),
    HD("HD"),
    AUTO("AUTO"),
    SD("SD");

    fun rank(priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST): Int = when (this) {
        RAW -> if (priority == BrandQualityPriority.RAW_FIRST) 5 else 4
        UHD -> if (priority == BrandQualityPriority.UHD_FIRST) 5 else 4
        HEVC -> 3
        HD -> 2
        AUTO -> 1
        SD -> 0
    }
}

/**
 * Configurable top-tier sort preference inside a brand:
 * - [RAW_FIRST]: `RAW` > `UHD` > `HEVC` > `HD` > `AUTO` > `SD`
 * - [UHD_FIRST]: `UHD` > `RAW` > `HEVC` > `HD` > `AUTO` > `SD`
 */
enum class BrandQualityPriority {
    RAW_FIRST,
    UHD_FIRST
}

/**
 * Client-side quality filter chips for Brand Channel lists matching actual provider feed tags.
 * Primary chips: `All`, `RAW`, `UHD`, `HEVC`, `HD`. Secondary/collapsed chip: `SD`.
 */
enum class BrandQualityFilter(
    val label: String,
    val isSecondary: Boolean = false
) {
    ALL("All"),
    RAW("RAW"),
    UHD("UHD"),
    HEVC("HEVC"),
    HD("HD"),
    SD("SD", isSecondary = true);

    fun matches(channel: BrandResolvedChannel): Boolean =
        matches(channel.feedTags)

    fun matches(feedTags: Set<StreamQuality>): Boolean = when (this) {
        ALL -> true
        RAW -> StreamQuality.RAW in feedTags
        UHD -> StreamQuality.UHD in feedTags && StreamQuality.SD !in feedTags
        HEVC -> StreamQuality.HEVC in feedTags
        HD -> StreamQuality.HD in feedTags && StreamQuality.SD !in feedTags
        SD -> StreamQuality.SD in feedTags
    }

    companion object {
        val PRIMARY_FILTERS: List<BrandQualityFilter> = entries.filterNot { it.isSecondary }
    }
}

/**
 * Curated shelf tabs dedicated to the `bein` brand catalog.
 */
enum class BeinShelfTab(val label: String) {
    SPORTS("Sports"),
    UHD("UHD"),
    RAW_8K("RAW / 8K"),
    ENTERTAINMENT("Entertainment"),
    ALL("All")
}

/**
 * Presentation model backed directly by ObjectBox [com.eliteprime.app.data.local.entity.LiveStream]
 * records synced from Xtream Codes `player_api.php`, keeping `stream_id`, `category_id`,
 * playback URLs, and proxy/cache semantics untouched.
 */
data class BrandResolvedChannel(
    val streamId: Long,
    val categoryId: String,
    val displayName: String,
    val rawName: String,
    val primaryQuality: StreamQuality = StreamQuality.AUTO,
    val feedTags: Set<StreamQuality> = setOf(primaryQuality),
    val rank: Int = BrandChannelQualityParser.computeRank(feedTags),
    val isUnverifiedEightKTag: Boolean = false,
    val conflict: Boolean = false,
    val brandKey: String,
    val streamIcon: String? = null,
    val isFavorite: Boolean = false,
    val epgChannelId: String? = null
) {
    /** Convenience primary quality label (`RAW`, `UHD`, `HEVC`, `HD`, `SD`, `AUTO`). */
    val quality: String get() = primaryQuality.label
}

/**
 * Parsed quality metadata extracted from raw Xtream channel names via Unicode NFKC folding.
 */
data class ParsedChannelQuality(
    val primaryQuality: StreamQuality,
    val feedTags: Set<StreamQuality>,
    val rank: Int,
    val isUnverifiedEightKTag: Boolean,
    val conflict: Boolean,
    val displayName: String
) {
    val quality: String get() = primaryQuality.label
}

/**
 * Unicode-aware provider feed & quality parser:
 * - Folds Unicode via [Normalizer.Form.NFKC] (with extra handling for non-NFKC modifier letters and
 *   unspaced superscript transitions like `1ᴴᴰ` or `1ᴿᴬᵂ`) before case-insensitive token matching.
 * - Maps provider tags explicitly:
 *   - `RAW` / `ᴿᴬᵂ` -> [StreamQuality.RAW]
 *   - `UHD` / `ᵁᴴᴰ` / `⁴ᴷ` / `⁸ᴷ` / `4K` / `2160p` / `3840p` -> [StreamQuality.UHD]
 *     (flags `8K` / `⁸ᴷ` as `isUnverifiedEightKTag = true`)
 *   - `HEVC` / `ʰᵉᵛᶜ` / `H.265` / `H265` -> [StreamQuality.HEVC]
 *   - `HD` / `ᴴᴰ` (and `FHD` / `1080p` / `720p`) -> [StreamQuality.HD]
 *   - `SD` / `ˢᴰ` / `LQ` / `480p` / `576p` -> [StreamQuality.SD]
 *   - Fallback when no tag matches -> [StreamQuality.AUTO]
 * - Preserves `rawName`, extracts multi-tag `feedTags`, never silently drops conflicting entries like
 *   `ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ`, and computes a clean UI `displayName`.
 */
object BrandChannelQualityParser {
    private val TAG_RAW_REGEX = Regex("""\braw\b""", RegexOption.IGNORE_CASE)
    private val TAG_8K_REGEX = Regex("""\b8k\b""", RegexOption.IGNORE_CASE)
    private val TAG_UHD_REGEX = Regex("""\b(?:uhd|4k|8k|2160p?|3840p?)\b""", RegexOption.IGNORE_CASE)
    private val TAG_HEVC_REGEX = Regex("""\b(?:hevc|h\.?265)\b""", RegexOption.IGNORE_CASE)
    private val TAG_HD_REGEX = Regex("""\b(?:fhd|full\s*hd|1080p?|hd|720p?)\b""", RegexOption.IGNORE_CASE)
    private val TAG_SD_REGEX = Regex("""\b(?:sd|lq|480p?|576p?|low)\b""", RegexOption.IGNORE_CASE)

    private val DIVIDER_HASH_REGEX = Regex("""#{5,}""")
    private val WRAPPED_DIVIDER_REGEX = Regex("""^#{3,}.*#{3,}$""")
    private val STRIP_DIVIDER_ORNAMENTS_REGEX = Regex("""#{2,}|[\u25C9\u25CF\u25AA\u2605\u2606]+""")
    private val BROKEN_SPORT_EMOJI_REGEX = Regex("""\bsp\s*[\u26BD\uFE0F]+\s*rts?\b""", RegexOption.IGNORE_CASE)
    private val BROKEN_SPORT_SPACE_REGEX = Regex("""\bsp\s+rts?\b""", RegexOption.IGNORE_CASE)
    private val SOCCER_EMOJI_REGEX = Regex("""[\u26BD\uFE0F]""")
    private val EMPTY_PARENS_REGEX = Regex("""\(\s*\)""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val BEIN_WORD_REGEX = Regex("""\bbein\b""", RegexOption.IGNORE_CASE)

    /**
     * Returns `true` for provider section divider dummy rows (e.g. `##### BEIN SPORTS #####`).
     */
    fun isDividerRow(rawName: String): Boolean {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return false
        return DIVIDER_HASH_REGEX.containsMatchIn(trimmed) || WRAPPED_DIVIDER_REGEX.matches(trimmed)
    }

    /**
     * Folds Unicode superscripts / compatibility characters via [Normalizer.Form.NFKC]
     * while inserting word boundaries where normal text transitions directly into superscript runs
     * (e.g., `Sports1ᴴᴰ` -> `Sports1 HD`).
     */
    fun foldUnicode(input: String): String {
        if (input.isEmpty()) return ""
        val spaced = StringBuilder(input.length + 8)
        var prevWasSuper = false
        var prevWasWord = false

        for (ch in input) {
            val isSuper = isSuperscriptOrModifierLetter(ch)
            if (isSuper && !prevWasSuper && prevWasWord) {
                spaced.append(' ')
            }
            val mapped = mapNonNfkcModifier(ch)
            spaced.append(mapped)
            prevWasSuper = isSuper
            prevWasWord = !isSuper && (ch.isLetterOrDigit())
        }
        return Normalizer.normalize(spaced.toString(), Normalizer.Form.NFKC)
    }

    /**
     * Computes a clean UI display label by stripping `#####` dividers and `SP⚽RTS` emoji noise
     * without discarding meaningful channel identity.
     */
    fun computeDisplayName(rawName: String, brandKey: String = ""): String {
        if (rawName.isBlank()) return ""
        var s = rawName.trim()
        s = STRIP_DIVIDER_ORNAMENTS_REGEX.replace(s, " ")
        s = BROKEN_SPORT_EMOJI_REGEX.replace(s, "Sports")
        s = BROKEN_SPORT_SPACE_REGEX.replace(s, "Sports")
        s = SOCCER_EMOJI_REGEX.replace(s, "")
        s = EMPTY_PARENS_REGEX.replace(s, "")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim(' ', '-', ':', '|')
        if (brandKey.equals("bein", ignoreCase = true)) {
            s = BEIN_WORD_REGEX.replace(s, "beIN")
        }
        return s.ifBlank { rawName.trim() }
    }

    fun computeRank(
        feedTags: Set<StreamQuality>,
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): Int {
        // Conflicting SD-tagged feeds (e.g. `ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ`) stay at SD rank
        if (StreamQuality.SD in feedTags) return StreamQuality.SD.rank(priority)

        val hasRaw = StreamQuality.RAW in feedTags
        val hasUhd = StreamQuality.UHD in feedTags
        return when {
            hasRaw && hasUhd -> 6
            hasRaw -> StreamQuality.RAW.rank(priority)
            hasUhd -> StreamQuality.UHD.rank(priority)
            StreamQuality.HEVC in feedTags -> StreamQuality.HEVC.rank(priority)
            StreamQuality.HD in feedTags -> StreamQuality.HD.rank(priority)
            else -> StreamQuality.AUTO.rank(priority)
        }
    }

    fun selectPrimaryQuality(
        feedTags: Set<StreamQuality>,
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): StreamQuality {
        if (StreamQuality.SD in feedTags) return StreamQuality.SD
        val hasRaw = StreamQuality.RAW in feedTags
        val hasUhd = StreamQuality.UHD in feedTags
        return when {
            hasRaw && hasUhd -> if (priority == BrandQualityPriority.RAW_FIRST) StreamQuality.RAW else StreamQuality.UHD
            hasRaw -> StreamQuality.RAW
            hasUhd -> StreamQuality.UHD
            StreamQuality.HEVC in feedTags -> StreamQuality.HEVC
            StreamQuality.HD in feedTags -> StreamQuality.HD
            else -> StreamQuality.AUTO
        }
    }

    fun parse(
        rawName: String,
        brandKey: String = "",
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): ParsedChannelQuality {
        if (rawName.isBlank()) {
            return ParsedChannelQuality(
                primaryQuality = StreamQuality.AUTO,
                feedTags = setOf(StreamQuality.AUTO),
                rank = StreamQuality.AUTO.rank(priority),
                isUnverifiedEightKTag = false,
                conflict = false,
                displayName = ""
            )
        }

        val folded = foldUnicode(rawName)
        val hasRaw = TAG_RAW_REGEX.containsMatchIn(folded)
        val has8k = TAG_8K_REGEX.containsMatchIn(folded)
        val hasUhd = has8k || TAG_UHD_REGEX.containsMatchIn(folded)
        val hasHevc = TAG_HEVC_REGEX.containsMatchIn(folded)
        val hasHd = TAG_HD_REGEX.containsMatchIn(folded)
        val hasSd = TAG_SD_REGEX.containsMatchIn(folded)

        val tags = LinkedHashSet<StreamQuality>()
        if (hasRaw) tags.add(StreamQuality.RAW)
        if (hasUhd) tags.add(StreamQuality.UHD)
        if (hasHevc) tags.add(StreamQuality.HEVC)
        if (hasHd) tags.add(StreamQuality.HD)
        if (hasSd) tags.add(StreamQuality.SD)
        if (tags.isEmpty()) tags.add(StreamQuality.AUTO)

        // Flag contradictory low-res SD paired with high-res UHD/HD (e.g. `ᵁᴴᴰ: beIN Sp⚽rts 1 ˢᵈ`)
        val conflict = hasSd && (hasUhd || hasHd)
        val primary = selectPrimaryQuality(tags, priority)
        val rank = computeRank(tags, priority)
        val display = computeDisplayName(rawName, brandKey)

        return ParsedChannelQuality(
            primaryQuality = primary,
            feedTags = tags,
            rank = rank,
            isUnverifiedEightKTag = has8k,
            conflict = conflict,
            displayName = display
        )
    }

    private fun isSuperscriptOrModifierLetter(ch: Char): Boolean {
        val code = ch.code
        return ch in '⁰'..'⁹' ||
            ch == '²' || ch == '³' || ch == '¹' ||
            code in 0x02B0..0x02FF || // Spacing Modifier Letters (ʰ, ˢ, etc.)
            code in 0x1D2C..0x1D6A || // Phonetic Extensions superscripts (ᴬ, ᴰ, ᴴ, ᴷ, ᴿ, ᵁ, ᵂ, ᵉ, ᵈ, ᵛ, etc.)
            code in 0x1D9B..0x1DBF || // Phonetic Extensions Supplement (ᶜ, ᶠ, etc.)
            code in 0x2070..0x207F || // Superscripts and Subscripts
            ch == 'ⱽ'
    }

    private fun mapNonNfkcModifier(ch: Char): Char = when (ch) {
        'ⱽ' -> 'V'
        'ᴋ' -> 'K'
        'ʜ' -> 'H'
        'ᴅ' -> 'D'
        'ʀ' -> 'R'
        'ᴀ' -> 'A'
        'ᴡ' -> 'W'
        'ᴜ' -> 'U'
        'ꜱ' -> 'S'
        'ᑫ' -> 'Q'
        else -> ch
    }
}

/**
 * Curated `beIN` shelf definitions and resolver matching the `meem` provider's verified feed IDs
 * while ignoring `#####` divider rows and gracefully falling back if another provider is connected.
 */
object BeinShelfCurator {
    const val CATEGORY_UHD = "454"
    const val CATEGORY_RAW_8K = "447"
    const val CATEGORY_ENTERTAINMENT = "484"

    data class CuratedSlot(
        val primaryStreamId: Long,
        val fallbackStreamId: Long? = null
    )

    /** Default `bein` core channels (`NEWS` + `1`–`9`): `ᴴᴰ` primary with `ᴿᴬᵂ` fallback. */
    val DEFAULT_CORE_SLOTS: List<CuratedSlot> = listOf(
        CuratedSlot(primaryStreamId = 264193L, fallbackStreamId = 264132L), // NEWS
        CuratedSlot(primaryStreamId = 264191L, fallbackStreamId = 264130L), // 1
        CuratedSlot(primaryStreamId = 264190L, fallbackStreamId = 264129L), // 2
        CuratedSlot(primaryStreamId = 264189L, fallbackStreamId = 264128L), // 3
        CuratedSlot(primaryStreamId = 264188L, fallbackStreamId = 264127L), // 4
        CuratedSlot(primaryStreamId = 264187L, fallbackStreamId = 264126L), // 5
        CuratedSlot(primaryStreamId = 264186L, fallbackStreamId = 264125L), // 6
        CuratedSlot(primaryStreamId = 264185L, fallbackStreamId = 264124L), // 7
        CuratedSlot(primaryStreamId = 264184L, fallbackStreamId = 264123L), // 8
        CuratedSlot(primaryStreamId = 264183L, fallbackStreamId = 264122L)  // 9
    )

    /** Extras appended to the default `bein` Sports tab: XTRA 1–3, NBA, AFC / AFC 1–3. */
    val DEFAULT_EXTRA_IDS: List<Long> = listOf(
        264182L, // XTRA 1
        264181L, // XTRA 2
        264180L, // XTRA 3
        264171L, // NBA
        263976L, // AFC
        263975L, // AFC 1
        263974L, // AFC 2
        263973L  // AFC 3
    )

    /** `UHD` tab (cat 454 `ᴴᴰ`, skipping `ˢᵈ`). */
    val UHD_TAB_IDS: List<Long> = listOf(
        264086L,
        264085L,
        264084L,
        264083L,
        264082L,
        264081L,
        264080L,
        264079L,
        264078L
    )

    /** `RAW` / `8K`-tagged tab (cat 447, marked with unverified 8K badge): NEWS + 1–9. */
    val RAW_8K_TAB_IDS: List<Long> = listOf(
        285645L, // NEWS
        285643L, // 1
        285642L, // 2
        285641L, // 3
        285640L, // 4
        285639L, // 5
        285638L, // 6
        285637L, // 7
        285636L, // 8
        285635L  // 9
    )

    /** Separate `Entertainment` tab (cat 484): MOVIES 1–4, SERIES 1–2, DRAMA, JEEM, NAT GEO WILD. */
    val ENTERTAINMENT_TAB_IDS: List<Long> = listOf(
        268762L, // MOVIES 1
        268761L, // MOVIES 2
        268760L, // MOVIES 3
        268759L, // MOVIES 4
        268758L, // SERIES 1
        268757L, // SERIES 2
        268756L, // DRAMA
        268754L, // JEEM
        268751L  // NAT GEO WILD
    )

    /**
     * Resolves the ordered channel list for a given [BeinShelfTab], ignoring `#####` divider rows.
     */
    fun channelsForTab(
        allChannels: List<BrandResolvedChannel>,
        tab: BeinShelfTab,
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): List<BrandResolvedChannel> {
        val valid = allChannels.filterNot { BrandChannelQualityParser.isDividerRow(it.rawName) }
        if (valid.isEmpty()) return emptyList()
        val byId = valid.associateBy { it.streamId }

        return when (tab) {
            BeinShelfTab.SPORTS -> {
                val curated = ArrayList<BrandResolvedChannel>(DEFAULT_CORE_SLOTS.size + DEFAULT_EXTRA_IDS.size)
                val seen = HashSet<Long>()
                for (slot in DEFAULT_CORE_SLOTS) {
                    val resolved = byId[slot.primaryStreamId]
                        ?: slot.fallbackStreamId?.let { byId[it] }
                    if (resolved != null && seen.add(resolved.streamId)) {
                        curated.add(resolved)
                    }
                }
                for (extraId in DEFAULT_EXTRA_IDS) {
                    val extra = byId[extraId]
                    if (extra != null && seen.add(extra.streamId)) {
                        curated.add(extra)
                    }
                }
                if (curated.isNotEmpty()) {
                    curated
                } else {
                    BrandChannelFilterEngine.sortChannels(
                        valid.filterNot { it.categoryId == CATEGORY_ENTERTAINMENT },
                        priority
                    )
                }
            }

            BeinShelfTab.UHD -> {
                val curated = UHD_TAB_IDS.mapNotNull { id ->
                    byId[id]?.takeIf { StreamQuality.SD !in it.feedTags }
                }
                if (curated.isNotEmpty()) {
                    curated
                } else {
                    val cat454 = valid.filter {
                        it.categoryId == CATEGORY_UHD && StreamQuality.SD !in it.feedTags
                    }
                    if (cat454.isNotEmpty()) {
                        BrandChannelFilterEngine.sortChannels(cat454, BrandQualityPriority.UHD_FIRST)
                    } else {
                        BrandChannelFilterEngine.sortChannels(
                            valid.filter {
                                it.categoryId != CATEGORY_ENTERTAINMENT &&
                                    BrandQualityFilter.UHD.matches(it)
                            },
                            BrandQualityPriority.UHD_FIRST
                        )
                    }
                }
            }

            BeinShelfTab.RAW_8K -> {
                val curated = RAW_8K_TAB_IDS.mapNotNull { id ->
                    byId[id]?.markUnverifiedEightK()
                }
                if (curated.isNotEmpty()) {
                    curated
                } else {
                    val cat447 = valid.filter { it.categoryId == CATEGORY_RAW_8K }
                        .map { it.markUnverifiedEightK() }
                    if (cat447.isNotEmpty()) {
                        BrandChannelFilterEngine.sortChannels(cat447, BrandQualityPriority.RAW_FIRST)
                    } else {
                        BrandChannelFilterEngine.sortChannels(
                            valid.filter {
                                it.categoryId != CATEGORY_ENTERTAINMENT &&
                                    (StreamQuality.RAW in it.feedTags || it.isUnverifiedEightKTag)
                            },
                            BrandQualityPriority.RAW_FIRST
                        )
                    }
                }
            }

            BeinShelfTab.ENTERTAINMENT -> {
                val curated = ENTERTAINMENT_TAB_IDS.mapNotNull { byId[it] }
                if (curated.isNotEmpty()) {
                    curated
                } else {
                    BrandChannelFilterEngine.sortChannels(
                        valid.filter { it.categoryId == CATEGORY_ENTERTAINMENT },
                        priority
                    )
                }
            }

            BeinShelfTab.ALL -> {
                BrandChannelFilterEngine.sortChannels(valid, priority)
            }
        }
    }

    fun computeTabCounts(
        allChannels: List<BrandResolvedChannel>,
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): Map<BeinShelfTab, Int> {
        val counts = LinkedHashMap<BeinShelfTab, Int>(BeinShelfTab.entries.size)
        for (tab in BeinShelfTab.entries) {
            counts[tab] = channelsForTab(allChannels, tab, priority).size
        }
        return counts
    }

    private fun BrandResolvedChannel.markUnverifiedEightK(): BrandResolvedChannel =
        if (isUnverifiedEightKTag) this else copy(isUnverifiedEightKTag = true)
}

/**
 * Unified row model for Brand Channel lists:
 * - [Group]: Click-to-dropdown shortcut grouping 2+ feeds of the same canonical channel
 *   (e.g., `beIN Sports 1`, `beIN Sports 2`, `MBC 1`, `DAZN 1`, `Eurosport 1`).
 * - [Single]: Standalone channel with only 1 feed, kept flat without a dropdown wrapper.
 */
sealed interface BrandChannelListEntry {
    val stableKey: String
    val title: String
    val logoUrl: String?
    val bestQuality: String
    val bestFeedTags: Set<StreamQuality>
    val maxRank: Int
    val hasConflict: Boolean
    val hasUnverifiedEightK: Boolean

    data class Group(
        override val stableKey: String,
        override val title: String,
        override val logoUrl: String?,
        override val bestQuality: String,
        override val bestFeedTags: Set<StreamQuality>,
        override val maxRank: Int,
        override val hasConflict: Boolean,
        override val hasUnverifiedEightK: Boolean = false,
        val channels: List<BrandResolvedChannel>
    ) : BrandChannelListEntry

    data class Single(
        override val stableKey: String,
        override val title: String,
        val channel: BrandResolvedChannel
    ) : BrandChannelListEntry {
        override val logoUrl: String? get() = channel.streamIcon
        override val bestQuality: String get() = channel.quality
        override val bestFeedTags: Set<StreamQuality> get() = channel.feedTags
        override val maxRank: Int get() = channel.rank
        override val hasConflict: Boolean get() = channel.conflict
        override val hasUnverifiedEightK: Boolean get() = channel.isUnverifiedEightKTag
    }
}

/**
 * Authoritative registry of brand cards, drawable mappings, shelf ordering, and exact
 * Xtream Codes `category_id` overrides.
 * Keeps `other` excluded from the Home shelf while exposing it inside the `explore_all` directory.
 */
object BrandCatalogRegistry {
    const val KEY_EXPLORE_ALL = "explore_all"
    const val KEY_OTHER = "other"

    /**
     * Exact Xtream `category_id` overrides for each brand card (no external JSON bundle).
     */
    val BRAND_CATEGORY_OVERRIDES: Map<String, List<String>> = mapOf(
        "tod" to listOf("509", "910", "912"),
        "starz_play" to listOf("460", "461", "462", "463", "765", "870"),
        "canal_plus" to listOf("653", "656", "766", "780"),
        "dstv" to listOf("705"),
        "osn" to listOf("488", "489", "490"),
        "tsn" to listOf("684"),
        "azam" to listOf("779"),
        "noorplay" to listOf("925"),
        "exxen" to listOf("610"),
        "tabii" to listOf("614"),
        "tnt" to listOf("630"),
        "dazn" to listOf("473", "591", "592", "642", "668", "669", "691", "803", "928"),
        "thmanyah" to listOf("795", "796", "810", "811", "812", "871", "929", "939"),
        "mbc_shahid" to listOf("429", "430", "431", "481", "482", "495", "496", "546", "835", "873"),
        "bein" to listOf("442", "443", "444", "445", "446", "447", "449", "450", "452", "454", "455", "605"),
        "sky" to listOf("584", "586", "590", "593", "594", "595", "596", "597", "600", "643"),
        "sky_cinema" to listOf("494", "590", "628", "640"),
        "stc" to listOf("428", "923"),
        "eurosport" to listOf("691", "773"),
        "f1" to listOf("632", "646", "669"),
        "ligue1" to listOf("788", "808", "809"),
        "tennis" to listOf("584", "884"),
        "spacetoon" to emptyList()
    )

    /** Separate beIN Entertainment category fetched alongside beIN Sports for the Entertainment tab. */
    val BEIN_ENTERTAINMENT_CATEGORY_IDS: List<String> = listOf(BeinShelfCurator.CATEGORY_ENTERTAINMENT)

    /** Carrier categories also checked for `STC: SPACETOON`. */
    val SPACETOON_PRIORITY_CATEGORY_IDS: List<String> = listOf("428", "923")

    val ALL_ASSIGNED_CATEGORY_IDS: Set<String> =
        (BRAND_CATEGORY_OVERRIDES.values.flatten() + BEIN_ENTERTAINMENT_CATEGORY_IDS).toSet()

    val SHOWCASE_BRANDS: List<BrandCardSpec> = listOf(
        BrandCardSpec("bein", "beIN", R.drawable.bein, 965),
        BrandCardSpec("tod", "TOD", R.drawable.tod, 21),
        BrandCardSpec("mbc_shahid", "MBC / Shahid", R.drawable.mbc_shahid, 615),
        BrandCardSpec("stc", "STC TV", R.drawable.stc, 278),
        BrandCardSpec("osn", "OSN", R.drawable.osn, 172),
        BrandCardSpec("thmanyah", "Thmanyah", R.drawable.thmanyah, 142),
        BrandCardSpec("starz_play", "STARZPLAY", R.drawable.starz_play, 50),
        BrandCardSpec("noorplay", "Noor Play", R.drawable.noorplay, 32),
        BrandCardSpec("spacetoon", "Spacetoon", R.drawable.spacetoon, 2),
        BrandCardSpec("canal_plus", "Canal+", R.drawable.canal_plus, 397),
        BrandCardSpec("sky", "Sky", R.drawable.sky, 251),
        BrandCardSpec("dazn", "DAZN", R.drawable.dazn, 213),
        BrandCardSpec("dstv", "DStv", R.drawable.dstv, 179),
        BrandCardSpec("eurosport", "Eurosport", R.drawable.eurosport, 106),
        BrandCardSpec("tsn", "TSN", R.drawable.tsn, 104),
        BrandCardSpec("tennis", "Tennis", R.drawable.tennis, 81),
        BrandCardSpec("azam", "Azam", R.drawable.azam, 80),
        BrandCardSpec("ligue1", "Ligue 1", R.drawable.ligue1, 60),
        BrandCardSpec("sky_cinema", "Sky Cinema", R.drawable.sky_cinema, 57),
        BrandCardSpec("f1", "Formula 1", R.drawable.f1, 48),
        BrandCardSpec("exxen", "Exxen", R.drawable.exxen, 28),
        BrandCardSpec("tnt", "TNT Sports", R.drawable.tnt, 21),
        BrandCardSpec("tabii", "tabii", R.drawable.tabii, 11)
    )

    val EXPLORE_ALL_CARD: BrandCardSpec = BrandCardSpec(
        key = KEY_EXPLORE_ALL,
        displayName = "Explore All",
        drawableRes = R.drawable.explore_all,
        defaultCount = 0,
        isExploreAll = true
    )

    val OTHER_BRAND: BrandCardSpec = BrandCardSpec(
        key = KEY_OTHER,
        displayName = "Other Channels",
        drawableRes = null,
        defaultCount = 12755,
        isOther = true
    )

    /**
     * Cards rendered on the Home screen "Explore by brand" horizontal shelf.
     * Excludes `other` and ends with the `explore_all` card.
     */
    val HOME_SHELF_BRANDS: List<BrandCardSpec> = SHOWCASE_BRANDS + EXPLORE_ALL_CARD

    /**
     * Complete brand directory shown when opening `explore_all` (includes `other`).
     */
    val ALL_DIRECTORY_BRANDS: List<BrandCardSpec> = SHOWCASE_BRANDS + OTHER_BRAND

    private val byKey: Map<String, BrandCardSpec> =
        (SHOWCASE_BRANDS + EXPLORE_ALL_CARD + OTHER_BRAND).associateBy { it.key }

    fun findByKey(key: String): BrandCardSpec? = byKey[key.trim().lowercase()]

    fun categoryIdsFor(brandKey: String): List<String> =
        BRAND_CATEGORY_OVERRIDES[brandKey.trim().lowercase()].orEmpty()

    /**
     * Full query category list for loading a brand from ObjectBox (includes cat `484` for `bein`).
     */
    fun queryCategoryIdsFor(brandKey: String): List<String> {
        val normalized = brandKey.trim().lowercase()
        val base = categoryIdsFor(normalized)
        return if (normalized == "bein") {
            (base + BEIN_ENTERTAINMENT_CATEGORY_IDS).distinct()
        } else {
            base
        }
    }
}

/**
 * Pure brand-assignment rules operating directly on Xtream `category_id` and raw channel names:
 * - `tod` covers `["509", "910", "912"]` and takes priority over `bein` for names matching `\btod\b`.
 * - `spacetoon` filters channels containing `spacetoon` or `سبيس تون` (including inside `428`, `923`).
 * - `bein` includes Sports categories plus Entertainment cat `484` (excluding TOD names).
 * - All other showcase brands map to their exact `category_id` overrides in [BrandCatalogRegistry].
 */
object BrandCatalogMatcher {
    private val TOD_NAME_REGEX = Regex("""\btod\b""", RegexOption.IGNORE_CASE)
    private val SPACETOON_NAME_REGEX = Regex("""spacetoon|سبيس\s*تون""", RegexOption.IGNORE_CASE)

    fun isTodChannelName(rawName: String): Boolean =
        rawName.isNotBlank() && TOD_NAME_REGEX.containsMatchIn(rawName)

    fun isSpacetoonChannelName(rawName: String): Boolean =
        rawName.isNotBlank() && SPACETOON_NAME_REGEX.containsMatchIn(rawName)

    fun matchesBrand(brandKey: String, categoryId: String?, rawName: String): Boolean {
        val normalizedBrand = brandKey.trim().lowercase()
        val cid = categoryId?.trim().orEmpty()
        return when (normalizedBrand) {
            "tod" -> {
                cid in BrandCatalogRegistry.categoryIdsFor("tod") || isTodChannelName(rawName)
            }
            "bein" -> {
                cid in BrandCatalogRegistry.queryCategoryIdsFor("bein") && !isTodChannelName(rawName)
            }
            "spacetoon" -> {
                isSpacetoonChannelName(rawName)
            }
            BrandCatalogRegistry.KEY_OTHER -> {
                cid !in BrandCatalogRegistry.ALL_ASSIGNED_CATEGORY_IDS &&
                    !isTodChannelName(rawName) &&
                    !isSpacetoonChannelName(rawName)
            }
            else -> {
                val allowed = BrandCatalogRegistry.categoryIdsFor(normalizedBrand)
                allowed.isNotEmpty() && cid in allowed
            }
        }
    }
}

/**
 * Pure filtering and sorting logic for brand channels.
 * Default sort order: `RAW` / `UHD` first (configurable via [BrandQualityPriority]),
 * then `HEVC`, `HD`, `AUTO`, `SD`, then natural channel number (`NEWS`, `1`–`9`, `XTRA`).
 */
object BrandChannelFilterEngine {
    private val NEWS_REGEX = Regex("""\bnews\b""", RegexOption.IGNORE_CASE)
    private val XTRA_REGEX = Regex("""\b(?:xtra|extra)\b""", RegexOption.IGNORE_CASE)
    private val MAX_REGEX = Regex("""\bmax\b""", RegexOption.IGNORE_CASE)
    private val NBA_REGEX = Regex("""\bnba\b""", RegexOption.IGNORE_CASE)
    private val AFC_REGEX = Regex("""\bafc\b""", RegexOption.IGNORE_CASE)
    private val CHANNEL_NUM_REGEX = Regex("""\b(\d{1,3})\b""")
    private val QUALITY_STRIP_REGEX = Regex(
        """\b(?:raw|uhd|4k|8k|hevc|h\.?265|fhd|hd|sd|lq|2160p?|3840p?|1080p?|720p?|480p?|576p?)\b""",
        RegexOption.IGNORE_CASE
    )

    private data class NaturalChannelOrderKey(
        val bucket: Int,
        val number: Int,
        val title: String
    ) : Comparable<NaturalChannelOrderKey> {
        override fun compareTo(other: NaturalChannelOrderKey): Int {
            val b = bucket.compareTo(other.bucket)
            if (b != 0) return b
            val n = number.compareTo(other.number)
            if (n != 0) return n
            return BrandChannelGroupingEngine.compareNatural(title, other.title)
        }
    }

    private fun naturalKeyFor(name: String, brandKey: String): NaturalChannelOrderKey {
        val folded = BrandChannelQualityParser.foldUnicode(
            BrandChannelQualityParser.computeDisplayName(name, brandKey)
        )
        val cleaned = QUALITY_STRIP_REGEX.replace(folded, " ").trim()
        val firstNum = CHANNEL_NUM_REGEX.find(cleaned)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val (bucket, number) = when {
            NEWS_REGEX.containsMatchIn(cleaned) -> 0 to 0
            XTRA_REGEX.containsMatchIn(cleaned) -> 2 to (firstNum ?: 0)
            MAX_REGEX.containsMatchIn(cleaned) -> 3 to (firstNum ?: 0)
            NBA_REGEX.containsMatchIn(cleaned) -> 4 to (firstNum ?: 0)
            AFC_REGEX.containsMatchIn(cleaned) -> 5 to (firstNum ?: 0)
            firstNum != null -> 1 to firstNum
            else -> 6 to Int.MAX_VALUE
        }
        return NaturalChannelOrderKey(bucket = bucket, number = number, title = cleaned)
    }

    fun comparator(
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): Comparator<BrandResolvedChannel> = Comparator { a, b ->
        val rankA = BrandChannelQualityParser.computeRank(a.feedTags, priority)
        val rankB = BrandChannelQualityParser.computeRank(b.feedTags, priority)
        val rankCmp = rankB.compareTo(rankA)
        if (rankCmp != 0) return@Comparator rankCmp

        val natCmp = naturalKeyFor(a.displayName, a.brandKey)
            .compareTo(naturalKeyFor(b.displayName, b.brandKey))
        if (natCmp != 0) return@Comparator natCmp

        a.streamId.compareTo(b.streamId)
    }

    val CHANNEL_COMPARATOR: Comparator<BrandResolvedChannel> = comparator(BrandQualityPriority.RAW_FIRST)

    fun sortChannels(
        channels: List<BrandResolvedChannel>,
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): List<BrandResolvedChannel> {
        if (channels.size <= 1) return channels
        return channels.sortedWith(comparator(priority))
    }

    fun filterChannels(
        channels: List<BrandResolvedChannel>,
        qualityFilter: BrandQualityFilter,
        query: String = "",
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): List<BrandResolvedChannel> {
        val trimmedQuery = query.trim()
        return channels.asSequence()
            .filterNot { BrandChannelQualityParser.isDividerRow(it.rawName) }
            .filter { ch -> qualityFilter.matches(ch) }
            .filter { ch ->
                if (trimmedQuery.isEmpty()) true
                else ch.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    ch.rawName.contains(trimmedQuery, ignoreCase = true) ||
                    BrandChannelQualityParser.foldUnicode(ch.rawName)
                        .contains(trimmedQuery, ignoreCase = true) ||
                    BrandChannelGroupingEngine.cleanSingleTitle(ch.displayName, ch.brandKey)
                        .contains(trimmedQuery, ignoreCase = true)
            }
            .sortedWith(comparator(priority))
            .toList()
    }

    fun computeQualityCounts(channels: List<BrandResolvedChannel>): Map<BrandQualityFilter, Int> {
        var total = 0
        var countRaw = 0
        var countUhd = 0
        var countHevc = 0
        var countHd = 0
        var countSd = 0
        for (ch in channels) {
            if (BrandChannelQualityParser.isDividerRow(ch.rawName)) continue
            total++
            if (BrandQualityFilter.RAW.matches(ch)) countRaw++
            if (BrandQualityFilter.UHD.matches(ch)) countUhd++
            if (BrandQualityFilter.HEVC.matches(ch)) countHevc++
            if (BrandQualityFilter.HD.matches(ch)) countHd++
            if (BrandQualityFilter.SD.matches(ch)) countSd++
        }
        return mapOf(
            BrandQualityFilter.ALL to total,
            BrandQualityFilter.RAW to countRaw,
            BrandQualityFilter.UHD to countUhd,
            BrandQualityFilter.HEVC to countHevc,
            BrandQualityFilter.HD to countHd,
            BrandQualityFilter.SD to countSd
        )
    }
}

/**
 * Groups multi-feed channels into expandable shortcut dropdowns (e.g., `beIN Sports 1`,
 * `beIN Sports 2`, `MBC 1`, `DAZN 1`, `Eurosport 1`, `Thmanyah 1`, `TNT Sports 1`, `Ligue 1+ 1`)
 * while leaving unique single-feed channels as normal direct rows.
 */
object BrandChannelGroupingEngine {
    private val PREFIX_REGEX = Regex(
        """^(?:(?:[A-Z0-9]{1,6}|TR\s+VIP|VIP|GOLD|PRIME|GOBX|STC|DSTV|SOLO|NOOR|NP|C\+|\u25C9|UHD|4K|8K)\s*[:|]\s*)+""",
        RegexOption.IGNORE_CASE
    )
    private val BROKEN_SPORT_REGEX = Regex("""\bsp\s*[\u26BD\uFE0F]?\s*rts?\b""", RegexOption.IGNORE_CASE)
    private val PAREN_NOISE_REGEX = Regex(
        """\((?:[^)]*(?:event\s+only|mobile|web|bk|720p|1080p|2160p|3840p|4k|8k|uhd|fhd|hd|sd|lq|raw|hevc|h\.?265|backup|\s*))\)""",
        RegexOption.IGNORE_CASE
    )
    private val LOCAL_STAR_REGEX = Regex("""\*local\*""", RegexOption.IGNORE_CASE)
    private val LIGUE1_REGEX = Regex("""\bligue\s*1\s*\+""", RegexOption.IGNORE_CASE)
    private val EURO_SPORTS_REGEX = Regex("""\beuro\s+sports?\b""", RegexOption.IGNORE_CASE)
    private val THAMANYA_REGEX = Regex("""\bthamanya\b""", RegexOption.IGNORE_CASE)
    private val SINGULAR_SPORT_REGEX = Regex(
        """\bsport\b(?=\s+\d|\s+max|\s+xtra|\s+extra|\s+premium|\s+news|\s+global|\s+nba|\s+afc)""",
        RegexOption.IGNORE_CASE
    )
    private val NOISE_TOKEN_REGEX = Regex(
        """\b(3840p|2160p|1080p|720p|480p|576p|8k|4k|uhd|fhd|hd|sd|raw|hevc|h\.?265|vip|lq|hq|amz|bak|backup|bk|mobile|web|50fps|60fps|event\s+only|local)\b""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_PLUS_REGEX = Regex("""\s*\+\s*$""")
    private val EMPTY_PARENS_REGEX = Regex("""\(\s*\)""")
    private val ORNAMENT_REGEX = Regex("""[\u25C9#]+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    // beIN-specific canonicalizers
    private val BEIN_WORD_REGEX = Regex("""^bein\b""", RegexOption.IGNORE_CASE)
    private val SPORTS_WORD_REGEX = Regex("""\bsports\b""", RegexOption.IGNORE_CASE)
    private val BEIN_NUM_XTRA_REGEX = Regex("""^beIN\s+Sports\s+(\d+)\s+(XTRA|EXTRA)$""", RegexOption.IGNORE_CASE)
    private val BEIN_NUM_MAX_REGEX = Regex("""^beIN\s+Sports\s+(\d+)\s+MAX$""", RegexOption.IGNORE_CASE)
    private val BEIN_NUM_LANG_REGEX = Regex("""^beIN\s+Sports\s+(\d+)\s+(ENGLISH|FRENCH)$""", RegexOption.IGNORE_CASE)
    private val BEIN_SERIE_REGEX = Regex("""^beIN\s+Serie\s+(\d+)$""", RegexOption.IGNORE_CASE)
    private val BEIN_NEWS_REGEX = Regex("""^beIN\s+Sports\s+NEWS$""", RegexOption.IGNORE_CASE)
    private val BEIN_CORE_NUMBERED_REGEX = Regex("""^beIN\s+Sports\s+(\d+)$""", RegexOption.IGNORE_CASE)
    private val BEIN_XTRA_REGEX = Regex("""^beIN\s+Sports\s+(?:XTRA|EXTRA)\b.*""", RegexOption.IGNORE_CASE)
    private val BEIN_SUB_SPORTS_REGEX = Regex("""^beIN\s+Sports\b.*""", RegexOption.IGNORE_CASE)

    // Thmanyah-specific: "THMANYAH 1 SPORT" -> "Thmanyah 1"
    private val THMANYAH_SPORT_SUFFIX_REGEX = Regex("""^(Thmanyah\s+\d+)\s+Sports?$""", RegexOption.IGNORE_CASE)

    // Natural number extraction for sorting 1, 2, ..., 9, 10
    private val NATURAL_TOKEN_REGEX = Regex("""(\d+|\D+)""")
    private val HAS_NUMBER_REGEX = Regex("""\b\d{1,2}\b""")

    private val RAW_PREFIX_EXTRACT_REGEX = Regex("""^([A-Z0-9\s+]{1,10}):\s*""", RegexOption.IGNORE_CASE)

    /**
     * Normalizes a single channel's display title so broken glyphs (e.g. `Sp⚽rts` / `Sp rts`)
     * and `#####` dividers read cleanly.
     */
    fun cleanSingleTitle(name: String, brandKey: String): String {
        val cleaned = BrandChannelQualityParser.computeDisplayName(name, brandKey)
        return cleaned.ifBlank { name.trim() }
    }

    /**
     * Computes `(canonicalKey, displayTitle)` for grouping duplicate/variant channel feeds.
     */
    fun canonicalGroupKeyAndTitle(name: String, brandKey: String): Pair<String, String> {
        var s = BrandChannelQualityParser.foldUnicode(name).trim()
        s = BROKEN_SPORT_REGEX.replace(s, "Sports")
        s = PREFIX_REGEX.replace(s, "").trim()
        s = PAREN_NOISE_REGEX.replace(s, " ")
        s = LOCAL_STAR_REGEX.replace(s, " ")
        s = ORNAMENT_REGEX.replace(s, " ")
        s = LIGUE1_REGEX.replace(s, "Ligue 1+")
        if (brandKey == "eurosport") {
            s = EURO_SPORTS_REGEX.replace(s, "Eurosport")
        }
        if (brandKey == "thmanyah") {
            s = THAMANYA_REGEX.replace(s, "Thmanyah")
        }
        s = SINGULAR_SPORT_REGEX.replace(s, "Sports")
        s = NOISE_TOKEN_REGEX.replace(s, " ")
        if (brandKey != "ligue1") {
            s = TRAILING_PLUS_REGEX.replace(s, "")
        }
        s = EMPTY_PARENS_REGEX.replace(s, "")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim(' ', '-', ':', '|')

        if (s.isBlank()) {
            s = cleanSingleTitle(name, brandKey)
        }

        when (brandKey) {
            "bein" -> {
                s = BEIN_WORD_REGEX.replace(s, "beIN")
                s = SPORTS_WORD_REGEX.replace(s, "Sports")
                BEIN_NUM_XTRA_REGEX.matchEntire(s)?.let { m ->
                    s = "beIN Sports XTRA ${m.groupValues[1]}"
                }
                BEIN_NUM_MAX_REGEX.matchEntire(s)?.let { m ->
                    s = "beIN Sports MAX ${m.groupValues[1]}"
                }
                BEIN_NUM_LANG_REGEX.matchEntire(s)?.let { m ->
                    val lang = m.groupValues[2].lowercase().replaceFirstChar { it.uppercase() }
                    s = "beIN Sports $lang ${m.groupValues[1]}"
                }
                BEIN_SERIE_REGEX.matchEntire(s)?.let { m ->
                    s = "beIN Series ${m.groupValues[1]}"
                }
            }
            "thmanyah" -> {
                if (s.startsWith("THMANYAH", ignoreCase = true)) {
                    s = "Thmanyah" + s.substring(8)
                }
                THMANYAH_SPORT_SUFFIX_REGEX.matchEntire(s)?.let { m ->
                    s = m.groupValues[1]
                }
            }
            "eurosport" -> {
                if (s.startsWith("EUROSPORT", ignoreCase = true)) {
                    s = "Eurosport" + s.substring(9)
                }
            }
        }

        val canonicalKey = s.lowercase()
        return canonicalKey to s
    }

    /**
     * Builds a concise, human-readable variant label for a channel inside an expanded dropdown
     * (e.g., `AR • RAW`, `FR • HD`, `TR VIP • HD`, `EN • HEVC`) so identical-named feeds are
     * immediately distinguishable.
     */
    fun formatVariantFeedLabel(channel: BrandResolvedChannel, groupTitle: String): String {
        val rawNorm = BrandChannelQualityParser.foldUnicode(channel.rawName)
            .replace("\u26BD", "o")
            .replace(ORNAMENT_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        val prefix = RAW_PREFIX_EXTRACT_REGEX.find(rawNorm)
            ?.groupValues?.getOrNull(1)
            ?.trim()
            ?.uppercase()
            ?.takeIf {
                it.isNotBlank() &&
                    !it.equals("UHD", ignoreCase = true) &&
                    it != "8K" &&
                    it != "4K"
            }

        val tags = LinkedHashSet<String>()
        if (prefix != null) tags.add(prefix)

        val upperRaw = rawNorm.uppercase()
        if (Regex("""\bEN\b|\bENGLISH\b""").containsMatchIn(upperRaw) && prefix != "EN") tags.add("EN")
        if (Regex("""\bFR\b|\bFRENCH\b""").containsMatchIn(upperRaw) && prefix != "FR") tags.add("FR")
        if (StreamQuality.RAW in channel.feedTags) tags.add("RAW")
        if (StreamQuality.UHD in channel.feedTags && StreamQuality.SD !in channel.feedTags) tags.add("UHD")
        if (StreamQuality.HEVC in channel.feedTags) tags.add("HEVC")
        if (StreamQuality.SD in channel.feedTags) tags.add("SD")
        if (Regex("""\b50FPS\b""").containsMatchIn(upperRaw)) tags.add("50fps")
        if (Regex("""\b60FPS\b""").containsMatchIn(upperRaw)) tags.add("60fps")
        if (Regex("""\bMOBILE\b""").containsMatchIn(upperRaw)) tags.add("Mobile")
        if (Regex("""\bBACKUP\b|\bBK\b""").containsMatchIn(upperRaw)) tags.add("Backup")
        if (Regex("""\bEVENT\s+ONLY\b""").containsMatchIn(upperRaw)) tags.add("Event")

        val qualityTag = channel.quality.trim().uppercase().takeIf { it.isNotEmpty() && it != "AUTO" }
        val subtitleParts = tags.toList()

        return if (subtitleParts.isNotEmpty()) {
            "$groupTitle · ${subtitleParts.joinToString(" • ")}"
        } else if (qualityTag != null) {
            "$groupTitle · $qualityTag"
        } else {
            cleanSingleTitle(channel.displayName, channel.brandKey)
        }
    }

    /**
     * Converts a curated list into flat 1-tap [BrandChannelListEntry.Single] entries while
     * preserving the exact curated order (used by curated `beIN` tabs).
     */
    fun buildFlatEntries(
        channels: List<BrandResolvedChannel>,
        brandKey: String
    ): List<BrandChannelListEntry> {
        val normalizedBrand = brandKey.trim().lowercase()
        return channels.map { ch ->
            BrandChannelListEntry.Single(
                stableKey = "single_${ch.streamId}_${ch.categoryId}",
                title = cleanSingleTitle(ch.displayName, normalizedBrand),
                channel = ch
            )
        }
    }

    /**
     * Groups a pre-filtered list of brand channels into expandable [BrandChannelListEntry.Group]
     * shortcuts (when 2+ feeds share a canonical channel) and flat [BrandChannelListEntry.Single]
     * items (when a channel has only 1 feed).
     */
    fun buildEntries(
        channels: List<BrandResolvedChannel>,
        brandKey: String,
        priority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST
    ): List<BrandChannelListEntry> {
        val valid = channels.filterNot { BrandChannelQualityParser.isDividerRow(it.rawName) }
        if (valid.isEmpty()) return emptyList()

        val normalizedBrand = brandKey.trim().lowercase()
        val buckets = LinkedHashMap<String, MutableList<BrandResolvedChannel>>()
        val preferredTitles = HashMap<String, String>()

        for (ch in valid) {
            val (key, title) = canonicalGroupKeyAndTitle(ch.displayName, normalizedBrand)
            buckets.getOrPut(key) { ArrayList() }.add(ch)
            if (!preferredTitles.containsKey(key)) {
                preferredTitles[key] = title
            }
        }

        val entries = ArrayList<BrandChannelListEntry>(buckets.size)
        for ((key, list) in buckets) {
            val title = preferredTitles[key] ?: list.first().displayName
            if (list.size >= 2) {
                val sortedFeeds = list.sortedWith(
                    compareByDescending<BrandResolvedChannel> {
                        BrandChannelQualityParser.computeRank(it.feedTags, priority)
                    }
                        .thenBy { it.conflict }
                        .thenBy { it.isUnverifiedEightKTag }
                        .thenBy { formatVariantFeedLabel(it, title).lowercase() }
                        .thenBy { it.streamId }
                )
                val best = sortedFeeds.first()
                val logo = sortedFeeds.firstOrNull { !it.streamIcon.isNullOrBlank() }?.streamIcon
                entries.add(
                    BrandChannelListEntry.Group(
                        stableKey = "grp_${normalizedBrand}_$key",
                        title = title,
                        logoUrl = logo,
                        bestQuality = best.quality,
                        bestFeedTags = best.feedTags,
                        maxRank = BrandChannelQualityParser.computeRank(best.feedTags, priority),
                        hasConflict = sortedFeeds.all { it.conflict },
                        hasUnverifiedEightK = sortedFeeds.all { it.isUnverifiedEightKTag },
                        channels = sortedFeeds
                    )
                )
            } else {
                val single = list.first()
                entries.add(
                    BrandChannelListEntry.Single(
                        stableKey = "single_${single.streamId}_${single.categoryId}",
                        title = cleanSingleTitle(single.displayName, normalizedBrand),
                        channel = single
                    )
                )
            }
        }

        return entries.sortedWith(entryComparator(normalizedBrand))
    }

    private fun entryComparator(brandKey: String): Comparator<BrandChannelListEntry> = Comparator { a, b ->
        val tierA = entryPriorityTier(a, brandKey)
        val tierB = entryPriorityTier(b, brandKey)
        if (tierA != tierB) return@Comparator tierA.compareTo(tierB)

        // Within flagship sports tiers (NEWS, 1..9, XTRA), preserve natural channel order
        if (tierA <= 2) {
            val nat = compareNatural(a.title, b.title)
            if (nat != 0) return@Comparator nat
        }

        // Otherwise sort by highest quality rank first, then natural numeric title
        val rankCmp = b.maxRank.compareTo(a.maxRank)
        if (rankCmp != 0) return@Comparator rankCmp

        val nat = compareNatural(a.title, b.title)
        if (nat != 0) return@Comparator nat

        a.stableKey.compareTo(b.stableKey)
    }

    private fun entryPriorityTier(entry: BrandChannelListEntry, brandKey: String): Int {
        return when (entry) {
            is BrandChannelListEntry.Group -> {
                if (brandKey == "bein") {
                    when {
                        BEIN_NEWS_REGEX.matches(entry.title) -> 0
                        BEIN_CORE_NUMBERED_REGEX.matches(entry.title) -> 1
                        BEIN_XTRA_REGEX.matches(entry.title) -> 2
                        BEIN_SUB_SPORTS_REGEX.matches(entry.title) -> 3
                        else -> 4
                    }
                } else {
                    if (HAS_NUMBER_REGEX.containsMatchIn(entry.title)) 1 else 4
                }
            }
            is BrandChannelListEntry.Single -> 5
        }
    }

    fun compareNatural(a: String, b: String): Int {
        val tokensA = NATURAL_TOKEN_REGEX.findAll(a.lowercase()).map { it.value }.toList()
        val tokensB = NATURAL_TOKEN_REGEX.findAll(b.lowercase()).map { it.value }.toList()
        val minSize = minOf(tokensA.size, tokensB.size)
        for (i in 0 until minSize) {
            val ta = tokensA[i]
            val tb = tokensB[i]
            val na = ta.toLongOrNull()
            val nb = tb.toLongOrNull()
            val cmp = if (na != null && nb != null) na.compareTo(nb) else ta.compareTo(tb)
            if (cmp != 0) return cmp
        }
        return tokensA.size.compareTo(tokensB.size)
    }
}
