package com.eliteprime.app.ui.screens.radar

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.model.MatchDayRelation
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.ui.components.MobileNavTab
import com.eliteprime.app.ui.components.MobileTopBar
import java.util.Locale
import kotlin.math.abs

@Composable
fun RadarScreen(
    onPlayChannel: (MatchedRadarChannel) -> Unit,
    onMovieClick: (Long) -> Unit,
    onSeriesClick: (Long) -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToLive: () -> Unit,
    onNavigateToCatchUp: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToMyArea: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onSearchTeam: (String) -> Unit = {},
    viewModel: RadarViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val context = LocalContext.current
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
        if (isLandscape) {
            MobileTopBar(
                activeTab = MobileNavTab.RADAR,
                isScrolled = true,
                onTabSelected = { tab ->
                    when (tab) {
                        MobileNavTab.HOME -> onNavigateToHome()
                        MobileNavTab.LIVE -> onNavigateToLive()
                        MobileNavTab.RADAR -> Unit
                        MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                        MobileNavTab.MOVIES -> onNavigateToMovies()
                        MobileNavTab.SERIES -> onNavigateToSeries()
                        MobileNavTab.MY_AREA -> onNavigateToMyArea()
                        MobileNavTab.SEARCH -> onNavigateToSearch()
                    }
                },
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings
            )

            // Ultra-compact single toolbar row in landscape so >= 2 competition rows fit above the fold
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF160E2B))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RadarSubTabPill(
                        title = stringResource(R.string.radar_tab_matches),
                        icon = Icons.Default.SportsSoccer,
                        selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                        activeColor = Color(0xFFA855F7),
                        height = 32.dp,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                    )
                    RadarSubTabPill(
                        title = stringResource(R.string.radar_tab_trending),
                        icon = Icons.Default.LocalFireDepartment,
                        selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
                        activeColor = Color(0xFFC084FC),
                        height = 32.dp,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectSubTab(RadarSubTab.TRENDING_NOW) }
                    )
                }

                IconButton(
                    onClick = { viewModel.refreshCurrentTab() },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.radar_refresh),
                        tint = Color(0xFFC084FC),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            // Portrait Top Header + Refresh
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.nav_radar_full),
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(
                    onClick = { viewModel.refreshCurrentTab() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.radar_refresh),
                        tint = Color(0xFFC084FC)
                    )
                }
            }

            // Segmented Sub-Tabs (Sports Radar | Trending Now)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF160E2B))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RadarSubTabPill(
                    title = stringResource(R.string.radar_tab_matches),
                    icon = Icons.Default.SportsSoccer,
                    selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                    activeColor = Color(0xFFA855F7),
                    height = 38.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                )
                RadarSubTabPill(
                    title = stringResource(R.string.radar_tab_trending),
                    icon = Icons.Default.LocalFireDepartment,
                    selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
                    activeColor = Color(0xFFC084FC),
                    height = 38.dp,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.selectSubTab(RadarSubTab.TRENDING_NOW) }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        when (uiState.activeSubTab) {
            RadarSubTab.SPORTS_RADAR -> {
                val filterLeagues = remember(uiState.matches) {
                    uiState.availableLeagues.ifEmpty { WhitelistedLeague.entries }
                }
                val chipVerticalPad = if (isLandscape) 4.dp else 6.dp

                // Competition Filter Chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        LeagueChip(
                            label = stringResource(R.string.radar_filter_all),
                            selected = uiState.selectedLeagueId == null,
                            verticalPad = chipVerticalPad,
                            onClick = { viewModel.selectLeagueFilter(null) }
                        )
                    }
                    items(filterLeagues, key = { it.id }) { league ->
                        LeagueChip(
                            label = if (isArabicLocale) league.displayNameAr else league.displayNameEn,
                            selected = uiState.selectedLeagueId == league.id,
                            verticalPad = chipVerticalPad,
                            onClick = { viewModel.selectLeagueFilter(league.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(if (isLandscape) 6.dp else 10.dp))

                when {
                    uiState.isLoadingMatches -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color(0xFFA855F7))
                        }
                    }

                    uiState.groupedMatches.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.radar_no_matches),
                                color = Color(0xFF8E95A5),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        val cardWidth = if (isLandscape) 268.dp else 258.dp
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = if (isLandscape) 4.dp else 6.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 12.dp else 16.dp)
                        ) {
                            items(uiState.groupedMatches, key = { it.leagueId }) { group ->
                                CompetitionMatchesRow(
                                    group = group,
                                    isArabicLocale = isArabicLocale,
                                    cardWidth = cardWidth,
                                    onMatchClick = { viewModel.onMatchClicked(it) }
                                )
                            }
                            item { Spacer(modifier = Modifier.height(14.dp)) }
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
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.radar_no_trending),
                                color = Color(0xFF8E95A5),
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    else -> {
                        val columns = if (isLandscape) 5 else 2
                        val trendingMovies = uiState.trendingMovies
                        val trendingSeries = uiState.trendingSeries
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(columns),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (trendingMovies.isNotEmpty()) {
                                item(
                                    key = "header_trending_movies",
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
                                    key = { _, item -> "movie_${item.item.mediaId}" }
                                ) { index, resolved ->
                                    MobileTrendingCard(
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
                                    key = "header_trending_series",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    TrendingSectionHeader(
                                        title = stringResource(R.string.trending_row_series_title),
                                        count = trendingSeries.size,
                                        isMovie = false,
                                        topPadding = if (trendingMovies.isNotEmpty()) 12.dp else 0.dp
                                    )
                                }
                                itemsIndexed(
                                    trendingSeries,
                                    key = { _, item -> "series_${item.item.mediaId}" }
                                ) { index, resolved ->
                                    MobileTrendingCard(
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
private fun CompetitionMatchesRow(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    cardWidth: Dp,
    onMatchClick: (RadarMatch) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        CompetitionRowHeader(
            group = group,
            isArabicLocale = isArabicLocale,
            horizontalPadding = 16.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(
                group.matches,
                key = { it.idEvent.ifBlank { "${it.homeTeam}_${it.awayTeam}_${it.dateEvent}" } }
            ) { match ->
                CompactRadarMatchCard(
                    match = match,
                    width = cardWidth,
                    onClick = { onMatchClick(match) }
                )
            }
        }
    }
}

@Composable
internal fun CompetitionRowHeader(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    horizontalPadding: Dp
) {
    val title = if (isArabicLocale) {
        group.league?.displayNameAr ?: group.fallbackName
    } else {
        group.league?.displayNameEn ?: group.fallbackName
    }
    val isCup = group.league?.isCup == true

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(Color(0xFF1F133A)),
            contentAlignment = Alignment.Center
        ) {
            if (group.badgeUrl.isNotBlank()) {
                AsyncImage(
                    model = group.badgeUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp)
                )
            } else {
                Icon(
                    imageVector = if (isCup) Icons.Default.EmojiEvents else Icons.Default.SportsSoccer,
                    contentDescription = null,
                    tint = if (isCup) Color(0xFFD8B4FE) else Color(0xFFA855F7),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Text(
            text = title,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color(0x28A855F7)
        ) {
            Text(
                text = "${group.matches.size}",
                color = Color(0xFFD8B4FE),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

@Composable
internal fun TrendingSectionHeader(
    title: String,
    count: Int,
    isMovie: Boolean,
    topPadding: Dp = 0.dp
) {
    val accent = if (isMovie) Color(0xFFA855F7) else Color(0xFF00E5FF)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isMovie) Icons.Default.Movie else Icons.Default.Tv,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = title,
            color = Color.White,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.16f)
        ) {
            Text(
                text = "$count",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
internal fun CompactRadarMatchCard(
    match: RadarMatch,
    width: Dp,
    showLeagueLabel: Boolean = false,
    onClick: () -> Unit
) {
    val status = match.status
    val isLive = status.isLiveNow
    val isFinished = status == RadarMatchStatus.FINISHED
    val homeAccent = remember(match.homeTeam) { teamAccentColor(match.homeTeam) }
    val awayAccent = remember(match.awayTeam) { teamAccentColor(match.awayTeam) }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isFinished) Color(0xFF181424) else Color(0xFF160E2B),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isFinished -> Color(0x389EA6B5)
                isLive -> Color(0x88FF1744)
                else -> Color(0x36A855F7)
            }
        ),
        modifier = Modifier
            .width(width)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isFinished) {
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFF211C30),
                                Color(0xFF181424),
                                Color(0xFF211C30)
                            )
                        )
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(
                                homeAccent.copy(alpha = 0.22f),
                                Color(0xFF160E2B),
                                awayAccent.copy(alpha = 0.22f)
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
internal fun CompactMatchCardContent(
    match: RadarMatch,
    showLeagueLabel: Boolean = false
) {
    val status = match.status
    val isLive = status.isLiveNow
    val isFinished = status == RadarMatchStatus.FINISHED
    val isArabicLocale = remember { Locale.getDefault().language == "ar" }
    val leagueLabel = remember(match.idLeague, match.leagueName, isArabicLocale) {
        val wl = WhitelistedLeague.fromId(match.idLeague)
        when {
            wl != null -> if (isArabicLocale) wl.displayNameAr else wl.displayNameEn
            else -> match.leagueName
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 11.dp, vertical = 10.dp)
    ) {
        // Top row: Day & kickoff pill (or Live/FT badge) + broadcaster count (active matches only)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MatchDayTimePill(match = match)

            if (!isFinished && match.tvChannels.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0x18FFFFFF)
                ) {
                    Text(
                        text = stringResource(R.string.radar_broadcasters_count, match.tvChannels.size),
                        color = Color(0xFFB5BDCB),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Middle row: Both team crests side-by-side around score / VS
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TeamBadge(
                    url = match.homeBadgeSmallUrl,
                    contentDescription = match.homeTeam,
                    sizeDp = 36,
                    dimmed = isFinished
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = match.homeTeam,
                    color = if (isFinished) Color(0xFF9EA5B2) else Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 6.dp)
            ) {
                val hasScore = match.homeScore.isNotBlank() && match.awayScore.isNotBlank()
                if (hasScore && status != RadarMatchStatus.NOT_STARTED) {
                    Text(
                        text = "${match.homeScore} - ${match.awayScore}",
                        color = when {
                            isLive -> Color(0xFFFF5252)
                            isFinished -> Color(0xFFC5CBD6)
                            else -> Color.White
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                } else {
                    Text(
                        text = "VS",
                        color = Color(0xFF7B859A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                TeamBadge(
                    url = match.awayBadgeSmallUrl,
                    contentDescription = match.awayTeam,
                    sizeDp = 36,
                    dimmed = isFinished
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = match.awayTeam,
                    color = if (isFinished) Color(0xFF9EA5B2) else Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(7.dp))
        HorizontalDivider(color = if (isFinished) Color(0x229EA6B5) else Color(0x16FFFFFF))
        Spacer(modifier = Modifier.height(6.dp))

        // Bottom broadcaster / league / action strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tvPreview = match.tvChannels.take(2).joinToString(" • ") { it.channelName }
            val leftLabel = when {
                isFinished -> leagueLabel.ifBlank { match.venue }
                showLeagueLabel && leagueLabel.isNotBlank() && tvPreview.isNotBlank() -> "$leagueLabel • $tvPreview"
                showLeagueLabel && leagueLabel.isNotBlank() -> leagueLabel
                else -> tvPreview.ifBlank { match.venue.ifBlank { stringResource(R.string.radar_watch_channels) } }
            }
            Text(
                text = leftLabel,
                color = if (isFinished) Color(0xFF7B8290) else Color(0xFF8E97A9),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isFinished) {
                    stringResource(R.string.radar_goals_section_title)
                } else {
                    stringResource(R.string.radar_watch_channels)
                },
                color = if (isFinished) Color(0xFFA0A8B8) else Color(0xFFC084FC),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun MatchDayTimePill(match: RadarMatch) {
    val status = match.status
    val dayLabel = when (match.matchDayRelation()) {
        MatchDayRelation.TODAY -> stringResource(R.string.radar_day_today)
        MatchDayRelation.TOMORROW -> stringResource(R.string.radar_day_tomorrow)
        MatchDayRelation.OTHER -> match.formatShortDate()
    }
    val kickoff = match.formatLocalKickoffTime()
    val scheduledLabel = if (dayLabel.isNotBlank()) "$dayLabel • $kickoff" else kickoff

    val (bg, fg, label) = when (status) {
        RadarMatchStatus.LIVE -> Triple(
            Color(0x38FF1744),
            Color(0xFFFF5252),
            if (match.rawStatus.isNotBlank() && match.rawStatus != "LIVE") {
                "${stringResource(R.string.radar_status_live)} • ${match.rawStatus}"
            } else {
                stringResource(R.string.radar_status_live)
            }
        )
        RadarMatchStatus.HALFTIME -> Triple(Color(0x38A855F7), Color(0xFFD8B4FE), stringResource(R.string.radar_status_ht))
        RadarMatchStatus.FINISHED -> Triple(Color(0xFF282238), Color(0xFFAAB2C0), "${stringResource(R.string.radar_status_ft)} • $dayLabel")
        RadarMatchStatus.POSTPONED -> Triple(Color(0x28C084FC), Color(0xFFE9D5FF), stringResource(R.string.radar_status_postponed))
        RadarMatchStatus.NOT_STARTED -> {
            val isTomorrow = match.matchDayRelation() == MatchDayRelation.TOMORROW
            if (isTomorrow) {
                Triple(Color(0x2400E5FF), Color(0xFF00E5FF), scheduledLabel)
            } else {
                Triple(Color(0x30A855F7), Color(0xFFD8B4FE), scheduledLabel)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(7.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (status == RadarMatchStatus.LIVE) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFFF1744))
                )
            }
            Text(
                text = label,
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

internal fun teamAccentColor(teamName: String): Color {
    val lower = teamName.lowercase(Locale.US)
    return when {
        "real madrid" in lower || "tottenham" in lower || "valencia" in lower -> Color(0xFFD6DEEC)
        "barcelona" in lower || "psg" in lower || "paris" in lower || "bayern" in lower -> Color(0xFF2E5BFF)
        "arsenal" in lower || "liverpool" in lower || "manchester united" in lower || "milan" in lower || "atletico" in lower || "benfica" in lower -> Color(0xFFE53935)
        "manchester city" in lower || "napoli" in lower || "lazio" in lower || "marseille" in lower -> Color(0xFF29B6F6)
        "chelsea" in lower || "inter" in lower || "al hilal" in lower || "everton" in lower || "porto" in lower -> Color(0xFF1E88E5)
        "dortmund" in lower || "al nassr" in lower || "al ittihad" in lower || "villarreal" in lower -> Color(0xFFFFC107)
        "betis" in lower || "sporting" in lower || "celtic" in lower || "al ahli" in lower -> Color(0xFF2E7D32)
        "juventus" in lower || "newcastle" in lower -> Color(0xFF90A4AE)
        else -> {
            val palette = listOf(
                Color(0xFF00B8D4),
                Color(0xFF3949AB),
                Color(0xFFD81B60),
                Color(0xFF00897B),
                Color(0xFFF4511E),
                Color(0xFF8E24AA),
                Color(0xFF1E88E5),
                Color(0xFFFFA000)
            )
            palette[abs(lower.hashCode()) % palette.size]
        }
    }
}

@Composable
private fun RadarSubTabPill(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: Color,
    height: Dp = 38.dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(9.dp),
        color = if (selected) activeColor.copy(alpha = 0.18f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, activeColor.copy(alpha = 0.55f)) else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) activeColor else Color(0xFF8E95A5),
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = title,
                color = if (selected) Color.White else Color(0xFF8E95A5),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LeagueChip(
    label: String,
    selected: Boolean,
    verticalPad: Dp = 6.dp,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) Color(0xFFA855F7).copy(alpha = 0.24f) else Color(0xFF160E2B),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Color(0xFFA855F7) else Color(0x26A855F7)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFFE9D5FF) else Color(0xFFB8B2C8),
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = verticalPad)
        )
    }
}

@Composable
internal fun TeamBadge(
    url: String,
    contentDescription: String,
    sizeDp: Int = 36,
    dimmed: Boolean = false
) {
    val desaturatedFilter = remember(dimmed) {
        if (dimmed) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.18f) })
        } else {
            null
        }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (dimmed) Color(0xFF252932) else Color(0xFF1D2434)),
        contentAlignment = Alignment.Center
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                colorFilter = desaturatedFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .alpha(if (dimmed) 0.65f else 1f)
            )
        } else {
            Icon(
                imageVector = Icons.Default.SportsSoccer,
                contentDescription = contentDescription,
                tint = if (dimmed) Color(0xFF6B7280) else Color(0xFF7D8A9F),
                modifier = Modifier.size((sizeDp / 2).dp)
            )
        }
    }
}

@Composable
private fun MobileTrendingCard(
    rank: Int,
    resolved: ResolvedTrendingMedia,
    onClick: () -> Unit
) {
    val item = resolved.item
    val posterUrl = resolved.displayPosterUrl

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF160E2B),
        border = BorderStroke(
            1.dp,
            if (resolved.isPlayableInCatalog) Color(0x55A855F7) else Color(0x22FFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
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
                        .height(70.dp)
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
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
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
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            if (item.isMovie) R.string.radar_trending_type_movie
                            else R.string.radar_trending_type_series
                        ),
                        color = Color(0xFF00E5FF),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.radar_trending_views_format, item.viewsCount),
                        color = Color(0xFF8E97A9),
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}
