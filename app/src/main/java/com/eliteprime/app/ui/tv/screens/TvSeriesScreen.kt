package com.eliteprime.app.ui.tv.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.series.SeriesCategoryRow
import com.eliteprime.app.ui.screens.series.SeriesViewModel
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
// CINEMATIC THEME & COLOR SPECIFICATIONS FOR SERIES
// ============================================================================
private object SeriesTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark (#0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Button Teal (#00D2C4)
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan Focus Glow (#00E5FF)
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast title white
    val TextMuted = Color(0xFFA0A5B5)           // Muted metadata gray (#A0A5B5)
}

private data class SeriesHeroDetails(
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
    val series: Series
)

private fun Series.toHeroDetails(): SeriesHeroDetails {
    val cleaned = cleanStreamName(name)
    return SeriesHeroDetails(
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
        series = this
    )
}

// ============================================================================
// MAIN REDESIGNED VOD SERIES SCREEN (CINEMATIC LTR ARCHITECTURE)
// ============================================================================

@Composable
fun TvSeriesScreen(
    onBack: () -> Unit,
    onSeriesClick: (Series) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
    onShowAllCategoriesClick: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToLive: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    viewModel: SeriesViewModel = hiltViewModel()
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
            message = stringResource(R.string.history_remove_msg, cleanStreamName(target.name)),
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

    val scrollState = rememberLazyListState()
    val topBarFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var showCategoriesPopup by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(50)
        runCatching { topBarFocusRequester.requestFocus() }
    }

    val recentlyAdded by viewModel.recentlyAddedSeries.collectAsState()
    val trendingSeries by viewModel.trendingOnAppSeries.collectAsState()
    val topRated by viewModel.topRatedSeries.collectAsState()
    val categoryRows by viewModel.seriesCategoryRows.collectAsState()
    val seriesCategories by viewModel.seriesCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingSeries.collectAsState()

    // --- TMDB-ENRICHED BANNER POOL (Zero Empty Metadata Safeguard) ---
    val eligibleBannerItems = remember(recentlyAdded, topRated, categoryRows) {
        val candidates = (recentlyAdded + topRated + categoryRows.take(3).flatMap { it.items })
            .map { it.toHeroDetails() }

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

    // Auto-shuffle timer: switches featured series every 12 seconds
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

    // LAYOUT ARCHITECTURE (CINEMATIC LTR SPOTLIGHT)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SeriesTheme.Background)
    ) {
        // --- LAYER 1: BACKDROP IMAGE (Positioned on the RIGHT in LTR) ---
        currentFeaturedItem?.let { hero ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .fillMaxHeight(0.46f) // Compact Height (46%)
                    .align(Alignment.TopEnd) // RIGHT SIDE POSITIONING
            ) {
                Crossfade(
                    targetState = hero.backdropUrl ?: hero.posterUrl,
                    animationSpec = tween(1000),
                    label = "seriesSpotlightFade"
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
                                    SeriesTheme.Background, // Solid dark under left text area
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
                                    SeriesTheme.Background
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

        // --- LAYER 2: SCROLLABLE MAIN CONTENT (LazyColumn) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ITEM 1: TOP BAR (With "المسلسلات" active tab highlighted in Neon Cyan)
            item {
                ArenaTopBar(
                    activeTab = TvNavTab.SERIES,
                    isScrolled = !isTopScrolled.value,
                    topBarFocusRequester = topBarFocusRequester,
                    onTabSelected = { tab ->
                        when (tab) {
                            TvNavTab.HOME -> onNavigateToHome()
                            TvNavTab.LIVE -> onNavigateToLive()
                            TvNavTab.RADAR -> onNavigateToRadar()
                            TvNavTab.CATCH_UP -> onNavigateToCatchUp()
                            TvNavTab.MOVIES -> onNavigateToMovies()
                            TvNavTab.SERIES -> {}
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

            // ITEM 2: HERO METADATA (LEFT ALIGNED IN LTR, COMPACT METRICS)
            item {
                currentFeaturedItem?.let { hero ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.52f) // Takes left half of viewport
                            .padding(start = 48.dp, top = 8.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.Start // Strict LEFT alignment
                    ) {
                        // Title (headlineMedium: ~25.sp, Bold)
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

                        // Compact Badges row (Rating, FHD, +16, Year, Genre)
                        SeriesHeroMetadataBadges(hero = hero)

                        Spacer(modifier = Modifier.height(6.dp))

                        // Synopsis/Plot (max 2 lines, 12.sp)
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

                        // Action Buttons (Neon Glassmorphism Style)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            NeonPrimaryTvButton(
                                text = stringResource(R.string.action_watch_series),
                                icon = Icons.Default.PlayArrow,
                                onClick = { onSeriesClick(hero.series) }
                            )

                            NeonSecondaryTvButton(
                                text = stringResource(R.string.action_more_details),
                                icon = Icons.Default.Info,
                                onClick = { onSeriesClick(hero.series) }
                            )
                        }
                    }
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            if (seriesCategories.isNotEmpty()) {
                item {
                    Top10SeriesCategoriesRow(
                        categories = seriesCategories,
                        viewModel = viewModel,
                        onCategoryClick = onCategoryClick,
                        onShowAllClick = { showCategoriesPopup = true }
                    )
                }
            }

            if (trendingSeries.isNotEmpty()) {
                item(key = "tv_trending_series_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.trending_row_series_title)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp)
                        ) {
                            itemsIndexed(trendingSeries, key = { _, entry -> "tv_trend_series_${entry.media.id}" }) { _, entry ->
                                val series = entry.media
                                SeriesPosterCard(
                                    series = series,
                                    onClick = { onSeriesClick(series) },
                                    trendingViewsCount = entry.viewsCount
                                )
                            }
                        }
                    }
                }
            }

            if (recentlyAdded.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = stringResource(R.string.home_recently_added_series)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(recentlyAdded, key = { _, s -> s.id }) { _, series ->
                                SeriesPosterCard(
                                    series = series,
                                    onClick = { onSeriesClick(series) }
                                )
                            }
                        }
                    }
                }
            }

            if (continueWatching.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = stringResource(R.string.home_continue_watching)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(continueWatching, key = { _, h -> h.id }) { _, history ->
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

            if (topRated.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = stringResource(R.string.home_top_rated_series)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(topRated, key = { _, s -> s.id }) { _, series ->
                                SeriesPosterCard(
                                    series = series,
                                    onClick = { onSeriesClick(series) }
                                )
                            }
                        }
                    }
                }
            }

            // ITEM 6+: DYNAMIC XTREAM SERIES CATEGORIES
            itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            val itemsToShow = categoryRow.items.take(30)
                            itemsIndexed(itemsToShow, key = { _, s -> s.id }) { _, series ->
                                SeriesPosterCard(
                                    series = series,
                                    onClick = { onSeriesClick(series) }
                                )
                            }
                            item {
                                TvSeeMorePosterCard(
                                    title = stringResource(R.string.action_see_more),
                                    subtitle = categoryRow.categoryName,
                                    onClick = {
                                        onCategoryClick(categoryRow.categoryId, categoryRow.categoryName)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- D. ALL SERIES CATEGORIES POPUP DIALOG (MODAL OVERLAY) ---
        if (showCategoriesPopup) {
            SeriesCategoriesPopupDialog(
                categories = seriesCategories,
                viewModel = viewModel,
                onDismiss = { showCategoriesPopup = false },
                onCategoryClick = onCategoryClick
            )
        }
    }
}

// ============================================================================
// SERIES CATEGORIES POPUP DIALOG (1 CATEGORY PER LINE WITH SERIES COUNT)
// ============================================================================

@Composable
private fun SeriesCategoriesPopupDialog(
    categories: List<Category>,
    viewModel: SeriesViewModel,
    onDismiss: () -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit
) {
    val initialRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(200)
        try { initialRequester.requestFocus() } catch (_: Exception) {}
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .width(480.dp)
                .heightIn(max = 520.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF141820),
            border = BorderStroke(1.dp, SeriesTheme.AccentCyan.copy(alpha = 0.5f)),
            tonalElevation = 24.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Dialog Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.home_all_series_categories),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, categories.size),
                            color = SeriesTheme.TextMuted,
                            fontSize = 12.sp
                        )
                    }

                    // Close Button
                    var isCloseFocused by remember { mutableStateOf(false) }
                    TvSurfaceCard(
                        onClick = onDismiss,
                        modifier = Modifier
                            .onFocusChanged { isCloseFocused = it.isFocused }
                            .size(36.dp),
                        shape = ClickableSurfaceDefaults.shape(CircleShape),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = if (isCloseFocused) SeriesTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
                            focusedContainerColor = SeriesTheme.PrimaryTeal
                        )
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = if (isCloseFocused) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                val categoryCounts by viewModel.categoryCountsByRemoteId.collectAsState()
                // Vertical List: Each Category in One Line
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(categories, key = { _, cat -> cat.id }) { index, category ->
                        val count = categoryCounts[category.categoryId]
                            ?: categoryCounts[category.categoryId.trim()]
                            ?: viewModel.getCategoryCount(category.categoryId)
                        val modifier = if (index == 0) Modifier.focusRequester(initialRequester) else Modifier

                        SeriesCategoryLineItem(
                            categoryName = category.categoryName,
                            seriesCount = count,
                            modifier = modifier,
                            onClick = {
                                onDismiss()
                                onCategoryClick(category.categoryId, category.categoryName)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesCategoryLineItem(
    categoryName: String,
    seriesCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) SeriesTheme.PrimaryTeal else Color.White.copy(alpha = 0.06f),
            focusedContainerColor = SeriesTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, SeriesTheme.AccentCyan)),
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (isFocused) Color.Black else SeriesTheme.PrimaryTeal,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = categoryName,
                    color = if (isFocused) Color.Black else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (seriesCount > 0) {
                Surface(
                    color = if (isFocused) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_series_count, seriesCount),
                        color = if (isFocused) Color.Black else SeriesTheme.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Top10SeriesCategoriesRow(
    categories: List<Category>,
    viewModel: SeriesViewModel,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onShowAllClick: () -> Unit
) {
    val top10Categories = remember(categories) { categories.take(10) }
    val categoryCounts by viewModel.categoryCountsByRemoteId.collectAsState()

    TvContentRowSection(
        title = stringResource(R.string.home_series_categories)
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = 54.dp, end = 54.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                ShowAllCategoriesButton(onClick = onShowAllClick)
            }

            itemsIndexed(top10Categories, key = { _, cat -> cat.id }) { _, category ->
                val count = categoryCounts[category.categoryId]
                    ?: categoryCounts[category.categoryId.trim()]
                    ?: viewModel.getCategoryCount(category.categoryId)

                NeonCategoryChip(
                    categoryName = category.categoryName,
                    streamCount = count,
                    isSelected = false,
                    onClick = {
                        onCategoryClick(category.categoryId, category.categoryName)
                    }
                )
            }
        }
    }
}

