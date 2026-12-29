package com.eliteprime.app.ui.tv.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.MeemThumbnailPlaceholder
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.screens.myarea.FavoriteSubFilter
import com.eliteprime.app.ui.screens.myarea.HistorySubFilter
import com.eliteprime.app.ui.screens.myarea.MyAreaTab
import com.eliteprime.app.ui.screens.myarea.MyAreaViewModel
import com.eliteprime.app.ui.tv.core.*
import com.eliteprime.app.util.DeviceRenderProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private object MyAreaTvTheme {
    val Background: Color get() = com.eliteprime.app.ui.theme.AppColors.Canvas
    val PanelTop: Color get() = com.eliteprime.app.ui.theme.AppColors.CanvasElevated
    val PanelBottom: Color get() = com.eliteprime.app.ui.theme.AppColors.Canvas
    val CardTitleBg: Color get() = com.eliteprime.app.ui.theme.AppColors.Surface
    val PrimaryTeal: Color get() = com.eliteprime.app.ui.theme.AppColors.Brand
    val AccentCyan: Color get() = com.eliteprime.app.ui.theme.AppColors.BrandStrong
    val TextWhite: Color get() = com.eliteprime.app.ui.theme.AppColors.TextPrimary
    val TextMuted: Color get() = com.eliteprime.app.ui.theme.AppColors.TextSecondary
    val DangerRed = Color(0xFFFF5252)
    val StarGold: Color get() = com.eliteprime.app.ui.theme.AppColors.Gold
}

