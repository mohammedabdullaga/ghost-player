package com.eliteprime.app.ui.tv.screens

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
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
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import com.eliteprime.app.ui.tv.core.MeemTvRailScaffold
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

    MeemTvRailScaffold(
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
        val palette = LocalBrandPalette.current
        val liveMatchCount = remember(uiState.matches) { uiState.matches.count { it.status.isLiveNow } }
        val leagueCounts = remember(uiState.matches) {
            uiState.matches.groupingBy { it.idLeague }.eachCount()
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 20.dp)
        ) {
            // Minimalist Broadcast Header: Clean Title + Frosted Segmented Switcher + Circular Refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 4.dp)
                    .focusGroup(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.nav_radar_full),
                        color = palette.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp
                    )
                    val summaryLine = when {
                        uiState.activeSubTab == RadarSubTab.TRENDING_NOW && uiState.trendingItems.isNotEmpty() ->
                            "${uiState.trendingMovies.size} Movies  ·  ${uiState.trendingSeries.size} Series"
                        liveMatchCount > 0 ->
                            "$liveMatchCount LIVE  ·  ${uiState.matches.size} Matches  ·  ${uiState.availableLeagueChips.size} Leagues"
                        uiState.matches.isNotEmpty() ->
                            "${uiState.matches.size} Matches  ·  ${uiState.availableLeagueChips.size} Competitions"
                        else -> stringResource(R.string.radar_tab_matches)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (liveMatchCount > 0 && uiState.activeSubTab == RadarSubTab.SPORTS_RADAR) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.Live)
                            )
                        }
                        Text(
                            text = summaryLine,
                            color = if (liveMatchCount > 0 && uiState.activeSubTab == RadarSubTab.SPORTS_RADAR) {
                                AppColors.Live
                            } else {
                                Color(0xFF8E96A4)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Sleek Frosted Segmented Capsule Switcher (Apple TV / DAZN style)
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                        .padding(4.dp)
                        .focusGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RadarSegmentedTab(
                        label = stringResource(R.string.radar_tab_matches),
                        icon = Icons.Default.SportsSoccer,
                        count = uiState.matches.size.takeIf { it > 0 },
                        selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                        modifier = railEdgeFocusModifier,
                        focusRequester = initialContentFocusRequester,
                        onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                    )
                    RadarSegmentedTab(
                        label = stringResource(R.string.radar_tab_trending),
                        icon = Icons.Default.LocalFireDepartment,
                        count = uiState.trendingItems.size.takeIf { it > 0 },
                        selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
                        onClick = { viewModel.selectSubTab(RadarSubTab.TRENDING_NOW) }
                    )
                }

                RadarRefreshIconButton(
                    contentDescription = stringResource(R.string.radar_refresh),
                    onClick = { viewModel.refreshCurrentTab() }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (uiState.activeSubTab) {
                RadarSubTab.SPORTS_RADAR -> {
                    val filterLeagues = remember(uiState.matches) {
                        uiState.availableLeagueChips
                    }

                    // Clean Editorial Underline League Tabs (no noisy boxes or muddy fills)
                    if (filterLeagues.isNotEmpty()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusGroup(),
                                contentPadding = PaddingValues(horizontal = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item {
                                    RadarLeagueTab(
                                        label = stringResource(R.string.radar_filter_all),
                                        count = uiState.matches.size.takeIf { it > 0 },
                                        selected = uiState.selectedLeagueId == null,
                                        modifier = railEdgeFocusModifier,
                                        onClick = { viewModel.selectLeagueFilter(null) }
                                    )
                                }
                                items(filterLeagues, key = { it.id }) { league ->
                                    RadarLeagueTab(
                                        label = league.displayTitle(isArabicLocale),
                                        count = leagueCounts[league.id],
                                        selected = uiState.selectedLeagueId == league.id,
                                        onClick = { viewModel.selectLeagueFilter(league.id) }
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp)
                                    .height(1.dp)
                                    .background(Color.White.copy(alpha = 0.08f))
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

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
                            // Spacious 2-Column Broadcast Match Grid grouped by competition
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 32.dp),
                                verticalArrangement = Arrangement.spacedBy(22.dp)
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
 * Spacious 2-column broadcast match grid per league on TV so cards fill the screen cleanly
 * with full team names, vibrant crests, and bold scoreboards.
 */
@Composable
private fun TvCompetitionTelemetryGrid(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    railEdgeFocusModifier: Modifier = Modifier,
    onMatchClick: (RadarMatch) -> Unit
) {
    val rows = remember(group.matches) { group.matches.chunked(2) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CompetitionRowHeader(
            group = group,
            isArabicLocale = isArabicLocale,
            horizontalPadding = 0.dp
        )

        rows.forEach { rowMatches ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                rowMatches.forEachIndexed { colIndex, match ->
                    TvCompactRadarMatchCard(
                        match = match,
                        isExpanded = true,
                        modifier = Modifier
                            .weight(1f)
                            .then(if (colIndex == 0) railEdgeFocusModifier else Modifier),
                        onClick = { onMatchClick(match) }
                    )
                }
                if (rowMatches.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RadarSegmentedTab(
    label: String,
    icon: ImageVector,
    count: Int?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "radarSegScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color.White
            selected -> Color.White.copy(alpha = 0.15f)
            else -> Color.Transparent
        },
        animationSpec = tween(140),
        label = "radarSegBg"
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color(0xFF0A0B0E)
            selected -> Color.White
            else -> Color(0xFF9CA3AF)
        },
        animationSpec = tween(140),
        label = "radarSegFg"
    )

    Row(
        modifier = modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(36.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when {
                isFocused -> Color(0xFF0A0B0E)
                selected -> palette.primary
                else -> Color(0xFF7B8391)
            },
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        if (count != null) {
            Text(
                text = count.toString(),
                color = when {
                    isFocused -> Color(0xFF0A0B0E).copy(alpha = 0.58f)
                    selected -> Color.White.copy(alpha = 0.65f)
                    else -> Color(0xFF646C7A)
                },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RadarRefreshIconButton(
    contentDescription: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "radarRefreshScale"
    )

    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(40.dp)
            .clip(CircleShape)
            .background(if (isFocused) Color.White else Color.White.copy(alpha = 0.06f))
            .border(
                width = 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.11f),
                shape = CircleShape
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Refresh,
            contentDescription = contentDescription,
            tint = if (isFocused) Color(0xFF0A0B0E) else Color(0xFFD0D5DD),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun RadarLeagueTab(
    label: String,
    count: Int?,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "radarLeagueScale"
    )
    val textColor by animateColorAsState(
        targetValue = when {
            isFocused -> Color(0xFF0A0B0E)
            selected -> Color.White
            else -> Color(0xFF8E96A4)
        },
        animationSpec = tween(140),
        label = "radarLeagueFg"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (isFocused) Color.White else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (count != null) {
                Text(
                    text = count.toString(),
                    color = when {
                        isFocused -> Color(0xFF0A0B0E).copy(alpha = 0.55f)
                        selected -> palette.primary
                        else -> Color(0xFF5D6472)
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .width(if (selected && !isFocused) 26.dp else 0.dp)
                .height(2.5.dp)
                .clip(CircleShape)
                .background(if (selected && !isFocused) palette.primary else Color.Transparent)
        )
    }
}

@Composable
internal fun TvCompactRadarMatchCard(
    match: RadarMatch,
    showLeagueLabel: Boolean = false,
    isExpanded: Boolean = false,
    modifier: Modifier = Modifier.width(288.dp),
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    var isFocused by remember { mutableStateOf(false) }
    val isLive = match.status.isLiveNow
    val cardShape = shapes.cardShape

    val topSurface = when {
        isFocused -> Color(0xFF23262E)
        isLive -> androidx.compose.ui.graphics.lerp(palette.surfaceElevated, AppColors.Live, 0.10f)
        else -> palette.surfaceElevated
    }
    val bottomSurface = when {
        isFocused -> Color(0xFF171920)
        else -> palette.surface
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                val scale = if (isFocused) 1.025f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(Brush.verticalGradient(colors = listOf(topSurface, bottomSurface)))
            .border(
                width = if (isFocused) 2.dp else if (isLive) 1.5.dp else 1.dp,
                color = when {
                    isFocused -> Color.White
                    isLive -> AppColors.Live.copy(alpha = 0.78f)
                    else -> Color.White.copy(alpha = 0.09f)
                },
                shape = cardShape
            )
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        CompactMatchCardContent(
            match = match,
            showLeagueLabel = showLeagueLabel,
            isExpanded = isExpanded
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
                        error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                    )
                } else {
                    MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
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
