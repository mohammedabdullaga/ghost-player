package com.eliteprime.app.data.model

import androidx.annotation.DrawableRes
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.util.SearchTextNormalizer
import java.text.Normalizer

/**
 * Sub-category tab definition inside a VOD Brand collection page.
 * Optional sub-categories (e.g., Netflix Greek `351`) are collapsed behind a secondary toggle
 * by default while still remaining included in the brand's total pool.
 */
data class VodSubCategory(
    val id: String,
    val label: String,
    val categoryIds: List<String>,
    val isOptional: Boolean = false
)

/**
 * Authoritative configuration for a "Browse Movies by Brand" card and its themed collection page.
 * Swapping a text-only placeholder card for designed artwork later is a 1-line change via [drawableRes].
 */
data class VodBrandConfig(
    val id: String,
    val displayName: String,
    val primaryColor: Long,
    val surfaceColor: Long,
    val subCategories: List<VodSubCategory>,
    @param:DrawableRes val drawableRes: Int? = null,
    val secondaryAccentColor: Long = primaryColor
) {
    val allCategoryIds: List<String> = subCategories.flatMap { it.categoryIds }.distinct()
    val primarySubCategories: List<VodSubCategory> = subCategories.filterNot { it.isOptional }
    val optionalSubCategories: List<VodSubCategory> = subCategories.filter { it.isOptional }
}

/**
 * Sort options available inside a VOD Brand collection page.
 */
enum class VodBrandSortOption(val label: String) {
    NEWEST_ADDED("Newest Added"),
    YEAR_NEWEST("Year (Newest)"),
    RATING_HIGH_TO_LOW("Rating"),
    TITLE_AZ("A–Z")
}

/**
 * Quality / language filter chips shown inside a VOD Brand collection page when applicable.
 */
enum class VodBrandTagFilter(val label: String) {
    ALL("All"),
    UHD_4K("4K"),
    HDR("HDR"),
    ARABIC("Arabic"),
    ENGLISH("English")
}

/**
 * Presentation model wrapping an ObjectBox [Movie] with pre-parsed metadata (clean title, year,
 * added epoch, quality/language flags) so tab switching, sorting, filtering, and search run
 * instantaneously in memory with zero duplicate API or DB calls.
 */
data class VodBrandMovieItem(
    val movie: Movie,
    val streamId: Long = movie.id,
    val categoryId: String = movie.remoteCategoryId?.trim().orEmpty(),
    val cleanTitle: String,
    val rawTitle: String = movie.name,
    val year: Int?,
    val addedEpoch: Long,
    val rating: Double,
    val is4k: Boolean,
    val isHdr: Boolean,
    val isArabic: Boolean,
    val isEnglish: Boolean,
    val posterUrl: String?,
    val backdropUrl: String?
)

/**
 * Registry of all "Browse Movies by Brand" cards and their exact Xtream VOD `category_id` mappings.
 */
object VodBrandRegistry {
    const val SUB_CATEGORY_ALL = "all"

    val UHD_4K_CATEGORY_IDS: Set<String> = setOf("156", "182", "874", "330", "926", "276")
    val HDR_DOLBY_CATEGORY_IDS: Set<String> = setOf("874", "330", "926", "276")
    val ARABIC_CATEGORY_IDS: Set<String> = setOf("156", "226")
    val ENGLISH_CATEGORY_IDS: Set<String> = setOf("182", "263")
    val NON_ENGLISH_SPECIFIC_CATEGORY_IDS: Set<String> = setOf("156", "226", "234", "334", "346", "351")

