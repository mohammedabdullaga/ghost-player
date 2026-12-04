package com.eliteprime.app.ui.screens.series

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.screens.home.MobilePosterCardWithTag
import com.eliteprime.app.ui.screens.home.MobileSeeMorePosterCard
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.TvSeriesScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileSeriesTheme {
    val Background = Color(0xFF0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)
    val AccentCyan = Color(0xFF00E5FF)
    val TextMuted = Color(0xFFA0A5B5)
}

private data class MobileSeriesHeroDetails(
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

private fun Series.toMobileHeroDetails(): MobileSeriesHeroDetails {
    val cleaned = cleanStreamName(name)
    return MobileSeriesHeroDetails(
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

@Composable
fun SeriesScreen(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit = onNavigateToSearch,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToFavorites: () -> Unit = onNavigateToSearch,
    onSeriesClick: (Series) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    viewModel: SeriesViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()

    if (isTv) {
        TvSeriesScreen(
            onBack = onBack,
            onSeriesClick = onSeriesClick,
            onCategoryClick = onCategoryClick,
            onNavigateToLive = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onResumeHistoryItem = onResumeHistoryItem,
            viewModel = viewModel
        )
    } else {
        MobileSeriesScreenContent(
            onBack = onBack,
            onNavigateToHome = onNavigateToHome,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToLiveTv = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToFavorites = onNavigateToFavorites,
            onSeriesClick = onSeriesClick,
            onCategoryClick = onCategoryClick,
            onResumeHistoryItem = onResumeHistoryItem,
            viewModel = viewModel
        )
    }
}

@Composable
private fun MobileSeriesScreenContent(
    onBack: () -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onSeriesClick: (Series) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onResumeHistoryItem: (PlaybackHistory) -> Unit,
    viewModel: SeriesViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity

    BackHandler {
        onBack()
    }

    val scrollState = rememberLazyListState()
    var showCategoriesPopup by remember { mutableStateOf(false) }

    val recentlyAdded by viewModel.recentlyAddedSeries.collectAsState()
    val trendingSeries by viewModel.trendingOnAppSeries.collectAsState()
    val topRated by viewModel.topRatedSeries.collectAsState()
    val categoryRows by viewModel.seriesCategoryRows.collectAsState()
    val seriesCategories by viewModel.seriesCategories.collectAsState()
    val continueWatching by viewModel.continueWatchingSeries.collectAsState()

    // --- MOBILE HERO POOL (STRICT: ONLY SERIES WITH PLOT INFO) ---
    val eligibleBannerItems: List<MobileSeriesHeroDetails> = remember(recentlyAdded, topRated, categoryRows) {
        (recentlyAdded + topRated + categoryRows.flatMap { it.items })
            .map { it.toMobileHeroDetails() }
            .filter { item ->
                val hasArtwork = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
                val hasTitle = item.cleanTitle.isNotBlank()
                val hasPlotInfo = !item.overview.isNullOrBlank() && item.overview.trim().length > 10
                hasArtwork && hasTitle && hasPlotInfo
            }
            .distinctBy { it.cleanTitle }
            .shuffled()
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

    val currentHero: MobileSeriesHeroDetails? = remember(eligibleBannerItems, currentHeroIndex) {
        eligibleBannerItems.getOrNull(currentHeroIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    // SINGLE SEQUENTIAL LAZYCOLUMN (No vertical absolute overlap)
    LazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            .background(MobileSeriesTheme.Background),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. MOBILE TOP NAVIGATION BAR IN LANDSCAPE (Ensures navbar is visible so user can navigate anywhere)
        if (!isPortrait) {
            item {
                val isSyncing by viewModel.isSyncing.collectAsState()
                val syncStartedMsg = stringResource(R.string.sync_started_toast)
                val syncSuccessMsg = stringResource(R.string.sync_success_toast)
                val syncFailedMsg = stringResource(R.string.sync_failed_toast)
                MobileTopBar(
                    activeTab = MobileNavTab.SERIES,
                    isScrolled = !isTopScrolled.value,
                    onTabSelected = { tab ->
                        when (tab) {
                            MobileNavTab.HOME -> onNavigateToHome()
                            MobileNavTab.LIVE -> onNavigateToLiveTv()
                            MobileNavTab.RADAR -> onNavigateToRadar()
                            MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                            MobileNavTab.MOVIES -> onNavigateToMovies()
                            MobileNavTab.SERIES -> {}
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
            if (isPortrait) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .background(Color(0xFF0B0E14))
                ) {
                    currentHero?.let { hero ->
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

                            MobileSeriesHeroBadges(hero = hero)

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
                                    text = stringResource(R.string.action_watch_series),
                                    icon = Icons.Default.PlayArrow,
                                    onClick = { onSeriesClick(hero.series) }
                                )

                                MobileSecondaryButton(
                                    text = stringResource(R.string.action_details),
                                    icon = Icons.Default.Info,
                                    onClick = { onSeriesClick(hero.series) }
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
                    currentHero?.let { hero ->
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

                            MobileSeriesHeroBadges(hero = hero)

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
                                    text = stringResource(R.string.action_watch_series),
                                    icon = Icons.Default.PlayArrow,
                                    onClick = { onSeriesClick(hero.series) }
                                )

                                MobileSecondaryButton(
                                    text = stringResource(R.string.action_details),
                                    icon = Icons.Default.Info,
                                    onClick = { onSeriesClick(hero.series) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2.5 WEEKLY TRENDING SERIES ON APP
        if (trendingSeries.isNotEmpty()) {
            item(key = "mobile_trending_series_row") {
                MobileSeriesSectionHeader(title = stringResource(R.string.trending_row_series_title)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(trendingSeries, key = { _, entry -> "trend_series_${entry.media.id}" }) { _, entry ->
                            val series = entry.media
                            val rating = if (series.rating > 0) String.format("%.1f", series.rating) else null
                            MobilePosterCardWithTag(
                                title = series.name,
                                posterUrl = series.cover ?: series.backdropUrl,
                                rating = rating,
                                year = series.releaseDate?.take(4),
                                onClick = { onSeriesClick(series) },
                                isFavorite = series.isFavorite,
                                onToggleFavorite = { viewModel.toggleFavorite(series) },
                                trendingViewsCount = entry.viewsCount
                            )
                        }
                    }
                }
            }
        }

        // 3. ROW 1 (IMMEDIATE FIRST SHELF BELOW HERO): Recently Added Series
        if (recentlyAdded.isNotEmpty()) {
            item {
                MobileSeriesSectionHeader(title = stringResource(R.string.home_recently_added_series)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(recentlyAdded, key = { _, s -> s.id }) { _, series ->
                            val rating = if (series.rating > 0) String.format("%.1f", series.rating) else null
                            MobilePosterCardWithTag(
                                title = series.name,
                                posterUrl = series.cover ?: series.backdropUrl,
                                rating = rating,
                                year = series.releaseDate?.take(4),
                                onClick = { onSeriesClick(series) },
                                isFavorite = series.isFavorite,
                                onToggleFavorite = { viewModel.toggleFavorite(series) }
                            )
                        }
                    }
                }
            }
        }

        // 4. ROW 2: "باقات المسلسلات" (CATEGORY CHIPS ROW)
        if (seriesCategories.isNotEmpty()) {
            item {
                MobileTop10SeriesCategoriesRow(
                    categories = seriesCategories,
                    viewModel = viewModel,
                    onCategoryClick = { catId, catName -> onCategoryClick(catId, catName) },
                    onShowAllClick = { showCategoriesPopup = true }
                )
            }
        }

        // 6. Top Rated Series WITH TITLE TAGS
        if (topRated.isNotEmpty()) {
            item {
                MobileSeriesSectionHeader(title = stringResource(R.string.home_top_rated_series)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(topRated, key = { _, s -> s.id }) { _, series ->
                            val rating = if (series.rating > 0) String.format("%.1f", series.rating) else null
                            MobilePosterCardWithTag(
                                title = series.name,
                                posterUrl = series.cover ?: series.backdropUrl,
                                rating = rating,
                                year = series.releaseDate?.take(4),
                                onClick = { onSeriesClick(series) },
                                isFavorite = series.isFavorite,
                                onToggleFavorite = { viewModel.toggleFavorite(series) }
                            )
                        }
                    }
                }
            }
        }

        // 7. Continue Watching
        if (continueWatching.isNotEmpty()) {
            item {
                MobileSeriesSectionHeader(title = stringResource(R.string.home_continue_watching)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(continueWatching, key = { _, h -> h.id }) { _, history ->
                            MobileSeriesContinueCard(
                                history = history,
                                onClick = { onResumeHistoryItem(history) }
                            )
                        }
                    }
                }
            }
        }

        // 8+. DYNAMIC XTREAM SERIES CATEGORIES
        itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
            if (categoryRow.items.isNotEmpty()) {
                MobileSeriesSectionHeader(
                    title = categoryRow.categoryName,
                    onSeeAllClick = { onCategoryClick(categoryRow.categoryId, categoryRow.categoryName) }
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        val itemsToShow = categoryRow.items.take(30)
                        itemsIndexed(itemsToShow, key = { _, s -> s.id }) { _, series ->
                            val rating = if (series.rating > 0) String.format("%.1f", series.rating) else null
                            MobilePosterCardWithTag(
                                title = series.name,
                                posterUrl = series.cover ?: series.backdropUrl,
                                rating = rating,
                                year = series.releaseDate?.take(4),
                                onClick = { onSeriesClick(series) },
                                isFavorite = series.isFavorite,
                                onToggleFavorite = { viewModel.toggleFavorite(series) }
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
        MobileSeriesCategoriesPopupDialog(
            categories = seriesCategories,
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
// MOBILE HELPER COMPONENTS FOR SERIES
// ============================================================================

@Composable
private fun MobileSeriesHeroBadges(hero: MobileSeriesHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = MobileSeriesTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, MobileSeriesTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MobileSeriesTheme.PrimaryTeal,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = MobileSeriesTheme.PrimaryTeal,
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
                color = MobileSeriesTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MobileSeriesSectionHeader(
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
                .padding(horizontal = 20.dp, vertical = 4.dp)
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
                        .background(MobileSeriesTheme.AccentCyan, RoundedCornerShape(2.dp))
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
                        color = MobileSeriesTheme.AccentCyan,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = stringResource(R.string.action_show_all),
                        tint = MobileSeriesTheme.AccentCyan,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        content()
    }
}

@Composable
private fun MobileTop10SeriesCategoriesRow(
    categories: List<Category>,
    viewModel: SeriesViewModel,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    onShowAllClick: () -> Unit
) {
    val top10Categories = remember(categories) { categories.take(10) }

    MobileSeriesSectionHeader(title = stringResource(R.string.home_series_categories)) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // First item: Prominent Show All Action Button
            item {
                Surface(
                    onClick = onShowAllClick,
                    modifier = Modifier.height(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = MobileSeriesTheme.PrimaryTeal.copy(alpha = 0.22f),
                    border = BorderStroke(1.5.dp, MobileSeriesTheme.PrimaryTeal)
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
                            tint = MobileSeriesTheme.PrimaryTeal,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_show_all),
                            color = MobileSeriesTheme.PrimaryTeal,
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
                                    .background(MobileSeriesTheme.PrimaryTeal.copy(alpha = 0.18f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$count",
                                    color = MobileSeriesTheme.PrimaryTeal,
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
private fun MobileSeriesContinueCard(
    history: PlaybackHistory,
    onClick: () -> Unit
) {
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }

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

        // 4K Ultra HD Badge / Quality Tag on top-start
        QualityBadge(
            qualityTag = qualityTag,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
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
            Row(
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (languageTag != null) {
                    Surface(
                        color = Color(0xFFA855F7),
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Text(
                            text = languageTag,
                            color = Color.Black,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = cleanTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val progress = if (history.durationMs > 0) history.lastPositionMs.toFloat() / history.durationMs else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp),
            color = MobileSeriesTheme.PrimaryTeal,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
    }
}

@Composable
private fun MobileSeriesCategoriesPopupDialog(
    categories: List<Category>,
    viewModel: SeriesViewModel,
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
            border = BorderStroke(1.dp, MobileSeriesTheme.AccentCyan.copy(alpha = 0.5f)),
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
                            text = stringResource(R.string.home_all_series_categories),
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_categories_available, categories.size),
                            color = MobileSeriesTheme.TextMuted,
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
                                        tint = MobileSeriesTheme.PrimaryTeal,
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
                                        text = stringResource(R.string.home_series_count, count),
                                        color = MobileSeriesTheme.TextMuted,
                                        fontSize = 11.sp,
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
}
