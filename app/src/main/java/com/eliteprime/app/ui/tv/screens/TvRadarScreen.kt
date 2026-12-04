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
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.ui.screens.radar.CompactMatchCardContent
import com.eliteprime.app.ui.screens.radar.CompetitionMatchGroup
import com.eliteprime.app.ui.screens.radar.CompetitionRowHeader
import com.eliteprime.app.ui.screens.radar.MatchChannelsDialog
import com.eliteprime.app.ui.screens.radar.RadarSubTab
import com.eliteprime.app.ui.screens.radar.RadarViewModel
import com.eliteprime.app.ui.screens.radar.TrendingSectionHeader
import com.eliteprime.app.ui.screens.radar.teamAccentColor
import com.eliteprime.app.ui.tv.core.ArenaTopBar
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
    val isArabicLocale = Locale.getDefault().language.equals("ar", ignoreCase = true)
    val notInPlaylistMsg = stringResource(R.string.radar_trending_not_in_playlist)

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF140B29), Color(0xFF090514))
                )
            )
    ) {
        ArenaTopBar(
            activeTab = TvNavTab.RADAR,
            isScrolled = true,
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
            onNavigateToSettings = onNavigateToSettings,
            topBarFocusRequester = topBarFocusRequester
        )

        // Compact Sub-Tabs & Refresh Row (D-pad focusGroup) so >= 2 competition rows fit immediately
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 6.dp)
                .focusGroup(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TvRadarSubTabButton(
                title = stringResource(R.string.radar_tab_matches),
                icon = Icons.Default.SportsSoccer,
                selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                activeColor = Color(0xFFA855F7),
                onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
            )
            TvRadarSubTabButton(
                title = stringResource(R.string.radar_tab_trending),
                icon = Icons.Default.LocalFireDepartment,
                selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
                activeColor = Color(0xFFC084FC),
                onClick = { viewModel.selectSubTab(RadarSubTab.TRENDING_NOW) }
            )
            Spacer(modifier = Modifier.weight(1f))
            TvRadarSubTabButton(
                title = stringResource(R.string.radar_refresh),
                icon = Icons.Default.Refresh,
                selected = false,
                activeColor = Color(0xFFC084FC),
                onClick = { viewModel.refreshCurrentTab() }
            )
        }

        when (uiState.activeSubTab) {
            RadarSubTab.SPORTS_RADAR -> {
                val filterLeagues = remember(uiState.matches) {
                    uiState.availableLeagues.ifEmpty { WhitelistedLeague.entries }
                }

                // Compact Competition Filter Chips Row
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusGroup(),
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        TvLeagueChip(
                            label = stringResource(R.string.radar_filter_all),
                            selected = uiState.selectedLeagueId == null,
                            onClick = { viewModel.selectLeagueFilter(null) }
                        )
                    }
                    items(filterLeagues, key = { it.id }) { league ->
                        TvLeagueChip(
                            label = if (isArabicLocale) league.displayNameAr else league.displayNameEn,
                            selected = uiState.selectedLeagueId == league.id,
                            onClick = { viewModel.selectLeagueFilter(league.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                when {
                    uiState.isLoadingMatches -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFFA855F7))
                        }
                    }

                    uiState.groupedMatches.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.radar_no_matches),
                                color = Color(0xFF8E95A5),
                                fontSize = 16.sp
                            )
                        }
                    }

                    else -> {
                        // Horizontal competition rows inside a vertical LazyColumn
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 4.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(uiState.groupedMatches, key = { it.leagueId }) { group ->
                                TvCompetitionMatchesRow(
                                    group = group,
                                    isArabicLocale = isArabicLocale,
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
                            CircularProgressIndicator(color = Color(0xFFA855F7))
                        }
                    }

                    uiState.trendingItems.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.radar_no_trending),
                                color = Color(0xFF8E95A5),
                                fontSize = 16.sp
                            )
                        }
                    }

                    else -> {
                        val trendingMovies = uiState.trendingMovies
                        val trendingSeries = uiState.trendingSeries
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(5),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 32.dp, vertical = 10.dp),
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

@Composable
private fun TvCompetitionMatchesRow(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    onMatchClick: (RadarMatch) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusGroup()
    ) {
        CompetitionRowHeader(
            group = group,
            isArabicLocale = isArabicLocale,
            horizontalPadding = 32.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                group.matches,
                key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
            ) { match ->
                TvCompactRadarMatchCard(
                    match = match,
                    onClick = { onMatchClick(match) }
                )
            }
        }
    }
}

