package com.eliteprime.app.util

import java.text.Normalizer
import java.util.Locale

enum class HeroLanguageTier(val rank: Int) {
    /** Confirmed Arabic or English category / metadata with no foreign-language signals. */
    PREFERRED(0),

    /** Ambiguous or untagged category/title with clean Latin/numeric text. */
    NEUTRAL(1),

    /** Kurdish (Sorani/Badini/Kurmanji) or other non-Arabic/non-English language. */
    OTHER_LANGUAGE(2)
}

/**
 * Classifies and prioritizes Movie & Series hero banner candidates so Arabic and English
 * categories/titles are featured ahead of Kurdish and other-language categories.
 *
 * Keeps graceful fallback: if a user's playlist only contains other-language items, those
 * items are still returned so the hero stage is never blank.
 */
object HeroLanguagePrioritizer {

    // Sorani Kurdish (ڕ ڵ ۆ ێ ە), Kurdish/Persian (پ چ ژ گ), and Urdu-specific Arabic-block letters.
    // Standard Arabic never uses these codepoints, so their presence reliably flags non-Arabic script.
    private val NON_ARABIC_ARABIC_SCRIPT_REGEX = Regex(
        "[\u0695\u06B5\u06C6\u06CE\u06D5\u067E\u0686\u0698\u06AF\u0679\u0688\u0691\u06BA\u06D2\u06BE]"
    )

    // Non-Arabic, non-Latin scripts (Greek, Cyrillic, Hebrew, Armenian, Georgian, Indic, Thai, CJK, Hangul, Kana).
    private val NON_ARABIC_OR_LATIN_SCRIPT_REGEX = Regex(
        "[\u0370-\u03FF\u0400-\u04FF\u0530-\u05FF\u0900-\u0E7F\u10A0-\u10FF\u1100-\u11FF\u3040-\u30FF\u4E00-\u9FFF\uAC00-\uD7AF]"
    )

    private val ARABIC_SCRIPT_REGEX = Regex("[\u0600-\u06FF]")

    // Delimited language prefix at start of category or title (optional quality/VOD prefix first).
    // Requires explicit separator (|, -, _, :, /) or enclosing brackets so English words like
    // "It Ends with Us", "In Time", or "No Country for Old Men" never match.
    private val OTHER_LANG_DELIMITED_PREFIX_REGEX = Regex(
        """^\s*(?:(?:4K|UHD|FHD|HD|SD|VIP|HEVC|RAW|NEW|TOP|VOD|SERIES|MOVIES?)\s*[-_|:/.]\s*)*[|\[(]?(?:KU|KRD|KURD|TR|TUR|FR|FRE|DE|GER|ES|SPA|IT|ITA|RU|RUS|NL|NLD|PT|POR|FA|PER|IR|GR|GRE|EL|RO|ROU|PL|POL|AL|ALB|SQ|BG|BGR|SE|SWE|DK|DAN|NO|NOR|FI|FIN|HU|HUN|CZ|CZE|SK|SVK|UA|UKR|PK|PAK|AF|AFG|BR|BRA|MX|LAT|LATINO|EX-?YU|YU|RS|HR|BA|MK|SI|IN|IND|HI|TA|TE|ML|PA|UR|PH|TL|TH|VN|ID|CN|ZH|JP|JA|KR|KO|HE|IL)(?:\s*[|\])]+|\s*[-_|:]\s+|\s*[-_|:]$)""",
        RegexOption.IGNORE_CASE
    )

    // Bracketed/piped non-AR/EN tag anywhere in a category or title, e.g. "|KU|", "[FR]", "(VOSTFR)".
    // Deliberately excludes origin-only codes like (JP)/(KR)/(IN) that sometimes appear on English/Arabic titles.
    private val OTHER_LANG_BRACKETED_TAG_REGEX = Regex(
        """[|\[(]\s*(?:KU|KRD|KURD|TR|FR|DE|ES|IT|RU|NL|PT|FA|GR|RO|PL|AL|BG|SE|DK|NO|FI|HU|CZ|SK|UA|PK|AF|BR|LATINO|EX-?YU|VOSTFR|SUBFR|VF)\s*[|\])]""",
        RegexOption.IGNORE_CASE
    )

    // Leading space-separated 2-3 letter code in category names only (e.g. "KU ANIME", "FR FILMS", "TR SERIES").
    // Excludes "IN" (e.g. "IN THEATERS"), "IT", "NO", "LA", "US", "UK".
    private val OTHER_LANG_CATEGORY_SPACE_PREFIX_REGEX = Regex(
        """^\s*(?:KU|KRD|KURD|TR|FR|DE|ES|RU|NL|PT|FA|IR|GR|RO|PL|AL|BG|SE|DK|FI|HU|CZ|SK|UA|PK|AF|BR|EXYU)\s+\S""",
        RegexOption.IGNORE_CASE
    )

