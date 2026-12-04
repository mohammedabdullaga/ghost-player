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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import com.eliteprime.app.ui.tv.core.suppressParentVerticalScroll
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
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
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.HomeCategoryRow
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.screens.movies.MovieCategoryRow
import com.eliteprime.app.ui.screens.movies.MovieViewModel
import com.eliteprime.app.ui.tv.core.ArenaTopBar
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.core.TvNavTab
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ============================================================================
// CINEMATIC THEME & COLOR SPECIFICATIONS
// ============================================================================
private object MovieTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark (#0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Button Teal (#00D2C4)
    val FocusBrightTeal = Color(0xFF00F0E0)     // Focused Button Bright Teal (#00F0E0)
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan Focus Glow (#00E5FF)
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast title white
    val TextMuted = Color(0xFFA0A5B5)           // Muted metadata gray (#A0A5B5)
    val TextSynopsis = Color(0xFFC0C4CC)        // Synopsis readable light gray (#C0C4CC)
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Glass
    val CategoryChipBg = Color(0xFF1E2430)      // Category Chip Background
}

private data class MovieHeroDetails(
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
    val movie: Movie
)

private fun Movie.toHeroDetails(): MovieHeroDetails {
    val cleaned = cleanStreamName(name)
    return MovieHeroDetails(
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
        movie = this
    )
}

// ============================================================================
// MAIN REDESIGNED VOD MOVIES SCREEN (CINEMATIC LTR ARCHITECTURE)
// ============================================================================

@Composable
fun TvMovieScreen(
    onBack: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
    onShowAllCategoriesClick: () -> Unit = {},
    onNavigateToHome: () -> Unit = {},
    onNavigateToLive: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    viewModel: MovieViewModel = hiltViewModel()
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

    val recentlyAdded by viewModel.recentlyAddedMovies.collectAsState()
    val trendingMovies by viewModel.trendingOnAppMovies.collectAsState()
    val topRated by viewModel.topRatedMovies.collectAsState()
    val categoryRows by viewModel.movieCategoryRows.collectAsState()
    val movieCategories by viewModel.movieCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingMovies.collectAsState()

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

    // Auto-shuffle timer: switches featured movie every 12 seconds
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
            .background(MovieTheme.Background)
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
                    label = "movieSpotlightFade"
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
                                    MovieTheme.Background, // Solid dark under left text area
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
                                    MovieTheme.Background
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
            // ITEM 1: NEON TOP BAR (With "الأفلام" active tab with neon underline)
            item {
                ArenaTopBar(
                    activeTab = TvNavTab.MOVIES,
                    isScrolled = !isTopScrolled.value,
                    topBarFocusRequester = topBarFocusRequester,
                    onTabSelected = { tab ->
                        when (tab) {
                            TvNavTab.HOME -> onNavigateToHome()
                            TvNavTab.LIVE -> onNavigateToLive()
                            TvNavTab.RADAR -> onNavigateToRadar()
                            TvNavTab.CATCH_UP -> onNavigateToCatchUp()
                            TvNavTab.MOVIES -> {}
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

            // ITEM 2: HERO METADATA (LEFT ALIGNED IN LTR, COMPACT METRICS)
            item {
                currentFeaturedItem?.let { hero ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.52f) // Takes left half of viewport
                            .padding(start = 54.dp, top = 8.dp, bottom = 8.dp), // Overscan fixed 54.dp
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

                        // Compact Badges row (Rating, 4K, +16, Year, Genre)
                        MovieHeroMetadataBadges(hero = hero)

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
                                text = stringResource(R.string.action_play_now),
                                icon = Icons.Default.PlayArrow,
                                onClick = { onMovieClick(hero.movie) }
                            )

                            com.eliteprime.app.ui.tv.core.NeonSecondaryTvButton(
                                text = stringResource(R.string.action_more_details),
                                icon = Icons.Default.Info,
                                onClick = { onMovieClick(hero.movie) }
                            )
                        }
                    }
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            if (movieCategories.isNotEmpty()) {
                item {
                    Top10MovieCategoriesRow(
                        categories = movieCategories,
                        viewModel = viewModel,
                        onCategoryClick = onCategoryClick,
                        onShowAllClick = { showCategoriesPopup = true }
                    )
                }
            }

            if (trendingMovies.isNotEmpty()) {
                item(key = "tv_trending_movies_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.trending_row_movies_title)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp)
                        ) {
                            itemsIndexed(trendingMovies, key = { _, entry -> "tv_trend_movie_${entry.media.id}" }) { _, entry ->
                                val movie = entry.media
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) },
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
                        title = stringResource(R.string.home_recently_added_movies)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(recentlyAdded, key = { _, m -> m.id }) { _, movie ->
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) }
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
                                MovieContinueWatchingCard(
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
                        title = stringResource(R.string.home_top_rated_movies)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(topRated, key = { _, m -> m.id }) { _, movie ->
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) }
                                )
                            }
                        }
                    }
                }
            }

            // ITEM 6+: DYNAMIC XTREAM MOVIE CATEGORIES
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
                            itemsIndexed(itemsToShow, key = { _, m -> m.id }) { _, movie ->
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) }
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

        // --- D. ALL MOVIE CATEGORIES POPUP DIALOG (MODAL OVERLAY) ---
        if (showCategoriesPopup) {
            MovieCategoriesPopupDialog(
                categories = movieCategories,
                viewModel = viewModel,
                onDismiss = { showCategoriesPopup = false },
                onCategoryClick = onCategoryClick
            )
        }
    }
}

