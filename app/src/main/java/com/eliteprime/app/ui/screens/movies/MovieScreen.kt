package com.eliteprime.app.ui.screens.movies

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.eliteprime.app.R
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import com.eliteprime.app.ui.components.MeemFastImage
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.ui.screens.home.MobileSeeMorePosterCard
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.tv.screens.TvMovieScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.HeroLanguagePrioritizer
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.ui.components.DynamicBrandCardsRow
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileMovieTheme {
    val Background: Color get() = AppColors.Canvas
    val PrimaryTeal: Color get() = AppColors.Brand
    val AccentCyan: Color get() = AppColors.BrandStrong
    val TextWhite: Color get() = AppColors.TextPrimary
    val TextMuted: Color get() = AppColors.TextSecondary
    val CategoryChipBg: Color get() = AppColors.Surface
}

private data class MobileMovieHeroDetails(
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
    val movie: Movie
)

private fun Movie.toMobileHeroDetails(): MobileMovieHeroDetails {
    val cleaned = cleanStreamName(name)
    return MobileMovieHeroDetails(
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
        movie = this
    )
}

@Composable
fun MovieScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit = onNavigateToSearch,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit = onNavigateToSearch,
    onMovieClick: (Movie) -> Unit,
    onPlayMovie: (Movie) -> Unit = {},
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
    onVodBrandClick: (String) -> Unit = {},
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    viewModel: MovieViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()

    if (isTv) {
        TvMovieScreen(
            onBack = onBack,
            onMovieClick = onMovieClick,
            onCategoryClick = onCategoryClick,
            onVodBrandClick = onVodBrandClick,
            onDynamicBrandCardClick = onDynamicBrandCardClick,
            onNavigateToLive = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onResumeHistoryItem = onResumeHistoryItem,
            viewModel = viewModel
        )
    } else {
        MobileMovieScreenContent(
            onBack = onBack,
            onNavigateToHome = onNavigateToHome,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToLiveTv = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = onNavigateToFavorites,
            onMovieClick = onMovieClick,
            onPlayMovie = onPlayMovie,
            onCategoryClick = onCategoryClick,
            onVodBrandClick = onVodBrandClick,
            onDynamicBrandCardClick = onDynamicBrandCardClick,
            onResumeHistoryItem = onResumeHistoryItem,
            viewModel = viewModel
        )
    }
}

