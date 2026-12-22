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
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.ui.components.ExploreByBrandShelf
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.MeemEditorialHeroStage
import com.eliteprime.app.ui.components.MeemTvEditorialLandscapeCard
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.theme.AppColors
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
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark (#0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Button Teal (#00D2C4)
    val FocusBrightTeal = Color(0xFF00F0E0)     // Focused Button Bright Teal (#00F0E0)
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast title white
    val TextMuted = Color(0xFFA0A5B5)           // Muted metadata gray (#A0A5B5)
    val TextSynopsis = Color(0xFFC0C4CC)        // Synopsis readable light gray (#C0C4CC)
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Glass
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
    onCategoryClick: (categoryId: String, categoryName: String, type: String) -> Unit = { _, _, _ -> },
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    onPlayMatchChannel: (MatchedRadarChannel) -> Unit = {},
    onSearchTeam: (String) -> Unit = {},
    onBrandClick: (String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var showExitDialog by remember { mutableStateOf(false) }
    var historyToRemove by remember { mutableStateOf<PlaybackHistory?>(null) }

    BackHandler {
        showExitDialog = true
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

    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()
    val brandRowListState = rememberLazyListState()
    val brandFocusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val topBarFocusRequester = remember { FocusRequester() }
    val heroPrimaryFocusRequester = remember { FocusRequester() }
    var didRequestInitialFocus by remember { mutableStateOf(false) }
    var heroHasFocus by remember { mutableStateOf(false) }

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

    // Focus restoration:
    // - If returning from BrandCatalogScreen, restore focus directly onto the clicked Brand card.
    // - Otherwise, on initial launch focus the Hero Play button so the left rail stays collapsed.
    LaunchedEffect(currentFeaturedItem != null) {
        if (!didRequestInitialFocus) {
            val pendingBrandKey = viewModel.lastClickedBrandKey
            if (pendingBrandKey != null) {
                viewModel.lastClickedBrandKey = null
                didRequestInitialFocus = true
                val brandIdx = BrandCatalogRegistry.HOME_SHELF_BRANDS
                    .indexOfFirst { it.key == pendingBrandKey }
                    .coerceAtLeast(0)
                brandRowListState.scrollToItem(brandIdx)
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
                        scrollState.scrollToItem(1)
                    }
                }
            } else if (currentFeaturedItem != null) {
                delay(80)
                runCatching { heroPrimaryFocusRequester.requestFocus() }
                didRequestInitialFocus = true
            }
        }
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    // COLLAPSIBLE FLOATING LEFT RAIL + ASYMMETRIC EDITORIAL STAGE
    MeemTvRailScaffold(
        activeTab = TvNavTab.HOME,
        topBarFocusRequester = topBarFocusRequester,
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
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ITEM 1: ASYMMETRIC SPLIT EDITORIAL HERO STAGE
            item {
                currentFeaturedItem?.let { hero ->
                    MeemEditorialHeroStage(
                        title = hero.cleanTitle,
                        overview = hero.overview,
                        posterUrl = hero.posterUrl,
                        backdropUrl = hero.backdropUrl,
                        rating = hero.voteAverage,
                        qualityTag = hero.qualityTag,
                        year = hero.year,
                        genre = hero.genre,
                        eyebrow = if (hero.type == "series") stringResource(R.string.nav_series) else stringResource(R.string.nav_movies),
                        currentIndex = currentFeaturedIndex,
                        totalCount = eligibleBannerItems.size,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .onFocusChanged { heroHasFocus = it.hasFocus }
                    ) {
                        NeonPrimaryTvButton(
                            text = stringResource(R.string.action_play_now),
                            icon = Icons.Default.PlayArrow,
                            focusRequester = heroPrimaryFocusRequester,
                            onClick = {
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
                        )

                        NeonSecondaryTvButton(
                            text = stringResource(R.string.action_more_details),
                            icon = Icons.Default.Info,
                            onClick = {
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
                        )
                    }
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            // EXPLORE BY BRAND SHELF (16:9 Artwork Cards)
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

            if (uiState.topTeamMatches.isNotEmpty()) {
                item(key = "tv_home_top_matches_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.home_top_matches_title)
                    ) {
                        LazyRow(
                            modifier = Modifier.focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp)
                        ) {
                            items(
                                uiState.topTeamMatches,
                                key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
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

            // VARIED SHELF RHYTHM: 16:9 Editorial Landscape Cards for Trending Now
            if (uiState.appTrendingItems.isNotEmpty()) {
                item(key = "tv_home_app_trending_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.trending_row_home_title)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp)
                        ) {
                            itemsIndexed(
                                uiState.appTrendingItems,
                                key = { idx, entry ->
                                    when (val media = entry.media) {
                                        is Movie -> "tv_trend_m_${media.id}"
                                        is Series -> "tv_trend_s_${media.id}"
                                        else -> "tv_trend_$idx"
                                    }
                                }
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

            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = stringResource(R.string.home_recently_added)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp)
                        ) {
                            itemsIndexed(uiState.recentlyAdded) { _, item ->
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

            if (uiState.continueWatching.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = stringResource(R.string.home_continue_watching)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp)
                        ) {
                            itemsIndexed(uiState.continueWatching) { _, history ->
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
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(36.dp), // Sleek fixed 36.dp height
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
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
            focusedBorder = Border(BorderStroke(1.5.dp, if (isPrimary) Color.White else MeemHomeTheme.PrimaryTeal)),
            border = Border(BorderStroke(1.dp, if (isPrimary) Color.Transparent else Color.White.copy(alpha = 0.2f)))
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
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = tween(200),
        label = "posterScale"
    )

    Column(
        modifier = Modifier
            .width(140.dp)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                        .border(2.dp, AppColors.Brand, RoundedCornerShape(16.dp))
                } else {
                    Modifier.border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
                }
            )
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.CanvasElevated)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        // Pure unobstructed 2:3 poster artwork — Ghost TV app logo fallback if missing/failed
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(AppColors.Surface)
        ) {
            if (validPosterUrl != null) {
                SubcomposeAsyncImage(
                    model = validPosterUrl,
                    contentDescription = cleanTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                )
            } else {
                MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
            }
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
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(220),
        label = "cwScale"
    )

    Column(
        modifier = Modifier
            .width(220.dp)
            .scale(scale)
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
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(AppColors.Surface)
        ) {
            if (validCwArtwork != null) {
                SubcomposeAsyncImage(
                    model = validCwArtwork,
                    contentDescription = cleanTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.48f) }
                )
            } else {
                MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.48f)
            }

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
