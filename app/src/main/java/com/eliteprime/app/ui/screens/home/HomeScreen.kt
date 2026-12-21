package com.eliteprime.app.ui.screens.home

import android.app.Activity
import android.content.res.Configuration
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.screens.radar.CompactRadarMatchCard
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.TvHomeScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileTheme {
    val Background = Color(0xFF0B0E14)          // Deep Dark
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Teal
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan
    val TextMuted = Color(0xFFA0A5B5)           // Muted Gray
}

private data class MobileHeroDetails(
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

private fun Any.toMobileHeroDetails(): MobileHeroDetails? {
    return when (this) {
        is Movie -> {
            val cleaned = cleanStreamName(name)
            MobileHeroDetails(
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
            MobileHeroDetails(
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
            MobileHeroDetails(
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
            MobileHeroDetails(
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

@Composable
fun HomeScreen(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToContinueWatching: () -> Unit,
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
    val isTv = context.isTelevisionDevice()

    if (isTv) {
        TvHomeScreen(
            onNavigateToLive = onNavigateToLiveTv,
            onNavigateToRadar = onNavigateToRadar,
            onNavigateToCatchUp = onNavigateToCatchUp,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToTrending = onNavigateToTrending,
            onNavigateToContinueWatching = onNavigateToContinueWatching,
            onMovieClick = onMovieClick,
            onSeriesClick = onSeriesClick,
            onCategoryClick = onCategoryClick,
            onResumeHistoryItem = onResumeHistoryItem,
            onPlayMatchChannel = onPlayMatchChannel,
            onSearchTeam = onSearchTeam,
            onBrandClick = onBrandClick,
            viewModel = viewModel
        )
    } else {
        val configuration = LocalConfiguration.current
        if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            MobilePortraitHomeScreen(
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToLiveTv = onNavigateToLiveTv,
                onNavigateToRadar = onNavigateToRadar,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToTrending = onNavigateToTrending,
                onNavigateToDownloads = onNavigateToDownloads,
                onNavigateToContinueWatching = onNavigateToContinueWatching,
                onMovieClick = onMovieClick,
                onSeriesClick = onSeriesClick,
                onCategoryClick = onCategoryClick,
                onResumeHistoryItem = onResumeHistoryItem,
                onPlayMatchChannel = onPlayMatchChannel,
                onSearchTeam = onSearchTeam,
                onBrandClick = onBrandClick,
                viewModel = viewModel
            )
        } else {
            MobileHomeScreenContent(
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings,
                onNavigateToLiveTv = onNavigateToLiveTv,
                onNavigateToRadar = onNavigateToRadar,
                onNavigateToCatchUp = onNavigateToCatchUp,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToTrending = onNavigateToTrending,
                onNavigateToDownloads = onNavigateToDownloads,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToContinueWatching = onNavigateToContinueWatching,
                onMovieClick = onMovieClick,
                onSeriesClick = onSeriesClick,
                onCategoryClick = onCategoryClick,
                onResumeHistoryItem = onResumeHistoryItem,
                onPlayMatchChannel = onPlayMatchChannel,
                onSearchTeam = onSearchTeam,
                onBrandClick = onBrandClick,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun MobileHomeScreenContent(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToContinueWatching: () -> Unit,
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
    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val syncFailedMsg = stringResource(R.string.sync_failed_toast)
    val cwRemovedMsg = stringResource(R.string.fav_removed)
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        showExitDialog = true
    }

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()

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

    // --- MOBILE HERO POOL SELECTION & AUTO-SHUFFLE (STRICT: ONLY ITEMS WITH PLOT INFO) ---
    val eligibleHeroItems = remember(uiState.recentlyAdded, uiState.trendingMovies, uiState.continueWatching) {
        (uiState.recentlyAdded + uiState.trendingMovies + uiState.continueWatching)
            .mapNotNull { it.toMobileHeroDetails() }
            .filter { item ->
                val hasArtwork = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
                val hasTitle = item.cleanTitle.isNotBlank()
                val hasPlotInfo = !item.overview.isNullOrBlank() && item.overview.trim().length > 10
                hasArtwork && hasTitle && hasPlotInfo
            }
            .distinctBy { it.cleanTitle }
            .shuffled()
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    val isSyncing by viewModel.isSyncing.collectAsState()

    GhostMobileRailScaffold(
        activeTab = MobileNavTab.HOME,
        onTabSelected = { tab ->
            when (tab) {
                MobileNavTab.HOME -> {}
                MobileNavTab.LIVE -> onNavigateToLiveTv()
                MobileNavTab.RADAR -> onNavigateToRadar()
                MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                MobileNavTab.MOVIES -> onNavigateToMovies()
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
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

        // 1. SCROLLABLE ASYMMETRIC SPLIT EDITORIAL HERO CAROUSEL
        if (eligibleHeroItems.isNotEmpty()) {
            item(key = "home_hero_carousel") {
                GhostPortraitHeroCarousel(
                    items = eligibleHeroItems,
                    horizontalPadding = 16.dp,
                    key = { "${it.type}_${it.id}_${it.cleanTitle}" }
                ) { hero ->
                    GhostEditorialHeroStage(
                        title = hero.cleanTitle,
                        overview = hero.overview,
                        posterUrl = hero.posterUrl,
                        backdropUrl = hero.backdropUrl,
                        rating = hero.voteAverage,
                        qualityTag = hero.qualityTag,
                        year = hero.year,
                        genre = hero.genre,
                        eyebrow = if (hero.type == "series") stringResource(R.string.nav_series) else stringResource(R.string.nav_movies),
                        currentIndex = 0,
                        totalCount = 0,
                        isCompact = true
                    ) {
                        MobilePrimaryButton(
                            text = stringResource(R.string.action_play_now),
                            icon = Icons.Default.PlayArrow,
                            onClick = {
                                when (val item = hero.originalItem) {
                                    is Movie -> onMovieClick(item)
                                    is Series -> onSeriesClick(item)
                                }
                            }
                        )

                        MobileSecondaryButton(
                            text = stringResource(R.string.action_details),
                            icon = Icons.Default.Info,
                            onClick = {
                                when (val item = hero.originalItem) {
                                    is Movie -> onMovieClick(item)
                                    is Series -> onSeriesClick(item)
                                }
                            }
                        )
                    }
                }
            }
        }

        // 2. EXPLORE BY BRAND SHELF (16:9 Artwork Cards)
        item(key = "home_explore_by_brand_row") {
            ExploreByBrandShelf(
                onBrandClick = onBrandClick,
                isTv = false,
                horizontalPadding = 16.dp,
                cardWidth = 176.dp
            )
        }

        // 3.2 TOP EUROPEAN CLUBS MATCHES (Today & Tomorrow)
        if (uiState.topTeamMatches.isNotEmpty()) {
            item(key = "home_top_matches_row") {
                MobileSectionHeader(
                    title = stringResource(R.string.home_top_matches_title),
                    onClick = onNavigateToRadar
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        items(
                            uiState.topTeamMatches,
                            key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
                        ) { match ->
                            CompactRadarMatchCard(
                                match = match,
                                width = 232.dp,
                                showLeagueLabel = true,
                                onClick = { viewModel.onMatchClicked(match) }
                            )
                        }
                    }
                }
            }
        }

        // 3.5 WEEKLY TRENDING ON APP SHELF (Varied 16:9 Editorial Landscape Cards)
        if (uiState.appTrendingItems.isNotEmpty()) {
            item(key = "home_app_trending_row") {
                MobileSectionHeader(title = stringResource(R.string.trending_row_home_title)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        itemsIndexed(uiState.appTrendingItems, key = { idx, entry ->
                            when (val media = entry.media) {
                                is Movie -> "trend_m_${media.id}"
                                is Series -> "trend_s_${media.id}"
                                else -> "trend_$idx"
                            }
                        }) { _, entry ->
                            val item = entry.media
                            val title = when (item) {
                                is Movie -> item.name
                                is Series -> item.name
                                else -> ""
                            }
                            val artworkUrl = when (item) {
                                is Movie -> item.streamIcon?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                                is Series -> item.cover?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                                else -> null
                            }
                            val rating = when (item) {
                                is Movie -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                                is Series -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                                else -> null
                            }
                            val isFav = when (item) {
                                is Movie -> item.isFavorite
                                is Series -> item.isFavorite
                                else -> false
                            }

                            GhostMobileEditorialLandscapeCard(
                                rawTitle = title,
                                artworkUrl = artworkUrl,
                                rating = rating,
                                trendingViewsCount = entry.viewsCount,
                                isFavorite = isFav,
                                onClick = {
                                    when (item) {
                                        is Movie -> onMovieClick(item)
                                        is Series -> onSeriesClick(item)
                                    }
                                },
                                onToggleFavorite = {
                                    when (item) {
                                        is Movie -> viewModel.toggleFavorite(item)
                                        is Series -> viewModel.toggleFavorite(item)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 4. RECENTLY ADDED SHELF WITH TITLE TAGS
        if (uiState.recentlyAdded.isNotEmpty()) {
            item {
                MobileSectionHeader(title = stringResource(R.string.home_recently_added)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(uiState.recentlyAdded, key = { _, item ->
                            when (item) {
                                is Movie -> item.id
                                is Series -> item.id
                                else -> 0L
                            }
                        }) { _, item ->
                            val title = when (item) {
                                is Movie -> item.name
                                is Series -> item.name
                                else -> ""
                            }
                            val posterUrl = when (item) {
                                is Movie -> item.streamIcon ?: item.backdropUrl
                                is Series -> item.cover ?: item.backdropUrl
                                else -> null
                            }
                            val rating = when (item) {
                                is Movie -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                                is Series -> if (item.rating > 0) String.format("%.1f", item.rating) else null
                                else -> null
                            }
                            val year = when (item) {
                                is Movie -> item.releaseDate?.take(4)
                                is Series -> item.releaseDate?.take(4)
                                else -> null
                            }
                            val isFav = when (item) {
                                is Movie -> item.isFavorite
                                is Series -> item.isFavorite
                                else -> false
                            }

                            MobilePosterCardWithTag(
                                title = title,
                                posterUrl = posterUrl,
                                rating = rating,
                                year = year,
                                onClick = {
                                    when (item) {
                                        is Movie -> onMovieClick(item)
                                        is Series -> onSeriesClick(item)
                                    }
                                },
                                isFavorite = isFav,
                                onToggleFavorite = {
                                    when (item) {
                                        is Movie -> viewModel.toggleFavorite(item)
                                        is Series -> viewModel.toggleFavorite(item)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // 5. CONTINUE WATCHING
        if (uiState.continueWatching.isNotEmpty()) {
            item {
                MobileSectionHeader(
                    title = stringResource(R.string.home_continue_watching),
                    onClick = onNavigateToContinueWatching
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        itemsIndexed(uiState.continueWatching, key = { _, h -> h.id }) { _, history ->
                            MobileContinueWatchingCard(
                                history = history,
                                onClick = { onResumeHistoryItem(history) },
                                onRemove = {
                                    viewModel.removeFromHistory(history)
                                    Toast.makeText(context, cwRemovedMsg, Toast.LENGTH_SHORT).show()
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
// MOBILE HELPER COMPONENTS WITH TITLE TAGS
// ============================================================================

@Composable
private fun MobileHeroBadges(hero: MobileHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = MobileTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, MobileTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MobileTheme.PrimaryTeal,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = MobileTheme.PrimaryTeal,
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
                color = MobileTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MobileSectionHeader(
    title: String,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        ) {
            Text(
                text = title,
                color = com.eliteprime.app.ui.theme.AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
        }
        content()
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
    val favAddedMsg = stringResource(R.string.fav_added)
    val favRemovedMsg = stringResource(R.string.fav_removed)
    var showMenu by remember { mutableStateOf(false) }

    val cleanTitle = remember(title) { resolveCardDisplayTitle(title) }
    val languageTag = remember(title) { extractLanguageTag(title) }
    val qualityTag = remember(title) { extractQualityTag(title) }
    val validPosterUrl = remember(posterUrl) { posterUrl?.takeIf { it.isNotBlank() } }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .width(106.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(com.eliteprime.app.ui.theme.AppColors.CanvasElevated)
                .border(1.dp, com.eliteprime.app.ui.theme.AppColors.Outline, RoundedCornerShape(14.dp))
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
            // Pure unobstructed 2:3 poster artwork — Ghost TV app logo fallback if missing/failed
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(com.eliteprime.app.ui.theme.AppColors.Surface)
            ) {
                if (validPosterUrl != null) {
                    SubcomposeAsyncImage(
                        model = validPosterUrl,
                        contentDescription = cleanTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                    )
                } else {
                    GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
                }
            }

            // Generous fixed-height bottom-docked metadata strip so rating & year never clip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 7.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = com.eliteprime.app.ui.theme.AppColors.TextPrimary,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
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
                    if (!rating.isNullOrBlank() && rating != "0.0") {
                        InlineMetaPill(text = "★ $rating")
                    }
                    if (!year.isNullOrBlank()) {
                        InlineMetaPill(text = year)
                    } else if (qualityTag != null) {
                        InlineMetaPill(text = qualityTag)
                    }
                    if (languageTag != null) {
                        InlineMetaPill(text = languageTag, accent = true)
                    }
                    if (trendingViewsCount != null && trendingViewsCount > 0L) {
                        InlineMetaPill(text = "🔥$trendingViewsCount", accent = true)
                    }
                    if (isFavorite) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = "Favorite",
                            tint = com.eliteprime.app.ui.theme.AppColors.Live,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                }
            }
        }

        if (onToggleFavorite != null) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(Color(0xFF161C26))
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(if (isFavorite) R.string.fav_remove else R.string.fav_add),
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
fun MobileSeeMorePosterCard(
    title: String? = null,
    subtitle: String? = null,
    width: Dp = 106.dp,
    onClick: () -> Unit
) {
    val resolvedTitle = title ?: stringResource(R.string.action_see_more)
    Column(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A2332), Color(0xFF131822))
                )
            )
            .border(1.dp, Color(0xFF00D2C4).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = Color(0xFF00D2C4).copy(alpha = 0.18f),
                    shape = CircleShape,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = resolvedTitle,
                            tint = Color(0xFF00D2C4),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = resolvedTitle,
                    color = Color(0xFF00D2C4),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .background(Color(0xFF11151D)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = subtitle ?: stringResource(R.string.action_browse_all),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun MobileContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val validArtworkUrl = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val progress = if (history.durationMs > 0) (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0.02f, 1f) else 0f
    var showMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(com.eliteprime.app.ui.theme.AppColors.CanvasElevated)
            .border(1.dp, com.eliteprime.app.ui.theme.AppColors.Outline, RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(com.eliteprime.app.ui.theme.AppColors.Surface)
        ) {
            if (validArtworkUrl != null) {
                SubcomposeAsyncImage(
                    model = validArtworkUrl,
                    contentDescription = cleanTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { ShimmerBox(Modifier.fillMaxSize()) },
                    error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.48f) }
                )
            } else {
                GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.48f)
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = com.eliteprime.app.ui.theme.AppColors.Brand,
                trackColor = com.eliteprime.app.ui.theme.AppColors.Canvas.copy(alpha = 0.65f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = cleanTitle,
                    color = com.eliteprime.app.ui.theme.AppColors.TextPrimary,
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
                    if (history.seasonNumber != null && history.episodeNumber != null) {
                        InlineMetaPill(text = "S${history.seasonNumber} E${history.episodeNumber}", accent = true)
                    }
                    if (qualityTag != null) InlineMetaPill(text = qualityTag)
                    if (languageTag != null) InlineMetaPill(text = languageTag, accent = true)
                }
            }

            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.action_options),
                        tint = com.eliteprime.app.ui.theme.AppColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(Color(0xFF161C26))
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_remove_continue),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showMenu = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}
