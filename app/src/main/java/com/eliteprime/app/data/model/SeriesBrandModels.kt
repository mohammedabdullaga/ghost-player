package com.eliteprime.app.data.model

import androidx.annotation.DrawableRes
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.util.SearchTextNormalizer
import java.text.Normalizer

/**
 * Sub-category tab definition inside a Series Brand collection page.
 * Optional sub-categories (e.g., Turkish TV networks `NOW TV`, `TV8`, `ATV`, `ShowTV`)
 * start collapsed behind quick `+` expand chips while remaining part of the brand's total pool.
 */
data class SeriesSubCategory(
    val id: String,
    val label: String,
    val categoryIds: List<String>,
    val isOptional: Boolean = false
)

/**
 * Authoritative configuration for a "Browse Series by Brand" card and its themed collection page.
 * Swapping a text-only placeholder card for designed artwork later is a 1-line change via [drawableRes].
 */
data class SeriesBrandConfig(
    val id: String,
    val displayName: String,
    val primaryColor: Long,
    val surfaceColor: Long,
    val subCategories: List<SeriesSubCategory>,
    @param:DrawableRes val drawableRes: Int? = null,
    val secondaryAccentColor: Long = primaryColor,
    val isOptionalBrand: Boolean = false
) {
    val allCategoryIds: List<String> = subCategories.flatMap { it.categoryIds }.distinct()
    val primarySubCategories: List<SeriesSubCategory> = subCategories.filterNot { it.isOptional }
    val optionalSubCategories: List<SeriesSubCategory> = subCategories.filter { it.isOptional }
}

/**
 * Sort options available inside a Series Brand collection page.
 */
enum class SeriesBrandSortOption(val label: String) {
    NEWEST_ADDED("Newest Added"),
    YEAR_NEWEST("Year (Newest)"),
    RATING_HIGH_TO_LOW("Rating"),
    TITLE_AZ("A–Z")
}

/**
 * Quality / language filter chips shown dynamically inside a Series Brand page when applicable.
 */
enum class SeriesBrandTagFilter(val label: String) {
    ALL("All"),
    UHD_4K("4K"),
    ARABIC("Arabic"),
    ENGLISH("English"),
    TURKISH("Turkish")
}

/**
 * Presentation model wrapping an ObjectBox [Series] with pre-parsed metadata (clean title, year,
 * lastModified epoch, quality/language flags) so tab switching, sorting, filtering, and search
 * execute instantaneously in memory with zero duplicate API or DB calls.
 */
data class SeriesBrandItem(
    val series: Series,
    val seriesId: Long = series.id,
    val categoryId: String = series.remoteCategoryId?.trim().orEmpty(),
    val cleanTitle: String,
    val rawTitle: String = series.name,
    val year: Int?,
    val lastModifiedEpoch: Long,
    val rating: Double,
    val is4k: Boolean,
    val isArabic: Boolean,
    val isEnglish: Boolean,
    val isTurkish: Boolean,
    val posterUrl: String?,
    val backdropUrl: String?
)

/**
 * Registry of all "Browse Series by Brand" cards and their exact Xtream Series `category_id` mappings.
 */
object SeriesBrandRegistry {
    const val SUB_CATEGORY_ALL = "all"

    val UHD_4K_CATEGORY_IDS: Set<String> = setOf("36", "37")
    val ARABIC_CATEGORY_IDS: Set<String> = setOf("16", "49", "17", "18", "19", "36")
    val ENGLISH_CATEGORY_IDS: Set<String> = setOf("37", "76", "78", "82", "89", "90", "131", "423", "855")
    val TURKISH_CATEGORY_IDS: Set<String> = setOf("94", "95", "97", "98", "99", "820", "821", "822")
    val NON_ENGLISH_SPECIFIC_CATEGORY_IDS: Set<String> = setOf(
        "16", "17", "18", "19", "36", "49", "77", "94", "95", "97", "98", "99",
        "104", "109", "130", "410", "820", "821", "822"
    )

