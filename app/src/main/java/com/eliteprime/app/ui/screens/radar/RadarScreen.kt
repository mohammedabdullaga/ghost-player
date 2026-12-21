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
import androidx.compose.material.icons.filled.LiveTv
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
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.model.MatchDayRelation
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.ui.components.GhostAppLogoPlaceholder
import com.eliteprime.app.ui.components.GhostMobilePillChip
import com.eliteprime.app.ui.components.GhostMobileRailScaffold
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.MobileNavTab
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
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
    val screenWidthDp = configuration.screenWidthDp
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

    GhostMobileRailScaffold(
        activeTab = MobileNavTab.RADAR,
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas)
                .statusBarsPadding()
        ) {
            // Compact Editorial Header + Segmented Pill Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (isLandscape) 8.dp else 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isLandscape) {
                    Text(
                        text = stringResource(R.string.nav_radar_full),
                        color = AppColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = stringResource(R.string.nav_radar_full),
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    GhostMobilePillChip(
                        label = stringResource(R.string.radar_tab_matches),
                        icon = Icons.Default.SportsSoccer,
                        selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                        onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                    )
                    GhostMobilePillChip(
                        label = stringResource(R.string.radar_tab_trending),
                        icon = Icons.Default.LocalFireDepartment,
                        selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
                        onClick = { viewModel.selectSubTab(RadarSubTab.TRENDING_NOW) }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                }

                Surface(
                    onClick = { viewModel.refreshCurrentTab() },
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = BorderStroke(1.dp, AppColors.Outline),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.radar_refresh),
                            tint = AppColors.Brand,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (!isLandscape) {
                // Portrait Segmented Pill Sub-Tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(AppColors.CanvasElevated)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GhostMobilePillChip(
                        label = stringResource(R.string.radar_tab_matches),
                        icon = Icons.Default.SportsSoccer,
                        selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                    )
                    GhostMobilePillChip(
                        label = stringResource(R.string.radar_tab_trending),
                        icon = Icons.Default.LocalFireDepartment,
                        selected = uiState.activeSubTab == RadarSubTab.TRENDING_NOW,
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

                    // Unified Rounded League Filter Chips
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            GhostMobilePillChip(
                                label = stringResource(R.string.radar_filter_all),
                                selected = uiState.selectedLeagueId == null,
                                onClick = { viewModel.selectLeagueFilter(null) }
                            )
                        }
                        items(filterLeagues, key = { it.id }) { league ->
                            GhostMobilePillChip(
                                label = if (isArabicLocale) league.displayNameAr else league.displayNameEn,
                                selected = uiState.selectedLeagueId == league.id,
                                onClick = { viewModel.selectLeagueFilter(league.id) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    when {
                        uiState.isLoadingMatches -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = AppColors.Brand)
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
                                    color = AppColors.TextSecondary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        else -> {
                            val columns = if (isLandscape || screenWidthDp >= 580) 2 else 1
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(uiState.groupedMatches, key = { it.leagueId }) { group ->
                                    CompetitionTelemetryGrid(
                                        group = group,
                                        isArabicLocale = isArabicLocale,
                                        columns = columns,
                                        onMatchClick = { viewModel.onMatchClicked(it) }
                                    )
                                }
                                item { Spacer(modifier = Modifier.height(18.dp)) }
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
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.radar_no_trending),
                                    color = AppColors.TextSecondary,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        else -> {
                            val columns = if (isLandscape) 4 else 2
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
}

/**
 * Compact 2-column / dense telemetry strip grid per league.
 */
@Composable
private fun CompetitionTelemetryGrid(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    columns: Int,
    onMatchClick: (RadarMatch) -> Unit
) {
    val rows = remember(group.matches, columns) { group.matches.chunked(columns) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CompetitionRowHeader(
            group = group,
            isArabicLocale = isArabicLocale,
            horizontalPadding = 0.dp
        )

        rows.forEach { rowMatches ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowMatches.forEach { match ->
                    CompactRadarMatchCard(
                        match = match,
                        modifier = Modifier.weight(1f),
                        onClick = { onMatchClick(match) }
                    )
                }
                repeat(columns - rowMatches.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Subtle rounded league header chip replacing the old plain row.
 */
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
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AppColors.Surface,
            border = BorderStroke(1.dp, AppColors.Outline)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(AppColors.CanvasElevated),
                    contentAlignment = Alignment.Center
                ) {
                    if (group.badgeUrl.isNotBlank()) {
                        AsyncImage(
                            model = group.badgeUrl,
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(2.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (isCup) Icons.Default.EmojiEvents else Icons.Default.SportsSoccer,
                            contentDescription = null,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                Text(
                    text = title,
                    color = AppColors.TextPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                InlineMetaPill(text = "${group.matches.size}", accent = true)
            }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = AppColors.BrandMuted,
            modifier = Modifier.size(28.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isMovie) Icons.Default.Movie else Icons.Default.Tv,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        InlineMetaPill(text = "$count", accent = true)
    }
}

@Composable
internal fun CompactRadarMatchCard(
    match: RadarMatch,
    width: Dp? = null,
    showLeagueLabel: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isLive = match.status.isLiveNow
    val isFinished = match.status == RadarMatchStatus.FINISHED

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isFinished) AppColors.CanvasElevated.copy(alpha = 0.78f) else AppColors.CanvasElevated,
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isLive -> AppColors.Live.copy(alpha = 0.75f)
                else -> AppColors.Outline
            }
        ),
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        CompactMatchCardContent(
            match = match,
            showLeagueLabel = showLeagueLabel
        )
    }
}

/**
 * Telemetry-style compact match strip:
 * - Subtle top header: league/day chip on start + tucked channel trigger pill on end.
 * - Center telemetry row: Team crests & names flanking a center status/score capsule.
 */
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
    val hasScore = match.homeScore.isNotBlank() && match.awayScore.isNotBlank() && status != RadarMatchStatus.NOT_STARTED

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Header strip: Subtle league/day tag + secondary channel trigger tucked neatly
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showLeagueLabel && leagueLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.Surface
                ) {
                    Text(
                        text = leagueLabel,
                        color = AppColors.TextSecondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 132.dp)
                            .padding(horizontal = 7.dp, vertical = 2.5.dp)
                    )
                }
            } else {
                MatchDayTimePill(match = match)
            }

            // Secondary channel/goals pill trigger
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isFinished) AppColors.Surface else AppColors.BrandMuted,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isFinished) AppColors.Outline else AppColors.Brand.copy(alpha = 0.45f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = if (isFinished) AppColors.TextSecondary else AppColors.Brand,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = when {
                            isFinished -> stringResource(R.string.radar_goals_section_title)
                            match.tvChannels.size == 1 -> stringResource(R.string.radar_channel_single)
                            match.tvChannels.size > 1 -> stringResource(R.string.radar_channels_count, match.tvChannels.size)
                            else -> stringResource(R.string.radar_watch_channels)
                        },
                        color = if (isFinished) AppColors.TextSecondary else AppColors.Brand,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Telemetry body: Home badge+name | Center Status/Score Capsule | Away badge+name
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Home Team
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TeamBadge(
                    url = match.homeBadgeSmallUrl,
                    contentDescription = match.homeTeam,
                    sizeDp = 32,
                    dimmed = isFinished
                )
                Text(
                    text = match.homeTeam,
                    color = if (isFinished) AppColors.TextSecondary else AppColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Center Status / Score Capsule
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when {
                    isLive -> AppColors.Live.copy(alpha = 0.16f)
                    else -> AppColors.Surface
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        isLive -> AppColors.Live.copy(alpha = 0.65f)
                        else -> AppColors.Outline
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (hasScore) {
                        Text(
                            text = "${match.homeScore} : ${match.awayScore}",
                            color = if (isLive) AppColors.Live else AppColors.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isLive) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(AppColors.Live)
                                )
                            }
                            Text(
                                text = when (status) {
                                    RadarMatchStatus.LIVE -> match.rawStatus.ifBlank { stringResource(R.string.radar_status_live) }
                                    RadarMatchStatus.HALFTIME -> stringResource(R.string.radar_status_ht)
                                    RadarMatchStatus.FINISHED -> stringResource(R.string.radar_status_ft)
                                    else -> ""
                                },
                                color = if (isLive) AppColors.Live else AppColors.TextTertiary,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = match.formatLocalKickoffTime().ifBlank { "VS" },
                            color = AppColors.Brand,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = when (match.matchDayRelation()) {
                                MatchDayRelation.TODAY -> stringResource(R.string.radar_day_today)
                                MatchDayRelation.TOMORROW -> stringResource(R.string.radar_day_tomorrow)
                                MatchDayRelation.OTHER -> match.formatShortDate()
                            },
                            color = AppColors.TextTertiary,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Away Team
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TeamBadge(
                    url = match.awayBadgeSmallUrl,
                    contentDescription = match.awayTeam,
                    sizeDp = 32,
                    dimmed = isFinished
                )
                Text(
                    text = match.awayTeam,
                    color = if (isFinished) AppColors.TextSecondary else AppColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
            AppColors.Live.copy(alpha = 0.18f),
            AppColors.Live,
            if (match.rawStatus.isNotBlank() && match.rawStatus != "LIVE") {
                "${stringResource(R.string.radar_status_live)} • ${match.rawStatus}"
            } else {
                stringResource(R.string.radar_status_live)
            }
        )
        RadarMatchStatus.HALFTIME -> Triple(AppColors.BrandMuted, AppColors.Brand, stringResource(R.string.radar_status_ht))
        RadarMatchStatus.FINISHED -> Triple(AppColors.Surface, AppColors.TextSecondary, "${stringResource(R.string.radar_status_ft)} • $dayLabel")
        RadarMatchStatus.POSTPONED -> Triple(AppColors.Surface, AppColors.Warning, stringResource(R.string.radar_status_postponed))
        RadarMatchStatus.NOT_STARTED -> Triple(AppColors.Surface, AppColors.TextSecondary, scheduledLabel)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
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
                        .size(5.5.dp)
                        .clip(CircleShape)
                        .background(AppColors.Live)
                )
            }
            Text(
                text = label,
                color = fg,
                fontSize = 9.5.sp,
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
internal fun TeamBadge(
    url: String,
    contentDescription: String,
    sizeDp: Int = 34,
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
            .background(AppColors.Surface),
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
                tint = AppColors.TextTertiary,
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
    val displayTitle = remember(item.title) { resolveCardDisplayTitle(item.title) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Outline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
    ) {
        Column {
            // Pure unobstructed 2:3 poster artwork — ContentScale.Fit prevents cropping, Ghost TV logo fallback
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

            // Generous fixed-height bottom-docked metadata strip
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayTitle,
                    color = AppColors.TextPrimary,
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
                    InlineMetaPill(text = "#$rank", accent = true)
                    InlineMetaPill(
                        text = stringResource(
                            if (item.isMovie) R.string.radar_trending_type_movie
                            else R.string.radar_trending_type_series
                        )
                    )
                    InlineMetaPill(text = "🔥 ${item.viewsCount}", accent = true)
                }
            }
        }
    }
}
