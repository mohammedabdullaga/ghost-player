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
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.ui.screens.home.MobileSeeMorePosterCard
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.tv.screens.TvMovieScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileMovieTheme {
    val Background = Color(0xFF0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)
    val AccentCyan = Color(0xFF00E5FF)
    val TextWhite = Color(0xFFFFFFFF)
    val TextMuted = Color(0xFFA0A5B5)
    val CategoryChipBg = Color(0xFF1E2430)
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
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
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
            onCategoryClick = onCategoryClick,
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
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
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
    val trendingMovies by viewModel.trendingOnAppMovies.collectAsState()
    val topRated by viewModel.topRatedMovies.collectAsState()
    val categoryRows by viewModel.movieCategoryRows.collectAsState()
    val movieCategories by viewModel.movieCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingMovies.collectAsState()

    // --- MOBILE HERO POOL ---
    val eligibleBannerItems = remember(recentlyAdded, topRated, categoryRows) {
        val candidates = (recentlyAdded + topRated + categoryRows.flatMap { it.items })
            .map { it.toMobileHeroDetails() }
            .filter { item ->
                val hasArtwork = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
                val hasTitle = item.cleanTitle.isNotBlank()
                hasArtwork && hasTitle
            }
            .distinctBy { it.cleanTitle }

        val withOverview = candidates.filter { !it.overview.isNullOrBlank() && it.overview.trim().length > 5 }
        if (withOverview.isNotEmpty()) withOverview.shuffled() else candidates.shuffled()
    }

    var currentHeroIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(eligibleBannerItems) {
        if (eligibleBannerItems.isNotEmpty()) {
            while (isActive) {
                delay(10000)
                currentHeroIndex = (currentHeroIndex + 1) % eligibleBannerItems.size
            }
        }
    }

    val currentHero = remember(eligibleBannerItems, currentHeroIndex) {
        eligibleBannerItems.getOrNull(currentHeroIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    // SINGLE SEQUENTIAL LAZYCOLUMN (Tight list spacing, no vertical overlap)
    LazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            .background(MobileMovieTheme.Background),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. MOBILE TOP NAVIGATION BAR IN LANDSCAPE (Ensures navbar is visible so user can navigate anywhere)
        if (!isPortrait) {
            item {
                val isSyncing by viewModel.isSyncing.collectAsState()
                val syncStartedMsg = stringResource(R.string.sync_started_toast)
                val syncSuccessMsg = stringResource(R.string.sync_success_toast)
                val syncFailedMsg = stringResource(R.string.sync_failed_toast)
                MobileTopBar(
                    activeTab = MobileNavTab.MOVIES,
                    isScrolled = !isTopScrolled.value,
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
                    isSyncing = isSyncing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 2.dp)
                )
            }
        }

        // 2. HERO COMPACT SECTION (320dp in Portrait matches Home, 210dp in Landscape)
        item {
            if (currentHero != null) {
                if (isPortrait) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .background(Color(0xFF0B0E14))
                    ) {
                        currentHero.let { hero ->
                            SubcomposeAsyncImage(
                                model = hero.backdropUrl ?: hero.posterUrl,
                                contentDescription = hero.cleanTitle,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize(),
                                loading = { ShimmerBox(Modifier.fillMaxSize()) },
                                error = { ShimmerBox(Modifier.fillMaxSize()) }
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(80.dp)
                                    .align(Alignment.TopCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color(0xCC0B0E14),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color(0x880B0E14),
                                                Color(0xEE0B0E14),
                                                Color(0xFF0B0E14)
                                            ),
                                            startY = 120f
                                        )
                                    )
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = hero.cleanTitle,
                                    style = TextStyle(
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.9f),
                                            offset = Offset(1f, 1f),
                                            blurRadius = 6f
                                        )
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                MobileMovieHeroBadges(hero = hero)

                                if (!hero.overview.isNullOrBlank()) {
                                    Text(
                                        text = hero.overview,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = Color(0xFFC0C4CC),
                                            textAlign = TextAlign.Center
                                        ),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.5.sp,
                                        lineHeight = 15.sp
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    MobilePrimaryButton(
                                        text = stringResource(R.string.action_play_now),
                                        icon = Icons.Default.PlayArrow,
                                        onClick = { onMovieClick(hero.movie) }
                                    )

                                    MobileSecondaryButton(
                                        text = stringResource(R.string.action_details),
                                        icon = Icons.Default.Info,
                                        onClick = { onMovieClick(hero.movie) }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .background(Color(0xFF0B0E14))
                    ) {
                        currentHero.let { hero ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .fillMaxHeight()
                                    .align(Alignment.CenterEnd)
                            ) {
                                SubcomposeAsyncImage(
                                    model = hero.backdropUrl ?: hero.posterUrl,
                                    contentDescription = hero.cleanTitle,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize(),
                                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                                    error = { ShimmerBox(Modifier.fillMaxSize()) }
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.horizontalGradient(
                                                colors = listOf(
                                                    Color(0xFF0B0E14),
                                                    Color(0xF00B0E14),
                                                    Color(0x660B0E14),
                                                    Color.Transparent
                                                ),
                                                startX = 0f,
                                                endX = 350f
                                            )
                                        )
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color(0x990B0E14),
                                                    Color(0xFF0B0E14)
                                                ),
                                                startY = 90f
                                            )
                                        )
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth(0.50f)
                                    .align(Alignment.CenterStart)
                                    .padding(start = 20.dp, top = 8.dp, bottom = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = hero.cleanTitle,
                                    style = TextStyle(
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = Shadow(
                                            color = Color.Black.copy(alpha = 0.85f),
                                            offset = Offset(1f, 1f),
                                            blurRadius = 4f
                                        )
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                MobileMovieHeroBadges(hero = hero)

                                if (!hero.overview.isNullOrBlank()) {
                                    Text(
                                        text = hero.overview,
                                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFC0C4CC)),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    MobilePrimaryButton(
                                        text = stringResource(R.string.action_play_now),
                                        icon = Icons.Default.PlayArrow,
                                        onClick = { onMovieClick(hero.movie) }
                                    )

                                    MobileSecondaryButton(
                                        text = stringResource(R.string.action_details),
                                        icon = Icons.Default.Info,
                                        onClick = { onMovieClick(hero.movie) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2.5 WEEKLY TRENDING MOVIES ON APP
        if (trendingMovies.isNotEmpty()) {
            item(key = "mobile_trending_movies_row") {
                MobileMovieSectionHeader(title = stringResource(R.string.trending_row_movies_title)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(trendingMovies, key = { _, entry -> "trend_movie_${entry.media.id}" }) { _, entry ->
                            val movie = entry.media
                            val rating = if (movie.rating > 0) String.format("%.1f", movie.rating) else null
                            MobilePosterCardWithTag(
                                title = movie.name,
                                posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                rating = rating,
                                year = movie.releaseDate?.take(4),
                                onClick = { onMovieClick(movie) },
                                isFavorite = movie.isFavorite,
                                onToggleFavorite = { viewModel.toggleFavorite(movie) },
                                trendingViewsCount = entry.viewsCount
                            )
                        }
                    }
                }
            }
        }

        // 3. ROW 1 (IMMEDIATE FIRST SHELF BELOW HERO): Recently Added Movies
        if (recentlyAdded.isNotEmpty()) {
            item {
                MobileMovieSectionHeader(title = stringResource(R.string.home_recently_added_movies)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(recentlyAdded, key = { _, m -> m.id }) { _, movie ->
                            val rating = if (movie.rating > 0) String.format("%.1f", movie.rating) else null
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

        // 4. ROW 2: "باقات الأفلام" (CATEGORY CHIPS ROW)
        if (movieCategories.isNotEmpty()) {
            item {
                MobileTop10MovieCategoriesRow(
                    categories = movieCategories,
                    viewModel = viewModel,
                    onCategoryClick = { catId, catName -> onCategoryClick(catId, catName) },
                    onShowAllClick = { showCategoriesPopup = true }
                )
            }
        }



        // 6. Top Rated Movies WITH TITLE TAGS
        if (topRated.isNotEmpty()) {
            item {
                MobileMovieSectionHeader(title = stringResource(R.string.home_top_rated_movies)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(topRated, key = { _, m -> m.id }) { _, movie ->
                            val rating = if (movie.rating > 0) String.format("%.1f", movie.rating) else null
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

        // 7. Continue Watching
        if (continueWatching.isNotEmpty()) {
            item {
                MobileMovieSectionHeader(title = stringResource(R.string.home_continue_watching)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(continueWatching, key = { _, h -> h.id }) { _, history ->
                            MobileMovieContinueCard(
                                history = history,
                                onClick = { onResumeHistoryItem(history) }
                            )
                        }
                    }
                }
            }
        }

        // 8+. DYNAMIC XTREAM MOVIE CATEGORIES
        itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
            if (categoryRow.items.isNotEmpty()) {
                MobileMovieSectionHeader(
                    title = categoryRow.categoryName,
                    onSeeAllClick = { onCategoryClick(categoryRow.categoryId, categoryRow.categoryName) }
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        val itemsToShow = categoryRow.items.take(30)
                        itemsIndexed(itemsToShow, key = { _, m -> m.id }) { _, movie ->
                            val rating = if (movie.rating > 0) String.format("%.1f", movie.rating) else null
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
                                width = 112.dp,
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

    // --- 4. POPUP CATEGORIES DIALOG ---
    if (showCategoriesPopup) {
        MobileCategoriesPopupDialog(
            categories = movieCategories,
            viewModel = viewModel,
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
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .then(
                    if (onSeeAllClick != null) Modifier.clickable { onSeeAllClick() }
                    else Modifier
                )
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .background(MobileMovieTheme.PrimaryTeal, RoundedCornerShape(2.dp))
                )
                Text(
                    text = title.uppercase(),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }

            if (onSeeAllClick != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_show_all),
                        color = MobileMovieTheme.PrimaryTeal,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.action_show_all),
                        tint = MobileMovieTheme.PrimaryTeal,
                        modifier = Modifier.size(13.dp)
                    )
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

    val cleanTitle = remember(title) { cleanStreamName(title) }
    val languageTag = remember(title) { extractLanguageTag(title) }
    val qualityTag = remember(title) { extractQualityTag(title) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .width(112.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF151B26))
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(Color(0xFF1E2430))
            ) {
                SubcomposeAsyncImage(
                    model = posterUrl,
                    contentDescription = cleanTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = { ShimmerBox(Modifier.fillMaxSize()) }
                )

                // 4K Ultra HD Badge / Quality Tag on top-start
                QualityBadge(
                    qualityTag = qualityTag,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                )

                if (!rating.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .align(Alignment.TopEnd)
                            .background(Color(0xBB000000), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "★ $rating",
                            color = Color(0xFF00E5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Favorite Badge
                if (isFavorite) {
                    Box(
                        modifier = Modifier
                            .padding(start = if (qualityTag != null) (if (qualityTag == "4K") 36.dp else 42.dp) else 4.dp, top = 4.dp)
                            .align(Alignment.TopStart)
                            .background(Color(0xCCFF4081), CircleShape)
                            .padding(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = Color.White,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }

                // Trending Fire Counter Badge (Bottom-Start)
                if (trendingViewsCount != null && trendingViewsCount > 0L) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xDD190E2E),
                        border = BorderStroke(1.dp, Color(0x99A855F7)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = "🔥 $trendingViewsCount",
                            color = Color(0xFFE9D5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Dedicated Centered Title Card Box with Language Tag anchored to corner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .background(Color(0xFF151B26)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (languageTag != null) 30.dp else 4.dp,
                            end = 4.dp,
                            top = 2.dp,
                            bottom = 2.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cleanTitle,
                        color = Color.White,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 12.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }

                // Static Language Tag anchored to bottom-start corner with inverted curvature
                if (languageTag != null) {
                    Surface(
                        color = Color(0xFFA855F7),
                        shape = RoundedCornerShape(bottomStart = 8.dp, topEnd = 6.dp),
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        Text(
                            text = languageTag,
                            color = Color.Black,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.5.dp)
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
                modifier = Modifier.background(Color(0xFF161C26))
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                            contentDescription = null,
                            tint = if (isFavorite) Color(0xFFFF5252) else Color(0xFFFF4081),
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
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }

    Box(
        modifier = Modifier
            .width(180.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() }
    ) {
        SubcomposeAsyncImage(
            model = history.backdropUrl ?: history.posterUrl,
            contentDescription = cleanTitle,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.88f),
            contentScale = ContentScale.Crop,
            loading = { ShimmerBox(Modifier.fillMaxSize()) },
            error = { ShimmerBox(Modifier.fillMaxSize()) }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                ),
            contentAlignment = Alignment.BottomStart
        ) {
            Text(
                text = cleanTitle,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(6.dp)
            )
        }

        val progress = if (history.durationMs > 0) history.lastPositionMs.toFloat() / history.durationMs else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp),
            color = MobileMovieTheme.PrimaryTeal,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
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
