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

    var currentHeroIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(eligibleHeroItems) {
        if (eligibleHeroItems.isNotEmpty()) {
            while (isActive) {
                delay(10000)
                currentHeroIndex = (currentHeroIndex + 1) % eligibleHeroItems.size
            }
        }
    }

    val currentHero = remember(eligibleHeroItems, currentHeroIndex) {
        eligibleHeroItems.getOrNull(currentHeroIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    // SINGLE SEQUENTIAL LAZYCOLUMN (Collapsed dead vertical space)
    LazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            .background(MobileTheme.Background),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. MOBILE TOP NAVIGATION BAR
        item {
            val isSyncing by viewModel.isSyncing.collectAsState()
            MobileTopBar(
                activeTab = MobileNavTab.HOME,
                isScrolled = !isTopScrolled.value,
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
                isSyncing = isSyncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 2.dp)
            )
        }

        // 2. HERO COMPACT SECTION (210dp Height preserves 16:9 backdrop depth)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .background(Color(0xFF0B0E14))
            ) {
                currentHero?.let { hero ->
                    // BACKDROP IMAGE LAYER (Right-aligned 75% width, expands cleanly)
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

                        // Mandatory Gradient 1: Smooth Left Fade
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

                        // Mandatory Gradient 2: Bottom Fade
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

                    // FOREGROUND METADATA (Left-aligned, zero vertical gap)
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

                        MobileHeroBadges(hero = hero)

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
        }

        // 3. ROW SPACER
        item {
            Spacer(modifier = Modifier.height(8.dp))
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

        // 3.5 WEEKLY TRENDING ON APP SHELF (Movies & Series watched this week)
        if (uiState.appTrendingItems.isNotEmpty()) {
            item(key = "home_app_trending_row") {
                MobileSectionHeader(title = stringResource(R.string.trending_row_home_title)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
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
                                },
                                trendingViewsCount = entry.viewsCount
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

        // 6. DOWNLOADS
        if (uiState.downloadsCount > 0) {
            item {
                MobileSectionHeader(title = stringResource(R.string.home_downloads)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable { onNavigateToDownloads() }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Download,
                                contentDescription = null,
                                tint = MobileTheme.PrimaryTeal,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.home_downloads_titles_count, uiState.downloadsCount),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.home_tap_to_browse),
                                    color = MobileTheme.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7+. DYNAMIC XTREAM CATEGORIES
        itemsIndexed(uiState.categoryRows, key = { _, cat -> "${cat.type}_${cat.categoryId}" }) { _, categoryRow ->
            if (categoryRow.items.isNotEmpty()) {
                MobileSectionHeader(title = categoryRow.categoryName) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 20.dp)
                    ) {
                        val itemsToShow = categoryRow.items.take(30)
                        itemsIndexed(itemsToShow) { _, item ->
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
                        item {
                            MobileSeeMorePosterCard(
                                title = stringResource(R.string.action_see_more),
                                subtitle = categoryRow.categoryName,
                                width = 102.dp,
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
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .padding(start = 20.dp, bottom = 8.dp)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(MobileTheme.AccentCyan, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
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

    val cleanTitle = remember(title) { cleanStreamName(title) }
    val languageTag = remember(title) { extractLanguageTag(title) }
    val qualityTag = remember(title) { extractQualityTag(title) }

    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .width(102.dp) // Proportional width for mobile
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
            // Pure 2:3 Aspect Ratio Poster
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(Color(0xFF141923))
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
                        .padding(3.dp)
                )

                // Rating Badge (Subtle top-right corner only, if valid)
                if (!rating.isNullOrBlank() && rating != "0.0") {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .align(Alignment.TopEnd)
                            .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "★ $rating",
                            color = Color(0xFF00E5FF),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Favorite Badge
                if (isFavorite) {
                    Box(
                        modifier = Modifier
                            .padding(start = if (qualityTag != null) (if (qualityTag == "4K") 34.dp else 40.dp) else 4.dp, top = 4.dp)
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
                        color = Color(0xDD1A1108),
                        border = BorderStroke(1.dp, Color(0x88FF6D00)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                    ) {
                        Text(
                            text = "🔥 $trendingViewsCount",
                            color = Color(0xFFFFCA28),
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
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 12.sp,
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
    width: Dp = 102.dp,
    onClick: () -> Unit
) {
    val resolvedTitle = title ?: stringResource(R.string.action_see_more)
    Column(
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1A2332), Color(0xFF131822))
                )
            )
            .border(1.dp, Color(0xFF00D2C4).copy(alpha = 0.35f), RoundedCornerShape(8.dp))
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
                .height(38.dp)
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
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }
    var showMenu by remember { mutableStateOf(false) }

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
            color = MobileTheme.PrimaryTeal,
            trackColor = Color.White.copy(alpha = 0.2f)
        )

        // 3-dots button and menu
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
        ) {
            IconButton(
                onClick = { showMenu = true },
                modifier = Modifier
                    .size(26.dp)
                    .background(Color.Black.copy(alpha = 0.65f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.action_options),
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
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