    val BRANDS: List<VodBrandConfig> = listOf(
        VodBrandConfig(
            id = "netflix",
            displayName = "Netflix",
            primaryColor = 0xFFE50914L,
            secondaryAccentColor = 0xFFB20710L,
            surfaceColor = 0xFF141414L,
            subCategories = listOf(
                VodSubCategory(id = "movies", label = "Movies", categoryIds = listOf("233")),
                VodSubCategory(id = "asian", label = "Asian Movies", categoryIds = listOf("234")),
                VodSubCategory(id = "anime", label = "Anime", categoryIds = listOf("235")),
                VodSubCategory(id = "kids", label = "Kids", categoryIds = listOf("236")),
                VodSubCategory(id = "french", label = "French Films", categoryIds = listOf("334", "346")),
                VodSubCategory(id = "greek", label = "Greek", categoryIds = listOf("351"), isOptional = true)
            )
        ),
        VodBrandConfig(
            id = "disney_plus",
            displayName = "Disney+",
            primaryColor = 0xFF0063E5L,
            secondaryAccentColor = 0xFF38BDF8L,
            surfaceColor = 0xFF040714L,
            subCategories = listOf(
                VodSubCategory(id = "movies", label = "Movies", categoryIds = listOf("239")),
                VodSubCategory(id = "kids", label = "Kids", categoryIds = listOf("240"))
            )
        ),
        VodBrandConfig(
            id = "apple_tv",
            displayName = "Apple TV+",
            primaryColor = 0xFFFFFFFFL,
            secondaryAccentColor = 0xFF9CA3AFL,
            surfaceColor = 0xFF1C1C1EL,
            subCategories = listOf(
                VodSubCategory(id = "movies", label = "Movies", categoryIds = listOf("241")),
                VodSubCategory(id = "kids", label = "Kids", categoryIds = listOf("242"))
            )
        ),
        VodBrandConfig(
            id = "marvel",
            displayName = "Marvel",
            primaryColor = 0xFFED1D24L,
            secondaryAccentColor = 0xFFB91C1CL,
            surfaceColor = 0xFF121212L,
            subCategories = listOf(
                VodSubCategory(id = "movies", label = "Movies", categoryIds = listOf("195"))
            )
        ),
        VodBrandConfig(
            id = "dc",
            displayName = "DC",
            primaryColor = 0xFF0476F2L,
            secondaryAccentColor = 0xFF60A5FAL,
            surfaceColor = 0xFF0A0E17L,
            subCategories = listOf(
                VodSubCategory(id = "movies", label = "Movies", categoryIds = listOf("196"))
            )
        ),
        VodBrandConfig(
            id = "wwe",
            displayName = "WWE",
            primaryColor = 0xFFE01A22L,
            secondaryAccentColor = 0xFFF5C518L,
            surfaceColor = 0xFF0D0D0DL,
            subCategories = listOf(
                VodSubCategory(id = "arabic", label = "Arabic", categoryIds = listOf("226")),
                VodSubCategory(id = "english", label = "English", categoryIds = listOf("263"))
            )
        ),
        VodBrandConfig(
            id = "uhd_hdr_dolby",
            displayName = "4K / HDR / Dolby",
            primaryColor = 0xFFF5C518L,
            secondaryAccentColor = 0xFF00E5FFL,
            surfaceColor = 0xFF0A1628L,
            subCategories = listOf(
                VodSubCategory(id = "arabic_4k", label = "Arabic 4K", categoryIds = listOf("156")),
                VodSubCategory(id = "foreign_4k", label = "Foreign 4K", categoryIds = listOf("182")),
                VodSubCategory(id = "hdr_dolby", label = "4K HDR Dolby", categoryIds = listOf("874", "330", "926", "276"))
            )
        )
    )

    private val byId: Map<String, VodBrandConfig> = BRANDS.associateBy { it.id }

    fun findById(brandId: String): VodBrandConfig? = byId[brandId.trim().lowercase()]
}

/**
 * Pure metadata extraction, sorting, filtering, and search engine for VOD Brand movies.
 */
