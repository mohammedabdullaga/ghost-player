package com.eliteprime.app.ui.tv.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface as TvSurface
import com.eliteprime.app.ui.components.MeemFastImage
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.ui.components.CuratedMediaShelfRow
import com.eliteprime.app.ui.components.DynamicBrandCardsRow
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.components.ExploreByBrandShelf
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.MeemCustomHeroBannerSection
import com.eliteprime.app.ui.components.MeemDynamicHeroSection
import com.eliteprime.app.ui.components.MeemEditorialHeroStage
import com.eliteprime.app.ui.components.MeemSmartNavbar
import com.eliteprime.app.ui.components.MeemTvEditorialLandscapeCard
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.LocalOpeningIntroActive
import com.eliteprime.app.ui.components.SmartNavPill
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.components.resolveOrderedHomeRows
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.tv.core.MeemTvRailScaffold
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.core.NeonSecondaryTvButton
import com.eliteprime.app.ui.tv.core.TvNavTab
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import com.eliteprime.app.ui.tv.core.suppressParentVerticalScroll
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ============================================================================
// CINEMATIC THEME & COLOR SPECIFICATIONS
// ============================================================================
private object MeemHomeTheme {
    val Background: Color get() = AppColors.Canvas
    val PrimaryTeal: Color get() = AppColors.Brand
    val FocusBrightTeal: Color get() = AppColors.BrandStrong
    val TextWhite: Color get() = AppColors.TextPrimary
    val TextMuted: Color get() = AppColors.TextSecondary
    val TextSynopsis: Color get() = AppColors.TextSecondary
    val TopBarFrosted: Color get() = AppColors.Canvas.copy(alpha = 0.94f)
}

private val REGEX_PREFIX_CODE = Regex("^[A-Z0-9]{2,5}(-[A-Z0-9]{2,5})*\\s*-\\s*", RegexOption.IGNORE_CASE)
private val REGEX_PROVIDER_COLON_PREFIX = Regex(
    "^(SUBS?|CAM|HDCAM|TS|HDTS|WEB-?DL|BLURAY|NF|AMZN|DSNP|ATVP|SHAHID|OSN|AR|EN|TR|FR|ES|DE|IT|IN|KU|KH|EG|SH|SY|LB|SA|KW|AE|IQ|MA|TN|DZ|S|M|F)\\s*:\\s*",
    RegexOption.IGNORE_CASE
)
private val REGEX_LANG_TAG = Regex("^(AR|EN|TR|FR|4K|FHD|HD|VIP|HEVC)[\\s\\-_|:]+", RegexOption.IGNORE_CASE)
private val REGEX_MULTI_TAG = Regex("(?i)^(\\s*(\\|[A-Z0-9_-]+\\||[A-Z0-9_-]+-AR\\s*-?|[A-Z0-9_-]+\\s*\\|\\s*|4K-AR|-AR-|VIP-|HEVC-|FHD-|HD-))+\\s*")
private val REGEX_YEAR_PAREN = Regex("\\(\\d{4}\\)")
private val REGEX_SUFFIX_TAG = Regex("(?i)\\s*\\|\\s*(4K|FHD|HD|SD|HEVC|VIP|AR)\\s*$")