    // Full language words matched against category names (Latin word-bounded + Arabic/Kurdish script).
    private val OTHER_LANG_CATEGORY_LATIN_WORDS_REGEX = Regex(
        """\b(?:kurdish|kurdi|kurd|sorani|badini|kurmanji|farsi|persian|iranian|turkish|turkce|türkçe|turk|french|francais|français|vostfr|subfr|german|deutsch|spanish|espanol|español|latino|castellano|italian|italiano|greek|hellas|russian|dutch|nederlands|portuguese|portugues|português|brazilian|dublado|polish|polski|romanian|romana|română|albanian|shqip|swedish|svenska|norwegian|norsk|danish|dansk|finnish|suomi|ex-?yu|balkan|serbian|croatian|bosnian|bulgarian|hungarian|czech|slovak|ukrainian|hindi|indian|bollywood|tamil|telugu|malayalam|punjabi|urdu|pakistani|afghan|filipino|tagalog|indonesian|vietnamese|thai|chinese|cantonese|mandarin|korean|japanese)\b""",
        RegexOption.IGNORE_CASE
    )

    private val OTHER_LANG_CATEGORY_ARABIC_WORDS_REGEX = Regex(
        """کوردی|كردي|كردية|كردى|كوردي|كوردى|فارسي|فارسية|فارسی|ايراني|إيراني|ايرانية|إيرانية|تركي|تركية|تركى|فرنسي|فرنسية|فرنسى|ألماني|الماني|ألمانية|المانية|إسباني|اسباني|إسبانية|اسبانية|إيطالي|ايطالي|إيطالية|ايطالية|يوناني|يونانية|روسي|روسية|هولندي|هولندية|برتغالي|برتغالية|بولندي|بولندية|روماني|رومانية|ألباني|الباني|هندي|هندية|هندى|كوري|كورية|ياباني|يابانية|صيني|صينية|أردو|اردو|باكستاني|فلبيني"""
    )

    // Unambiguous non-AR/EN language words safe to detect directly in stream titles.
    private val OTHER_LANG_TITLE_WORDS_REGEX = Regex(
        """\b(?:kurdish|kurdi|sorani|badini|kurmanji|vostfr|subfr|dublado|bollywood)\b|کوردی|كردي|كردية|كوردي|كوردى""",
        RegexOption.IGNORE_CASE
    )

    // Explicit Arabic / English delimited prefixes or bracketed tags.
    private val PREFERRED_DELIMITED_TAG_REGEX = Regex(
        """^\s*(?:(?:4K|UHD|FHD|HD|SD|VIP|HEVC|RAW|NEW|TOP|VOD|SERIES|MOVIES?)\s*[-_|:/.]\s*)*[|\[(]?(?:AR|ARA|ARABIC|MENA|KSA|EGY|EN|ENG|ENGLISH|US|USA|UK|GB)(?:\s*[|\])]+|\s*[-_|:]\s+|\s*[-_|:]$)|[|\[(]\s*(?:AR|ARA|ARABIC|EN|ENG|ENGLISH|US|USA|UK)\s*[|\])]""",
        RegexOption.IGNORE_CASE
    )

    private val PREFERRED_CATEGORY_SPACE_PREFIX_REGEX = Regex(
        """^\s*(?:AR|ARA|EN|ENG|US|USA|UK)\s+\S""",
        RegexOption.IGNORE_CASE
    )

    private val PREFERRED_CATEGORY_LATIN_WORDS_REGEX = Regex(
        """\b(?:arabic|arab|arabi|egypt|egyptian|gulf|khaleeji|syrian|lebanese|ramadan|shahid|watchit|osn|rotana|mbc|english|hollywood|netflix|disney|apple|hbo|amazon|prime|marvel|dc|paramount|hulu|peacock|starz|showtime|wwe|4k|uhd|hdr|dolby|movies?|films?|series|shows?|action|comedy|drama|thriller|horror|sci-?fi|animation|kids|family|documentary|crime|mystery|adventure|fantasy|romance|western|war|biography|top|latest|new|trending|popular|classic|box\s*office|cinema|oscar)\b""",
        RegexOption.IGNORE_CASE
    )

    private val PREFERRED_CATEGORY_ARABIC_WORDS_REGEX = Regex(
        """عربي|عربية|عربى|أفلام|افلام|مسلسلات|مصري|مصرية|خليجي|خليجية|سوري|سورية|لبناني|لبنانية|شامي|رمضان|شاهد|مترجم|مترجمة|مدبلج|مدبلجة|أجنبي|أجنبية|اجنبي|اجنبية|عراقي|عراقية|سعودي|سعودية|كويتي|كويتية|مغربي|مغربية|تونسي|تونسية|أردني|أردنية"""
    )