    val BRANDS: List<SeriesBrandConfig> = listOf(
        SeriesBrandConfig(
            id = "netflix",
            displayName = "Netflix",
            primaryColor = 0xFFE50914L,
            secondaryAccentColor = 0xFFB20710L,
            surfaceColor = 0xFF141414L,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("76")),
                SeriesSubCategory(id = "asia", label = "Asia", categoryIds = listOf("77")),
                SeriesSubCategory(id = "wwe", label = "WWE", categoryIds = listOf("78")),
                SeriesSubCategory(id = "anime", label = "Anime", categoryIds = listOf("80")),
                SeriesSubCategory(id = "kids", label = "Kids", categoryIds = listOf("81")),
                SeriesSubCategory(id = "fr", label = "FR", categoryIds = listOf("104", "109")),
                SeriesSubCategory(id = "de", label = "DE", categoryIds = listOf("130")),
                SeriesSubCategory(id = "es", label = "ES", categoryIds = listOf("410"))
            )
        ),
        SeriesBrandConfig(
            id = "shahid",
            displayName = "Shahid",
            primaryColor = 0xFF00C853L,
            secondaryAccentColor = 0xFF69F0AEL,
            surfaceColor = 0xFF0B1117L,
            subCategories = listOf(
                SeriesSubCategory(id = "originals", label = "Originals", categoryIds = listOf("16")),
                SeriesSubCategory(id = "kids", label = "Kids", categoryIds = listOf("49"))
            )
        ),
        SeriesBrandConfig(
            id = "tod",
            displayName = "TOD",
            primaryColor = 0xFF7C3AEDL,
            secondaryAccentColor = 0xFFA78BFAL,
            surfaceColor = 0xFF120B24L,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("18"))
            )
        ),
        SeriesBrandConfig(
            id = "viu",
            displayName = "VIU",
            primaryColor = 0xFFF5B800L,
            secondaryAccentColor = 0xFFFFD54FL,
            surfaceColor = 0xFF14120AL,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("19"))
            )
        ),
        SeriesBrandConfig(
            id = "watch_it",
            displayName = "WATCH IT",
            primaryColor = 0xFF00A8E8L,
            secondaryAccentColor = 0xFF38BDF8L,
            surfaceColor = 0xFF09131CL,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("17"))
            )
        ),
        SeriesBrandConfig(
            id = "prime_video",
            displayName = "Prime Video",
            primaryColor = 0xFF00A8E1L,
            secondaryAccentColor = 0xFF67E8F9L,
            surfaceColor = 0xFF0F171EL,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("82", "412"))
            )
        ),
        SeriesBrandConfig(
            id = "disney_plus",
            displayName = "Disney+",
            primaryColor = 0xFF0063E5L,
            secondaryAccentColor = 0xFF38BDF8L,
            surfaceColor = 0xFF040714L,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("89"))
            )
        ),
        SeriesBrandConfig(
            id = "discovery",
            displayName = "Discovery",
            primaryColor = 0xFF0057FFL,
            secondaryAccentColor = 0xFF60A5FAL,
            surfaceColor = 0xFF0A101DL,
            subCategories = listOf(
                SeriesSubCategory(id = "series", label = "Series", categoryIds = listOf("90"))
            )
        ),
        SeriesBrandConfig(
            id = "turkish_ott_tv",
            displayName = "Turkish OTT & TV",
            primaryColor = 0xFFE11D48L,
            secondaryAccentColor = 0xFFF59E0BL,
            surfaceColor = 0xFF160B10L,
            subCategories = listOf(
                SeriesSubCategory(id = "blutv", label = "BluTV", categoryIds = listOf("97", "98")),
                SeriesSubCategory(id = "tabii", label = "Tabii", categoryIds = listOf("94")),
                SeriesSubCategory(id = "exxen", label = "Exxen", categoryIds = listOf("95")),
                SeriesSubCategory(id = "now_tv", label = "NOW TV", categoryIds = listOf("99"), isOptional = true),
                SeriesSubCategory(id = "tv8", label = "TV8", categoryIds = listOf("820"), isOptional = true),
                SeriesSubCategory(id = "atv", label = "ATV", categoryIds = listOf("822"), isOptional = true),
                SeriesSubCategory(id = "showtv", label = "ShowTV", categoryIds = listOf("821"), isOptional = true)
            )
        ),
        SeriesBrandConfig(
            id = "uhd_4k_series",
            displayName = "4K Series",
            primaryColor = 0xFFF5C518L,
            secondaryAccentColor = 0xFF00E5FFL,
            surfaceColor = 0xFF0A1628L,
            subCategories = listOf(
                SeriesSubCategory(id = "arabic_4k", label = "Arabic 4K", categoryIds = listOf("36")),
                SeriesSubCategory(id = "foreign_4k", label = "Foreign 4K", categoryIds = listOf("37"))
            )
        ),
        SeriesBrandConfig(
            id = "marvel_studios",
            displayName = "Marvel Studios",
            primaryColor = 0xFFED1D24L,
            secondaryAccentColor = 0xFFB91C1CL,
            surfaceColor = 0xFF121212L,
            subCategories = listOf(
                SeriesSubCategory(id = "marvel", label = "Marvel Studios", categoryIds = listOf("131"))
            ),
            isOptionalBrand = true
        ),
        SeriesBrandConfig(
            id = "wwe",
            displayName = "WWE",
            primaryColor = 0xFFE01A22L,
            secondaryAccentColor = 0xFFF5C518L,
            surfaceColor = 0xFF0D0D0DL,
            subCategories = listOf(
                SeriesSubCategory(id = "wwe", label = "WWE", categoryIds = listOf("855"))
            ),
            isOptionalBrand = true
        ),
        SeriesBrandConfig(
            id = "adult_swim",
            displayName = "Adult Swim",
            primaryColor = 0xFFFFFFFFL,
            secondaryAccentColor = 0xFF9CA3AFL,
            surfaceColor = 0xFF101012L,
            subCategories = listOf(
                SeriesSubCategory(id = "adult_swim", label = "Adult Swim", categoryIds = listOf("423"))
            ),
            isOptionalBrand = true
        )
    )

    private val byId: Map<String, SeriesBrandConfig> = BRANDS.associateBy { it.id }

    fun findById(brandId: String): SeriesBrandConfig? = byId[brandId.trim().lowercase()]
}