private val REGEX_LANG_AR = Regex(".*(\\b|[-_\\|:\\[\\(])(AR|ARABIC|ARA)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_EN = Regex(".*(\\b|[-_\\|:\\[\\(])(EN|ENGLISH|ENG)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_TR = Regex(".*(\\b|[-_\\|:\\[\\(])(TR|TURKISH|TURK)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_FR = Regex(".*(\\b|[-_\\|:\\[\\(])(FR|FRENCH)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_DE = Regex(".*(\\b|[-_\\|:\\[\\(])(DE|GERMAN)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_ES = Regex(".*(\\b|[-_\\|:\\[\\(])(ES|SPANISH)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_IT = Regex(".*(\\b|[-_\\|:\\[\\(])(IT|ITALIAN)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_RU = Regex(".*(\\b|[-_\\|:\\[\\(])(RU|RUSSIAN)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_NL = Regex(".*(\\b|[-_\\|:\\[\\(])(NL|DUTCH)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_PT = Regex(".*(\\b|[-_\\|:\\[\\(])(PT|PORTUGUESE)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_IN = Regex(".*(\\b|[-_\\|:\\[\\(])(HINDI|INDIAN)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_KU = Regex(".*(\\b|[-_\\|:\\[\\(])(KU|KURDISH|KURD)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_FA = Regex(".*(\\b|[-_\\|:\\[\\(])(FA|FARSI|PERSIAN|IR)(\\b|[-_\\|:\\]\\)]).*")
private val REGEX_LANG_OTHER_PREFIX = Regex("^\\s*(?:(?:4K|UHD|FHD|HD|SD|VIP|HEVC|RAW)\\s*[-_\\|:]\\s*)?(?:\\||\\[|\\()?(IN|GR|RO|PL|AL|BG|SE|DK|NO|FI|HU|CZ|SK|UA|PK|AF|BR|LATINO|EX-YU)(?:\\||\\]|\\)|\\s*[-_\\|:]\\s+).*")

// Helper to extract language tag (AR, EN, TR, FR, etc.) from raw IPTV stream titles
fun extractLanguageTag(rawName: String): String? {
    if (rawName.isBlank()) return null
    val upper = rawName.uppercase()
    return when {
        REGEX_LANG_AR.matches(upper) ||
        upper.startsWith("AR-") || upper.startsWith("AR ") || upper.startsWith("AR_") || upper.startsWith("AR:") ||
        upper.contains("-AR-") || upper.contains("|AR|") || upper.contains("[AR]") -> "AR"

        REGEX_LANG_EN.matches(upper) ||
        upper.startsWith("EN-") || upper.startsWith("EN ") || upper.startsWith("EN_") || upper.startsWith("EN:") ||
        upper.contains("-EN-") || upper.contains("|EN|") || upper.contains("[EN]") -> "EN"

        REGEX_LANG_TR.matches(upper) ||
        upper.startsWith("TR-") || upper.startsWith("TR ") || upper.contains("-TR-") || upper.contains("|TR|") || upper.contains("[TR]") -> "TR"

        REGEX_LANG_FR.matches(upper) ||
        upper.startsWith("FR-") || upper.startsWith("FR ") || upper.contains("-FR-") || upper.contains("|FR|") || upper.contains("[FR]") -> "FR"

        REGEX_LANG_DE.matches(upper) ||
        upper.startsWith("DE-") || upper.startsWith("DE ") || upper.contains("-DE-") || upper.contains("|DE|") || upper.contains("[DE]") -> "DE"

        REGEX_LANG_ES.matches(upper) ||
        upper.startsWith("ES-") || upper.startsWith("ES ") || upper.contains("-ES-") || upper.contains("|ES|") || upper.contains("[ES]") -> "ES"

        REGEX_LANG_IT.matches(upper) ||
        upper.startsWith("IT-") || upper.startsWith("IT ") || upper.contains("-IT-") || upper.contains("|IT|") || upper.contains("[IT]") -> "IT"

        REGEX_LANG_RU.matches(upper) ||
        upper.startsWith("RU-") || upper.startsWith("RU ") || upper.contains("-RU-") || upper.contains("|RU|") || upper.contains("[RU]") -> "RU"

        REGEX_LANG_NL.matches(upper) ||
        upper.startsWith("NL-") || upper.startsWith("NL ") || upper.contains("-NL-") || upper.contains("|NL|") || upper.contains("[NL]") -> "NL"

        REGEX_LANG_PT.matches(upper) ||
        upper.startsWith("PT-") || upper.startsWith("PT ") || upper.contains("-PT-") || upper.contains("|PT|") || upper.contains("[PT]") -> "PT"

        REGEX_LANG_IN.matches(upper) ||
        upper.startsWith("IN-") || upper.startsWith("IN ") || upper.contains("-IN-") || upper.contains("|IN|") || upper.contains("[IN]") -> "IN"

        REGEX_LANG_KU.matches(upper) ||
        upper.startsWith("KU-") || upper.startsWith("KU ") || upper.contains("-KU-") || upper.contains("|KU|") || upper.contains("[KU]") -> "KU"

        REGEX_LANG_FA.matches(upper) ||
        upper.startsWith("FA-") || upper.startsWith("FA ") || upper.contains("-FA-") || upper.contains("|FA|") || upper.contains("[FA]") -> "FA"

        else -> REGEX_LANG_OTHER_PREFIX.matchEntire(upper)?.groupValues?.getOrNull(1)
    }
}

/**
 * Returns true if the item/category should be shown given the [hideNonArContent] setting.
 * - When [hideNonArContent] is false: all content is shown.
 * - When [hideNonArContent] is true:
 *   - Content WITHOUT a language prefix/tag (tag == null) is untouched (always shown).
 *   - Content with "AR" tag is shown.
 *   - Content with a non-AR language tag (EN, FR, TR, DE, etc.) is hidden.
 */
fun shouldShowByContentFilter(rawName: String, hideNonArContent: Boolean): Boolean {
    if (!hideNonArContent) return true
    val tag = extractLanguageTag(rawName)
    return tag == null || tag == "AR"
}

// Helper to extract quality tag (4K, FHD, HD, etc.) from raw IPTV stream titles
fun extractQualityTag(rawName: String): String? {
    if (rawName.isBlank()) return null
    val upper = rawName.uppercase()
    return when {
        upper.contains("4K") || upper.contains("UHD") -> "4K"
        upper.contains("FHD") || upper.contains("1080P") -> "FHD"
        upper.contains("HD") || upper.contains("720P") -> "HD"
        upper.contains("SD") -> "SD"
        else -> null
    }
}

// Backward-compatible helper returning all stream badges
fun extractStreamBadges(rawName: String): List<String> {
    return listOfNotNull(extractLanguageTag(rawName), extractQualityTag(rawName))
}

@Composable
fun QualityBadge(
    qualityTag: String?,
    modifier: Modifier = Modifier
) {
    if (qualityTag.isNullOrBlank()) return

    if (qualityTag == "4K") {
        Image(
            painter = painterResource(id = R.drawable.ic_4k_ultra_hd),
            contentDescription = "4K Ultra HD",
            modifier = modifier.size(30.dp),
            contentScale = ContentScale.Fit
        )
    } else {
        Surface(
            color = Color(0xD90B0E14),
            shape = RoundedCornerShape(6.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = modifier
        ) {
            Text(
                text = qualityTag,
                color = Color.White,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

// Helper to strip technical IPTV stream prefixes and suffixes
fun cleanStreamName(rawName: String): String {
    if (rawName.isBlank()) return rawName
    var name = rawName
    var prev = ""
    var iterations = 0
    while (name != prev && iterations < 5) {
        prev = name
        iterations++
        name = name
            .replace(REGEX_PROVIDER_COLON_PREFIX, "")
            .replace(REGEX_PREFIX_CODE, "")
            .replace(REGEX_LANG_TAG, "")
            .replace(REGEX_MULTI_TAG, "")
            .replace(REGEX_YEAR_PAREN, "")
            .replace(REGEX_SUFFIX_TAG, "")
            .trim()
    }
    return name.ifBlank { rawName }
}

private data class TvHeroDetails(
    val id: Long,
    val rawTitle: String,
    val cleanTitle: String,
    val overview: String?,
    val backdropUrl: String?,
    val posterUrl: String?,
    val voteAverage: Double?,
    val year: String?,
    val genre: String?,
    val qualityTag: String,
    val ratingTag: String,
    val type: String,
    val originalItem: Any
)

private fun Any.toHeroDetails(): TvHeroDetails? {
    return when (this) {
        is Movie -> {
            val cleaned = cleanStreamName(name)
            TvHeroDetails(
                id = id,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = plot,
                backdropUrl = backdropUrl ?: streamIcon,
                posterUrl = streamIcon ?: backdropUrl,
                voteAverage = rating.takeIf { it > 0 },
                year = releaseDate?.take(4),
                genre = genre,
                qualityTag = if (name.contains("4K", ignoreCase = true)) "4K" else "FHD",
                ratingTag = "+16",
                type = "movie",
                originalItem = this
            )
        }
        is Series -> {
            val cleaned = cleanStreamName(name)
            TvHeroDetails(
                id = id,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = plot,
                backdropUrl = backdropUrl ?: cover,
                posterUrl = cover ?: backdropUrl,
                voteAverage = rating.takeIf { it > 0 },
                year = releaseDate?.take(4),
                genre = genre,
                qualityTag = "FHD",
                ratingTag = "+16",
                type = "series",
                originalItem = this
            )
        }
        is PlaybackHistory -> {
            val cleaned = cleanStreamName(name)
            TvHeroDetails(
                id = streamId,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = null,
                backdropUrl = backdropUrl ?: posterUrl,
                posterUrl = posterUrl ?: backdropUrl,
                voteAverage = null,
                year = null,
                genre = null,
                qualityTag = "HD",
                ratingTag = "+16",
                type = if (type.contains("series")) "series" else "movie",
                originalItem = this
            )
        }
        is TrendingItem<*> -> {
            val matched = localMatch ?: return null
            val cleaned = cleanStreamName(title)
            TvHeroDetails(
                id = tmdbId.toLong(),
                rawTitle = title,
                cleanTitle = cleaned,
                overview = overview,
                backdropUrl = backdropUrl ?: posterUrl,
                posterUrl = posterUrl ?: backdropUrl,
                voteAverage = voteAverage,
                year = releaseDate?.take(4),
                genre = genres.firstOrNull(),
                qualityTag = "4K",
                ratingTag = "+16",
                type = if (matched is Series) "series" else "movie",
                originalItem = matched
            )
        }
        else -> null
    }
}

// ============================================================================
// MAIN REDESIGNED HOME SCREEN (COMPACT METRICS & LTR ORIENTED)
// ============================================================================

@Composable
fun TvHomeScreen(
    onNavigateToLive: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTrending: () -> Unit = {},
    onNavigateToContinueWatching: () -> Unit = {},
    onMovieClick: (Movie) -> Unit = {},
    onSeriesClick: (Series) -> Unit = {},
    onChannelClick: (LiveStream) -> Unit = {},
    onCategoryClick: (categoryId: String, categoryName: String, type: String) -> Unit = { _, _, _ -> },
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    onPlayMatchChannel: (MatchedRadarChannel) -> Unit = {},
    onSearchTeam: (String) -> Unit = {},
    onBrandClick: (String) -> Unit = {},
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    onNavigateToRegionalHub: (String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val homeScope = rememberCoroutineScope()
    var showExitDialog by remember { mutableStateOf(false) }
    var historyToRemove by remember { mutableStateOf<PlaybackHistory?>(null) }

    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()
    val brandRowListState = rememberLazyListState()
    val brandFocusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val topBarFocusRequester = remember { FocusRequester() }
    val heroPrimaryFocusRequester = remember { FocusRequester() }
    var didRequestInitialFocus by remember { mutableStateOf(false) }
    var heroHasFocus by remember { mutableStateOf(false) }
    var navbarHasFocus by remember { mutableStateOf(false) }
    val isVelvetRose = LocalBrandPalette.current.isVelvetRose

    BackHandler {
        val isScrolledDown = scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0
        if (isVelvetRose && isScrolledDown && !navbarHasFocus) {
            // Move focus out of LazyColumn FIRST so BringIntoView on the focused shelf card
            // cannot cancel the scroll back to (0, 0).
            runCatching { topBarFocusRequester.requestFocus() }
            homeScope.launch {
                scrollState.animateScrollToItem(0, 0)
            }
        } else {
            showExitDialog = true
        }
    }

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    if (historyToRemove != null) {
        val target = historyToRemove!!
        TvConfirmDialog(
            title = stringResource(R.string.history_remove_title),
            message = stringResource(R.string.history_remove_msg, target.name),
            confirmText = stringResource(R.string.generic_remove),
            confirmColor = Color(0xFFEF5350),
            icon = Icons.Default.Delete,
            onConfirm = {
                viewModel.removeFromHistory(target)
                historyToRemove = null
            },
            onDismiss = { historyToRemove = null }
        )
    }

    // Whenever focus returns to the Hero card from lower rows, scroll cleanly back to top (0, 0)
    // so the entire Hero stage is visible instead of stopping half-clipped at the bottom CTA buttons.
    LaunchedEffect(heroHasFocus) {
        if (heroHasFocus) {
            withFrameNanos { }
            if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                scrollState.animateScrollToItem(0, 0)
            }
        }
    }

    // Whenever focus reaches the Velvet Rose top navbar from a scrolled lower row,
    // scroll Home back to (0, 0) so the Hero stage is restored cleanly below the navbar
    // instead of leaving half-clipped shelf rows under the navbar.
    LaunchedEffect(navbarHasFocus) {
        if (isVelvetRose && navbarHasFocus) {
            withFrameNanos { }
            if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                scrollState.animateScrollToItem(0, 0)
            }
        }
    }

    uiState.selectedMatch?.let { selectedMatch ->
        MatchChannelsDialog(
            match = selectedMatch,
            isLoading = uiState.isLoadingMatchChannels,
            channels = uiState.matchedMatchChannels,
            isLoadingGoals = uiState.isLoadingMatchGoals,
            goals = uiState.matchGoals,
            onChannelClick = { matched ->
                viewModel.dismissMatchChannelsDialog()
                onPlayMatchChannel(matched)
            },
            onSearchTeam = { team ->
                viewModel.dismissMatchChannelsDialog()
                onSearchTeam(team)
            },
            onDismiss = { viewModel.dismissMatchChannelsDialog() }
        )
    }

    // --- TMDB-ONLY BANNER POOL LOGIC (Zero Empty Metadata Safeguard) ---
    val eligibleBannerItems = remember(uiState.recentlyAdded, uiState.trendingMovies, uiState.appTrendingItems) {
        val candidates = (uiState.recentlyAdded + uiState.trendingMovies + uiState.appTrendingItems.map { it.media })
            .mapNotNull { it.toHeroDetails() }

        // Filter strictly for items with valid backdrop AND non-empty plot (> 20 chars)
        val enriched = candidates.filter { item ->
            val hasBackdrop = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
            val hasPlot = !item.overview.isNullOrBlank() && item.overview.length > 20
            hasBackdrop && hasPlot
        }.distinctBy { it.cleanTitle }

        if (enriched.isNotEmpty()) {
            enriched.shuffled()
        } else {
            candidates.filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                .distinctBy { it.cleanTitle }
                .shuffled()
        }
    }

    var currentFeaturedIndex by remember { mutableIntStateOf(0) }

    // Auto-shuffle timer: switches featured item every 12 seconds
    LaunchedEffect(eligibleBannerItems) {
        if (eligibleBannerItems.isNotEmpty()) {
            while (isActive) {
                delay(12000) // 12 seconds
                currentFeaturedIndex = (currentFeaturedIndex + 1) % eligibleBannerItems.size
            }
        }
    }

    val currentFeaturedItem = remember(eligibleBannerItems, currentFeaturedIndex) {
        eligibleBannerItems.getOrNull(currentFeaturedIndex)
    }

    val brandConfig = LocalBrandConfig.current
    val activeProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current
    val isKidsMode = activeProfile.isKids
    val homeBrandCards = remember(brandConfig, isKidsMode) {
        val raw = brandConfig.resolvedHomeBrandCards()
        if (isKidsMode) {
            com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(raw, brandConfig.kidsProfile)
        } else {
            raw
        }
    }

    val enabledShelves = remember(uiState.homeShelves) {
        uiState.homeShelves.filter { it.enabled }.map { it.id }
    }
    val orderedHomeRows = remember(brandConfig.ui.homeRowOrder, enabledShelves, uiState.hasCustomHomeShelves, isKidsMode) {
        val base = resolveOrderedHomeRows(
            remoteRowOrder = brandConfig.ui.homeRowOrder,
            enabledLocalShelves = enabledShelves,
            hasCustomLocalOrder = uiState.hasCustomHomeShelves
        )
        if (isKidsMode) base.filterNot { it == "top_matches" } else base
    }
    val isHeroEnabled = remember(enabledShelves) { HomeShelfId.HERO_STAGE in enabledShelves }

    // Fetch TMDB Title Logo for active Hero slide (memory + disk cached in TmdbLogoRepository)
    LaunchedEffect(currentFeaturedItem?.type, currentFeaturedItem?.id) {
        val hero = currentFeaturedItem ?: return@LaunchedEffect
        val key = "${hero.type}:${hero.id}"
        val knownTmdbId = when (val orig = hero.originalItem) {
            is Movie -> orig.tmdbId.toInt().takeIf { it > 0 }
            is Series -> orig.tmdbId.toInt().takeIf { it > 0 }
            is TrendingItem<*> -> orig.tmdbId.takeIf { it > 0 }
            else -> null
        }
        viewModel.resolveHeroLogo(
            heroKey = key,
            streamId = hero.id,
            rawTitle = hero.rawTitle,
            isSeries = hero.type == "series",
            knownTmdbId = knownTmdbId
        )
    }

    val isIntroActive = LocalOpeningIntroActive.current
    val isProfilePickerActive = com.eliteprime.app.ui.theme.LocalProfilePickerActive.current
    val hasCustomHeroBanner = brandConfig.heroBanner.isActive()
    val hasHeroContent = hasCustomHeroBanner || currentFeaturedItem != null

    // Reset initial focus flag whenever the profile picker opens or the active profile changes
    // so entering a profile always lands focus directly on main Home content instead of the sidebar.
    LaunchedEffect(activeProfile.id, isProfilePickerActive) {
        if (isProfilePickerActive) {
            didRequestInitialFocus = false
        }
    }

    // Focus restoration:
    // - Wait until OpeningIntroOverlay and ProfileSelectionScreen finish so focus is never blocked
    //   and never falls back to expanding the collapsible left sidebar rail.
    // - If returning from BrandCatalogScreen, restore focus directly onto the clicked Brand card.
    // - Otherwise, on initial launch or profile entry focus the Hero Play button / custom banner.
    LaunchedEffect(hasHeroContent, isHeroEnabled, isIntroActive, isProfilePickerActive, activeProfile.id, isKidsMode) {
        if (isIntroActive || isProfilePickerActive) return@LaunchedEffect
        if (!didRequestInitialFocus) {
            val pendingBrandKey = viewModel.lastClickedBrandKey
            if (isKidsMode) {
                repeat(4) {
                    delay(60)
                    if (runCatching { heroPrimaryFocusRequester.requestFocus() }.isSuccess) {
                        didRequestInitialFocus = true
                        return@LaunchedEffect
                    }
                }
                didRequestInitialFocus = true
            } else if (pendingBrandKey != null) {
                viewModel.lastClickedBrandKey = null
                didRequestInitialFocus = true
                val brandIdx = BrandCatalogRegistry.HOME_SHELF_BRANDS
                    .indexOfFirst { it.key == pendingBrandKey }
                    .coerceAtLeast(0)
                brandRowListState.scrollToItem(brandIdx)
                val brandShelfIndex = orderedHomeRows.indexOf("brand_cards").coerceAtLeast(0) + 1
                repeat(10) { attempt ->
                    delay(40)
                    val requester = brandFocusRequesters[pendingBrandKey]
                    if (requester != null) {
                        val focused = try {
                            requester.requestFocus()
                            true
                        } catch (_: Exception) {
                            false
                        }
                        if (focused) return@LaunchedEffect
                    } else if (attempt == 2) {
                        scrollState.scrollToItem(brandShelfIndex)
                    }
                }
            } else if (isHeroEnabled && hasHeroContent) {
                repeat(4) {
                    delay(60)
                    if (runCatching { heroPrimaryFocusRequester.requestFocus() }.isSuccess) {
                        didRequestInitialFocus = true
                        return@LaunchedEffect
                    }
                }
                didRequestInitialFocus = true
            } else if (!isHeroEnabled) {
                delay(60)
                runCatching {
                    val firstBrand = brandFocusRequesters.values.firstOrNull()
                    if (firstBrand != null) firstBrand.requestFocus() else topBarFocusRequester.requestFocus()
                }
                didRequestInitialFocus = true
            }
        }
    }

    val isHeroAttached by remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 }
    }
    val openProfilePicker = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current

    val homeContent: @Composable (Modifier) -> Unit = { listModifier ->
        if (isKidsMode) {
            com.eliteprime.app.ui.components.KidsEasyHomeContent(
                profile = activeProfile,
                uiState = uiState,
                approvedBrandCards = homeBrandCards,
                isTv = true,
                isCompactPortrait = false,
                scrollState = scrollState,
                onSwitchProfile = openProfilePicker,
                onNavigateToLive = onNavigateToLive,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToFavorites = onNavigateToFavorites,
                onChannelClick = onChannelClick,
                onMovieClick = onMovieClick,
                onSeriesClick = onSeriesClick,
                onResumeHistory = onResumeHistoryItem,
                onToggleFavoriteMovie = { viewModel.toggleFavorite(it) },
                onToggleFavoriteSeries = { viewModel.toggleFavorite(it) },
                onDynamicBrandCardClick = onDynamicBrandCardClick,
                modifier = listModifier,
                initialFocusRequester = heroPrimaryFocusRequester,
                topBarFocusRequester = topBarFocusRequester,
                onResolveSpotlightLogo = { heroKey, streamId, rawTitle, isSeries, knownTmdbId ->
                    viewModel.resolveHeroLogo(
                        heroKey = heroKey,
                        streamId = streamId,
                        rawTitle = rawTitle,
                        isSeries = isSeries,
                        knownTmdbId = knownTmdbId
                    )
                }
            )
        } else LazyColumn(
            state = scrollState,
            modifier = listModifier.focusProperties { canFocus = false },
            contentPadding = PaddingValues(top = if (isVelvetRose) 6.dp else 12.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isKidsMode && brandConfig.featuredEvent.isActive()) {
                item(key = "tv_home_featured_event_strip") {
                    com.eliteprime.app.ui.components.MeemFeaturedEventStrip(
                        event = brandConfig.featuredEvent,
                        isTv = true,
                        upFocusRequester = if (isVelvetRose) topBarFocusRequester else null,
                        downFocusRequester = heroPrimaryFocusRequester,
                        onWatchClick = {
                            viewModel.resolveFeaturedEventChannel(
                                channelId = brandConfig.featuredEvent.resolvedChannelIdLong(),
                                channelName = brandConfig.featuredEvent.channelName
                            ) { resolvedChannel ->
                                if (resolvedChannel != null) {
                                    onChannelClick(resolvedChannel)
                                } else {
                                    onNavigateToLive()
                                }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp)
                    )
                }
            }

            orderedHomeRows.forEach { rowKey ->
                when (rowKey) {
                    "hero_stage" -> {
                        item(key = "tv_home_hero_stage") {
                            if (hasCustomHeroBanner) {
                                MeemCustomHeroBannerSection(
                                    heroBanner = brandConfig.heroBanner,
                                    isTv = true,
                                    heroHeight = 328.dp,
                                    focusRequester = heroPrimaryFocusRequester,
                                    upFocusRequester = if (isVelvetRose) topBarFocusRequester else null,
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp, vertical = 4.dp)
                                        .onFocusChanged { heroHasFocus = it.hasFocus }
                                )
                            } else currentFeaturedItem?.let { hero ->
                                val openHeroItem: () -> Unit = {
                                    when (val item = hero.originalItem) {
                                        is Movie -> onMovieClick(item)
                                        is Series -> onSeriesClick(item)
                                        is PlaybackHistory -> onResumeHistoryItem(item)
                                        is TrendingItem<*> -> {
                                            if (item.localMatch is Movie) onMovieClick(item.localMatch)
                                            else if (item.localMatch is Series) onSeriesClick(item.localMatch)
                                        }
                                    }
                                }
                                val heroKey = "${hero.type}:${hero.id}"
                                val initialFav = when (val item = hero.originalItem) {
                                    is Movie -> item.isFavorite
                                    is Series -> item.isFavorite
                                    is TrendingItem<*> -> (item.localMatch as? Movie)?.isFavorite
                                        ?: (item.localMatch as? Series)?.isFavorite
                                        ?: false
                                    else -> false
                                }
                                var localWatchlistOverride by remember(heroKey) { mutableStateOf<Boolean?>(null) }
                                val isInWatchlist = localWatchlistOverride
                                    ?: uiState.favoriteVod.any { fav ->
                                        when (fav) {
                                            is Movie -> hero.type == "movie" && fav.id == hero.id
                                            is Series -> hero.type == "series" && fav.id == hero.id
                                            else -> false
                                        }
                                    }
                                    || initialFav
                                val toggleHeroWatchlist: () -> Unit = {
                                    val nextState = !isInWatchlist
                                    when (val item = hero.originalItem) {
                                        is Movie -> {
                                            localWatchlistOverride = nextState
                                            viewModel.toggleFavorite(item)
                                        }
                                        is Series -> {
                                            localWatchlistOverride = nextState
                                            viewModel.toggleFavorite(item)
                                        }
                                        is TrendingItem<*> -> {
                                            when (val local = item.localMatch) {
                                                is Movie -> {
                                                    localWatchlistOverride = nextState
                                                    viewModel.toggleFavorite(local)
                                                }
                                                is Series -> {
                                                    localWatchlistOverride = nextState
                                                    viewModel.toggleFavorite(local)
                                                }
                                            }
                                        }
                                    }
                                }
                                MeemDynamicHeroSection(
                                    title = hero.cleanTitle,
                                    backdropUrl = hero.backdropUrl ?: hero.posterUrl,
                                    statusBadge = if (hero.type == "series") {
                                        stringResource(R.string.hero_badge_new_episode)
                                    } else {
                                        stringResource(R.string.hero_badge_featured)
                                    },
                                    subtitle = hero.overview,
                                    tmdbLogoUrl = uiState.heroLogoUrls[heroKey],
                                    isInWatchlist = isInWatchlist,
                                    onWatchNow = openHeroItem,
                                    onToggleWatchlist = toggleHeroWatchlist,
                                    onDetails = openHeroItem,
                                    isTv = true,
                                    heroHeight = 360.dp,
                                    totalSlides = eligibleBannerItems.size,
                                    activeSlideIndex = currentFeaturedIndex,
                                    rating = hero.voteAverage,
                                    year = hero.year,
                                    qualityTag = hero.qualityTag,
                                    genre = hero.genre,
                                    watchFocusRequester = heroPrimaryFocusRequester,
                                    upFocusRequester = if (isVelvetRose) topBarFocusRequester else null,
                                    modifier = Modifier
                                        .padding(horizontal = 24.dp)
                                        .onFocusChanged { heroHasFocus = it.hasFocus }
                                )
                            } ?: Spacer(modifier = Modifier.height(160.dp))
                        }
                    }

                    "brand_cards" -> {
                        if (homeBrandCards.isNotEmpty()) {
                            item(key = "tv_home_cf_brand_cards_row") {
                                DynamicBrandCardsRow(
                                    cards = homeBrandCards,
                                    onCardClick = onDynamicBrandCardClick,
                                    title = stringResource(R.string.home_explore_by_brand),
                                    isTv = true,
                                    horizontalPadding = 24.dp,
                                    cardWidth = 204.dp,
                                    listState = brandRowListState
                                )
                            }
                        } else if (!isKidsMode) {
                            item(key = "tv_home_explore_by_brand_row") {
                                ExploreByBrandShelf(
                                    onBrandClick = { brandKey ->
                                        viewModel.lastClickedBrandKey = brandKey
                                        onBrandClick(brandKey)
                                    },
                                    isTv = true,
                                    horizontalPadding = 24.dp,
                                    cardWidth = 204.dp,
                                    listState = brandRowListState,
                                    itemFocusRequesters = brandFocusRequesters
                                )
                            }
                        }
                    }

                    "trending_turkish" -> {
                        if (uiState.turkishItems.isNotEmpty()) {
                            item(key = "tv_home_turkish_row") {
                                CuratedMediaShelfRow(
                                    title = stringResource(R.string.home_trending_turkish),
                                    items = uiState.turkishItems,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    isTv = true,
                                    actionLabel = stringResource(R.string.action_see_more),
                                    onActionClick = { onNavigateToRegionalHub("turkish") }
                                )
                            }
                        }
                    }

                    "arabic_drama" -> {
                        if (uiState.arabicDramaItems.isNotEmpty()) {
                            item(key = "tv_home_arabic_drama_row") {
                                CuratedMediaShelfRow(
                                    title = stringResource(R.string.home_arabic_drama),
                                    items = uiState.arabicDramaItems,
                                    onMovieClick = onMovieClick,
                                    onSeriesClick = onSeriesClick,
                                    isTv = true,
                                    actionLabel = stringResource(R.string.action_see_more),
                                    onActionClick = { onNavigateToRegionalHub("khaliji_shahid") }
                                )
                            }
                        }
                    }

                    "top_matches" -> {
                        if (uiState.topTeamMatches.isNotEmpty()) {
                            item(key = "tv_home_top_matches_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_top_matches_title)
                                ) {
                                    LazyRow(
                                        modifier = Modifier.focusGroup(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            uiState.topTeamMatches,
                                            key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } },
                                            contentType = { "tv_radar_match" }
                                        ) { match ->
                                            TvCompactRadarMatchCard(
                                                match = match,
                                                showLeagueLabel = true,
                                                onClick = { viewModel.onMatchClicked(match) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "trending_now" -> {
                        if (uiState.appTrendingItems.isNotEmpty()) {
                            item(key = "tv_home_app_trending_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.trending_row_home_title)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        itemsIndexed(
                                            uiState.appTrendingItems,
                                            key = { idx, entry ->
                                                when (val media = entry.media) {
                                                    is Movie -> "tv_trend_m_${media.id}"
                                                    is Series -> "tv_trend_s_${media.id}"
                                                    else -> "tv_trend_$idx"
                                                }
                                            },
                                            contentType = { _, _ -> "tv_trending_card" }
                                        ) { _, entry ->
                                            val item = entry.media
                                            val rawTitle = when (item) {
                                                is Movie -> item.name
                                                is Series -> item.name
                                                else -> ""
                                            }
                                            val artwork = when (item) {
                                                is Movie -> item.streamIcon?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                                                is Series -> item.cover?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                                                else -> null
                                            }
                                            val rating = when (item) {
                                                is Movie -> item.rating
                                                is Series -> item.rating
                                                else -> 0.0
                                            }
                                            MeemTvEditorialLandscapeCard(
                                                rawTitle = rawTitle,
                                                artworkUrl = artwork,
                                                rating = rating,
                                                trendingViewsCount = entry.viewsCount,
                                                onClick = {
                                                    when (item) {
                                                        is Movie -> onMovieClick(item)
                                                        is Series -> onSeriesClick(item)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "continue_watching" -> {
                        if (uiState.continueWatching.isNotEmpty()) {
                            item(key = "tv_home_continue_watching_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_continue_watching)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        itemsIndexed(
                                            uiState.continueWatching,
                                            key = { idx, h -> "tv_cw_${h.type}_${h.streamId}_${h.seriesId ?: 0L}_$idx" },
                                            contentType = { _, _ -> "tv_cw_card" }
                                        ) { _, history ->
                                            ContinueWatchingCard(
                                                history = history,
                                                onClick = { onResumeHistoryItem(history) },
                                                onLongClick = { historyToRemove = history }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "because_you_watched" -> {
                        val personalizedItems = uiState.becauseYouWatched.ifEmpty { uiState.recentlyAdded }
                        if (personalizedItems.isNotEmpty()) {
                            item(key = "tv_home_because_you_watched_row") {
                                val rowTitle = if (uiState.becauseYouWatched.isNotEmpty()) {
                                    uiState.becauseYouWatchedAnchor?.takeIf { it.isNotBlank() }?.let {
                                        stringResource(R.string.home_because_you_watched, it)
                                    } ?: stringResource(R.string.home_picked_for_you)
                                } else {
                                    stringResource(R.string.home_recently_added)
                                }
                                TvContentRowSection(
                                    title = rowTitle
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        itemsIndexed(
                                            personalizedItems,
                                            key = { idx, item ->
                                                when (item) {
                                                    is Movie -> "tv_byw_m_${item.id}"
                                                    is Series -> "tv_byw_s_${item.id}"
                                                    else -> "tv_byw_$idx"
                                                }
                                            },
                                            contentType = { _, _ -> "tv_poster_card" }
                                        ) { _, item ->
                                            MoviePosterCard(
                                                item = item,
                                                onClick = {
                                                    when (item) {
                                                        is Movie -> onMovieClick(item)
                                                        is Series -> onSeriesClick(item)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "favorite_channels" -> {
                        if (uiState.favoriteChannels.isNotEmpty()) {
                            item(key = "tv_home_fav_channels_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_shelf_favorite_channels)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            uiState.favoriteChannels,
                                            key = { "tv_fav_ch_${it.id}" },
                                            contentType = { "tv_fav_channel" }
                                        ) { channel ->
                                            TvFavoriteChannelHomeCard(
                                                channel = channel,
                                                onClick = { onChannelClick(channel) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "favorite_vod" -> {
                        if (uiState.favoriteVod.isNotEmpty()) {
                            item(key = "tv_home_fav_vod_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_shelf_favorite_vod)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        itemsIndexed(
                                            uiState.favoriteVod,
                                            key = { idx, item ->
                                                when (item) {
                                                    is Movie -> "tv_fav_m_${item.id}"
                                                    is Series -> "tv_fav_s_${item.id}"
                                                    else -> "tv_fav_$idx"
                                                }
                                            }
                                        ) { _, item ->
                                            MoviePosterCard(
                                                item = item,
                                                onClick = {
                                                    when (item) {
                                                        is Movie -> onMovieClick(item)
                                                        is Series -> onSeriesClick(item)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "top_rated_movies" -> {
                        if (uiState.topRatedMovies.isNotEmpty()) {
                            item(key = "tv_home_top_rated_movies_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_shelf_top_rated_movies)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            uiState.topRatedMovies,
                                            key = { "tv_top_m_${it.id}" }
                                        ) { movie ->
                                            MoviePosterCard(
                                                item = movie,
                                                onClick = { onMovieClick(movie) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "top_rated_series" -> {
                        if (uiState.topRatedSeries.isNotEmpty()) {
                            item(key = "tv_home_top_rated_series_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_shelf_top_rated_series)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            uiState.topRatedSeries,
                                            key = { "tv_top_s_${it.id}" }
                                        ) { series ->
                                            MoviePosterCard(
                                                item = series,
                                                onClick = { onSeriesClick(series) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "movies" -> {
                        if (uiState.recentlyAddedMovies.isNotEmpty()) {
                            item(key = "tv_home_recent_movies_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_shelf_recent_movies)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            uiState.recentlyAddedMovies,
                                            key = { "tv_rec_m_${it.id}" }
                                        ) { movie ->
                                            MoviePosterCard(
                                                item = movie,
                                                onClick = { onMovieClick(movie) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "recently_added_series" -> {
                        if (uiState.recentlyAddedSeries.isNotEmpty()) {
                            item(key = "tv_home_recent_series_row") {
                                TvContentRowSection(
                                    title = stringResource(R.string.home_shelf_recent_series)
                                ) {
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                                    ) {
                                        items(
                                            uiState.recentlyAddedSeries,
                                            key = { "tv_rec_s_${it.id}" }
                                        ) { series ->
                                            MoviePosterCard(
                                                item = series,
                                                onClick = { onSeriesClick(series) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (isVelvetRose && !isKidsMode) {
        Column(modifier = Modifier.fillMaxSize()) {
            MeemSmartNavbar(
                activePill = SmartNavPill.HOME,
                onSelectPill = { pill ->
                    when (pill) {
                        SmartNavPill.HOME -> {}
                        SmartNavPill.TURKISH -> onNavigateToRegionalHub("turkish")
                        SmartNavPill.KHALIJI_SHAHID -> onNavigateToRegionalHub("khaliji_shahid")
                        SmartNavPill.SERIES -> onNavigateToSeries()
                        SmartNavPill.MOVIES -> onNavigateToMovies()
                        SmartNavPill.LIVE_TV -> onNavigateToLive()
                    }
                },
                onOpenSearch = onNavigateToSearch,
                onOpenMyArea = onNavigateToFavorites,
                onOpenSettings = onNavigateToSettings,
                isTv = true,
                firstFocusRequester = topBarFocusRequester,
                downFocusRequester = if (isHeroEnabled && hasHeroContent && isHeroAttached) {
                    heroPrimaryFocusRequester
                } else {
                    null
                },
                onMoveDown = {
                    if (isHeroEnabled && hasHeroContent) {
                        if (scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0) {
                            runCatching { heroPrimaryFocusRequester.requestFocus() }
                        } else {
                            homeScope.launch {
                                scrollState.scrollToItem(0, 0)
                                withFrameNanos { }
                                runCatching { heroPrimaryFocusRequester.requestFocus() }
                            }
                        }
                    } else {
                        val firstBrandRequester = BrandCatalogRegistry.HOME_SHELF_BRANDS
                            .firstNotNullOfOrNull { brandFocusRequesters[it.key] }
                        if (firstBrandRequester != null) {
                            runCatching { firstBrandRequester.requestFocus() }
                        }
                    }
                },
                onFocusChanged = { navbarHasFocus = it }
            )
            homeContent(Modifier.weight(1f).fillMaxWidth())
        }
    } else {
        val isHeroScrolled by remember {
            derivedStateOf {
                scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 36
            }
        }
        // COLLAPSIBLE FLOATING LEFT RAIL + ASYMMETRIC EDITORIAL STAGE
        MeemTvRailScaffold(
            activeTab = TvNavTab.HOME,
            topBarFocusRequester = topBarFocusRequester,
            isContentScrolled = isHeroScrolled,
            onKidsTopBarMoveDown = if (isKidsMode) {
                {
                    homeScope.launch {
                        scrollState.scrollToItem(0, 0)
                        withFrameNanos { }
                        if (runCatching { heroPrimaryFocusRequester.requestFocus() }.isFailure) {
                            withFrameNanos { }
                            runCatching { heroPrimaryFocusRequester.requestFocus() }
                        }
                    }
                }
            } else {
                null
            },
            onTabSelected = { tab ->
                when (tab) {
                    TvNavTab.HOME -> {}
                    TvNavTab.LIVE -> onNavigateToLive()
                    TvNavTab.RADAR -> onNavigateToRadar()
                    TvNavTab.CATCH_UP -> onNavigateToCatchUp()
                    TvNavTab.MOVIES -> onNavigateToMovies()
                    TvNavTab.SERIES -> onNavigateToSeries()
                    TvNavTab.FAVORITES -> onNavigateToFavorites()
                    TvNavTab.SEARCH -> onNavigateToSearch()
                }
            },
            onNavigateToSettings = onNavigateToSettings
        ) {
            homeContent(Modifier.fillMaxSize())
        }
    }
}

// ============================================================================
// COMPACT METADATA BADGES & STREAMLINED CTA BUTTONS
// ============================================================================

@Composable
private fun HeroMetadataBadges(hero: TvHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Rating Badge (Star + Value)
        hero.voteAverage?.let { rating ->
            RatingBadge(rating = String.format("%.1f", rating))
        }

        // Quality Badge ("4K" / "FHD")
        CompactTagBadge(text = hero.qualityTag)

        // Age Rating Badge ("+16")
        CompactTagBadge(text = hero.ratingTag)

        // Year
        hero.year?.let { yr ->
            Text(
                text = yr,
                color = MeemHomeTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Genre
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = MeemHomeTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CompactTagBadge(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.height(20.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RatingBadge(rating: String) {
    Surface(
        color = MeemHomeTheme.PrimaryTeal.copy(alpha = 0.2f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, MeemHomeTheme.PrimaryTeal),
        modifier = Modifier.height(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = "Rating",
                tint = MeemHomeTheme.PrimaryTeal,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                color = MeemHomeTheme.PrimaryTeal,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TvCompactButton(
    text: String,
    icon: ImageVector,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(36.dp), // Sleek fixed 36.dp height
        shape = ClickableSurfaceDefaults.shape(brandStyle.buttonShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isPrimary) {
                if (isFocused) MeemHomeTheme.FocusBrightTeal else MeemHomeTheme.PrimaryTeal
            } else {
                if (isFocused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f)
            },
            focusedContainerColor = if (isPrimary) MeemHomeTheme.FocusBrightTeal else Color.White.copy(alpha = 0.35f)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(brandStyle.focusedBorderWidthDp, if (isPrimary) Color.White else MeemHomeTheme.PrimaryTeal)),
            border = Border(BorderStroke(brandStyle.borderWidthDp, if (isPrimary) Color.Transparent else Color.White.copy(alpha = 0.2f)))
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = if (isPrimary) Color.Black else MeemHomeTheme.TextWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = if (isPrimary) Color.Black else MeemHomeTheme.TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}



// ============================================================================
// CONTENT ROW CONTAINERS & POSTER CARDS WITH BORDER FOCUS GLOW
// ============================================================================

@Composable
private fun TvContentRowSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .padding(vertical = 6.dp)
            .suppressParentVerticalScroll()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 24.dp, bottom = 10.dp)
        ) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
        }
        content()
    }
}

@Composable
private fun MoviePosterCard(
    item: Any,
    onClick: () -> Unit,
    trendingViewsCount: Long? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = when (item) {
        is Movie -> item.streamIcon ?: item.backdropUrl
        is Series -> item.cover ?: item.backdropUrl
        is TrendingItem<*> -> item.posterUrl
        else -> null
    }

    val rawTitle = when (item) {
        is Movie -> item.name
        is Series -> item.name
        is TrendingItem<*> -> item.title
        else -> ""
    }

    val ratingValue = when (item) {
        is Movie -> item.rating.takeIf { it > 0.0 }
        is Series -> item.rating.takeIf { it > 0.0 }
        is TrendingItem<*> -> item.voteAverage.takeIf { it > 0.0 }
        else -> null
    }

    val yearValue = when (item) {
        is Movie -> item.releaseDate?.take(4)?.takeIf { it.length == 4 }
        is Series -> item.releaseDate?.take(4)?.takeIf { it.length == 4 }
        is TrendingItem<*> -> item.releaseDate?.take(4)?.takeIf { it.length == 4 }
        else -> null
    }

    val cleanTitle = remember(rawTitle) { resolveCardDisplayTitle(rawTitle) }
    val qualityTag = remember(rawTitle) { extractQualityTag(rawTitle) }
    val languageTag = remember(rawTitle) { extractLanguageTag(rawTitle) }
    val validPosterUrl = remember(posterUrl) { posterUrl?.takeIf { it.isNotBlank() } }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(150),
        label = "posterScale"
    )

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Column(
        modifier = Modifier
            .width(140.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    val base = Modifier.border(brandStyle.focusedBorderWidthDp, AppColors.Brand, brandStyle.posterShape)
                    if (DeviceRenderProfile.isReducedTier()) {
                        base
                    } else {
                        Modifier
                            .shadow(14.dp, brandStyle.posterShape, ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                            .then(base)
                    }
                } else {
                    Modifier.border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.posterShape)
                }
            )
            .clip(brandStyle.posterShape)
            .background(AppColors.CanvasElevated)
    ) {
        // Pure unobstructed 2:3 poster artwork — zero-subcomposition downsampled AsyncImage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(AppColors.Surface)
        ) {
            MeemFastImage(
                url = validPosterUrl,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthPx = 300,
                targetHeightPx = 450,
                logoScale = 0.56f
            )
        }

        // Generous fixed-height footer so title + rating/year/tags NEVER clip below card edges
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cleanTitle,
                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (ratingValue != null) {
                    InlineMetaPill(
                        text = "★ ${String.format(java.util.Locale.US, "%.1f", ratingValue)}",
                        inverted = isFocused
                    )
                }
                if (yearValue != null) {
                    InlineMetaPill(text = yearValue, inverted = isFocused)
                } else if (qualityTag != null) {
                    InlineMetaPill(text = qualityTag, inverted = isFocused)
                }
                if (languageTag != null) {
                    InlineMetaPill(text = languageTag, inverted = isFocused, accent = true)
                }
                if (trendingViewsCount != null && trendingViewsCount > 0L) {
                    InlineMetaPill(text = "🔥 $trendingViewsCount", inverted = isFocused, accent = true)
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var longPressJob: Job? by remember { mutableStateOf(null) }
    var isCenterDown by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val validCwArtwork = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val progress = remember(history.lastPositionMs, history.durationMs) {
        if (history.durationMs > 0L) {
            (history.lastPositionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0.02f, 1f)
        } else 0f
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(150),
        label = "cwScale"
    )

    Column(
        modifier = Modifier
            .width(220.dp)
            .onFocusChanged {
                isFocused = it.isFocused
                if (!it.isFocused) {
                    longPressJob?.cancel()
                    longPressJob = null
                    isCenterDown = false
                    longPressTriggered = false
                }
            }
            .onPreviewKeyEvent { keyEvent ->
                val isOkKey = keyEvent.key == Key.DirectionCenter ||
                    keyEvent.key == Key.Enter ||
                    keyEvent.key == Key.NumPadEnter
                if (isOkKey) {
                    when (keyEvent.type) {
                        KeyEventType.KeyDown -> {
                            if (!isCenterDown) {
                                isCenterDown = true
                                longPressTriggered = false
                                longPressJob?.cancel()
                                longPressJob = scope.launch {
                                    delay(550)
                                    longPressTriggered = true
                                    onLongClick()
                                }
                            } else if (!longPressTriggered && keyEvent.nativeKeyEvent.isLongPress) {
                                longPressTriggered = true
                                longPressJob?.cancel()
                                longPressJob = null
                                onLongClick()
                            }
                            true
                        }
                        KeyEventType.KeyUp -> {
                            longPressJob?.cancel()
                            longPressJob = null
                            val shouldClick = isCenterDown && !longPressTriggered
                            isCenterDown = false
                            longPressTriggered = false
                            if (shouldClick) {
                                onClick()
                            }
                            true
                        }
                        else -> false
                    }
                } else if (keyEvent.key == Key.Menu && keyEvent.type == KeyEventType.KeyDown) {
                    onLongClick()
                    true
                } else {
                    false
                }
            }
            .clickable { onClick() }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = MeemHomeTheme.PrimaryTeal,
                            spotColor = MeemHomeTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = MeemHomeTheme.PrimaryTeal,
                            shape = RoundedCornerShape(12.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF131822))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(AppColors.Surface)
        ) {
            MeemFastImage(
                url = validCwArtwork,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                targetWidthPx = 440,
                targetHeightPx = 248,
                logoScale = 0.48f
            )

            // Progress bar cleanly docked at the bottom edge of thumbnail
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.5.dp),
                color = AppColors.Brand,
                trackColor = AppColors.Canvas.copy(alpha = 0.72f)
            )
        }

        val qualityTag = remember(history.name) { extractQualityTag(history.name) }
        val languageTag = remember(history.name) { extractLanguageTag(history.name) }
        val episodeTag = remember(history.type, history.seasonNumber, history.episodeNumber) {
            if ((history.type == "series" || history.type == "series_episode") &&
                history.seasonNumber != null && history.episodeNumber != null
            ) {
                "S${history.seasonNumber} E${history.episodeNumber}"
            } else null
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cleanTitle,
                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (episodeTag != null) {
                    InlineMetaPill(text = episodeTag, inverted = isFocused, accent = true)
                }
                if (qualityTag != null) {
                    InlineMetaPill(text = qualityTag, inverted = isFocused)
                }
                if (languageTag != null) {
                    InlineMetaPill(text = languageTag, inverted = isFocused, accent = true)
                }
            }
        }
    }
}

@Composable
private fun TvFavoriteChannelHomeCard(
    channel: LiveStream,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val cleanName = remember(channel.name) { resolveCardDisplayTitle(channel.name) }
    val qualityTag = remember(channel.name) { extractQualityTag(channel.name) }
    val iconUrl = remember(channel.streamIcon) { channel.streamIcon?.takeIf { it.isNotBlank() } }

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    Column(
        modifier = Modifier
            .width(184.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .then(
                if (isFocused) {
                    val base = Modifier.border(brandStyle.focusedBorderWidthDp, AppColors.Brand, brandStyle.cardShape)
                    if (DeviceRenderProfile.isReducedTier()) {
                        base
                    } else {
                        Modifier
                            .shadow(14.dp, brandStyle.cardShape, ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                            .then(base)
                    }
                } else {
                    Modifier.border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.cardShape)
                }
            )
            .clip(brandStyle.cardShape)
            .background(AppColors.CanvasElevated)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .background(AppColors.Surface),
            contentAlignment = Alignment.Center
        ) {
            MeemFastImage(
                url = iconUrl,
                contentDescription = cleanName,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                contentScale = ContentScale.Fit,
                targetWidthPx = 180,
                targetHeightPx = 180,
                logoScale = 0.45f
            )

            // Compact LIVE indicator pill
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                color = Color(0xFFD32F2F),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = cleanName,
                color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
            )
            if (qualityTag != null) {
                InlineMetaPill(text = qualityTag, inverted = isFocused)
            }
        }
    }
}

// ============================================================================
// SHIMMER PLACEHOLDER FOR IMAGE LOADING
// ============================================================================

private val StaticPlaceholderBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF141820),
        Color(0xFF1E2532),
        Color(0xFF141820)
    )
)

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(StaticPlaceholderBrush)
    )
}