    private val ENGLISH_OVERVIEW_STOPWORDS_REGEX = Regex(
        """\b(?:the|and|with|from|that|this|into|after|when|their|they|his|her|who|for|are|was|have|been|will|about|through|world|life|young)\b""",
        RegexOption.IGNORE_CASE
    )

    private fun foldUnicode(input: String): String {
        if (input.isEmpty()) return ""
        return Normalizer.normalize(input, Normalizer.Form.NFKC)
    }

    /**
     * Classifies a category name alone (useful for ordering category rows when harvesting hero candidates).
     */
    fun classifyCategoryName(categoryName: String?): HeroLanguageTier {
        if (categoryName.isNullOrBlank()) return HeroLanguageTier.NEUTRAL

        if (NON_ARABIC_ARABIC_SCRIPT_REGEX.containsMatchIn(categoryName) ||
            NON_ARABIC_OR_LATIN_SCRIPT_REGEX.containsMatchIn(categoryName)
        ) {
            return HeroLanguageTier.OTHER_LANGUAGE
        }

        val folded = foldUnicode(categoryName)
        if (OTHER_LANG_DELIMITED_PREFIX_REGEX.containsMatchIn(folded) ||
            OTHER_LANG_BRACKETED_TAG_REGEX.containsMatchIn(folded) ||
            OTHER_LANG_CATEGORY_SPACE_PREFIX_REGEX.containsMatchIn(folded) ||
            OTHER_LANG_CATEGORY_LATIN_WORDS_REGEX.containsMatchIn(folded) ||
            OTHER_LANG_CATEGORY_ARABIC_WORDS_REGEX.containsMatchIn(folded)
        ) {
            return HeroLanguageTier.OTHER_LANGUAGE
        }

        if (PREFERRED_DELIMITED_TAG_REGEX.containsMatchIn(folded) ||
            PREFERRED_CATEGORY_SPACE_PREFIX_REGEX.containsMatchIn(folded) ||
            PREFERRED_CATEGORY_LATIN_WORDS_REGEX.containsMatchIn(folded) ||
            PREFERRED_CATEGORY_ARABIC_WORDS_REGEX.containsMatchIn(folded) ||
            ARABIC_SCRIPT_REGEX.containsMatchIn(categoryName)
        ) {
            return HeroLanguageTier.PREFERRED
        }

        return HeroLanguageTier.NEUTRAL
    }

    /**
     * Classifies a hero candidate using its category name, raw title, and optional plot overview.
     */
    fun classify(
        categoryName: String?,
        rawTitle: String,
        overview: String?
    ): HeroLanguageTier {
        // 1. Hard script checks on title & overview (catches Sorani Kurdish, Persian, Urdu, Greek, Cyrillic, CJK, etc.)
        if (NON_ARABIC_ARABIC_SCRIPT_REGEX.containsMatchIn(rawTitle) ||
            NON_ARABIC_OR_LATIN_SCRIPT_REGEX.containsMatchIn(rawTitle) ||
            (!overview.isNullOrBlank() && (
                NON_ARABIC_ARABIC_SCRIPT_REGEX.containsMatchIn(overview) ||
                    NON_ARABIC_OR_LATIN_SCRIPT_REGEX.containsMatchIn(overview)
                ))
        ) {
            return HeroLanguageTier.OTHER_LANGUAGE
        }

        // 2. Category language classification (strongest signal for provider buckets like "KU | ANIME", "مسلسلات كردية", "FR | FILMS")
        val categoryTier = classifyCategoryName(categoryName)
        if (categoryTier == HeroLanguageTier.OTHER_LANGUAGE) {
            return HeroLanguageTier.OTHER_LANGUAGE
        }

        // 3. Explicit non-AR/EN tag/prefix directly on the stream title (e.g. "KU: ...", "FR - ...", "[TR] ...")
        val foldedTitle = foldUnicode(rawTitle)
        if (OTHER_LANG_DELIMITED_PREFIX_REGEX.containsMatchIn(foldedTitle) ||
            OTHER_LANG_BRACKETED_TAG_REGEX.containsMatchIn(foldedTitle) ||
            OTHER_LANG_TITLE_WORDS_REGEX.containsMatchIn(foldedTitle)
        ) {
            return HeroLanguageTier.OTHER_LANGUAGE
        }

        // 4. Positive Arabic / English confirmation
        if (categoryTier == HeroLanguageTier.PREFERRED) {
            return HeroLanguageTier.PREFERRED
        }
        if (PREFERRED_DELIMITED_TAG_REGEX.containsMatchIn(foldedTitle) ||
            ARABIC_SCRIPT_REGEX.containsMatchIn(rawTitle) ||
            (!overview.isNullOrBlank() && ARABIC_SCRIPT_REGEX.containsMatchIn(overview))
        ) {
            return HeroLanguageTier.PREFERRED
        }
        if (!overview.isNullOrBlank() && ENGLISH_OVERVIEW_STOPWORDS_REGEX.containsMatchIn(overview)) {
            return HeroLanguageTier.PREFERRED
        }

        return HeroLanguageTier.NEUTRAL
    }

