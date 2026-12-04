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
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.HomeCategoryRow
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.tv.core.ArenaTopBar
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
private object ArenaTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark (#0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Button Teal (#00D2C4)
    val FocusBrightTeal = Color(0xFF00F0E0)     // Focused Button Bright Teal (#00F0E0)
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast title white
    val TextMuted = Color(0xFFA0A5B5)           // Muted metadata gray (#A0A5B5)
    val TextSynopsis = Color(0xFFC0C4CC)        // Synopsis readable light gray (#C0C4CC)
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Glass
}

private val REGEX_PREFIX_CODE = Regex("^[A-Z0-9]{2,5}(-[A-Z0-9]{2,5})*\\s*-\\s*", RegexOption.IGNORE_CASE)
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
                type = if (localMatch is Series) "series" else "movie",
                originalItem = localMatch ?: this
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
    val topBarFocusRequester = remember { FocusRequester() }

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

    LaunchedEffect(Unit) {
        delay(50)
        runCatching { topBarFocusRequester.requestFocus() }
    }

    // --- TMDB-ONLY BANNER POOL LOGIC (Zero Empty Metadata Safeguard) ---
    val eligibleBannerItems = remember(uiState.categoryRows, uiState.recentlyAdded, uiState.trendingMovies) {
        val poolFromCategories = uiState.categoryRows.take(3).flatMap { it.items }
        val candidates = (poolFromCategories + uiState.recentlyAdded + uiState.trendingMovies)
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

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    // LAYOUT STRUCTURE (LTR ORIENTED, COMPACT METRICS)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaTheme.Background)
    ) {
        // --- 1. BACKDROP IMAGE LAYER (Covers upper 48% of viewport) ---
        currentFeaturedItem?.let { hero ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .fillMaxHeight(0.48f) // Compact Height (48%)
                    .align(Alignment.TopEnd) // RIGHT SIDE POSITIONING
            ) {
                Crossfade(
                    targetState = hero.backdropUrl ?: hero.posterUrl,
                    animationSpec = tween(1000),
                    label = "heroSpotlightFade"
                ) { imageUrl ->
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        contentDescription = hero.cleanTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { ShimmerBox(Modifier.fillMaxSize()) }
                    )
                }

                // Gradient Left: Fades smoothly from right-image into the left-text dark background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ArenaTheme.Background, // Solid dark under left text area
                                    Color(0x990B0E14),
                                    Color.Transparent
                                ),
                                startX = 0f
                            )
                        )
                )

                // Gradient Bottom: Fades smoothly into the content rows below
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x990B0E14),
                                    ArenaTheme.Background
                                ),
                                startY = 80f
                            )
                        )
                )

                // Gradient Top: Subtle darkening for TopBar legibility
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xCC0B0E14),
                                    Color.Transparent
                                ),
                                endY = 80f
                            )
                        )
                )
            }
        }

        // --- 2. SCROLLABLE MAIN CONTENT LAYER (TvLazyColumn) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp) // Tight vertical row arrangement
        ) {
            // ITEM 1: NEON TOP BAR (Fixed safe padding from top edge)
            item {
                ArenaTopBar(
                    activeTab = TvNavTab.HOME,
                    isScrolled = !isTopScrolled.value,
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
                    onNavigateToSettings = onNavigateToSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp, vertical = 10.dp)
                )
            }

            // ITEM 2: HERO METADATA (COMPACT FONT & SPACING BELOW TOPBAR)
            item {
                currentFeaturedItem?.let { hero ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.52f) // Takes left half of viewport
                            .padding(start = 44.dp, top = 8.dp, bottom = 8.dp), // Minimal top margin
                        horizontalAlignment = Alignment.Start // Strict LEFT alignment
                    ) {
                        // Title (headlineMedium: ~24.sp - 26.sp, Bold)
                        Text(
                            text = hero.cleanTitle,
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.85f),
                                    offset = Offset(2f, 2f),
                                    blurRadius = 6f
                                )
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Compact Badges row (Rating, 4K, +16, Year, Genre)
                        HeroMetadataBadges(hero = hero)

                        Spacer(modifier = Modifier.height(6.dp))

                        // Synopsis/Plot (max 2 lines, 12.sp, 16.sp line height)
                        if (!hero.overview.isNullOrBlank()) {
                            Text(
                                text = hero.overview,
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFC0C4CC)),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Streamlined Action Buttons Row (Neon Glassmorphism Style)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            NeonPrimaryTvButton(
                                text = stringResource(R.string.action_play_now),
                                icon = Icons.Default.PlayArrow,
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
                    }
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            if (uiState.topTeamMatches.isNotEmpty()) {
                item(key = "tv_home_top_matches_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.home_top_matches_title)
                    ) {
                        LazyRow(
                            modifier = Modifier.focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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

            if (uiState.appTrendingItems.isNotEmpty()) {
                item(key = "tv_home_app_trending_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.trending_row_home_title)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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
                                MoviePosterCard(
                                    item = item,
                                    onClick = {
                                        when (item) {
                                            is Movie -> onMovieClick(item)
                                            is Series -> onSeriesClick(item)
                                        }
                                    },
                                    trendingViewsCount = entry.viewsCount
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
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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

            // ITEM 5+: DYNAMIC XTREAM CATEGORIES
            // Render each category only if it has streams (capped at 30 with See More button).
            itemsIndexed(uiState.categoryRows, key = { _, cat -> "${cat.type}_${cat.categoryId}" }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
                        ) {
                            val itemsToShow = categoryRow.items.take(30)
                            itemsIndexed(itemsToShow) { _, item ->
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
                            item {
                                TvHomeSeeMorePosterCard(
                                    title = stringResource(R.string.action_see_more),
                                    subtitle = categoryRow.categoryName,
                                    onClick = {
                                        onCategoryClick(categoryRow.categoryId, categoryRow.categoryName, categoryRow.type)
                                    }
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
                color = ArenaTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Genre
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = ArenaTheme.TextMuted,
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
        color = ArenaTheme.PrimaryTeal.copy(alpha = 0.2f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, ArenaTheme.PrimaryTeal),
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
                tint = ArenaTheme.PrimaryTeal,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                color = ArenaTheme.PrimaryTeal,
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
                if (isFocused) ArenaTheme.FocusBrightTeal else ArenaTheme.PrimaryTeal
            } else {
                if (isFocused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f)
            },
            focusedContainerColor = if (isPrimary) ArenaTheme.FocusBrightTeal else Color.White.copy(alpha = 0.35f)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, if (isPrimary) Color.White else ArenaTheme.PrimaryTeal)),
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
                tint = if (isPrimary) Color.Black else ArenaTheme.TextWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = if (isPrimary) Color.Black else ArenaTheme.TextWhite,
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
            .padding(vertical = 8.dp)
            .suppressParentVerticalScroll()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 44.dp, bottom = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(ArenaTheme.PrimaryTeal, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = ArenaTheme.TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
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

    val cleanTitle = remember(rawTitle) { cleanStreamName(rawTitle) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(220),
        label = "posterScale"
    )

    Column(
        modifier = Modifier
            .width(138.dp)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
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
            }
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            SubcomposeAsyncImage(
                model = posterUrl,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { ShimmerBox(Modifier.fillMaxSize()) },
                error = { ShimmerBox(Modifier.fillMaxSize()) }
            )

            // 4K Ultra HD Badge / Quality Tag on top-start
            val qualityTag = remember(rawTitle) { extractQualityTag(rawTitle) }
            QualityBadge(
                qualityTag = qualityTag,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 5.dp, top = 5.dp)
            )

            // Trending Fire Counter Badge (Bottom-Start)
            if (trendingViewsCount != null && trendingViewsCount > 0L) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = Color(0xDD1A1108),
                    border = BorderStroke(1.dp, Color(0x88FF6D00)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "🔥 $trendingViewsCount",
                        color = Color(0xFFFFCA28),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        val languageTag = remember(rawTitle) { extractLanguageTag(rawTitle) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(if (isFocused) ArenaTheme.PrimaryTeal else Color(0xFF151B26)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (languageTag != null) 34.dp else 6.dp,
                        end = 6.dp,
                        top = 3.dp,
                        bottom = 3.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cleanTitle,
                    color = if (isFocused) Color(0xFF080B10) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    lineHeight = 14.5.sp,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                )
            }

            // Static Language Tag anchored to bottom-start corner with inverted curvature
            if (languageTag != null) {
                Surface(
                    color = Color(0xFFFF6D00),
                    shape = RoundedCornerShape(bottomStart = 12.dp, topEnd = 9.dp),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = languageTag,
                        color = Color.Black,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvHomeSeeMorePosterCard(
    title: String? = null,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val displayTitle = title ?: stringResource(R.string.action_see_more)
    val displaySubtitle = subtitle ?: stringResource(R.string.action_browse_all)
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(220),
        label = "homeSeeMorePosterScale"
    )

    Column(
        modifier = Modifier
            .width(138.dp)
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
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
                            shape = RoundedCornerShape(12.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = ArenaTheme.PrimaryTeal.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isFocused) Brush.verticalGradient(
                    listOf(ArenaTheme.PrimaryTeal.copy(alpha = 0.25f), Color(0xFF131822))
                ) else Brush.verticalGradient(
                    listOf(Color(0xFF1A2230), Color(0xFF111620))
                )
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = if (isFocused) ArenaTheme.PrimaryTeal else ArenaTheme.PrimaryTeal.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = displayTitle,
                            tint = if (isFocused) Color.Black else ArenaTheme.PrimaryTeal,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = displayTitle,
                    color = if (isFocused) ArenaTheme.PrimaryTeal else Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(if (isFocused) ArenaTheme.PrimaryTeal else Color(0xFF151B26)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displaySubtitle,
                color = if (isFocused) Color(0xFF080B10) else ArenaTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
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

    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }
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
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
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
        ) {
            SubcomposeAsyncImage(
                model = history.backdropUrl ?: history.posterUrl,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { ShimmerBox(Modifier.fillMaxSize()) },
                error = { ShimmerBox(Modifier.fillMaxSize()) }
            )

            // Series Episode Badge on top-start
            if ((history.type == "series" || history.type == "series_episode") &&
                history.seasonNumber != null && history.episodeNumber != null
            ) {
                Surface(
                    color = Color(0xD90B0E14),
                    shape = RoundedCornerShape(topStart = 12.dp, bottomEnd = 8.dp),
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Text(
                        text = "S${history.seasonNumber} E${history.episodeNumber}",
                        color = ArenaTheme.PrimaryTeal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // 4K Ultra HD Badge / Quality Tag on top-end
            val qualityTag = remember(history.name) { extractQualityTag(history.name) }
            QualityBadge(
                qualityTag = qualityTag,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 5.dp, top = 5.dp)
            )

            // Play badge on bottom-end
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 8.dp, bottom = 8.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9080A0F))
                    .border(1.dp, ArenaTheme.PrimaryTeal, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = ArenaTheme.PrimaryTeal,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Progress bar at the bottom of the thumbnail
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.5.dp),
                color = ArenaTheme.PrimaryTeal,
                trackColor = Color.Black.copy(alpha = 0.65f)
            )
        }

        val languageTag = remember(history.name) { extractLanguageTag(history.name) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .background(if (isFocused) ArenaTheme.PrimaryTeal else Color(0xFF151B26)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (languageTag != null) 34.dp else 6.dp,
                        end = 6.dp,
                        top = 3.dp,
                        bottom = 3.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cleanTitle,
                    color = if (isFocused) Color(0xFF080B10) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    lineHeight = 14.5.sp,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                )
            }

            // Static Language Tag anchored to bottom-start corner with inverted curvature
            if (languageTag != null) {
                Surface(
                    color = Color(0xFFFF6D00),
                    shape = RoundedCornerShape(bottomStart = 12.dp, topEnd = 9.dp),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = languageTag,
                        color = Color.Black,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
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
