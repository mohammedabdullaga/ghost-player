package com.eliteprime.app.ui.screens.radar

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.model.MatchDayRelation
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.MeemMobilePillChip
import com.eliteprime.app.ui.components.MeemMobileRailScaffold
import com.eliteprime.app.ui.components.InlineMetaPill
import com.eliteprime.app.ui.components.MobileNavTab
import com.eliteprime.app.ui.components.resolveCardDisplayTitle
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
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

    MeemMobileRailScaffold(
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
                    MeemMobilePillChip(
                        label = stringResource(R.string.radar_tab_matches),
                        icon = Icons.Default.SportsSoccer,
                        selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                        onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                    )
                    MeemMobilePillChip(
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
                    MeemMobilePillChip(
                        label = stringResource(R.string.radar_tab_matches),
                        icon = Icons.Default.SportsSoccer,
                        selected = uiState.activeSubTab == RadarSubTab.SPORTS_RADAR,
                        modifier = Modifier.weight(1f),
                        onClick = { viewModel.selectSubTab(RadarSubTab.SPORTS_RADAR) }
                    )
                    MeemMobilePillChip(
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
                        uiState.availableLeagueChips
                    }

                    // Dynamic League Filter Chips (only shows active competitions present in today's/upcoming slate)
                    if (filterLeagues.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item {
                                MeemMobilePillChip(
                                    label = stringResource(R.string.radar_filter_all),
                                    selected = uiState.selectedLeagueId == null,
                                    onClick = { viewModel.selectLeagueFilter(null) }
                                )
                            }
                            items(filterLeagues, key = { it.id }) { league ->
                                MeemMobilePillChip(
                                    label = league.displayTitle(isArabicLocale),
                                    selected = uiState.selectedLeagueId == league.id,
                                    onClick = { viewModel.selectLeagueFilter(league.id) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    PullToRefreshBox(
                        isRefreshing = uiState.isRefreshing,
                        onRefresh = { viewModel.refreshCurrentTab() },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        when {
                            uiState.isLoadingMatches && uiState.matches.isEmpty() -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = AppColors.Brand)
                                }
                            }

                            uiState.groupedMatches.isEmpty() -> {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(24.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    item {
                                        Text(
                                            text = stringResource(R.string.radar_no_matches),
                                            color = AppColors.TextSecondary,
                                            fontSize = 14.sp,
                                            textAlign = TextAlign.Center
                                        )
                                    }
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
 * Broadcast-grade competition section header with accent rail, frosted crest badge,
 * bold league name, match count pill, and fading editorial hairline divider.
 */
@Composable
internal fun CompetitionRowHeader(
    group: CompetitionMatchGroup,
    isArabicLocale: Boolean,
    horizontalPadding: Dp
) {
    val palette = LocalBrandPalette.current
    val title = group.displayTitle(isArabicLocale)
    val isCup = group.isCup
    val liveCount = remember(group.matches) { group.matches.count { it.status.isLiveNow } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Vertical broadcast accent bar
        Box(
            modifier = Modifier
                .width(3.5.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (liveCount > 0) AppColors.Live else palette.primary)
        )

        // Frosted circular competition crest plate so dark crests stay crisp on dark canvas
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (group.badgeUrl.isNotBlank()) {
                SubcomposeAsyncImage(
                    model = group.badgeUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    error = {
                        Icon(
                            imageVector = if (isCup) Icons.Default.EmojiEvents else Icons.Default.SportsSoccer,
                            contentDescription = null,
                            tint = palette.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            } else {
                Icon(
                    imageVector = if (isCup) Icons.Default.EmojiEvents else Icons.Default.SportsSoccer,
                    contentDescription = null,
                    tint = palette.secondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        Text(
            text = title,
            color = palette.textPrimary,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = "${group.matches.size}",
            color = Color(0xFF7E8694),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )

        if (liveCount > 0) {
            Surface(
                shape = CircleShape,
                color = AppColors.Live.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, AppColors.Live.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(AppColors.Live)
                    )
                    Text(
                        text = "$liveCount ${stringResource(R.string.radar_status_live)}",
                        color = AppColors.Live,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Subtle fading editorial divider filling the rest of the header row
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.12f),
                            Color.Transparent
                        )
                    )
                )
        )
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
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val isLive = match.status.isLiveNow
    val cardShape = shapes.cardShape

    Box(
        modifier = modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .clip(cardShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        if (isLive) AppColors.Live.copy(alpha = 0.10f) else palette.surfaceElevated,
                        palette.surface
                    )
                )
            )
            .border(
                width = if (isLive) 1.5.dp else 1.dp,
                color = if (isLive) AppColors.Live.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.09f),
                shape = cardShape
            )
            .clickable { onClick() }
    ) {
        CompactMatchCardContent(
            match = match,
            showLeagueLabel = showLeagueLabel,
            isExpanded = false
        )
    }
}

/**
 * Broadcast-grade match scoreboard card:
 * - Top bar: status/day/time badge on start + crisp channels/goals action pill on end.
 * - Center scoreboard: Full-color frosted team crests & names flanking a bold score/kickoff plate.
 */
@Composable
internal fun CompactMatchCardContent(
    match: RadarMatch,
    showLeagueLabel: Boolean = false,
    isExpanded: Boolean = false
) {
    val palette = LocalBrandPalette.current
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
    val homeInt = match.homeScore.toIntOrNull()
    val awayInt = match.awayScore.toIntOrNull()
    val homeLeading = homeInt != null && awayInt != null && homeInt > awayInt
    val awayLeading = homeInt != null && awayInt != null && awayInt > homeInt

    val badgeSize = if (isExpanded) 46 else 36
    val teamFontSize = if (isExpanded) 13.5.sp else 11.5.sp
    val teamLineHeight = if (isExpanded) 16.sp else 14.sp
    val scoreFontSize = if (isExpanded) 22.sp else 16.sp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isExpanded) 18.dp else 12.dp,
                vertical = if (isExpanded) 14.dp else 10.dp
            ),
        verticalArrangement = Arrangement.spacedBy(if (isExpanded) 12.dp else 9.dp)
    ) {
        // Top Broadcast Meta Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showLeagueLabel && leagueLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = palette.background.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, palette.divider.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = leagueLabel,
                        color = palette.textSecondary,
                        fontSize = if (isExpanded) 10.5.sp else 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = if (isExpanded) 170.dp else 132.dp)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            } else {
                MatchDayTimePill(match = match)
            }

            // Secondary channel/goals pill trigger
            Surface(
                shape = CircleShape,
                color = when {
                    isLive -> AppColors.Live.copy(alpha = 0.18f)
                    else -> Color.White.copy(alpha = 0.07f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        isLive -> AppColors.Live.copy(alpha = 0.65f)
                        else -> Color.White.copy(alpha = 0.13f)
                    }
                )
            ) {
                Row(
                    modifier = Modifier.padding(
                        horizontal = if (isExpanded) 10.dp else 8.dp,
                        vertical = if (isExpanded) 4.dp else 3.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = when {
                            isLive -> AppColors.Live
                            isFinished -> Color(0xFF9CA3AF)
                            else -> palette.primary
                        },
                        modifier = Modifier.size(if (isExpanded) 12.5.sp.value.dp else 11.dp)
                    )
                    Text(
                        text = when {
                            isFinished -> stringResource(R.string.radar_goals_section_title)
                            match.tvChannels.size == 1 -> stringResource(R.string.radar_channel_single)
                            match.tvChannels.size > 1 -> stringResource(R.string.radar_channels_count, match.tvChannels.size)
                            else -> stringResource(R.string.radar_watch_channels)
                        },
                        color = when {
                            isLive -> AppColors.Live
                            isFinished -> Color(0xFFB6BDCB)
                            else -> Color(0xFFF3F5F8)
                        },
                        fontSize = if (isExpanded) 10.5.sp else 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        // Broadcast Scoreboard Row: Home Crest+Name | Center Score/Kickoff Capsule | Away Crest+Name
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isExpanded) 12.dp else 6.dp)
        ) {
            // Home Team
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isExpanded) 7.dp else 5.dp)
            ) {
                TeamBadge(
                    url = match.homeBadgeSmallUrl,
                    contentDescription = match.homeTeam,
                    sizeDp = badgeSize,
                    dimmed = isFinished && awayLeading
                )
                Text(
                    text = match.homeTeam,
                    color = if (isFinished && awayLeading) palette.textSecondary else palette.textPrimary,
                    fontSize = teamFontSize,
                    lineHeight = teamLineHeight,
                    fontWeight = if (homeLeading || !isFinished) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = if (isExpanded) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = if (isExpanded) 32.dp else 16.dp)
                )
            }

            // Center Broadcast Score / Kickoff Plate
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = when {
                    isLive -> AppColors.Live.copy(alpha = 0.18f)
                    else -> Color.Black.copy(alpha = 0.52f)
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = when {
                        isLive -> AppColors.Live.copy(alpha = 0.72f)
                        else -> Color.White.copy(alpha = 0.09f)
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = if (isExpanded) 96.dp else 70.dp)
                        .padding(
                            horizontal = if (isExpanded) 14.dp else 10.dp,
                            vertical = if (isExpanded) 9.dp else 6.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (hasScore) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = match.homeScore,
                                color = when {
                                    isLive -> AppColors.Live
                                    awayLeading -> palette.textSecondary
                                    else -> palette.textPrimary
                                },
                                fontSize = scoreFontSize,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "-",
                                color = palette.textSecondary.copy(alpha = 0.55f),
                                fontSize = if (isExpanded) 16.sp else 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = match.awayScore,
                                color = when {
                                    isLive -> AppColors.Live
                                    homeLeading -> palette.textSecondary
                                    else -> palette.textPrimary
                                },
                                fontSize = scoreFontSize,
                                fontWeight = FontWeight.Black
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (isLive) {
                                Box(
                                    modifier = Modifier
                                        .size(5.5.dp)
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
                                color = if (isLive) AppColors.Live else Color(0xFF9CA3AF),
                                fontSize = if (isExpanded) 10.sp else 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    } else {
                        Text(
                            text = match.formatLocalKickoffTime().ifBlank { "VS" },
                            color = palette.textPrimary,
                            fontSize = if (isExpanded) 17.sp else 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = when (match.matchDayRelation()) {
                                MatchDayRelation.TODAY -> stringResource(R.string.radar_day_today)
                                MatchDayRelation.TOMORROW -> stringResource(R.string.radar_day_tomorrow)
                                MatchDayRelation.OTHER -> match.formatShortDate()
                            },
                            color = palette.primary,
                            fontSize = if (isExpanded) 10.sp else 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Away Team
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isExpanded) 7.dp else 5.dp)
            ) {
                TeamBadge(
                    url = match.awayBadgeSmallUrl,
                    contentDescription = match.awayTeam,
                    sizeDp = badgeSize,
                    dimmed = isFinished && homeLeading
                )
                Text(
                    text = match.awayTeam,
                    color = if (isFinished && homeLeading) palette.textSecondary else palette.textPrimary,
                    fontSize = teamFontSize,
                    lineHeight = teamLineHeight,
                    fontWeight = if (awayLeading || !isFinished) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = if (isExpanded) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.heightIn(min = if (isExpanded) 32.dp else 16.dp)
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
        RadarMatchStatus.HALFTIME -> Triple(Color.White.copy(alpha = 0.08f), LocalBrandPalette.current.primary, stringResource(R.string.radar_status_ht))
        RadarMatchStatus.FINISHED -> Triple(Color.White.copy(alpha = 0.06f), Color(0xFF9CA3AF), "${stringResource(R.string.radar_status_ft)} • $dayLabel")
        RadarMatchStatus.POSTPONED -> Triple(Color.White.copy(alpha = 0.06f), AppColors.Warning, stringResource(R.string.radar_status_postponed))
        RadarMatchStatus.NOT_STARTED -> Triple(Color.White.copy(alpha = 0.06f), Color(0xFFA1A8B6), scheduledLabel)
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

private fun teamMonogram(teamName: String): String {
    val words = teamName.trim().split(Regex("[\\s-]+")).filter { it.isNotBlank() }
    return when {
        words.isEmpty() -> "FC"
        words.size == 1 -> words[0].take(3).uppercase(Locale.US)
        else -> words.take(3).map { it.first() }.joinToString("").uppercase(Locale.US)
    }
}

@Composable
internal fun TeamBadge(
    url: String,
    contentDescription: String,
    sizeDp: Int = 38,
    dimmed: Boolean = false
) {
    val accent = remember(contentDescription) { teamAccentColor(contentDescription) }
    val monogram = remember(contentDescription) { teamMonogram(contentDescription) }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val fallbackCrest: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(accent.copy(alpha = 0.24f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monogram,
                    color = Color.White.copy(alpha = if (dimmed) 0.78f else 0.96f),
                    fontSize = (sizeDp * 0.29f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }

        if (url.isNotBlank()) {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding((sizeDp * 0.14f).dp)
                    .alpha(if (dimmed) 0.84f else 1f),
                loading = { fallbackCrest() },
                error = { fallbackCrest() }
            )
        } else {
            fallbackCrest()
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
                        error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                    )
                } else {
                    MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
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