    /**
     * Prioritizes hero candidates so Arabic and English items are featured ahead of Kurdish and
     * other-language items:
     * - When [HeroLanguageTier.PREFERRED] items exist, returns them exclusively once at least
     *   [minPreferredPool] items are available (or appends [HeroLanguageTier.NEUTRAL] if fewer).
     * - Never mixes [HeroLanguageTier.OTHER_LANGUAGE] into the pool as long as any preferred or
     *   neutral item exists.
     * - Falls back to [HeroLanguageTier.OTHER_LANGUAGE] only if no preferred/neutral items exist.
     */
    fun <T> prioritize(
        items: List<T>,
        shuffleWithinTier: Boolean = false,
        minPreferredPool: Int = 5,
        categoryNameOf: (T) -> String?,
        rawTitleOf: (T) -> String,
        overviewOf: (T) -> String?
    ): List<T> {
        if (items.isEmpty()) return emptyList()

        val preferred = ArrayList<T>()
        val neutral = ArrayList<T>()
        val otherLanguage = ArrayList<T>()

        for (item in items) {
            when (classify(categoryNameOf(item), rawTitleOf(item), overviewOf(item))) {
                HeroLanguageTier.PREFERRED -> preferred.add(item)
                HeroLanguageTier.NEUTRAL -> neutral.add(item)
                HeroLanguageTier.OTHER_LANGUAGE -> otherLanguage.add(item)
            }
        }

        val orderedPreferred = if (shuffleWithinTier) preferred.shuffled() else preferred
        val orderedNeutral = if (shuffleWithinTier) neutral.shuffled() else neutral
        val orderedOther = if (shuffleWithinTier) otherLanguage.shuffled() else otherLanguage

        return when {
            orderedPreferred.size >= minPreferredPool -> orderedPreferred
            orderedPreferred.isNotEmpty() -> orderedPreferred + orderedNeutral
            orderedNeutral.isNotEmpty() -> orderedNeutral
            else -> orderedOther
        }
    }

    /**
     * End-to-end hero pool selector shared by Movies & Series screens:
     * 1. Deduplicates candidates by normalized clean title.
     * 2. Prefers items with both artwork and non-trivial plot when preferred/neutral items have plots.
     * 3. If enriched (plot-bearing) items are ONLY other-language while preferred Arabic/English items
     *    exist with artwork, prefers the Arabic/English items over showing Kurdish/other-language plots.
     * 4. Falls back cleanly so the hero banner is never empty.
     */
    fun <T> selectHeroBannerItems(
        candidates: List<T>,
        shuffleWithinTier: Boolean = false,
        minPlotLength: Int = 20,
        cleanTitleOf: (T) -> String,
        categoryNameOf: (T) -> String?,
        rawTitleOf: (T) -> String,
        overviewOf: (T) -> String?,
        hasArtworkOf: (T) -> Boolean
    ): List<T> {
        if (candidates.isEmpty()) return emptyList()

        val withArtwork = candidates
            .filter { hasArtworkOf(it) && cleanTitleOf(it).isNotBlank() }
            .distinctBy { cleanTitleOf(it).lowercase(Locale.ROOT) }

        if (withArtwork.isEmpty()) return emptyList()

        val enriched = withArtwork.filter { item ->
            val plot = overviewOf(item)?.trim().orEmpty()
            plot.length > minPlotLength
        }

        val enrichedHasPreferredOrNeutral = enriched.any {
            classify(categoryNameOf(it), rawTitleOf(it), overviewOf(it)) != HeroLanguageTier.OTHER_LANGUAGE
        }

        if (enrichedHasPreferredOrNeutral) {
            return prioritize(
                items = enriched,
                shuffleWithinTier = shuffleWithinTier,
                categoryNameOf = categoryNameOf,
                rawTitleOf = rawTitleOf,
                overviewOf = overviewOf
            )
        }

        val artworkHasPreferredOrNeutral = withArtwork.any {
            classify(categoryNameOf(it), rawTitleOf(it), overviewOf(it)) != HeroLanguageTier.OTHER_LANGUAGE
        }
        if (artworkHasPreferredOrNeutral) {
            return prioritize(
                items = withArtwork,
                shuffleWithinTier = shuffleWithinTier,
                categoryNameOf = categoryNameOf,
                rawTitleOf = rawTitleOf,
                overviewOf = overviewOf
            )
        }

        val fallbackSource = if (enriched.isNotEmpty()) enriched else withArtwork
        return if (shuffleWithinTier) fallbackSource.shuffled() else fallbackSource
    }
}