@Composable
internal fun TvCompactRadarMatchCard(
    match: RadarMatch,
    showLeagueLabel: Boolean = false,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLive = match.status.isLiveNow
    val isFinished = match.status == com.eliteprime.app.data.model.RadarMatchStatus.FINISHED
    val homeAccent = remember(match.homeTeam) { teamAccentColor(match.homeTeam) }
    val awayAccent = remember(match.awayTeam) { teamAccentColor(match.awayTeam) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when {
            isFinished && isFocused -> Color(0xFF28213A)
            isFinished -> Color(0xFF181424)
            isFocused -> Color(0xFF241548)
            else -> Color(0xFF160E2B)
        },
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = when {
                isFinished && isFocused -> Color(0xFFD8B4FE)
                isFinished -> Color(0x389EA6B5)
                isFocused -> Color(0xFFA855F7)
                isLive -> Color(0x88FF1744)
                else -> Color(0x36A855F7)
            }
        ),
        modifier = Modifier
            .width(276.dp)
            .graphicsLayer {
                val scale = if (isFocused) 1.03f else 1f
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isFinished) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                if (isFocused) Color(0xFF322848) else Color(0xFF211C30),
                                if (isFocused) Color(0xFF28213A) else Color(0xFF181424),
                                if (isFocused) Color(0xFF322848) else Color(0xFF211C30)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                homeAccent.copy(alpha = if (isFocused) 0.30f else 0.22f),
                                if (isFocused) Color(0xFF241548) else Color(0xFF160E2B),
                                awayAccent.copy(alpha = if (isFocused) 0.30f else 0.22f)
                            )
                        )
                    }
                )
        ) {
            CompactMatchCardContent(
                match = match,
                showLeagueLabel = showLeagueLabel
            )
        }
    }
}

@Composable
private fun TvRadarSubTabButton(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            isFocused -> activeColor.copy(alpha = 0.28f)
            selected -> activeColor.copy(alpha = 0.18f)
            else -> Color(0xFF160E2B)
        },
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = when {
                isFocused -> Color.White
                selected -> activeColor
                else -> Color(0x28A855F7)
            }
        ),
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isFocused || selected) activeColor else Color(0xFF9AA3B5),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                color = if (isFocused || selected) Color.White else Color(0xFFA8B0C0),
                fontSize = 12.5.sp,
                fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TvLeagueChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = when {
            isFocused -> Color(0xFFA855F7).copy(alpha = 0.32f)
            selected -> Color(0xFFA855F7).copy(alpha = 0.22f)
            else -> Color(0xFF160E2B)
        },
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = when {
                isFocused -> Color.White
                selected -> Color(0xFFA855F7)
                else -> Color(0x28A855F7)
            }
        ),
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = if (isFocused || selected) Color.White else Color(0xFFB8B2C8),
            fontSize = 11.5.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun TvTrendingMediaCard(
    rank: Int,
    resolved: ResolvedTrendingMedia,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val item = resolved.item
    val posterUrl = resolved.displayPosterUrl

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF160E2B),
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = when {
                isFocused -> Color(0xFFA855F7)
                resolved.isPlayableInCatalog -> Color(0x55A855F7)
                else -> Color(0x22FFFFFF)
            }
        ),
        modifier = Modifier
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .background(Color(0xFF1E1338))
            ) {
                if (posterUrl.isNotBlank()) {
                    AsyncImage(
                        model = posterUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = if (item.isMovie) Icons.Default.Movie else Icons.Default.Tv,
                        contentDescription = null,
                        tint = Color(0xFF6B5B8A),
                        modifier = Modifier
                            .size(40.dp)
                            .align(Alignment.Center)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xEE090514))
                            )
                        )
                )

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC090514),
                    border = BorderStroke(1.dp, Color(0xFFA855F7)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "#$rank",
                        color = Color(0xFFD8B4FE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xDD190E2E),
                    border = BorderStroke(1.dp, Color(0x88A855F7)),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.radar_trending_watching_now)} • ${item.viewsCount}",
                        color = Color(0xFFE9D5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        if (item.isMovie) R.string.radar_trending_type_movie
                        else R.string.radar_trending_type_series
                    ),
                    color = Color(0xFF00E5FF),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
