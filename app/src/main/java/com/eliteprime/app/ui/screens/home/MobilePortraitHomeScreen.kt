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
import androidx.compose.foundation.border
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
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    onBrandClick: (String) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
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

    LazyColumn(
        state = scrollState,
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas),
        contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. SCROLLABLE PORTRAIT ASYMMETRIC EDITORIAL HERO CAROUSEL
        if (eligibleHeroItems.isNotEmpty()) {
            item(key = "portrait_hero_carousel") {
                GhostPortraitHeroCarousel(
                    items = eligibleHeroItems,
                    key = { "${it.type}_${it.id}_${it.cleanTitle}" }
                ) { hero ->
                    GhostPortraitEditorialHeroStage(
                        title = hero.cleanTitle,
                        overview = hero.overview,
                        posterUrl = hero.posterUrl,
                        backdropUrl = hero.backdropUrl,
                        rating = hero.voteAverage,
                        qualityTag = hero.qualityTag,
                        year = hero.year,
                        eyebrow = if (hero.type == "series") stringResource(R.string.nav_series) else stringResource(R.string.nav_movies)
                    ) {
                        MobilePrimaryButton(
                            text = stringResource(R.string.action_play_now),
                            icon = Icons.Default.PlayArrow,
                            modifier = Modifier.weight(1f),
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
                            modifier = Modifier.weight(1f),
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

        // 1.1 EXPLORE BY BRAND SHELF (16:9 Artwork Cards)
        item(key = "portrait_explore_by_brand_row") {
            ExploreByBrandShelf(
                onBrandClick = onBrandClick,
                isTv = false,
                horizontalPadding = 16.dp,
                cardWidth = 160.dp
            )
        }

        // 1.2 TOP EUROPEAN CLUBS MATCHES (Today & Tomorrow)
        if (uiState.topTeamMatches.isNotEmpty()) {
            item(key = "portrait_top_matches_row") {
                GhostEditorialSectionHeader(
                    title = stringResource(R.string.home_top_matches_title),
                    horizontalPadding = 16.dp,
                    actionLabel = stringResource(R.string.action_see_more),
                    onActionClick = onNavigateToRadar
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

        // 1.5 WEEKLY TRENDING ON APP SHELF (16:9 Editorial Landscape Cards)
        if (uiState.appTrendingItems.isNotEmpty()) {
            item(key = "portrait_app_trending_row") {
                GhostEditorialSectionHeader(
                    title = stringResource(R.string.trending_row_home_title),
                    horizontalPadding = 16.dp
                ) {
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

        // 2. RECENTLY ADDED SHELF WITH TITLE TAGS
        if (uiState.recentlyAdded.isNotEmpty()) {
            item {
                GhostEditorialSectionHeader(
                    title = stringResource(R.string.home_recently_added),
                    horizontalPadding = 16.dp
                ) {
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
                GhostEditorialSectionHeader(
                    title = stringResource(R.string.home_continue_watching),
                    horizontalPadding = 16.dp,
                    actionLabel = stringResource(R.string.action_see_more),
                    onActionClick = onNavigateToContinueWatching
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
    }
}

// ============================================================================
// PORTRAIT HELPER COMPONENTS
// ============================================================================

@Composable
private fun PortraitContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val cleanTitle = remember(history.name) { resolveCardDisplayTitle(history.name) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }
    val validArtworkUrl = remember(history.backdropUrl, history.posterUrl) {
        history.backdropUrl?.takeIf { it.isNotBlank() } ?: history.posterUrl?.takeIf { it.isNotBlank() }
    }
    val progress = if (history.durationMs > 0) (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0.02f, 1f) else 0f
    var showMenu by remember { mutableStateOf(false) }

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

            // Subtle dark scrim + resume play badge
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, AppColors.Canvas.copy(alpha = 0.48f))
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(AppColors.CanvasElevated.copy(alpha = 0.84f))
                    .border(1.dp, AppColors.Brand.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(19.dp)
                )
            }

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
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(AppColors.CanvasElevated)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.action_remove_continue),
                                color = AppColors.TextPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = null,
                                tint = AppColors.Live,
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