@Composable
private fun ShowAllCategoriesButton(onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(250),
        label = "showAllSeriesScale"
    )

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(42.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) SeriesTheme.PrimaryTeal else Color(0x3300E5FF),
            focusedContainerColor = SeriesTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White)),
            border = Border(BorderStroke(1.5.dp, SeriesTheme.PrimaryTeal))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.action_show_all),
                color = if (isFocused) Color.Black else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = if (isFocused) Color.Black else SeriesTheme.PrimaryTeal,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// ============================================================================
// HERO METADATA BADGES & STREAMLINED BUTTONS
// ============================================================================

@Composable
private fun SeriesHeroMetadataBadges(hero: SeriesHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Rating Badge (Star + Value)
        hero.voteAverage?.let { rating ->
            RatingBadge(rating = String.format("%.1f", rating))
        }

        // Quality Badge ("FHD")
        CompactTagBadge(text = hero.qualityTag)

        // Age Rating Badge ("+16")
        CompactTagBadge(text = hero.ratingTag)

        // Year
        hero.year?.let { yr ->
            Text(
                text = yr,
                color = SeriesTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Genre
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = SeriesTheme.TextMuted,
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
        color = SeriesTheme.PrimaryTeal.copy(alpha = 0.2f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, SeriesTheme.PrimaryTeal),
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
                tint = SeriesTheme.PrimaryTeal,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                color = SeriesTheme.PrimaryTeal,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

// ============================================================================
// CONTENT ROW CONTAINERS & POSTER CARDS WITH GPU GRAPHICS LAYER ANIMATION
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
            modifier = Modifier.padding(start = 54.dp, bottom = 10.dp) // TV Safe Zone (54.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(SeriesTheme.PrimaryTeal, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = SeriesTheme.TextWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
        content()
    }
}

@Composable
private fun SeriesPosterCard(
    series: Series,
    onClick: () -> Unit,
    trendingViewsCount: Long? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = series.cover ?: series.backdropUrl
    val cleanTitle = remember(series.name) { cleanStreamName(series.name) }
    val qualityTag = remember(series.name) { extractQualityTag(series.name) }
    val languageTag = remember(series.name) { extractLanguageTag(series.name) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(220),
        label = "seriesPosterScale"
    )

    Column(
        modifier = Modifier
            .width(146.dp)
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
                            ambientColor = SeriesTheme.PrimaryTeal,
                            spotColor = SeriesTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = SeriesTheme.PrimaryTeal,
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
            QualityBadge(
                qualityTag = qualityTag,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 5.dp, top = 5.dp)
            )

            if (series.rating > 0) {
                Surface(
                    color = Color(0xD90B0E14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "★ %.1f", series.rating),
                        color = SeriesTheme.PrimaryTeal,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            // Trending Fire Counter Badge (Bottom-Start)
            if (trendingViewsCount != null && trendingViewsCount > 0L) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = Color(0xDD190E2E),
                    border = BorderStroke(1.dp, Color(0x99A855F7)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "🔥 $trendingViewsCount",
                        color = Color(0xFFE9D5FF),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(if (isFocused) SeriesTheme.PrimaryTeal else Color(0xFF151B26)),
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
                    fontSize = 12.5.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    lineHeight = 15.sp,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                )
            }

            // Static Language Tag anchored to bottom-start corner with inverted curvature
            if (languageTag != null) {
                Surface(
                    color = Color(0xFFA855F7),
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
private fun TvSeeMorePosterCard(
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
        label = "seeMorePosterScale"
    )

    Column(
        modifier = Modifier
            .width(146.dp)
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
                            ambientColor = SeriesTheme.PrimaryTeal,
                            spotColor = SeriesTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = SeriesTheme.PrimaryTeal,
                            shape = RoundedCornerShape(12.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = SeriesTheme.PrimaryTeal.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isFocused) Brush.verticalGradient(
                    listOf(SeriesTheme.PrimaryTeal.copy(alpha = 0.25f), Color(0xFF131822))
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
                    color = if (isFocused) SeriesTheme.PrimaryTeal else SeriesTheme.PrimaryTeal.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = displayTitle,
                            tint = if (isFocused) Color.Black else SeriesTheme.PrimaryTeal,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Text(
                    text = displayTitle,
                    color = if (isFocused) SeriesTheme.PrimaryTeal else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(
                    if (isFocused) SeriesTheme.PrimaryTeal else Color(0xFF151B26)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displaySubtitle,
                color = if (isFocused) Color(0xFF080B10) else SeriesTheme.TextMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
    var isFocused by remember { mutableStateOf(false) }
    var longPressJob: Job? by remember { mutableStateOf(null) }
    var isCenterDown by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val progress = remember(history.lastPositionMs, history.durationMs) {
        if (history.durationMs > 0L) {
            (history.lastPositionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0.02f, 1f)
        } else 0f
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(220),
        label = "cwSeriesScale"
    )

    Column(
        modifier = Modifier
            .width(220.dp)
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
                            ambientColor = SeriesTheme.PrimaryTeal,
                            spotColor = SeriesTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = SeriesTheme.PrimaryTeal,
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

            // 4K Ultra HD Badge / Quality Tag on top-start
            QualityBadge(
                qualityTag = qualityTag,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 5.dp, top = 5.dp)
            )

            if (history.seasonNumber != null && history.episodeNumber != null) {
                Surface(
                    color = Color(0xD90B0E14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "S${history.seasonNumber} E${history.episodeNumber}",
                        color = SeriesTheme.PrimaryTeal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 7.dp, bottom = 9.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9080A0F))
                    .border(1.dp, SeriesTheme.PrimaryTeal, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = SeriesTheme.PrimaryTeal,
                    modifier = Modifier.size(15.dp)
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
                color = SeriesTheme.PrimaryTeal,
                trackColor = Color.Black.copy(alpha = 0.65f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(if (isFocused) SeriesTheme.PrimaryTeal else Color(0xFF151B26)),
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
                    fontSize = 12.5.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    lineHeight = 15.sp,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                )
            }

            // Static Language Tag anchored to bottom-start corner with inverted curvature
            if (languageTag != null) {
                Surface(
                    color = Color(0xFFA855F7),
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
