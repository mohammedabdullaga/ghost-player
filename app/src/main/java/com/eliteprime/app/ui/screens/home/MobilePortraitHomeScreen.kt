package com.eliteprime.app.ui.screens.home

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object PortraitTheme {
    val Background = Color(0xFF0B0E14)          // Deep Dark
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Teal
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan
    val TextMuted = Color(0xFFA0A5B5)           // Muted Gray
}

private data class PortraitHeroDetails(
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

private fun Any.toPortraitHeroDetails(): PortraitHeroDetails? {
    return when (this) {
        is Movie -> {
            val cleaned = cleanStreamName(name)
            PortraitHeroDetails(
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
            PortraitHeroDetails(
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
            PortraitHeroDetails(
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
            PortraitHeroDetails(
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
fun MobilePortraitHomeScreen(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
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
    val cwRemovedMsg = stringResource(R.string.fav_removed)
    var showExitDialog by remember { mutableStateOf(false) }
    var currentTab by remember { mutableStateOf("home") }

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

    // --- PORTRAIT HERO POOL SELECTION & AUTO-SHUFFLE (STRICT: ONLY ITEMS WITH PLOT INFO) ---
    val eligibleHeroItems: List<PortraitHeroDetails> = remember(uiState.recentlyAdded, uiState.trendingMovies, uiState.continueWatching) {
        (uiState.recentlyAdded + uiState.trendingMovies + uiState.continueWatching)
            .mapNotNull { it.toPortraitHeroDetails() }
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

    val currentHero: PortraitHeroDetails? = remember(eligibleHeroItems, currentHeroIndex) {
        eligibleHeroItems.getOrNull(currentHeroIndex)
    }

    LazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            .background(PortraitTheme.Background),
        contentPadding = PaddingValues(bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. PORTRAIT HERO BILLBOARD SECTION
        item {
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

                            PortraitHeroBadgesRow(hero = hero)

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
                                    onClick = {
                                        when (val item = hero.originalItem) {
                                            is Movie -> onMovieClick(item)
                                            is Series -> onSeriesClick(item)
                                        }
                                    }
                                )

                                MobileSecondaryButton(
                                    text = stringResource(R.string.action_more_details),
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

            // 1.2 TOP EUROPEAN CLUBS MATCHES (Today & Tomorrow)
            if (uiState.topTeamMatches.isNotEmpty()) {
                item(key = "portrait_top_matches_row") {
                    PortraitSectionHeader(
                        title = stringResource(R.string.home_top_matches_title),
                        onClick = onNavigateToRadar
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            items(
                                uiState.topTeamMatches,
                                key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
                            ) { match ->
                                CompactRadarMatchCard(
                                    match = match,
                                    width = 224.dp,
                                    showLeagueLabel = true,
                                    onClick = { viewModel.onMatchClicked(match) }
                                )
                            }
                        }
                    }
                }
            }

            // 1.5 WEEKLY TRENDING ON APP SHELF (Movies & Series watched this week)
            if (uiState.appTrendingItems.isNotEmpty()) {
                item(key = "portrait_app_trending_row") {
                    PortraitSectionHeader(title = stringResource(R.string.trending_row_home_title)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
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

            // 2. RECENTLY ADDED SHELF WITH TITLE TAGS
            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    PortraitSectionHeader(title = stringResource(R.string.home_recently_added)) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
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

            // 3. CONTINUE WATCHING
            if (uiState.continueWatching.isNotEmpty()) {
                item {
                    PortraitSectionHeader(
                        title = stringResource(R.string.home_continue_watching),
                        onClick = onNavigateToContinueWatching
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(uiState.continueWatching, key = { _, h -> h.id }) { _, history ->
                                PortraitContinueWatchingCard(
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

            // 4. DOWNLOADS
            if (uiState.downloadsCount > 0) {
                item {
                    PortraitSectionHeader(title = stringResource(R.string.home_downloads)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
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
                                    tint = PortraitTheme.PrimaryTeal,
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
                                        color = PortraitTheme.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5+. DYNAMIC XTREAM CATEGORIES
            itemsIndexed(uiState.categoryRows, key = { _, cat -> "${cat.type}_${cat.categoryId}" }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    PortraitSectionHeader(title = categoryRow.categoryName) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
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
// PORTRAIT HELPER COMPONENTS
// ============================================================================

@Composable
private fun PortraitHeroBadgesRow(hero: PortraitHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = PortraitTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, PortraitTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = PortraitTheme.PrimaryTeal,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = PortraitTheme.PrimaryTeal,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Text(
                text = hero.qualityTag,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }

        hero.year?.let { yr ->
            Text(
                text = yr,
                color = PortraitTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun PortraitSectionHeader(
    title: String,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .padding(start = 16.dp, bottom = 8.dp)
                .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(PortraitTheme.AccentCyan, RoundedCornerShape(2.dp))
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
private fun PortraitContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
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
            color = PortraitTheme.PrimaryTeal,
            trackColor = Color.White.copy(alpha = 0.2f)
        )

        // 3-dots menu button in top corner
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