object VodBrandFilterEngine {
    private val YEAR_PAREN_OR_BRACKET_REGEX = Regex("""[(\[\s\-]((?:19|20)\d{2})(?:[)\]\s\-]|$)""")
    private val YEAR_STANDALONE_REGEX = Regex("""\b((?:19|20)\d{2})\b""")
    private val TAG_4K_REGEX = Regex("""\b(?:4k|uhd|2160p?|3840p?)\b""", RegexOption.IGNORE_CASE)
    private val TAG_HDR_REGEX = Regex("""\b(?:hdr10\+?|hdr|dolby(?:\s+vision|\s+atmos)?|dv|atmos)\b""", RegexOption.IGNORE_CASE)
    private val ARABIC_SCRIPT_REGEX = Regex("""[\u0600-\u06FF]""")
    private val ARABIC_PREFIX_REGEX = Regex("""(?:^|\b)(?:ar|ara|arabic|eg|egy|sa|sy|lb)\b(?:\s*[:|\-]|\s|$)""", RegexOption.IGNORE_CASE)
    private val ENGLISH_PREFIX_REGEX = Regex("""(?:^|\b)(?:en|eng|english|us|uk)\b(?:\s*[:|\-]|\s|$)""", RegexOption.IGNORE_CASE)
    private val FOREIGN_NON_EN_PREFIX_REGEX = Regex("""^(?:fr|gr|tr|es|de|it|pt|ru|nl|pl|in|hi|kr|jp|cn|asia|asian|greek|french)\s*[:|\-]""", RegexOption.IGNORE_CASE)
    private val LEADING_PREFIX_REGEX = Regex("""^(?:[A-Z]{2,4}(?:\s*-\s*[A-Z]{2,4})?|\dK|UHD|FHD|HD|NF|DSNP|ATVP|WWE)\s*[:|\-]\s*""", RegexOption.IGNORE_CASE)
    private val QUALITY_BRACKET_REGEX = Regex("""[\[(]\s*(?:4k|uhd|fhd|hd|sd|hdr10\+?|hdr|dolby|hevc|1080p|2160p|720p|multi|sub|ar|en|fr)\s*[\])]""", RegexOption.IGNORE_CASE)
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

    fun cleanMovieTitle(rawTitle: String): String {
        var s = rawTitle.trim()
        s = LEADING_PREFIX_REGEX.replace(s, "")
        s = QUALITY_BRACKET_REGEX.replace(s, " ")
        s = MULTI_SPACE_REGEX.replace(s, " ").trim(' ', '-', ':', '|')
        return s.ifBlank { rawTitle.trim() }
    }

    fun toBrandMovieItem(movie: Movie): VodBrandMovieItem {
        val raw = movie.name.trim()
        val catId = movie.remoteCategoryId?.trim().orEmpty()
        val folded = Normalizer.normalize(raw, Normalizer.Form.NFKC)
        val is4k = catId in VodBrandRegistry.UHD_4K_CATEGORY_IDS || TAG_4K_REGEX.containsMatchIn(folded)
        val isHdr = catId in VodBrandRegistry.HDR_DOLBY_CATEGORY_IDS || TAG_HDR_REGEX.containsMatchIn(folded)
        val isArabic = catId in VodBrandRegistry.ARABIC_CATEGORY_IDS ||
            ARABIC_SCRIPT_REGEX.containsMatchIn(raw) ||
            ARABIC_PREFIX_REGEX.containsMatchIn(folded)
        val isEnglish = catId in VodBrandRegistry.ENGLISH_CATEGORY_IDS ||
            ENGLISH_PREFIX_REGEX.containsMatchIn(folded) ||
            (!isArabic && catId !in VodBrandRegistry.NON_ENGLISH_SPECIFIC_CATEGORY_IDS &&
                !FOREIGN_NON_EN_PREFIX_REGEX.containsMatchIn(folded))

        val poster = movie.streamIcon?.takeIf { it.isNotBlank() } ?: movie.backdropUrl?.takeIf { it.isNotBlank() }
        val backdrop = movie.backdropUrl?.takeIf { it.isNotBlank() } ?: poster

        return VodBrandMovieItem(
            movie = movie,
            streamId = movie.id,
            categoryId = catId,
            cleanTitle = cleanMovieTitle(raw),
            rawTitle = raw,
            year = parseYear(raw, movie.releaseDate),
            addedEpoch = movie.added?.trim()?.toLongOrNull() ?: 0L,
            rating = movie.rating,
            is4k = is4k,
            isHdr = isHdr,
            isArabic = isArabic,
            isEnglish = isEnglish,
            posterUrl = poster,
            backdropUrl = backdrop
        )
    }