// ============================================================================
// MOVIE CATEGORIES POPUP DIALOG (1 CATEGORY PER LINE WITH MOVIE COUNT)
// ============================================================================

@Composable
private fun MovieCategoriesPopupDialog(
    categories: List<Category>,
    viewModel: MovieViewModel,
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
            border = BorderStroke(1.dp, MovieTheme.AccentCyan.copy(alpha = 0.5f)),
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
                            text = stringResource(R.string.home_all_movie_categories),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, categories.size),
                            color = MovieTheme.TextMuted,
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
                            containerColor = if (isCloseFocused) MovieTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
                            focusedContainerColor = MovieTheme.PrimaryTeal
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

                // Vertical List: Each Category in One Line
                val categoryCounts by viewModel.categoryCountsByRemoteId.collectAsState()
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

                        MovieCategoryLineItem(
                            categoryName = category.categoryName,
                            movieCount = count,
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
private fun MovieCategoryLineItem(
    categoryName: String,
    movieCount: Int,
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
            containerColor = if (isFocused) MovieTheme.PrimaryTeal else Color.White.copy(alpha = 0.06f),
            focusedContainerColor = MovieTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, MovieTheme.AccentCyan)),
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
                    tint = if (isFocused) Color.Black else MovieTheme.PrimaryTeal,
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

            if (movieCount > 0) {
                Surface(
                    color = if (isFocused) Color.Black.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.home_movie_count, movieCount),
                        color = if (isFocused) Color.Black else MovieTheme.TextMuted,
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
private fun Top10MovieCategoriesRow(
    categories: List<Category>,
    viewModel: MovieViewModel,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onShowAllClick: () -> Unit
) {
    val top10Categories = remember(categories) { categories.take(10) }
    val categoryCounts by viewModel.categoryCountsByRemoteId.collectAsState()

    TvContentRowSection(
        title = stringResource(R.string.home_movie_categories)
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
        label = "showAllScale"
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
            containerColor = if (isFocused) MovieTheme.PrimaryTeal else Color(0x3300E5FF),
            focusedContainerColor = MovieTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White)),
            border = Border(BorderStroke(1.5.dp, MovieTheme.PrimaryTeal))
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
                tint = if (isFocused) Color.Black else MovieTheme.PrimaryTeal,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

// ============================================================================
// NEON CATEGORY CHIP (NEON UNDERLINE + SUBTLE GLASS)
// ============================================================================

@Composable
fun NeonCategoryChip(
    categoryName: String,
    streamCount: Int?,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val animatedScale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium),
        label = "scale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isFocused -> Color(0x331E2A38)
                    isSelected -> Color(0x221E2A38)
                    else -> Color(0x1A222B35)
                }
            )
            .border(
                width = if (isFocused) 1.5.dp else 1.dp,
                color = when {
                    isFocused -> Color(0xFF00E5FF)
                    isSelected -> Color(0x6600E5FF)
                    else -> Color(0x1AFFFFFF)
                },
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = categoryName,
                    color = if (isFocused || isSelected) Color.White else Color(0xFFA0A5B5),
                    fontSize = 13.sp,
                    fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Medium
                )

                if (streamCount != null && streamCount > 0) {
                    Text(
                        text = "($streamCount)",
                        color = if (isFocused) Color(0xFF00E5FF) else Color(0xFF6B7280),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            // Neon Underline Indicator (Visible on focus or active selection)
            if (isFocused || isSelected) {
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .height(3.dp)
                        .width(32.dp)
                        .drawBehind {
                            // Soft bloom glow
                            drawRoundRect(
                                color = Color(0x5500E5FF),
                                size = Size(size.width + 10.dp.toPx(), size.height + 4.dp.toPx()),
                                topLeft = Offset(-5.dp.toPx(), -2.dp.toPx()),
                                cornerRadius = CornerRadius(4.dp.toPx())
                            )
                            // Sharp inner neon line
                            drawRoundRect(
                                color = Color(0xFF00E5FF),
                                cornerRadius = CornerRadius(2.dp.toPx())
                            )
                        }
                )
            }
        }
    }
}