@Composable
private fun MobileMovieScreenContent(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onPlayMovie: (Movie) -> Unit = {},
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onVodBrandClick: (String) -> Unit,
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit,
    onResumeHistoryItem: (PlaybackHistory) -> Unit,
    viewModel: MovieViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity

    BackHandler {
        onBack()
    }

    val scrollState = rememberLazyListState()
    var showCategoriesPopup by remember { mutableStateOf(false) }

    val recentlyAdded by viewModel.recentlyAddedMovies.collectAsState()
    val heroMovies by viewModel.heroMovies.collectAsState()
    val trendingMovies by viewModel.trendingOnAppMovies.collectAsState()
    val topRated by viewModel.topRatedMovies.collectAsState()
    val categoryRows by viewModel.movieCategoryRows.collectAsState()
    val movieCategories by viewModel.movieCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingMovies.collectAsState()
    val vodBrandCounts by viewModel.vodBrandCounts.collectAsState()
    val heroLogoUrls by viewModel.heroLogoUrls.collectAsState()

    // --- MOBILE HERO POOL (Prioritizes Arabic & English categories over Kurdish/other languages) ---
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
            .map { it.toMobileHeroDetails() }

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

    var currentHeroIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(eligibleBannerItems.size) {
        if (eligibleBannerItems.size > 1) {
            while (isActive) {
                delay(10000)
                currentHeroIndex = (currentHeroIndex + 1) % eligibleBannerItems.size
            }
        }
    }

    val safeHeroIndex = if (eligibleBannerItems.isNotEmpty()) currentHeroIndex % eligibleBannerItems.size else 0
    val currentHero = remember(eligibleBannerItems, safeHeroIndex) {
        eligibleBannerItems.getOrNull(safeHeroIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val syncFailedMsg = stringResource(R.string.sync_failed_toast)

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    MeemMobileRailScaffold(
        activeTab = MobileNavTab.MOVIES,
        onTabSelected = { tab ->
            when (tab) {
                MobileNavTab.HOME -> onNavigateToHome()
                MobileNavTab.LIVE -> onNavigateToLiveTv()
                MobileNavTab.RADAR -> onNavigateToRadar()
                MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                MobileNavTab.MOVIES -> {}
                MobileNavTab.SERIES -> onNavigateToSeries()
                MobileNavTab.MY_AREA -> onNavigateToFavorites()
                MobileNavTab.SEARCH -> onNavigateToSearch()
            }
        },
        onNavigateToSearch = onNavigateToSearch,
        onNavigateToSettings = onNavigateToSettings,
        onSyncClick = {
            Toast.makeText(context, syncStartedMsg, Toast.LENGTH_SHORT).show()
            viewModel.syncCatalog { success ->
                Toast.makeText(
                    context,
                    if (success) syncSuccessMsg else syncFailedMsg,
                    Toast.LENGTH_SHORT
                ).show()
            }
        },
        isSyncing = isSyncing
    ) {
        LazyColumn(
            state = scrollState,
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas),
            contentPadding = PaddingValues(
                top = if (isPortrait) 8.dp else 12.dp,
                bottom = 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. ASYMMETRIC EDITORIAL HERO STAGE
            item(key = "mobile_movie_hero_stage") {
                if (isPortrait && eligibleBannerItems.isNotEmpty()) {
                    MeemPortraitHeroCarousel(
                        items = eligibleBannerItems,
                        key = { "movie_hero_${it.movie.id}" }
                    ) { hero ->
                        LaunchedEffect(hero.movie.id) {
                            viewModel.resolveHeroLogo(
                                movieId = hero.movie.id,
                                rawTitle = hero.rawTitle,
                                knownTmdbId = hero.movie.tmdbId.takeIf { it > 0L }?.toInt()
                            )
                        }
                        MeemPortraitEditorialHeroStage(
                            title = hero.cleanTitle,
                            overview = hero.overview,
                            posterUrl = hero.posterUrl,
                            backdropUrl = hero.backdropUrl,
                            rating = hero.voteAverage,
                            qualityTag = hero.qualityTag,
                            year = hero.year,
                            eyebrow = stringResource(R.string.nav_movies),
                            tmdbLogoUrl = heroLogoUrls[hero.movie.id]
                        ) {
                            MobilePrimaryButton(
                                text = stringResource(R.string.action_play_now),
                                icon = Icons.Default.PlayArrow,
                                modifier = Modifier.weight(1f),
                                onClick = { onPlayMovie(hero.movie) }
                            )
                            MobileSecondaryButton(
                                text = stringResource(R.string.action_details),
                                icon = Icons.Default.Info,
                                modifier = Modifier.weight(1f),
                                onClick = { onMovieClick(hero.movie) }
                            )
                        }
                    }
                } else if (currentHero != null) {
                    val hero = currentHero
                    LaunchedEffect(hero.movie.id) {
                        viewModel.resolveHeroLogo(
                            movieId = hero.movie.id,
                            rawTitle = hero.rawTitle,
                            knownTmdbId = hero.movie.tmdbId.takeIf { it > 0L }?.toInt()
                        )
                    }
                    var localFav by remember(hero.movie.id) { mutableStateOf(hero.movie.isFavorite) }
                    com.eliteprime.app.ui.components.MeemDynamicHeroSection(
                        title = hero.cleanTitle,
                        backdropUrl = hero.backdropUrl ?: hero.posterUrl,
                        statusBadge = stringResource(R.string.nav_movies),
                        subtitle = hero.overview,
                        tmdbLogoUrl = heroLogoUrls[hero.movie.id],
                        isInWatchlist = localFav,
                        onWatchNow = { onPlayMovie(hero.movie) },
                        onToggleWatchlist = {
                            localFav = !localFav
                            viewModel.toggleFavorite(hero.movie)
                        },
                        onDetails = { onMovieClick(hero.movie) },
                        isTv = false,
                        heroHeight = 290.dp,
                        totalSlides = eligibleBannerItems.size,
                        activeSlideIndex = safeHeroIndex,
                        rating = hero.voteAverage,
                        year = hero.year,
                        qualityTag = hero.qualityTag,
                        genre = hero.genre,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 2. CATEGORY BROWSER TRIGGER BAR (replaces flat chip strip -> modal bottom sheet)
            if (movieCategories.isNotEmpty()) {
                item(key = "mobile_movie_category_browser_trigger") {
                    MeemCategoryBrowserTriggerBar(
                        title = stringResource(R.string.home_movie_categories),
                        categoriesCount = movieCategories.size,
                        onOpenBrowser = { showCategoriesPopup = true },
                        isTv = false,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            // 2.5 BROWSE MOVIES BY BRAND SHELF (Cloudflare Movies surface cards with offline fallback)
            item(key = "mobile_browse_movies_by_brand_shelf") {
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
                        isTv = false,
                        horizontalPadding = 16.dp,
                        cardWidth = 160.dp
                    )
                } else if (!isKidsProfile) {
                    BrowseMoviesByBrandShelf(
                        brandCounts = vodBrandCounts,
                        onBrandClick = onVodBrandClick,
                        isTv = false
                    )
                }
            }

            // 3. WEEKLY TRENDING MOVIES — 16:9 Editorial Landscape Cards
            if (trendingMovies.isNotEmpty()) {
                item(key = "mobile_trending_movies_row") {
                    MobileMovieSectionHeader(title = stringResource(R.string.trending_row_movies_title)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(trendingMovies, key = { _, entry -> "trend_movie_${entry.media.id}" }) { _, entry ->
                                val movie = entry.media
                                val rating = if (movie.rating > 0) String.format(java.util.Locale.US, "%.1f", movie.rating) else null
                                MeemMobileEditorialLandscapeCard(
                                    rawTitle = movie.name,
                                    artworkUrl = movie.streamIcon?.takeIf { it.isNotBlank() } ?: movie.backdropUrl,
                                    rating = rating,
                                    trendingViewsCount = entry.viewsCount,
                                    isFavorite = movie.isFavorite,
                                    onClick = { onMovieClick(movie) },
                                    onToggleFavorite = { viewModel.toggleFavorite(movie) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. CONTINUE WATCHING (directly below Trending Now)
            if (continueWatching.isNotEmpty()) {
                item(key = "mobile_continue_watching_movies_row") {
                    MobileMovieSectionHeader(title = stringResource(R.string.home_continue_watching)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(
                                continueWatching,
                                key = { idx, h -> "m_cw_${h.type}_${h.streamId}_$idx" }
                            ) { _, history ->
                                MobileMovieContinueCard(
                                    history = history,
                                    onClick = { onResumeHistoryItem(history) }
                                )
                            }
                        }
                    }
                }
            }

            // 5. RECENTLY ADDED MOVIES (directly below Continue Watching)
            if (recentlyAdded.isNotEmpty()) {
                item(key = "mobile_recently_added_movies_row") {
                    MobileMovieSectionHeader(title = stringResource(R.string.home_recently_added_movies)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(recentlyAdded, key = { _, m -> m.id }) { _, movie ->
                                val rating = if (movie.rating > 0) String.format(java.util.Locale.US, "%.1f", movie.rating) else null
                                MobilePosterCardWithTag(
                                    title = movie.name,
                                    posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                    rating = rating,
                                    year = movie.releaseDate?.take(4),
                                    onClick = { onMovieClick(movie) },
                                    isFavorite = movie.isFavorite,
                                    onToggleFavorite = { viewModel.toggleFavorite(movie) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. TOP RATED MOVIES
            if (topRated.isNotEmpty()) {
                item(key = "mobile_top_rated_movies_row") {
                    MobileMovieSectionHeader(title = stringResource(R.string.home_top_rated_movies)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(topRated, key = { _, m -> m.id }) { _, movie ->
                                val rating = if (movie.rating > 0) String.format(java.util.Locale.US, "%.1f", movie.rating) else null
                                MobilePosterCardWithTag(
                                    title = movie.name,
                                    posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                    rating = rating,
                                    year = movie.releaseDate?.take(4),
                                    onClick = { onMovieClick(movie) },
                                    isFavorite = movie.isFavorite,
                                    onToggleFavorite = { viewModel.toggleFavorite(movie) }
                                )
                            }
                        }
                    }
                }
            }

            // 7+. DYNAMIC XTREAM MOVIE CATEGORIES
            itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    MobileMovieSectionHeader(
                        title = categoryRow.categoryName,
                        onSeeAllClick = { onCategoryClick(categoryRow.categoryId, categoryRow.categoryName) }
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            val itemsToShow = categoryRow.items.take(30)
                            itemsIndexed(itemsToShow, key = { _, m -> m.id }) { _, movie ->
                                val rating = if (movie.rating > 0) String.format(java.util.Locale.US, "%.1f", movie.rating) else null
                                MobilePosterCardWithTag(
                                    title = movie.name,
                                    posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                    rating = rating,
                                    year = movie.releaseDate?.take(4),
                                    onClick = { onMovieClick(movie) },
                                    isFavorite = movie.isFavorite,
                                    onToggleFavorite = { viewModel.toggleFavorite(movie) }
                                )
                            }
                            item {
                                MobileSeeMorePosterCard(
                                    title = stringResource(R.string.action_see_more),
                                    subtitle = categoryRow.categoryName,
                                    width = 114.dp,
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
    }

    // MODAL CATEGORY BROWSER BOTTOM SHEET
    if (showCategoriesPopup) {
        MeemMobileCategoryBottomSheet(
            title = stringResource(R.string.home_all_movie_categories),
            categories = movieCategories,
            countProvider = { catId -> viewModel.getCategoryCount(catId) },
            onDismiss = { showCategoriesPopup = false },
            onCategoryClick = { catId, catName ->
                showCategoriesPopup = false
                onCategoryClick(catId, catName)
            }
        )
    }
}

// ============================================================================
// MOBILE HELPER COMPONENTS FOR MOVIES
// ============================================================================

@Composable
private fun MobileMovieHeroBadges(hero: MobileMovieHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = MobileMovieTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, MobileMovieTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MobileMovieTheme.PrimaryTeal,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = MobileMovieTheme.PrimaryTeal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(3.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Text(
                text = hero.qualityTag,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        hero.year?.let { yr ->
            Text(
                text = yr,
                color = MobileMovieTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MobileMovieSectionHeader(
    title: String,
    onSeeAllClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (onSeeAllClick != null) {
                Surface(
                    onClick = onSeeAllClick,
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = BorderStroke(1.dp, AppColors.Outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_show_all),
                            color = AppColors.Brand,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = stringResource(R.string.action_show_all),
                            tint = AppColors.Brand,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }
        content()
    }
}

@Composable
private fun MobileTop10MovieCategoriesRow(
    categories: List<Category>,
    viewModel: MovieViewModel,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onShowAllClick: () -> Unit
) {
    val top10Categories = remember(categories) { categories.take(10) }

    MobileMovieSectionHeader(title = stringResource(R.string.home_movie_categories)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // First item: Prominent Show All Action Button
            item {
                Surface(
                    onClick = onShowAllClick,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MobileMovieTheme.PrimaryTeal.copy(alpha = 0.22f),
                    border = BorderStroke(1.5.dp, MobileMovieTheme.PrimaryTeal)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = MobileMovieTheme.PrimaryTeal,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_show_all),
                            color = MobileMovieTheme.PrimaryTeal,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            itemsIndexed(top10Categories, key = { _, cat -> cat.id }) { _, category ->
                val count = remember(category.categoryId) {
                    viewModel.getCategoryCount(category.categoryId)
                }

                Box(
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161F2E))
                        .border(BorderStroke(1.dp, Color(0xFF2E3E56)), RoundedCornerShape(10.dp))
                        .clickable { onCategoryClick(category.categoryId, category.categoryName) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = category.categoryName,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MobileMovieTheme.PrimaryTeal.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$count",
                                    color = MobileMovieTheme.PrimaryTeal,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MobilePosterCardWithTag(
    title: String,
    posterUrl: String?,
    rating: String? = null,
    year: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trendingViewsCount: Long? = null
) {
    val context = LocalContext.current
    var showMenu by remember { mutableStateOf(false) }

    val cleanTitle = remember(title) { resolveCardDisplayTitle(title) }
    val languageTag = remember(title) { extractLanguageTag(title) }
    val qualityTag = remember(title) { extractQualityTag(title) }
    val validPosterUrl = remember(posterUrl) { posterUrl?.takeIf { it.isNotBlank() } }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .width(114.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AppColors.CanvasElevated)
                .border(1.dp, AppColors.Outline, RoundedCornerShape(14.dp))
                .pointerInput(title, isFavorite, onToggleFavorite) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = {
                            if (onToggleFavorite != null) {
                                showMenu = true
                            } else if (onLongClick != null) {
                                onLongClick()
                            }
                        }
                    )
                }
        ) {
            // Pure unobstructed 2:3 artwork — Ghost TV app logo fallback when missing/failed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(AppColors.Surface)
            ) {
                MeemFastImage(
                    url = validPosterUrl,
                    contentDescription = cleanTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    targetWidthPx = 300,
                    targetHeightPx = 450,
                    logoScale = 0.56f
                )
            }

            // Generous fixed-height bottom-docked metadata footer so rating/tags never clip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = AppColors.TextPrimary,
                    fontSize = 11.sp,
                    lineHeight = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!rating.isNullOrBlank()) {
                        InlineMetaPill(text = "★ $rating")
                    }
                    if (qualityTag != null) {
                        InlineMetaPill(text = qualityTag)
                    }
                    if (languageTag != null) {
                        InlineMetaPill(text = languageTag, accent = true)
                    }
                    if (trendingViewsCount != null && trendingViewsCount > 0L) {
                        InlineMetaPill(text = "🔥 $trendingViewsCount", accent = true)
                    }
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = AppColors.Live,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }

        if (onToggleFavorite != null) {
            val favRemovedMsg = stringResource(R.string.fav_removed)
            val favAddedMsg = stringResource(R.string.fav_added)
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(AppColors.SurfaceElevated)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add),
                            color = AppColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                            contentDescription = null,
                            tint = AppColors.Live,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onToggleFavorite()
                        val msg = if (isFavorite) favRemovedMsg else favAddedMsg
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

@Composable
private fun MobileMovieContinueCard(
    history: PlaybackHistory,
    onClick: () -> Unit
) {
    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val validArtworkUrl = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val progress = if (history.durationMs > 0) (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0.02f, 1f) else 0f

    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.CanvasElevated)
            .border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(AppColors.Surface)
        ) {
            MeemFastImage(
                url = validArtworkUrl,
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
                    .height(3.dp),
                color = AppColors.Brand,
                trackColor = AppColors.Canvas.copy(alpha = 0.65f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = AppColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    lineHeight = 14.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.height(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (qualityTag != null) InlineMetaPill(text = qualityTag)
                    if (languageTag != null) InlineMetaPill(text = languageTag, accent = true)
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(AppColors.BrandMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun MobileCategoriesPopupDialog(
    categories: List<Category>,
    viewModel: MovieViewModel,
    onDismiss: () -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 480.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141820),
            border = BorderStroke(1.dp, MobileMovieTheme.AccentCyan.copy(alpha = 0.5f)),
            tonalElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.home_all_movie_categories),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, categories.size),
                            color = MobileMovieTheme.TextMuted,
                            fontSize = 11.sp
                        )
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(categories, key = { _, cat -> cat.id }) { _, category ->
                        val count = remember(category.categoryId) {
                            viewModel.getCategoryCount(category.categoryId)
                        }

                        Surface(
                            onClick = {
                                onDismiss()
                                onCategoryClick(category.categoryId, category.categoryName)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = Color.White.copy(alpha = 0.06f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = MobileMovieTheme.PrimaryTeal,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = category.categoryName,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (count > 0) {
                                    Text(
                                        text = stringResource(R.string.home_movie_count, count),
                                        color = MobileMovieTheme.TextMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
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