    fun matchesTagFilter(item: VodBrandMovieItem, filter: VodBrandTagFilter): Boolean = when (filter) {
        VodBrandTagFilter.ALL -> true
        VodBrandTagFilter.UHD_4K -> item.is4k
        VodBrandTagFilter.HDR -> item.isHdr
        VodBrandTagFilter.ARABIC -> item.isArabic
        VodBrandTagFilter.ENGLISH -> item.isEnglish
    }

    /**
     * Returns only applicable quality/language filter chips (always starting with [VodBrandTagFilter.ALL])
     * that actually have matching titles in the current movie pool.
     */
    fun availableTagFilters(items: List<VodBrandMovieItem>): List<VodBrandTagFilter> {
        if (items.isEmpty()) return listOf(VodBrandTagFilter.ALL)
        val result = ArrayList<VodBrandTagFilter>(VodBrandTagFilter.entries.size)
        result.add(VodBrandTagFilter.ALL)
        for (filter in VodBrandTagFilter.entries) {
            if (filter == VodBrandTagFilter.ALL) continue
            val matchCount = items.count { matchesTagFilter(it, filter) }
            if (matchCount > 0 && matchCount < items.size) {
                result.add(filter)
            } else if (matchCount > 0 && (filter == VodBrandTagFilter.UHD_4K || filter == VodBrandTagFilter.HDR)) {
                // Keep 4K / HDR badges visible on 4K-focused brands as informative filter chips
                result.add(filter)
            }
        }
        return result
    }

    fun computeSubCategoryCounts(
        brand: VodBrandConfig,
        allItems: List<VodBrandMovieItem>
    ): Map<String, Int> {
        val counts = LinkedHashMap<String, Int>(brand.subCategories.size + 1)
        counts[VodBrandRegistry.SUB_CATEGORY_ALL] = allItems.size
        for (sub in brand.subCategories) {
            val ids = sub.categoryIds.toSet()
            counts[sub.id] = allItems.count { it.categoryId in ids }
        }
        return counts
    }

    fun filterAndSort(
        brand: VodBrandConfig,
        allItems: List<VodBrandMovieItem>,
        selectedSubCategoryId: String = VodBrandRegistry.SUB_CATEGORY_ALL,
        tagFilter: VodBrandTagFilter = VodBrandTagFilter.ALL,
        sortOption: VodBrandSortOption = VodBrandSortOption.NEWEST_ADDED,
        searchQuery: String = ""
    ): List<VodBrandMovieItem> {
        val subCategoryIds: Set<String>? = if (selectedSubCategoryId == VodBrandRegistry.SUB_CATEGORY_ALL) {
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

        val comparator = comparatorFor(sortOption)
        return filtered.sortedWith(comparator).toList()
    }

    fun pickHeroMovie(items: List<VodBrandMovieItem>): VodBrandMovieItem? {
        if (items.isEmpty()) return null
        val newest = items.sortedWith(comparatorFor(VodBrandSortOption.NEWEST_ADDED))
        return newest.firstOrNull { !it.backdropUrl.isNullOrBlank() && !it.movie.plot.isNullOrBlank() }
            ?: newest.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
            ?: newest.first()
    }

    fun comparatorFor(sortOption: VodBrandSortOption): Comparator<VodBrandMovieItem> = when (sortOption) {
        VodBrandSortOption.NEWEST_ADDED ->
            compareByDescending<VodBrandMovieItem> { it.addedEpoch }
                .thenByDescending { it.streamId }
        VodBrandSortOption.YEAR_NEWEST ->
            compareByDescending<VodBrandMovieItem> { it.year ?: 0 }
                .thenByDescending { it.addedEpoch }
                .thenBy { it.cleanTitle.lowercase() }
        VodBrandSortOption.RATING_HIGH_TO_LOW ->
            compareByDescending<VodBrandMovieItem> { it.rating }
                .thenByDescending { it.addedEpoch }
                .thenBy { it.cleanTitle.lowercase() }
        VodBrandSortOption.TITLE_AZ ->
            compareBy<VodBrandMovieItem> { it.cleanTitle.lowercase() }
                .thenByDescending { it.year ?: 0 }
                .thenBy { it.streamId }
    }
}
