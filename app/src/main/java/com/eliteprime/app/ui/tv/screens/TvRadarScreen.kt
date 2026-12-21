package com.eliteprime.app.ui.tv.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.ui.components.GhostAppLogoPlaceholder
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.screens.radar.CompactMatchCardContent
import com.eliteprime.app.ui.screens.radar.CompetitionMatchGroup
import com.eliteprime.app.ui.screens.radar.CompetitionRowHeader
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.screens.radar.RadarSubTab
import com.eliteprime.app.ui.screens.radar.RadarViewModel
import com.eliteprime.app.ui.screens.radar.TrendingSectionHeader
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.GhostTvPillChip
import com.eliteprime.app.ui.tv.core.GhostTvRailScaffold
import com.eliteprime.app.ui.tv.core.TvNavTab
import java.util.Locale

@Composable
fun TvRadarScreen(
    onPlayChannel: (MatchedRadarChannel) -> Unit,
    onMovieClick: (Long) -> Unit,
    onSeriesClick: (Long) -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToLive: () -> Unit,
    onNavigateToCatchUp: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onSearchTeam: (String) -> Unit = {},
    viewModel: RadarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val topBarFocusRequester = remember { FocusRequester() }
    val initialContentFocusRequester = remember { FocusRequester() }
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val isArabicLocale = Locale.getDefault().language.equals("ar", ignoreCase = true)
    val notInPlaylistMsg = stringResource(R.string.radar_trending_not_in_playlist)

    val railEdgeFocusModifier = remember(topBarFocusRequester, isRtl) {
        Modifier.focusProperties {
            if (isRtl) right = topBarFocusRequester else left = topBarFocusRequester
        }
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(80)
        runCatching { initialContentFocusRequester.requestFocus() }
    }

    val selectedMatch = uiState.selectedMatch
    if (selectedMatch != null) {
        MatchChannelsDialog(
            match = selectedMatch,
            isLoading = uiState.isLoadingChannels,
            channels = uiState.matchedChannels,
            isLoadingGoals = uiState.isLoadingGoals,
            goals = uiState.matchGoals,
            onChannelClick = { matched ->
                viewModel.dismissMatchChannelsDialog()
                onPlayChannel(matched)
            },
            onSearchTeam = onSearchTeam,
            onDismiss = { viewModel.dismissMatchChannelsDialog() }
        )
    }

    GhostTvRailScaffold(
        activeTab = TvNavTab.RADAR,
        topBarFocusRequester = topBarFocusRequester,
        onTabSelected = { tab ->
            when (tab) {
                TvNavTab.HOME -> onNavigateToHome()
                TvNavTab.LIVE -> onNavigateToLive()
                TvNavTab.RADAR -> Unit
                TvNavTab.CATCH_UP -> onNavigateToCatchUp()
                TvNavTab.MOVIES -> onNavigateToMovies()
                TvNavTab.SERIES -> onNavigateToSeries()
                TvNavTab.FAVORITES -> onNavigateToFavorites()
                TvNavTab.SEARCH -> onNavigateToSearch()
            }
        },
        onNavigateToSettings = onNavigateToSettings
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 18.dp)
        ) {
            // Command Header: Title + Segmented Pill Sub-Tabs + Refresh Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.nav_radar_full),
                    color = AppColors.TextPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                Spacer(modifier = Modifier.width(8.dp))

                GhostTvPillChip(
                    label = stringResource(R.string.radar_tab_matches),
                    icon = Icons.Default.SportsSoccer,
                    selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                    modifier = railEdgeFocusModifier,
                    focusRequester = initialContentFocusRequester,
                    onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                )

                GhostTvPillChip(
                    label = stringResource(R.string.radar_tab_trending),
                    icon = Icons.Default.LocalFireDepartment,
                    selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
                    onClick = { viewModel.selectSubTab(RadarSubTab.TRENDING_NOW) }
                )

                Spacer(modifier = Modifier.weight(1f))

                GhostTvPillChip(
                    label = stringResource(R.string.radar_refresh),
                    icon = Icons.Default.Refresh,
                    selected = false,
                    onClick = { viewModel.refreshCurrentTab() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (uiState.activeSubTab) {
                RadarSubTab.SPORTS_RADAR -> {
                    val filterLeagues = remember(uiState.matches) {
                        uiState.availableLeagues.ifEmpty { WhitelistedLeague.entries }
                    }

                    // Smooth Rounded League Filter Pills
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            GhostTvPillChip(
                                label = stringResource(R.string.radar_filter_all),
                                selected = uiState.selectedLeagueId == null,
                                modifier = railEdgeFocusModifier,
                                onClick = { viewModel.selectLeagueFilter(null) }
                            )
                        }
                        items(filterLeagues, key = { it.id }) { league ->
                            GhostTvPillChip(
                                label = if (isArabicLocale) league.displayNameAr else league.displayNameEn,
                                selected = uiState.selectedLeagueId == league.id,
                                onClick = { viewModel.selectLeagueFilter(league.id) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    when {
                        uiState.isLoadingMatches -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = AppColors.Brand)
                            }
                        }

                        uiState.groupedMatches.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.radar_no_matches),
                                    color = AppColors.TextSecondary,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        else -> {
                            // Compact 2-Column / 3-Column Telemetry Match Grid grouped by league
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                items(uiState.groupedMatches, key = { it.leagueId }) { group ->
                                    TvCompetitionTelemetryGrid(
                                        group = group,
                                        isArabicLocale = isArabicLocale,
                                        railEdgeFocusModifier = railEdgeFocusModifier,
                                        onMatchClick = { viewModel.onMatchClicked(it) }
                                    )
                                }
                            }
                        }
                    }
                }

                RadarSubTab.TRENDING_NOW -> {
                    when {
                        uiState.isLoadingTrending -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = AppColors.Brand)
                            }
                        }

                        uiState.trendingItems.isEmpty() -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(R.string.radar_no_trending),
                                    color = AppColors.TextSecondary,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        else -> {
                            val trendingMovies = uiState.trendingMovies
                            val trendingSeries = uiState.trendingSeries
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(5),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                if (trendingMovies.isNotEmpty()) {
                                    item(
                                        key = "tv_header_trending_movies",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        TrendingSectionHeader(
                                            title = stringResource(R.string.trending_row_movies_title),
                                            count = trendingMovies.size,
                                            isMovie = true
                                        )
                                    }
                                    itemsIndexed(
                                        trendingMovies,
                                        key = { _, item -> "tv_movie_${item.item.mediaId}" }
                                    ) { index, resolved ->
                                        TvTrendingMediaCard(
                                            rank = index + 1,
                                            resolved = resolved,
                                            modifier = if (index % 5 == 0) railEdgeFocusModifier else Modifier,
                                            onClick = {
                                                when {
                                                    resolved.localMovieId != null -> onMovieClick(resolved.localMovieId)
                                                    resolved.localSeriesId != null -> onSeriesClick(resolved.localSeriesId)
                                                    else -> Toast.makeText(context, notInPlaylistMsg, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    }
                                }

                                if (trendingSeries.isNotEmpty()) {
                                    item(
                                        key = "tv_header_trending_series",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        TrendingSectionHeader(
                                            title = stringResource(R.string.trending_row_series_title),
                                            count = trendingSeries.size,
                                            isMovie = false,
                                            topPadding = if (trendingMovies.isNotEmpty()) 14.dp else 0.dp
                                        )
                                    }
                                    itemsIndexed(
                                        trendingSeries,
                                        key = { _, item -> "tv_series_${item.item.mediaId}" }
                                    ) { index, resolved ->
                                        TvTrendingMediaCard(
                                            rank = index + 1,
                                            resolved = resolved,
                                            modifier = if (index % 5 == 0) railEdgeFocusModifier else Modifier,
                                            onClick = {
                                                when {
                                                    resolved.localSeriesId != null -> onSeriesClick(resolved.localSeriesId)
                                                    resolved.localMovieId != null -> onMovieClick(resolved.localMovieId)
                                                    else -> Toast.makeText(context, notInPlaylistMsg, Toast.LENGTH_SHORT).show()
                                                }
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
    }
}

/**
 * Dense 3-column telemetry grid per league on TV (replaces single-row horizontal strips).
 */
@Composable
private fun TvCompetitionTelemetryGrid(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    railEdgeFocusModifier: Modifier = Modifier,
    onMatchClick: (RadarMatch) -> Unit
) {
    val rows = remember(group.matches) { group.matches.chunked(3) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CompetitionRowHeader(
            group = group,
            isArabicLocale = isArabicLocale,
            horizontalPadding = 0.dp
        )

        rows.forEach { rowMatches ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowMatches.forEachIndexed { colIndex, match ->
                    TvCompactRadarMatchCard(
                        match = match,
                        modifier = Modifier
                            .weight(1f)
                            .then(if (colIndex == 0) railEdgeFocusModifier else Modifier),
                        onClick = { onMatchClick(match) }
                    )
                }
                repeat(3 - rowMatches.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
internal fun TvCompactRadarMatchCard(
    match: RadarMatch,
    showLeagueLabel: Boolean = false,
    modifier: Modifier = Modifier.width(288.dp),
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLive = match.status.isLiveNow
    val isFinished = match.status == RadarMatchStatus.FINISHED

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = when {
            isFocused -> AppColors.SurfaceEmphasis
            isFinished -> AppColors.CanvasElevated.copy(alpha = 0.78f)
            else -> AppColors.CanvasElevated
        },
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = when {
                isFocused -> AppColors.Brand
                isLive -> AppColors.Live.copy(alpha = 0.7f)
                else -> AppColors.Outline
            }
        ),
        modifier = modifier
            .graphicsLayer {
                val scale = if (isFocused) 1.03f else 1f
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        CompactMatchCardContent(
            match = match,
            showLeagueLabel = showLeagueLabel
        )
    }
}

@Composable
private fun TvTrendingMediaCard(
    rank: Int,
    resolved: ResolvedTrendingMedia,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val item = resolved.item
    val posterUrl = resolved.displayPosterUrl
    val displayTitle = remember(item.title) { resolveCardDisplayTitle(item.title) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = if (isFocused) AppColors.Brand else AppColors.Outline
        ),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = if (isFocused) 1.04f else 1f
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Column {
            // Unobstructed 2:3 artwork — full image preserved without slicing, Ghost TV logo fallback
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(AppColors.Surface)
            ) {
                if (posterUrl.isNotBlank()) {
                    SubcomposeAsyncImage(
                        model = posterUrl,
                        contentDescription = displayTitle,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                    )
                } else {
                    GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
                }
            }

            // Generous fixed-height bottom-docked editorial metadata strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayTitle,
                    color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    InlineMetaPill(text = "#$rank", inverted = isFocused, accent = true)
                    InlineMetaPill(
                        text = stringResource(
                            if (item.isMovie) R.string.radar_trending_type_movie
                            else R.string.radar_trending_type_series
                        ),
                        inverted = isFocused
                    )
                    InlineMetaPill(text = "🔥 ${item.viewsCount}", inverted = isFocused, accent = true)
                }
            }
        }
    }
}
