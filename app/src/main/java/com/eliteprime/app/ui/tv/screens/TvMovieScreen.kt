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
import com.eliteprime.app.ui.components.MeemFastImage
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.VodBrandRegistry
import com.eliteprime.app.ui.components.MeemLogo
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.ui.components.BrowseMoviesByBrandShelf
import com.eliteprime.app.ui.components.DynamicBrandCardsRow
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.MeemCategoryBrowserTriggerBar
import com.eliteprime.app.ui.components.MeemEditorialHeroStage
import com.eliteprime.app.ui.components.MeemTvCategoryBrowserDialog
import com.eliteprime.app.ui.components.MeemTvEditorialLandscapeCard
import com.eliteprime.app.util.HeroLanguagePrioritizer
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.HomeCategoryRow
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.screens.movies.MovieCategoryRow
import com.eliteprime.app.ui.screens.movies.MovieViewModel
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.MeemTopBar
import com.eliteprime.app.ui.tv.core.MeemTvRailScaffold
import com.eliteprime.app.ui.tv.core.NeonPrimaryTvButton
import com.eliteprime.app.ui.tv.core.NeonSecondaryTvButton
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
    val Background: Color get() = AppColors.Canvas
    val PrimaryTeal: Color get() = AppColors.Brand
    val FocusBrightTeal: Color get() = AppColors.BrandStrong
    val AccentCyan: Color get() = AppColors.BrandStrong
    val TextWhite: Color get() = AppColors.TextPrimary
    val TextMuted: Color get() = AppColors.TextSecondary
    val TextSynopsis: Color get() = AppColors.TextSecondary
    val TopBarFrosted: Color get() = AppColors.Canvas.copy(alpha = 0.94f)
    val CategoryChipBg: Color get() = AppColors.Surface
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
    onVodBrandClick: (String) -> Unit = {},
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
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
    val brandListState = rememberLazyListState()
    val topBarFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val heroPrimaryFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    val brandFocusRequesters = remember {
        VodBrandRegistry.BRANDS.associate { it.id to FocusRequester() }
    }
    var didRequestInitialFocus by remember { mutableStateOf(false) }
    var heroHasFocus by remember { mutableStateOf(false) }
    var brandShelfHasFocus by remember { mutableStateOf(false) }
    var showCategoriesPopup by remember { mutableStateOf(false) }

    val recentlyAdded by viewModel.recentlyAddedMovies.collectAsState()
    val heroMovies by viewModel.heroMovies.collectAsState()
    val trendingMovies by viewModel.trendingOnAppMovies.collectAsState()
    val topRated by viewModel.topRatedMovies.collectAsState()
    val categoryRows by viewModel.movieCategoryRows.collectAsState()
    val movieCategories by viewModel.movieCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingMovies.collectAsState()
    val vodBrandCounts by viewModel.vodBrandCounts.collectAsState()
    val pendingReturnBrandId by viewModel.pendingReturnBrandId.collectAsState()

    // Whenever focus returns to the Hero card from lower rows, scroll cleanly back to top (0, 0)
    // so the entire Hero stage is visible instead of stopping half-clipped at the bottom CTA buttons.
    LaunchedEffect(heroHasFocus, pendingReturnBrandId) {
        if (heroHasFocus && pendingReturnBrandId == null) {
            withFrameNanos { }
            if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                scrollState.animateScrollToItem(0, 0)
            }
        }
    }

    // --- TMDB-ENRICHED BANNER POOL (Prioritizes Arabic & English categories over Kurdish/other languages) ---
    val categoryNameById = remember(movieCategories, categoryRows) {
        buildMap {
            for (cat in movieCategories) {
                put(cat.categoryId, cat.categoryName)
                put(cat.categoryId.trim(), cat.categoryName)
            }
            for (row in categoryRows) {
                put(row.categoryId, row.categoryName)
                put(row.categoryId.trim(), row.categoryName)
            }
        }
    }

    val eligibleBannerItems = remember(heroMovies, trendingMovies, recentlyAdded, topRated, categoryRows, categoryNameById) {
        val prioritizedRowItems = categoryRows
            .sortedBy { HeroLanguagePrioritizer.classifyCategoryName(it.categoryName).rank }
            .take(8)
            .flatMap { it.items.take(12) }

        val candidates = (heroMovies + trendingMovies.map { it.media } + recentlyAdded + topRated + prioritizedRowItems)
            .map { it.toHeroDetails() }

        HeroLanguagePrioritizer.selectHeroBannerItems(
            candidates = candidates,
            shuffleWithinTier = false,
            minPlotLength = 20,
            cleanTitleOf = { it.cleanTitle },
            categoryNameOf = { item ->
                val catId = item.movie.remoteCategoryId
                if (catId.isNullOrBlank()) null else categoryNameById[catId] ?: categoryNameById[catId.trim()]
            },
            rawTitleOf = { it.rawTitle },
            overviewOf = { it.overview },
            hasArtworkOf = { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
        )
    }

    var currentFeaturedIndex by remember { mutableIntStateOf(0) }

    // Auto-shuffle timer: switches featured movie every 12 seconds
    LaunchedEffect(eligibleBannerItems.size) {
        if (eligibleBannerItems.size > 1) {
            while (isActive) {
                delay(12000) // 12 seconds
                currentFeaturedIndex = (currentFeaturedIndex + 1) % eligibleBannerItems.size
            }
        }
    }

    val safeHeroIndex = if (eligibleBannerItems.isNotEmpty()) currentFeaturedIndex % eligibleBannerItems.size else 0
    val currentFeaturedItem = remember(eligibleBannerItems, safeHeroIndex) {
        eligibleBannerItems.getOrNull(safeHeroIndex)
    }
    val heroLogoUrls by viewModel.heroLogoUrls.collectAsState()
    LaunchedEffect(currentFeaturedItem?.movie?.id) {
        val hero = currentFeaturedItem ?: return@LaunchedEffect
        viewModel.resolveHeroLogo(
            movieId = hero.movie.id,
            rawTitle = hero.rawTitle,
            knownTmdbId = hero.movie.tmdbId.takeIf { it > 0L }?.toInt()
        )
    }

    // Restore TV D-pad focus directly onto the exact brand card when returning from BrandMoviesScreen
    LaunchedEffect(pendingReturnBrandId) {
        val brandId = pendingReturnBrandId ?: return@LaunchedEffect
        didRequestInitialFocus = true
        val brandShelfIndex = if (movieCategories.isNotEmpty()) 2 else 1
        val shelfInfo = scrollState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key == "tv_browse_movies_by_brand_shelf"
        }
        val isShelfFullyVisible = shelfInfo != null &&
            shelfInfo.offset >= scrollState.layoutInfo.viewportStartOffset &&
            shelfInfo.offset + shelfInfo.size <= scrollState.layoutInfo.viewportEndOffset
        if (!isShelfFullyVisible) {
            scrollState.scrollToItem(brandShelfIndex)
        }
        val brandIdx = VodBrandRegistry.BRANDS.indexOfFirst { it.id == brandId }
        if (brandIdx >= 0) {
            brandListState.scrollToItem(brandIdx)
        }
        val requester = brandFocusRequesters[brandId] ?: brandFocusRequesters.values.firstOrNull()
        // Re-assert focus across the NavHost pop animation window so the exiting screen's
        // detachment cannot steal focus back to the Hero CTA button.
        val retryDelays = longArrayOf(60L, 140L, 240L, 360L)
        for (waitMs in retryDelays) {
            withFrameNanos { }
            delay(waitMs)
            if (requester != null && !brandShelfHasFocus) {
                runCatching { requester.requestFocus() }
            }
        }
        viewModel.clearPendingReturnBrand()
    }

    LaunchedEffect(currentFeaturedItem != null, pendingReturnBrandId) {
        if (!didRequestInitialFocus && pendingReturnBrandId == null && currentFeaturedItem != null) {
            delay(90)
            if (scrollState.firstVisibleItemIndex > 0) {
                scrollState.scrollToItem(0, 0)
                withFrameNanos { }
                delay(60)
            }
            val focused = runCatching { heroPrimaryFocusRequester.requestFocus() }.isSuccess
            if (!focused) {
                runCatching { topBarFocusRequester.requestFocus() }
            }
            didRequestInitialFocus = true
        }
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val categoryCounts by viewModel.categoryCountsByRemoteId.collectAsState()

    val isHeroScrolled by remember {
        derivedStateOf {
            scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 36
        }
    }

    MeemTvRailScaffold(
        activeTab = TvNavTab.MOVIES,
        topBarFocusRequester = topBarFocusRequester,
        isContentScrolled = isHeroScrolled,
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
        onNavigateToSettings = onNavigateToSettings
    ) {
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ITEM 1: UNIFIED FULL-BLEED CINEMATIC HERO STAGE
            item {
                currentFeaturedItem?.let { hero ->
                    var localFav by remember(hero.movie.id) { mutableStateOf(hero.movie.isFavorite) }
                    com.eliteprime.app.ui.components.MeemDynamicHeroSection(
                        title = hero.cleanTitle,
                        backdropUrl = hero.backdropUrl ?: hero.posterUrl,
                        statusBadge = stringResource(R.string.nav_movies),
                        subtitle = hero.overview,
                        tmdbLogoUrl = heroLogoUrls[hero.movie.id],
                        isInWatchlist = localFav,
                        onWatchNow = { onMovieClick(hero.movie) },
                        onToggleWatchlist = {
                            localFav = !localFav
                            viewModel.toggleFavorite(hero.movie)
                        },
                        onDetails = { onMovieClick(hero.movie) },
                        isTv = true,
                        heroHeight = 360.dp,
                        totalSlides = eligibleBannerItems.size,
                        activeSlideIndex = safeHeroIndex,
                        rating = hero.voteAverage,
                        year = hero.year,
                        qualityTag = hero.qualityTag,
                        genre = hero.genre,
                        watchFocusRequester = heroPrimaryFocusRequester,
                        modifier = Modifier
                            .padding(horizontal = 24.dp)
                            .onFocusChanged { heroHasFocus = it.hasFocus }
                    )
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            // ITEM 2: MODAL CATEGORY BROWSER TRIGGER (Replaces flat horizontal category strip)
            if (movieCategories.isNotEmpty()) {
                item {
                    MeemCategoryBrowserTriggerBar(
                        title = stringResource(R.string.home_movie_categories),
                        categoriesCount = movieCategories.size,
                        onOpenBrowser = { showCategoriesPopup = true },
                        isTv = true,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }

            // ITEM 2.5: BROWSE MOVIES BY BRAND SHELF (Cloudflare Movies surface cards with offline fallback)
            item(key = "tv_browse_movies_by_brand_shelf") {
                val brandConfig = LocalBrandConfig.current
                val isKidsProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
                val moviesBrandCards = remember(brandConfig, isKidsProfile) {
                    val base = brandConfig.moviesBrandCards()
                    if (isKidsProfile) com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(base, brandConfig.kidsProfile) else base
                }
                if (moviesBrandCards.isNotEmpty()) {
                    DynamicBrandCardsRow(
                        cards = moviesBrandCards,
                        onCardClick = onDynamicBrandCardClick,
                        title = stringResource(R.string.home_explore_by_brand),
                        isTv = true,
                        horizontalPadding = 24.dp,
                        cardWidth = 204.dp,
                        modifier = Modifier.onFocusChanged { brandShelfHasFocus = it.hasFocus }
                    )
                } else if (!isKidsProfile) {
                    BrowseMoviesByBrandShelf(
                        brandCounts = vodBrandCounts,
                        onBrandClick = { brandId ->
                            viewModel.recordSelectedBrand(brandId)
                            onVodBrandClick(brandId)
                        },
                        isTv = true,
                        listState = brandListState,
                        brandFocusRequesters = brandFocusRequesters,
                        modifier = Modifier.onFocusChanged { brandShelfHasFocus = it.hasFocus }
                    )
                }
            }

            // VARIED RHYTHM: 16:9 Editorial Landscape Cards for Trending Movies
            if (trendingMovies.isNotEmpty()) {
                item(key = "tv_trending_movies_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.trending_row_movies_title)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            itemsIndexed(trendingMovies, key = { _, entry -> "tv_trend_movie_${entry.media.id}" }) { _, entry ->
                                val movie = entry.media
                                MeemTvEditorialLandscapeCard(
                                    rawTitle = movie.name,
                                    artworkUrl = movie.streamIcon?.takeIf { it.isNotBlank() } ?: movie.backdropUrl,
                                    rating = movie.rating,
                                    trendingViewsCount = entry.viewsCount,
                                    onClick = { onMovieClick(movie) }
                                )
                            }
                        }
                    }
                }
            }

            if (continueWatching.isNotEmpty()) {
                item(key = "tv_continue_watching_movies_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.home_continue_watching)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            itemsIndexed(
                                continueWatching,
                                key = { idx, h -> "tvm_cw_${h.type}_${h.streamId}_$idx" }
                            ) { _, history ->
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

            if (recentlyAdded.isNotEmpty()) {
                item(key = "tv_recently_added_movies_row") {
                    TvContentRowSection(
                        title = stringResource(R.string.home_recently_added_movies)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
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

            if (topRated.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = stringResource(R.string.home_top_rated_movies)
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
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

            // DYNAMIC XTREAM MOVIE CATEGORIES
            itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp)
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

        // 2-COLUMN GLASS MODAL CATEGORY BROWSER DIALOG
        if (showCategoriesPopup) {
            MeemTvCategoryBrowserDialog(
                title = stringResource(R.string.home_all_movie_categories),
                categories = movieCategories,
                countProvider = { catId ->
                    categoryCounts[catId] ?: categoryCounts[catId.trim()] ?: viewModel.getCategoryCount(catId)
                },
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
            .padding(vertical = 6.dp)
            .suppressParentVerticalScroll()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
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
    movie: Movie,
    onClick: () -> Unit,
    trendingViewsCount: Long? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = remember(movie.streamIcon, movie.backdropUrl) {
        movie.streamIcon?.takeIf { it.isNotBlank() } ?: movie.backdropUrl?.takeIf { it.isNotBlank() }
    }
    val cleanTitle = remember(movie.name) { resolveCardDisplayTitle(movie.name) }
    val qualityTag = remember(movie.name) { extractQualityTag(movie.name) }
    val languageTag = remember(movie.name) { extractLanguageTag(movie.name) }
    val yearTag = remember(movie.releaseDate) { movie.releaseDate?.take(4)?.takeIf { it.length == 4 } }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(150),
        label = "posterScale"
    )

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
                    val base = Modifier.border(2.dp, AppColors.Brand, RoundedCornerShape(16.dp))
                    if (DeviceRenderProfile.isReducedTier()) {
                        base
                    } else {
                        Modifier
                            .shadow(14.dp, RoundedCornerShape(16.dp), ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                            .then(base)
                    }
                } else {
                    Modifier.border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
                }
            )
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.CanvasElevated)
    ) {
        // Pure unobstructed 2:3 artwork — zero-subcomposition downsampled AsyncImage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(AppColors.Surface)
        ) {
            MeemFastImage(
                url = posterUrl,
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
                if (movie.rating > 0) {
                    InlineMetaPill(
                        text = String.format(java.util.Locale.US, "★ %.1f", movie.rating),
                        inverted = isFocused
                    )
                }
                if (yearTag != null) {
                    InlineMetaPill(text = yearTag, inverted = isFocused)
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
private fun TvSeeMorePosterCard(
    title: String? = null,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val displayTitle = title ?: stringResource(R.string.action_see_more)
    val displaySubtitle = subtitle ?: stringResource(R.string.action_browse_all)
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(150),
        label = "seeMorePosterScale"
    )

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
                    Modifier
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = MovieTheme.PrimaryTeal,
                            spotColor = MovieTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.dp,
                            color = MovieTheme.PrimaryTeal,
                            shape = RoundedCornerShape(16.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = MovieTheme.PrimaryTeal.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (isFocused) Brush.verticalGradient(
                    listOf(MovieTheme.PrimaryTeal.copy(alpha = 0.25f), Color(0xFF131822))
                ) else Brush.verticalGradient(
                    listOf(Color(0xFF1A2230), Color(0xFF111620))
                )
            )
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
                .height(64.dp)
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

    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val validCwArtwork = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val progress = remember(history.lastPositionMs, history.durationMs) {
        if (history.durationMs > 0L) {
            (history.lastPositionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0.02f, 1f)
        } else 0f
    }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(150),
        label = "cwMovieScale"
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
                            shape = RoundedCornerShape(16.dp),
                            ambientColor = AppColors.Brand,
                            spotColor = AppColors.Brand
                        )
                        .border(
                            width = 2.dp,
                            color = AppColors.Brand,
                            shape = RoundedCornerShape(16.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = AppColors.Outline,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.CanvasElevated)
    ) {
        // Pure unobstructed 16:9 artwork + bottom progress rail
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

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.5.dp),
                color = AppColors.Brand,
                trackColor = AppColors.Canvas.copy(alpha = 0.65f)
            )
        }

        // Fixed-height bottom-docked metadata footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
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
                    modifier = Modifier.height(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (qualityTag != null) {
                        InlineMetaPill(text = qualityTag, inverted = isFocused)
                    }
                    if (languageTag != null) {
                        InlineMetaPill(text = languageTag, inverted = isFocused, accent = true)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(if (isFocused) AppColors.Canvas.copy(alpha = 0.16f) else AppColors.BrandMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = if (isFocused) AppColors.Canvas else AppColors.Brand,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