/**
 * Pure metadata extraction, sorting, filtering, and search engine for Series Brand pages.
 */
object SeriesBrandFilterEngine {
    private val YEAR_PAREN_OR_BRACKET_REGEX = Regex("""[(\[\s\-]((?:19|20)\d{2})(?:[)\]\s\-]|$)""")
    private val YEAR_STANDALONE_REGEX = Regex("""\b((?:19|20)\d{2})\b""")
    private val TAG_4K_REGEX = Regex("""\b(?:4k|uhd|2160p?|3840p?)\b""", RegexOption.IGNORE_CASE)
    private val ARABIC_SCRIPT_REGEX = Regex("""[\u0600-\u06FF]""")
    private val ARABIC_PREFIX_REGEX = Regex("""(?:^|\b)(?:ar|ara|arabic|eg|egy|sa|sy|lb)\b(?:\s*[:|\-]|\s|$)""", RegexOption.IGNORE_CASE)
    private val ENGLISH_PREFIX_REGEX = Regex("""(?:^|\b)(?:en|eng|english|us|uk)\b(?:\s*[:|\-]|\s|$)""", RegexOption.IGNORE_CASE)
    private val TURKISH_PREFIX_REGEX = Regex("""(?:^|\b)(?:tr|tur|turk|turkish|blutv|tabii|exxen|showtv|atv|tv8)\b(?:\s*[:|\-]|\s|$)""", RegexOption.IGNORE_CASE)
    private val FOREIGN_NON_EN_PREFIX_REGEX = Regex("""^(?:fr|gr|tr|es|de|it|pt|ru|nl|pl|in|hi|kr|jp|cn|asia|asian|french|german|spanish)\s*[:|\-]""", RegexOption.IGNORE_CASE)
    private val LEADING_PREFIX_REGEX = Regex("""^(?:[A-Z]{2,4}(?:\s*-\s*[A-Z]{2,4})?|\dK|UHD|FHD|HD|NF|DSNP|AMZN|SHAHID|TOD|VIU|WATCHIT|WWE)\s*[:|\-]\s*""", RegexOption.IGNORE_CASE)
    private val QUALITY_BRACKET_REGEX = Regex("""[\[(]\s*(?:4k|uhd|fhd|hd|sd|hdr10\+?|hdr|dolby|hevc|1080p|2160p|720p|multi|sub|ar|en|fr|de|es|tr)\s*[\])]""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun parseYear(rawTitle: String, releaseDate: String? = null): Int? {
        val fromRelease = releaseDate?.trim()?.take(4)?.toIntOrNull()
        if (fromRelease != null && fromRelease in 1900..2100) return fromRelease

        val folded = Normalizer.normalize(rawTitle, Normalizer.Form.NFKC)
        val parenMatches = YEAR_PAREN_OR_BRACKET_REGEX.findAll(folded).toList()
        val parenYear = parenMatches.lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (parenYear != null && parenYear in 1900..2100) return parenYear

        val allMatches = YEAR_STANDALONE_REGEX.findAll(folded).toList()
        val lastYear = allMatches.lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull()
        return lastYear?.takeIf { it in 1900..2100 }
    }

    fun cleanSeriesTitle(rawTitle: String): String {
        var s = rawTitle.trim()
        s = LEADING_PREFIX_REGEX.replace(s, "")
        s = QUALITY_BRACKET_REGEX.replace(s, " ")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim(' ', '-', ':', '|')
        return s.ifBlank { rawTitle.trim() }
    }

    fun parseLastModifiedEpoch(raw: String?): Long {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return 0L
        return trimmed.toLongOrNull() ?: 0L
    }

    fun toBrandSeriesItem(series: Series): SeriesBrandItem {
        val raw = series.name.trim()
        val catId = series.remoteCategoryId?.trim().orEmpty()
        val folded = Normalizer.normalize(raw, Normalizer.Form.NFKC)

        val is4k = catId in SeriesBrandRegistry.UHD_4K_CATEGORY_IDS || TAG_4K_REGEX.containsMatchIn(folded)
        val isTurkish = catId in SeriesBrandRegistry.TURKISH_CATEGORY_IDS ||
            TURKISH_PREFIX_REGEX.containsMatchIn(folded)
        val isArabic = catId in SeriesBrandRegistry.ARABIC_CATEGORY_IDS ||
            ARABIC_SCRIPT_REGEX.containsMatchIn(raw) ||
            ARABIC_PREFIX_REGEX.containsMatchIn(folded)
        val isEnglish = catId in SeriesBrandRegistry.ENGLISH_CATEGORY_IDS ||
            ENGLISH_PREFIX_REGEX.containsMatchIn(folded) ||
            (!isArabic && !isTurkish &&
                catId !in SeriesBrandRegistry.NON_ENGLISH_SPECIFIC_CATEGORY_IDS &&
                !FOREIGN_NON_EN_PREFIX_REGEX.containsMatchIn(folded))

        val poster = series.cover?.takeIf { it.isNotBlank() } ?: series.backdropUrl?.takeIf { it.isNotBlank() }
        val backdrop = series.backdropUrl?.takeIf { it.isNotBlank() } ?: poster

        return SeriesBrandItem(
            series = series,
            seriesId = series.id,
            categoryId = catId,
            cleanTitle = cleanSeriesTitle(raw),
            rawTitle = raw,
            year = parseYear(raw, series.releaseDate),
            lastModifiedEpoch = parseLastModifiedEpoch(series.lastModified),
            rating = series.rating,
            is4k = is4k,
            isArabic = isArabic,
            isEnglish = isEnglish,
            isTurkish = isTurkish,
            posterUrl = poster,
            backdropUrl = backdrop
        )
    }

    fun matchesTagFilter(item: SeriesBrandItem, filter: SeriesBrandTagFilter): Boolean = when (filter) {
        SeriesBrandTagFilter.ALL -> true
        SeriesBrandTagFilter.UHD_4K -> item.is4k
        SeriesBrandTagFilter.ARABIC -> item.isArabic
        SeriesBrandTagFilter.ENGLISH -> item.isEnglish
        SeriesBrandTagFilter.TURKISH -> item.isTurkish
    }

    /**
     * Returns only applicable quality/language filter chips (always starting with [SeriesBrandTagFilter.ALL])
     * that actually partition or characterize the current series pool.
     */
    fun availableTagFilters(items: List<SeriesBrandItem>): List<SeriesBrandTagFilter> {
        if (items.isEmpty()) return listOf(SeriesBrandTagFilter.ALL)
        val result = ArrayList<SeriesBrandTagFilter>(SeriesBrandTagFilter.entries.size)
        result.add(SeriesBrandTagFilter.ALL)
        for (filter in SeriesBrandTagFilter.entries) {
            if (filter == SeriesBrandTagFilter.ALL) continue
            val matchCount = items.count { matchesTagFilter(it, filter) }
            if (matchCount > 0 && matchCount < items.size) {
                result.add(filter)
            } else if (matchCount > 0 && filter == SeriesBrandTagFilter.UHD_4K) {
                result.add(filter)
            }
        }
        return result
    }

    fun computeSubCategoryCounts(
        brand: SeriesBrandConfig,
        allItems: List<SeriesBrandItem>
    ): Map<String, Int> {
        val counts = LinkedHashMap<String, Int>(brand.subCategories.size + 1)
        counts[SeriesBrandRegistry.SUB_CATEGORY_ALL] = allItems.size
        for (sub in brand.subCategories) {
            val ids = sub.categoryIds.toSet()
            counts[sub.id] = allItems.count { it.categoryId in ids }
        }
        return counts
    }

    fun filterAndSort(
        brand: SeriesBrandConfig,
        allItems: List<SeriesBrandItem>,
        selectedSubCategoryId: String = SeriesBrandRegistry.SUB_CATEGORY_ALL,
        tagFilter: SeriesBrandTagFilter = SeriesBrandTagFilter.ALL,
        sortOption: SeriesBrandSortOption = SeriesBrandSortOption.NEWEST_ADDED,
        searchQuery: String = ""
    ): List<SeriesBrandItem> {
        val subCategoryIds: Set<String>? = if (selectedSubCategoryId == SeriesBrandRegistry.SUB_CATEGORY_ALL) {
            null
        } else {
            brand.subCategories.firstOrNull { it.id == selectedSubCategoryId }?.categoryIds?.toSet()
        }

        val trimmedQuery = searchQuery.trim()
        val preparedQuery = if (trimmedQuery.isNotEmpty()) SearchTextNormalizer.prepareQuery(trimmedQuery) else null

        val filtered = allItems.asSequence()
            .filter { item -> subCategoryIds == null || item.categoryId in subCategoryIds }
            .filter { item -> matchesTagFilter(item, tagFilter) }
            .filter { item ->
                if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    val normalizedHit = preparedQuery != null && !preparedQuery.isEmpty && (
                        SearchTextNormalizer.matchesQuery(item.rawTitle, preparedQuery) ||
                            SearchTextNormalizer.matchesQuery(item.cleanTitle, preparedQuery)
                        )
                    normalizedHit ||
                        item.cleanTitle.contains(trimmedQuery, ignoreCase = true) ||
                        item.rawTitle.contains(trimmedQuery, ignoreCase = true)
                }
            }

        return filtered.sortedWith(comparatorFor(sortOption)).toList()
    }

    fun pickHeroSeries(items: List<SeriesBrandItem>): SeriesBrandItem? {
        if (items.isEmpty()) return null
        val newest = items.sortedWith(comparatorFor(SeriesBrandSortOption.NEWEST_ADDED))
        return newest.firstOrNull { !it.backdropUrl.isNullOrBlank() && !it.series.plot.isNullOrBlank() }
            ?: newest.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
            ?: newest.first()
    }

    fun comparatorFor(sortOption: SeriesBrandSortOption): Comparator<SeriesBrandItem> = when (sortOption) {
        SeriesBrandSortOption.NEWEST_ADDED ->
            compareByDescending<SeriesBrandItem> { it.lastModifiedEpoch }
                .thenByDescending { it.seriesId }
        SeriesBrandSortOption.YEAR_NEWEST ->
            compareByDescending<SeriesBrandItem> { it.year ?: 0 }
                .thenByDescending { it.lastModifiedEpoch }
                .thenBy { it.cleanTitle.lowercase() }
        SeriesBrandSortOption.RATING_HIGH_TO_LOW ->
            compareByDescending<SeriesBrandItem> { it.rating }
                .thenByDescending { it.lastModifiedEpoch }
                .thenBy { it.cleanTitle.lowercase() }
        SeriesBrandSortOption.TITLE_AZ ->
            compareBy<SeriesBrandItem> { it.cleanTitle.lowercase() }
                .thenByDescending { it.year ?: 0 }
                .thenBy { it.seriesId }
    }
}