// ============================================================================
// HERO METADATA BADGES & STREAMLINED BUTTONS
// ============================================================================

@Composable
private fun MovieHeroMetadataBadges(hero: MovieHeroDetails) {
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
                color = MovieTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Genre
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = MovieTheme.TextMuted,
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
        color = MovieTheme.PrimaryTeal.copy(alpha = 0.2f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, MovieTheme.PrimaryTeal),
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
                tint = MovieTheme.PrimaryTeal,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                color = MovieTheme.PrimaryTeal,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PrimaryTvButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(36.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) MovieTheme.FocusBrightTeal else MovieTheme.PrimaryTeal,
            focusedContainerColor = MovieTheme.FocusBrightTeal
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, Color.White))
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
                tint = Color.Black,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = Color.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SecondaryTvButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(36.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f),
            focusedContainerColor = Color.White.copy(alpha = 0.35f)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, MovieTheme.PrimaryTeal)),
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)))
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
                tint = MovieTheme.TextWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = MovieTheme.TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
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
                    .background(MovieTheme.PrimaryTeal, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = MovieTheme.TextWhite,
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
    movie: Movie,
    onClick: () -> Unit,
    trendingViewsCount: Long? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = movie.streamIcon ?: movie.backdropUrl
    val cleanTitle = remember(movie.name) { cleanStreamName(movie.name) }
    val qualityTag = remember(movie.name) { extractQualityTag(movie.name) }
    val languageTag = remember(movie.name) { extractLanguageTag(movie.name) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = tween(220),
        label = "posterScale"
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
                            ambientColor = MovieTheme.PrimaryTeal,
                            spotColor = MovieTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = MovieTheme.PrimaryTeal,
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

            if (movie.rating > 0) {
                Surface(
                    color = Color(0xD90B0E14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "★ %.1f", movie.rating),
                        color = MovieTheme.PrimaryTeal,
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(if (isFocused) MovieTheme.PrimaryTeal else Color(0xFF151B26)),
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
                            ambientColor = MovieTheme.PrimaryTeal,
                            spotColor = MovieTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = MovieTheme.PrimaryTeal,
                            shape = RoundedCornerShape(12.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = MovieTheme.PrimaryTeal.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isFocused) Brush.verticalGradient(
                    listOf(MovieTheme.PrimaryTeal.copy(alpha = 0.25f), Color(0xFF131822))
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
                    color = if (isFocused) MovieTheme.PrimaryTeal else MovieTheme.PrimaryTeal.copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = displayTitle,
                            tint = if (isFocused) Color.Black else MovieTheme.PrimaryTeal,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Text(
                    text = displayTitle,
                    color = if (isFocused) MovieTheme.PrimaryTeal else Color.White,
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
                    if (isFocused) MovieTheme.PrimaryTeal else Color(0xFF151B26)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = displaySubtitle,
                color = if (isFocused) Color(0xFF080B10) else MovieTheme.TextMuted,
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
private fun MovieContinueWatchingCard(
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
        label = "cwMovieScale"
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
                            ambientColor = MovieTheme.PrimaryTeal,
                            spotColor = MovieTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = MovieTheme.PrimaryTeal,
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

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 7.dp, bottom = 9.dp)
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color(0xD9080A0F))
                    .border(1.dp, MovieTheme.PrimaryTeal, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = MovieTheme.PrimaryTeal,
                    modifier = Modifier.size(15.dp)
                )
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
                color = MovieTheme.PrimaryTeal,
                trackColor = Color.Black.copy(alpha = 0.65f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(if (isFocused) MovieTheme.PrimaryTeal else Color(0xFF151B26)),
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