@Composable
fun TvTrendingScreen(
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onBack: () -> Unit,
    initialTab: MyAreaTab = MyAreaTab.CONTINUE_WATCHING,
    onChannelClick: (LiveStream) -> Unit = {},
    onNavigateToMovieDetails: (Long) -> Unit = { id -> onMovieClick(Movie(id = id)) },
    onNavigateToSeriesDetails: (Long) -> Unit = { id -> onSeriesClick(Series(id = id)) },
    onResumeHistoryItem: ((PlaybackHistory) -> Unit)? = null,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToLive: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: MyAreaViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    val selectedTab by viewModel.selectedTab.collectAsState()
    val favoriteFilter by viewModel.favoriteFilter.collectAsState()
    val historyFilter by viewModel.historyFilter.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()

    val channels by viewModel.favoriteChannels.collectAsState(initial = emptyList())
    val movies by viewModel.favoriteMovies.collectAsState(initial = emptyList())
    val series by viewModel.favoriteSeries.collectAsState(initial = emptyList())
    val continueWatching by viewModel.continueWatching.collectAsState(initial = emptyList())

    val totalFavoritesCount = channels.size + movies.size + series.size
    val totalHistoryCount = continueWatching.size
    val moviesHistoryCount = remember(continueWatching) { continueWatching.count { it.type == "movie" } }
    val seriesHistoryCount = remember(continueWatching) { continueWatching.count { it.type == "series" || it.type == "series_episode" } }

    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var historyToRemove by remember { mutableStateOf<PlaybackHistory?>(null) }

    val firstSidebarRequester = remember { FocusRequester() }
    val topBarFocusRequester = remember { FocusRequester() }

    LaunchedEffect(initialTab) {
        viewModel.setTab(initialTab)
    }

    LaunchedEffect(Unit) {
        delay(220)
        runCatching { firstSidebarRequester.requestFocus() }
    }

    BackHandler { onBack() }

    val panelBrush = remember {
        Brush.verticalGradient(listOf(MyAreaTvTheme.PanelTop, MyAreaTvTheme.PanelBottom))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MyAreaTvTheme.Background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Unified Modern Top Navigation Bar
            MeemTopBar(
                activeTab = TvNavTab.FAVORITES,
                isScrolled = true,
                topBarFocusRequester = topBarFocusRequester,
                onTabSelected = { tab ->
                    when (tab) {
                        TvNavTab.HOME -> onNavigateToHome()
                        TvNavTab.LIVE -> onNavigateToLive()
                        TvNavTab.RADAR -> onNavigateToRadar()
                        TvNavTab.CATCH_UP -> onNavigateToCatchUp()
                        TvNavTab.MOVIES -> onNavigateToMovies()
                        TvNavTab.SERIES -> onNavigateToSeries()
                        TvNavTab.FAVORITES -> {}
                        TvNavTab.SEARCH -> onNavigateToSearch()
                    }
                },
                onNavigateToSettings = onNavigateToSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 8.dp)
            )

            // 2. Dual-Pane Glassmorphic Content Area
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 36.dp, end = 36.dp, top = 4.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // --- LEFT SIDEBAR PANE (26%) ---
                Column(
                    modifier = Modifier
                        .weight(0.26f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(panelBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                ) {
                    // Sidebar Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .background(Color.White.copy(alpha = 0.03f))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x1F00E5FF))
                                .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = MyAreaTvTheme.AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.tv_my_area_header),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.tv_my_area_stats, totalFavoritesCount, totalHistoryCount),
                                color = MyAreaTvTheme.TextMuted,
                                fontWeight = FontWeight.Medium,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.tv_my_area_main_sections),
                                color = MyAreaTvTheme.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        // Primary Mode: Continue Watching (1st)
                        item {
                            TvMyAreaSidebarItem(
                                label = stringResource(R.string.home_continue_watching),
                                icon = Icons.Rounded.History,
                                count = totalHistoryCount,
                                isSelected = selectedTab == MyAreaTab.CONTINUE_WATCHING,
                                modifier = Modifier.focusRequester(firstSidebarRequester),
                                onClick = {
                                    viewModel.setTab(MyAreaTab.CONTINUE_WATCHING)
                                    scope.launch { gridState.scrollToItem(0) }
                                }
                            )
                        }

                        // Primary Mode: Favorites (2nd)
                        item {
                            TvMyAreaSidebarItem(
                                label = stringResource(R.string.my_area_favorites),
                                icon = Icons.Rounded.Favorite,
                                count = totalFavoritesCount,
                                isSelected = selectedTab == MyAreaTab.FAVORITES,
                                onClick = {
                                    viewModel.setTab(MyAreaTab.FAVORITES)
                                    scope.launch { gridState.scrollToItem(0) }
                                }
                            )
                        }

                        item {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(if (selectedTab == MyAreaTab.FAVORITES) R.string.tv_my_area_filter_fav else R.string.tv_my_area_filter_hist),
                                color = MyAreaTvTheme.TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }

                        if (selectedTab == MyAreaTab.FAVORITES) {
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.tv_my_area_all_fav),
                                    icon = Icons.Default.GridView,
                                    count = totalFavoritesCount,
                                    isSelected = favoriteFilter == FavoriteSubFilter.ALL,
                                    onClick = {
                                        viewModel.setFavoriteFilter(FavoriteSubFilter.ALL)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.my_area_fav_movies),
                                    icon = Icons.Default.Movie,
                                    count = movies.size,
                                    isSelected = favoriteFilter == FavoriteSubFilter.MOVIES,
                                    onClick = {
                                        viewModel.setFavoriteFilter(FavoriteSubFilter.MOVIES)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.my_area_fav_series),
                                    icon = Icons.Default.VideoLibrary,
                                    count = series.size,
                                    isSelected = favoriteFilter == FavoriteSubFilter.SERIES,
                                    onClick = {
                                        viewModel.setFavoriteFilter(FavoriteSubFilter.SERIES)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.my_area_live_channels),
                                    icon = Icons.Default.LiveTv,
                                    count = channels.size,
                                    isSelected = favoriteFilter == FavoriteSubFilter.CHANNELS,
                                    onClick = {
                                        viewModel.setFavoriteFilter(FavoriteSubFilter.CHANNELS)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                        } else {
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.tv_my_area_all_hist),
                                    icon = Icons.Default.GridView,
                                    count = totalHistoryCount,
                                    isSelected = historyFilter == HistorySubFilter.ALL,
                                    onClick = {
                                        viewModel.setHistoryFilter(HistorySubFilter.ALL)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.tv_my_area_cw_movies),
                                    icon = Icons.Default.Movie,
                                    count = moviesHistoryCount,
                                    isSelected = historyFilter == HistorySubFilter.MOVIES,
                                    onClick = {
                                        viewModel.setHistoryFilter(HistorySubFilter.MOVIES)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                            item {
                                TvMyAreaSidebarItem(
                                    label = stringResource(R.string.tv_my_area_cw_series),
                                    icon = Icons.Default.VideoLibrary,
                                    count = seriesHistoryCount,
                                    isSelected = historyFilter == HistorySubFilter.SERIES,
                                    onClick = {
                                        viewModel.setHistoryFilter(HistorySubFilter.SERIES)
                                        scope.launch { gridState.scrollToItem(0) }
                                    }
                                )
                            }
                        }
                    }

                    // Bottom Action Footer
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                    Box(modifier = Modifier.padding(12.dp)) {
                        if (selectedTab == MyAreaTab.CONTINUE_WATCHING && totalHistoryCount > 0) {
                            var isClearFocused by remember { mutableStateOf(false) }
                            TvSurfaceCard(
                                onClick = { showClearHistoryDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .onFocusChanged { isClearFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = MyAreaTvTheme.DangerRed.copy(alpha = 0.14f),
                                    focusedContainerColor = MyAreaTvTheme.DangerRed
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, MyAreaTvTheme.DangerRed.copy(alpha = 0.4f))),
                                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = null,
                                        tint = if (isClearFocused) Color.White else MyAreaTvTheme.DangerRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.cw_clear_title),
                                        color = if (isClearFocused) Color.White else MyAreaTvTheme.DangerRed,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        } else {
                            var isSyncFocused by remember { mutableStateOf(false) }
                            val syncStartedMsg = stringResource(R.string.sync_started_toast)
                            val syncSuccessMsg = stringResource(R.string.sync_success_toast)
                            val syncFailedMsg = stringResource(R.string.sync_failed_toast)
                            TvSurfaceCard(
                                onClick = {
                                    Toast.makeText(context, syncStartedMsg, Toast.LENGTH_SHORT).show()
                                    viewModel.syncCatalog { success ->
                                        Toast.makeText(
                                            context,
                                            if (success) syncSuccessMsg else syncFailedMsg,
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .onFocusChanged { isSyncFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color(0x1A00E5FF),
                                    focusedContainerColor = MyAreaTvTheme.PrimaryTeal
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, Color(0x4000E5FF))),
                                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = if (isSyncFocused) Color(0xFF080A0F) else MyAreaTvTheme.AccentCyan,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            tint = if (isSyncFocused) Color(0xFF080A0F) else MyAreaTvTheme.AccentCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(if (isSyncing) R.string.nav_refreshing else R.string.nav_refresh_content),
                                        color = if (isSyncFocused) Color(0xFF080A0F) else MyAreaTvTheme.TextWhite,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // --- RIGHT CONTENT PANE (74%) ---
                Column(
                    modifier = Modifier
                        .weight(0.74f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(panelBrush)
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                ) {
                    val activeHeaderTitle = when (selectedTab) {
                        MyAreaTab.FAVORITES -> when (favoriteFilter) {
                            FavoriteSubFilter.ALL -> stringResource(R.string.tv_my_area_header_all_fav)
                            FavoriteSubFilter.CHANNELS -> stringResource(R.string.tv_my_area_header_fav_channels)
                            FavoriteSubFilter.MOVIES -> stringResource(R.string.my_area_fav_movies)
                            FavoriteSubFilter.SERIES -> stringResource(R.string.my_area_fav_series)
                        }
                        MyAreaTab.CONTINUE_WATCHING -> when (historyFilter) {
                            HistorySubFilter.ALL -> stringResource(R.string.tv_my_area_header_cw_all)
                            HistorySubFilter.MOVIES -> stringResource(R.string.tv_my_area_header_cw_movies)
                            HistorySubFilter.SERIES -> stringResource(R.string.tv_my_area_header_cw_series)
                        }
                    }

                    val activeHeaderCount = when (selectedTab) {
                        MyAreaTab.FAVORITES -> when (favoriteFilter) {
                            FavoriteSubFilter.ALL -> totalFavoritesCount
                            FavoriteSubFilter.CHANNELS -> channels.size
                            FavoriteSubFilter.MOVIES -> movies.size
                            FavoriteSubFilter.SERIES -> series.size
                        }
                        MyAreaTab.CONTINUE_WATCHING -> when (historyFilter) {
                            HistorySubFilter.ALL -> totalHistoryCount
                            HistorySubFilter.MOVIES -> moviesHistoryCount
                            HistorySubFilter.SERIES -> seriesHistoryCount
                        }
                    }

                    // Content Top Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(62.dp)
                            .background(Color.White.copy(alpha = 0.03f))
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MyAreaTvTheme.AccentCyan)
                            )
                            Text(
                                text = activeHeaderTitle,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 16.sp
                            )
                            Box(
                                modifier = Modifier
                                    .background(Color(0x1F00E5FF), RoundedCornerShape(8.dp))
                                    .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.items_count, activeHeaderCount),
                                    color = MyAreaTvTheme.AccentCyan,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        if (activeHeaderCount > 0) {
                            Text(
                                text = stringResource(R.string.tv_my_area_long_press_hint),
                                color = MyAreaTvTheme.TextMuted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                    // Content Grid or Empty State
                    if (activeHeaderCount == 0) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x1400E5FF))
                                        .border(1.dp, Color(0x3300E5FF), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == MyAreaTab.FAVORITES) Icons.Rounded.Favorite else Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = MyAreaTvTheme.AccentCyan,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Text(
                                    text = stringResource(if (selectedTab == MyAreaTab.FAVORITES) R.string.my_area_fav_empty_title else R.string.home_history_empty),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp
                                )
                                Text(
                                    text = stringResource(
                                        if (selectedTab == MyAreaTab.FAVORITES) R.string.tv_my_area_empty_fav_desc
                                        else R.string.tv_my_area_empty_cw_desc
                                    ),
                                    color = MyAreaTvTheme.TextMuted,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else if (selectedTab == MyAreaTab.FAVORITES) {
                        val showChannels = favoriteFilter == FavoriteSubFilter.ALL || favoriteFilter == FavoriteSubFilter.CHANNELS
                        val showMovies = favoriteFilter == FavoriteSubFilter.ALL || favoriteFilter == FavoriteSubFilter.MOVIES
                        val showSeries = favoriteFilter == FavoriteSubFilter.ALL || favoriteFilter == FavoriteSubFilter.SERIES

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(4),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            // 1. Movies (1st)
                            if (showMovies && movies.isNotEmpty()) {
                                if (favoriteFilter == FavoriteSubFilter.ALL) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        TvMyAreaSectionHeader(
                                            title = stringResource(R.string.my_area_fav_movies),
                                            count = movies.size,
                                            icon = Icons.Default.Movie
                                        )
                                    }
                                }
                                itemsIndexed(movies, key = { _, m -> "fav_mv_${m.id}" }) { _, movie ->
                                    TvMyAreaVodCard(
                                        title = cleanStreamName(movie.name),
                                        rawTitle = movie.name,
                                        posterUrl = movie.streamIcon ?: movie.backdropUrl,
                                        rating = movie.rating,
                                        badgeText = stringResource(R.string.badge_movie),
                                        onClick = { onMovieClick(movie) },
                                        onLongClick = { viewModel.toggleFavorite(movie) }
                                    )
                                }
                            }

                            // 2. Series (2nd)
                            if (showSeries && series.isNotEmpty()) {
                                if (favoriteFilter == FavoriteSubFilter.ALL) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        TvMyAreaSectionHeader(
                                            title = stringResource(R.string.my_area_fav_series),
                                            count = series.size,
                                            icon = Icons.Default.VideoLibrary
                                        )
                                    }
                                }
                                itemsIndexed(series, key = { _, s -> "fav_sr_${s.id}" }) { _, seriesItem ->
                                    TvMyAreaVodCard(
                                        title = cleanStreamName(seriesItem.name),
                                        rawTitle = seriesItem.name,
                                        posterUrl = seriesItem.cover ?: seriesItem.backdropUrl,
                                        rating = seriesItem.rating,
                                        badgeText = stringResource(R.string.badge_series),
                                        onClick = { onSeriesClick(seriesItem) },
                                        onLongClick = { viewModel.toggleFavorite(seriesItem) }
                                    )
                                }
                            }

                            // 3. Channels (3rd / Last)
                            if (showChannels && channels.isNotEmpty()) {
                                if (favoriteFilter == FavoriteSubFilter.ALL) {
                                    item(span = { GridItemSpan(maxLineSpan) }) {
                                        TvMyAreaSectionHeader(
                                            title = stringResource(R.string.my_area_live_channels),
                                            count = channels.size,
                                            icon = Icons.Default.LiveTv
                                        )
                                    }
                                }
                                itemsIndexed(channels, key = { _, ch -> "fav_ch_${ch.id}" }) { _, channel ->
                                    TvMyAreaChannelCard(
                                        channel = channel,
                                        onClick = { onChannelClick(channel) },
                                        onLongClick = { viewModel.toggleFavorite(channel) }
                                    )
                                }
                            }
                        }
                    } else {
                        val filteredHistory = remember(continueWatching, historyFilter) {
                            when (historyFilter) {
                                HistorySubFilter.ALL -> continueWatching
                                HistorySubFilter.MOVIES -> continueWatching.filter { it.type == "movie" }
                                HistorySubFilter.SERIES -> continueWatching.filter { it.type == "series" || it.type == "series_episode" }
                            }
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(20.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            itemsIndexed(filteredHistory, key = { index, h -> "hist_${h.type}_${h.streamId}_$index" }) { _, history ->
                                val progressFraction = remember(history.lastPositionMs, history.durationMs) {
                                    if (history.durationMs > 0L) {
                                        (history.lastPositionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0.02f, 1f)
                                    } else 0f
                                }
                                val isSeriesItem = history.type == "series" || history.type == "series_episode"
                                val episodeBadge = if (isSeriesItem && history.seasonNumber != null && history.episodeNumber != null) {
                                    "S${history.seasonNumber} E${history.episodeNumber}"
                                } else null
                                TvMyAreaContinueWatchingCard(
                                    title = cleanStreamName(history.name),
                                    rawTitle = history.name,
                                    thumbnailUrl = history.backdropUrl ?: history.posterUrl,
                                    badgeText = stringResource(if (isSeriesItem) R.string.badge_series else R.string.badge_movie),
                                    episodeBadge = episodeBadge,
                                    progressFraction = progressFraction,
                                    onClick = {
                                        if (onResumeHistoryItem != null) {
                                            onResumeHistoryItem(history)
                                        } else if (isSeriesItem) {
                                            val targetSeriesId = history.seriesId ?: history.streamId
                                            onNavigateToSeriesDetails(targetSeriesId)
                                        } else {
                                            onNavigateToMovieDetails(history.streamId)
                                        }
                                    },
                                    onLongClick = { historyToRemove = history }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (historyToRemove != null) {
        val target = historyToRemove!!
        TvConfirmDialog(
            title = stringResource(R.string.history_remove_title),
            message = stringResource(R.string.history_remove_msg, cleanStreamName(target.name)),
            confirmText = stringResource(R.string.generic_remove),
            confirmColor = MyAreaTvTheme.DangerRed,
            icon = Icons.Default.Delete,
            onConfirm = {
                viewModel.removeFromHistory(target)
                historyToRemove = null
            },
            onDismiss = { historyToRemove = null }
        )
    }

    if (showClearHistoryDialog) {
        TvConfirmDialog(
            title = stringResource(R.string.cw_clear_title),
            message = stringResource(R.string.tv_my_area_clear_confirm),
            confirmText = stringResource(R.string.cw_clear_all),
            confirmColor = MyAreaTvTheme.DangerRed,
            icon = Icons.Default.DeleteSweep,
            onConfirm = {
                viewModel.clearAllHistory()
                showClearHistoryDialog = false
            },
            onDismiss = { showClearHistoryDialog = false }
        )
    }
}

@Composable
private fun TvMyAreaSidebarItem(
    label: String,
    icon: ImageVector,
    count: Int,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isReduced = DeviceRenderProfile.isReducedTier()

    val containerBg = when {
        isFocused -> MyAreaTvTheme.PrimaryTeal
        isSelected -> Color(0x2900E5FF)
        else -> Color(0x0DFFFFFF)
    }

    val contentColor = when {
        isFocused -> Color(0xFF080A0F)
        isSelected -> Color.White
        else -> Color(0xFFCBD5E1)
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isReduced) 1.0f else 1.02f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(13.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerBg,
            focusedContainerColor = MyAreaTvTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isSelected) {
                Border(BorderStroke(1.5.dp, Color(0x8000E5FF)))
            } else {
                Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.06f)))
            },
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        when {
                            isFocused -> Color(0xFF080A0F)
                            isSelected -> MyAreaTvTheme.AccentCyan
                            else -> Color.Transparent
                        }
                    )
            )
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = when {
                    isFocused -> Color(0xFF080A0F)
                    isSelected -> MyAreaTvTheme.AccentCyan
                    else -> MyAreaTvTheme.TextMuted
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                color = contentColor,
                fontSize = 13.5.sp,
                fontWeight = if (isFocused || isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .background(
                        color = when {
                            isFocused -> Color(0x26080A0F)
                            isSelected -> Color(0x3300E5FF)
                            else -> Color(0x14FFFFFF)
                        },
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    color = when {
                        isFocused -> Color(0xFF080A0F)
                        isSelected -> MyAreaTvTheme.AccentCyan
                        else -> MyAreaTvTheme.TextMuted
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

@Composable
private fun TvMyAreaSectionHeader(
    title: String,
    count: Int,
    icon: ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MyAreaTvTheme.AccentCyan,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.5.sp
        )
        Text(
            text = "($count)",
            color = MyAreaTvTheme.AccentCyan,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun TvMyAreaVodCard(
    title: String,
    rawTitle: String? = null,
    posterUrl: String?,
    rating: Double?,
    badgeText: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val qualityTag = remember(rawTitle) {
        if (!rawTitle.isNullOrBlank()) extractQualityTag(rawTitle) else null
    }
    val languageTag = remember(rawTitle) {
        if (!rawTitle.isNullOrBlank()) extractLanguageTag(rawTitle) else null
    }

    val imageRequest = remember(posterUrl) {
        ImageRequest.Builder(context)
            .data(posterUrl)
            .size(Size(320, 480))
            .precision(Precision.INEXACT)
            .build()
    }

    TvSurfaceCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MyAreaTvTheme.CardTitleBg,
            focusedContainerColor = MyAreaTvTheme.CardTitleBg
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.5.dp, MyAreaTvTheme.PrimaryTeal))
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .background(Color(0xFF101622))
            ) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) },
                    error = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) }
                )

                // Type badge & 4K Ultra HD Badge / Quality Tag top-start
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QualityBadge(
                        qualityTag = qualityTag,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp)
                    )

                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp, start = if (qualityTag == null) 5.dp else 0.dp)
                            .background(Color(0xCC0B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = MyAreaTvTheme.AccentCyan,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // Rating badge top-right
                rating?.takeIf { it > 0.0 }?.let { r ->
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .background(Color(0xD90B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color(0x66FFC107), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "★ %.1f", r),
                            color = MyAreaTvTheme.StarGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Always-visible high-contrast bottom title bar with static language tag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(if (isFocused) MyAreaTvTheme.PrimaryTeal else MyAreaTvTheme.CardTitleBg),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (languageTag != null) 36.dp else 8.dp,
                            end = 8.dp,
                            top = 4.dp,
                            bottom = 4.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (isFocused) Color(0xFF080A0F) else MyAreaTvTheme.TextWhite,
                        fontSize = 13.sp,
                        fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = if (isFocused) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.5.sp,
                        modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                    )
                }

                // Static Language Tag anchored to bottom-start corner with inverted curvature
                if (languageTag != null) {
                    Surface(
                        color = MyAreaTvTheme.PrimaryTeal,
                        shape = RoundedCornerShape(bottomStart = 14.dp, topEnd = 10.dp),
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        Text(
                            text = languageTag,
                            color = Color.Black,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvMyAreaContinueWatchingCard(
    title: String,
    rawTitle: String? = null,
    thumbnailUrl: String?,
    badgeText: String,
    episodeBadge: String? = null,
    progressFraction: Float = 0f,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val qualityTag = remember(rawTitle) {
        if (!rawTitle.isNullOrBlank()) extractQualityTag(rawTitle) else null
    }
    val languageTag = remember(rawTitle) {
        if (!rawTitle.isNullOrBlank()) extractLanguageTag(rawTitle) else null
    }

    val imageRequest = remember(thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl)
            .size(Size(480, 270))
            .precision(Precision.INEXACT)
            .build()
    }

    TvSurfaceCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MyAreaTvTheme.CardTitleBg,
            focusedContainerColor = MyAreaTvTheme.CardTitleBg
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.5.dp, MyAreaTvTheme.PrimaryTeal))
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color(0xFF101622))
            ) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) },
                    error = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) }
                )

                // Type badge & 4K Ultra HD Badge / Quality Tag top-start
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    QualityBadge(
                        qualityTag = qualityTag,
                        modifier = Modifier.padding(start = 5.dp, top = 5.dp)
                    )

                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp, start = if (qualityTag == null) 5.dp else 0.dp)
                            .background(Color(0xCC0B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = MyAreaTvTheme.AccentCyan,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // Episode badge top-right
                if (episodeBadge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .background(Color(0xD90B0E14), RoundedCornerShape(6.dp))
                            .border(0.5.dp, Color(0x6600E5FF), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = episodeBadge,
                            color = MyAreaTvTheme.AccentCyan,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // Resume Play Badge on bottom-end
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 10.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xD9080A0F))
                        .border(1.dp, MyAreaTvTheme.AccentCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = MyAreaTvTheme.AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Progress bar for Continue Watching
                if (progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.5.dp)
                            .background(Color.Black.copy(alpha = 0.70f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(progressFraction)
                                .background(MyAreaTvTheme.AccentCyan)
                        )
                    }
                }
            }

            // Always-visible high-contrast bottom title bar with static language tag
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(if (isFocused) MyAreaTvTheme.PrimaryTeal else MyAreaTvTheme.CardTitleBg),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (languageTag != null) 36.dp else 8.dp,
                            end = 8.dp,
                            top = 3.dp,
                            bottom = 3.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        color = if (isFocused) Color(0xFF080A0F) else MyAreaTvTheme.TextWhite,
                        fontSize = 13.sp,
                        fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                        maxLines = if (isFocused) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        lineHeight = 15.5.sp,
                        modifier = if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier
                    )
                }

                // Static Language Tag anchored to bottom-start corner with inverted curvature
                if (languageTag != null) {
                    Surface(
                        color = MyAreaTvTheme.PrimaryTeal,
                        shape = RoundedCornerShape(bottomStart = 14.dp, topEnd = 10.dp),
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        Text(
                            text = languageTag,
                            color = Color.Black,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvMyAreaChannelCard(
    channel: LiveStream,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val imageRequest = remember(channel.streamIcon) {
        ImageRequest.Builder(context)
            .data(channel.streamIcon)
            .size(Size(180, 180))
            .precision(Precision.INEXACT)
            .build()
    }

    TvSurfaceCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = MyAreaTvTheme.CardTitleBg,
            focusedContainerColor = MyAreaTvTheme.CardTitleBg
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))),
            focusedBorder = Border(BorderStroke(2.5.dp, MyAreaTvTheme.PrimaryTeal))
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(Color(0xFF101622)),
                contentAlignment = Alignment.Center
            ) {
                // LIVE pill top-left
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .background(Color(0x2900E5FF), RoundedCornerShape(6.dp))
                        .border(0.5.dp, Color(0x8000E5FF), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "LIVE",
                        color = MyAreaTvTheme.AccentCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                // Star icon top-right
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = MyAreaTvTheme.StarGold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(15.dp)
                )

                // Channel Logo Pedestal
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF182030))
                        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SubcomposeAsyncImage(
                        model = imageRequest,
                        contentDescription = channel.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        loading = {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(0.7f),
                                contentScale = ContentScale.Fit
                            )
                        },
                        error = {
                            Image(
                                painter = painterResource(id = R.drawable.app_logo),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(0.7f),
                                contentScale = ContentScale.Fit
                            )
                        }
                    )
                }
            }

            // Always-visible high-contrast bottom title bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(if (isFocused) MyAreaTvTheme.PrimaryTeal else MyAreaTvTheme.CardTitleBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = channel.name,
                    color = if (isFocused) Color(0xFF080A0F) else MyAreaTvTheme.TextWhite,
                    fontSize = 12.5.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
                )
            }
        }
    }
}
