package com.eliteprime.app.ui.screens.myarea

import android.content.res.Configuration
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MyAreaTab(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    CONTINUE_WATCHING(R.string.home_continue_watching, Icons.Rounded.History),
    FAVORITES(R.string.my_area_favorites, Icons.Rounded.Favorite)
}

enum class FavoriteSubFilter(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    ALL(R.string.live_scope_all, Icons.Rounded.Favorite),
    MOVIES(R.string.nav_movies, Icons.Default.Movie),
    SERIES(R.string.nav_series, Icons.Default.Tv),
    CHANNELS(R.string.badge_live, Icons.Default.LiveTv)
}

enum class HistorySubFilter(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    ALL(R.string.live_scope_all, Icons.Rounded.History),
    MOVIES(R.string.nav_movies, Icons.Default.Movie),
    SERIES(R.string.nav_series, Icons.Default.Tv)
}

@HiltViewModel
class MyAreaViewModel @Inject constructor(
    boxStore: BoxStore,
    private val xtreamRepository: XtreamRepository,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    private val profileRepository: com.eliteprime.app.data.repository.ProfileRepository
) : ViewModel() {
    private val liveBox = boxStore.boxFor(LiveStream::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)

    private val _selectedTab = MutableStateFlow(MyAreaTab.CONTINUE_WATCHING)
    val selectedTab = _selectedTab.asStateFlow()

    private val _favoriteFilter = MutableStateFlow(FavoriteSubFilter.ALL)
    val favoriteFilter = _favoriteFilter.asStateFlow()

    private val _historyFilter = MutableStateFlow(HistorySubFilter.ALL)
    val historyFilter = _historyFilter.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing = _isSyncing.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val favoriteChannels = liveBox.query()
        .equal(LiveStream_.isFavorite, true)
        .order(LiveStream_.order)
        .build()
        .flow()
        .flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    val favoriteMovies = movieBox.query()
        .equal(Movie_.isFavorite, true)
        .order(Movie_.order)
        .build()
        .flow()
        .flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    val favoriteSeries = seriesBox.query()
        .equal(Series_.isFavorite, true)
        .order(Series_.order)
        .build()
        .flow()
        .flowOn(Dispatchers.IO)

    val continueWatching = playbackHistoryRepository.getRecentlyWatched(50).map { history ->
        history.filter { it.type != "live" }
    }.flowOn(Dispatchers.IO)

    fun setTab(tab: MyAreaTab) {
        _selectedTab.value = tab
    }

    fun setFavoriteFilter(filter: FavoriteSubFilter) {
        _favoriteFilter.value = filter
    }

    fun setHistoryFilter(filter: HistorySubFilter) {
        _historyFilter.value = filter
    }

    fun toggleFavorite(movie: Movie) {
        movie.isFavorite = !movie.isFavorite
        movieBox.put(movie)
        profileRepository.recordFavoriteChange(com.eliteprime.app.data.repository.ProfileRepository.TYPE_MOVIE, movie.id, movie.isFavorite)
    }

    fun toggleFavorite(series: Series) {
        series.isFavorite = !series.isFavorite
        seriesBox.put(series)
        profileRepository.recordFavoriteChange(com.eliteprime.app.data.repository.ProfileRepository.TYPE_SERIES, series.id, series.isFavorite)
    }

    fun toggleFavorite(channel: LiveStream) {
        channel.isFavorite = !channel.isFavorite
        liveBox.put(channel)
        profileRepository.recordFavoriteChange(com.eliteprime.app.data.repository.ProfileRepository.TYPE_LIVE, channel.id, channel.isFavorite)
    }

    fun removeFromHistory(history: PlaybackHistory) {
        viewModelScope.launch {
            playbackHistoryRepository.deleteHistory(
                streamId = history.streamId,
                type = history.type,
                providerId = history.providerId
            )
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            playbackHistoryRepository.clearAll()
        }
    }

    fun syncCatalog(onComplete: (Boolean) -> Unit = {}) {
        if (_isSyncing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams({}, {}, {})
                withContext(Dispatchers.Main) {
                    onComplete(true)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }
}

typealias FavoritesViewModel = MyAreaViewModel

@Composable
fun MyAreaScreen(
    initialTab: MyAreaTab = MyAreaTab.CONTINUE_WATCHING,
    onBack: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onChannelClick: (LiveStream) -> Unit,
    onNavigateToMovieDetails: (Long) -> Unit = { id -> onMovieClick(Movie(id = id)) },
    onNavigateToSeriesDetails: (Long) -> Unit = { id -> onSeriesClick(Series(id = id)) },
    onResumeHistoryItem: ((PlaybackHistory) -> Unit)? = null,
    onNavigateToHome: () -> Unit = {},
    onNavigateToLiveTv: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: MyAreaViewModel = hiltViewModel()
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val context = LocalContext.current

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

    val moviesHistoryCount = remember(continueWatching) {
        continueWatching.count { it.type == "movie" }
    }
    val seriesHistoryCount = remember(continueWatching) {
        continueWatching.count { it.type == "series" || it.type == "series_episode" }
    }

    var historyToDelete by remember { mutableStateOf<PlaybackHistory?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    // Initialize tab if provided
    LaunchedEffect(initialTab) {
        viewModel.setTab(initialTab)
    }

    BackHandler { onBack() }

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas)
                .then(if (isPortrait) Modifier.statusBarsPadding() else Modifier.systemBarsPadding())
        ) {
            // 1. In Landscape Mobile: Top Navigation Bar
            val syncStartedMsg = stringResource(R.string.sync_started_toast)
            val syncSuccessMsg = stringResource(R.string.sync_success_toast)
            val syncFailedMsg = stringResource(R.string.sync_failed_toast)
            if (!isPortrait) {
                MobileTopBar(
                    activeTab = MobileNavTab.MY_AREA,
                    isScrolled = false,
                    onTabSelected = { tab ->
                        when (tab) {
                            MobileNavTab.HOME -> onNavigateToHome()
                            MobileNavTab.LIVE -> onNavigateToLiveTv()
                            MobileNavTab.RADAR -> onNavigateToRadar()
                            MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                            MobileNavTab.MOVIES -> onNavigateToMovies()
                            MobileNavTab.SERIES -> onNavigateToSeries()
                            MobileNavTab.MY_AREA -> {}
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
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // 2. Header: Back button + Title (My Area) + Primary Tab Segmented Switcher
            if (isPortrait) {
                // Ghost Editorial Floating Pill Portrait Header
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = AppColors.CanvasElevated.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, AppColors.Outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = onBack,
                                shape = RoundedCornerShape(13.dp),
                                color = AppColors.Surface,
                                border = BorderStroke(1.dp, AppColors.Outline),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.generic_back),
                                        tint = AppColors.TextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.nav_my_area),
                                color = AppColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        // Top Action: Clear all if in history, or sync catalog
                        if (selectedTab == MyAreaTab.CONTINUE_WATCHING && totalHistoryCount > 0) {
                            Surface(
                                onClick = { showClearAllDialog = true },
                                shape = RoundedCornerShape(13.dp),
                                color = AppColors.Live.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, AppColors.Live.copy(alpha = 0.45f)),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteSweep,
                                        contentDescription = stringResource(R.string.cw_clear_all),
                                        tint = AppColors.Live,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        } else if (selectedTab == MyAreaTab.FAVORITES) {
                            Surface(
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
                                shape = RoundedCornerShape(13.dp),
                                color = AppColors.BrandMuted,
                                border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.45f)),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = stringResource(R.string.action_refresh),
                                        tint = AppColors.Brand,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Primary Tabs Switcher (المفضلة | متابعة المشاهدة)
                PrimaryTabsSwitcher(
                    selectedTab = selectedTab,
                    favoritesCount = totalFavoritesCount,
                    historyCount = totalHistoryCount,
                    onTabSelected = { viewModel.setTab(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )

                // Sub-filter Chips Row
                if (selectedTab == MyAreaTab.FAVORITES) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(FavoriteSubFilter.entries.toTypedArray()) { filter ->
                            SubFilterChip(
                                label = stringResource(filter.labelRes),
                                icon = filter.icon,
                                isSelected = favoriteFilter == filter,
                                count = when (filter) {
                                    FavoriteSubFilter.ALL -> totalFavoritesCount
                                    FavoriteSubFilter.CHANNELS -> channels.size
                                    FavoriteSubFilter.MOVIES -> movies.size
                                    FavoriteSubFilter.SERIES -> series.size
                                },
                                onClick = { viewModel.setFavoriteFilter(filter) }
                            )
                        }
                    }
                } else {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(HistorySubFilter.entries.toTypedArray()) { filter ->
                            SubFilterChip(
                                label = stringResource(filter.labelRes),
                                icon = filter.icon,
                                isSelected = historyFilter == filter,
                                count = when (filter) {
                                    HistorySubFilter.ALL -> totalHistoryCount
                                    HistorySubFilter.MOVIES -> moviesHistoryCount
                                    HistorySubFilter.SERIES -> seriesHistoryCount
                                },
                                onClick = { viewModel.setHistoryFilter(filter) }
                            )
                        }
                    }
                }
            } else {
                // Landscape Header: Back Button + Title + Primary Tabs + Sub-Filters side by side
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.nav_my_area),
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )

                        // Compact Primary Tabs Switcher
                        PrimaryTabsSwitcher(
                            selectedTab = selectedTab,
                            favoritesCount = totalFavoritesCount,
                            historyCount = totalHistoryCount,
                            onTabSelected = { viewModel.setTab(it) },
                            isCompact = true
                        )
                    }

                    // Landscape Right: Sub-Filters + Clear All
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedTab == MyAreaTab.CONTINUE_WATCHING && totalHistoryCount > 0) {
                            IconButton(
                                onClick = { showClearAllDialog = true },
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color(0x1AFF5252), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = stringResource(R.string.cw_clear_all),
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (selectedTab == MyAreaTab.FAVORITES) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(FavoriteSubFilter.entries.toTypedArray()) { filter ->
                                    SubFilterChip(
                                        label = stringResource(filter.labelRes),
                                        icon = filter.icon,
                                        isSelected = favoriteFilter == filter,
                                        count = when (filter) {
                                            FavoriteSubFilter.ALL -> totalFavoritesCount
                                            FavoriteSubFilter.CHANNELS -> channels.size
                                            FavoriteSubFilter.MOVIES -> movies.size
                                            FavoriteSubFilter.SERIES -> series.size
                                        },
                                        onClick = { viewModel.setFavoriteFilter(filter) }
                                    )
                                }
                            }
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(HistorySubFilter.entries.toTypedArray()) { filter ->
                                    SubFilterChip(
                                        label = stringResource(filter.labelRes),
                                        icon = filter.icon,
                                        isSelected = historyFilter == filter,
                                        count = when (filter) {
                                            HistorySubFilter.ALL -> totalHistoryCount
                                            HistorySubFilter.MOVIES -> moviesHistoryCount
                                            HistorySubFilter.SERIES -> seriesHistoryCount
                                        },
                                        onClick = { viewModel.setHistoryFilter(filter) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Tab Content
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                if (selectedTab == MyAreaTab.FAVORITES) {
                    FavoritesTabContent(
                        favoriteFilter = favoriteFilter,
                        channels = channels,
                        movies = movies,
                        series = series,
                        isPortrait = isPortrait,
                        onChannelClick = onChannelClick,
                        onMovieClick = onMovieClick,
                        onSeriesClick = onSeriesClick,
                        onToggleMovieFavorite = { viewModel.toggleFavorite(it) },
                        onToggleSeriesFavorite = { viewModel.toggleFavorite(it) }
                    )
                } else {
                    ContinueWatchingTabContent(
                        historyFilter = historyFilter,
                        continueWatching = continueWatching,
                        isPortrait = isPortrait,
                        onMovieClick = { history ->
                            if (onResumeHistoryItem != null) {
                                onResumeHistoryItem(history)
                            } else {
                                onNavigateToMovieDetails(history.streamId)
                            }
                        },
                        onSeriesClick = { history ->
                            if (onResumeHistoryItem != null) {
                                onResumeHistoryItem(history)
                            } else {
                                val seriesId = history.seriesId ?: history.streamId
                                onNavigateToSeriesDetails(seriesId)
                            }
                        },
                        onRemove = { historyToDelete = it }
                    )
                }
            }
        }

        // Delete Single History Item Confirmation Dialog
        if (historyToDelete != null) {
            val entry = historyToDelete!!
            AlertDialog(
                onDismissRequest = { historyToDelete = null },
                shape = RoundedCornerShape(20.dp),
                containerColor = Color(0xFF0C101B),
                icon = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0x26FF5252), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.history_remove_title),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.history_remove_msg, cleanStreamName(entry.name)),
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.removeFromHistory(entry)
                            historyToDelete = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.generic_remove),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { historyToDelete = null },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = stringResource(R.string.generic_cancel),
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
            )
        }

        // Clear All History Confirmation Dialog
        if (showClearAllDialog) {
            val cwClearedMsg = stringResource(R.string.cw_cleared_toast)
            AlertDialog(
                onDismissRequest = { showClearAllDialog = false },
                shape = RoundedCornerShape(20.dp),
                containerColor = Color(0xFF0C101B),
                icon = {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Color(0x26FF5252), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                },
                title = {
                    Text(
                        text = stringResource(R.string.cw_clear_title),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.cw_clear_msg),
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.clearAllHistory()
                            showClearAllDialog = false
                            Toast.makeText(context, cwClearedMsg, Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cw_clear_all),
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showClearAllDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = stringResource(R.string.generic_cancel),
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun PrimaryTabsSwitcher(
    selectedTab: MyAreaTab,
    favoritesCount: Int,
    historyCount: Int,
    onTabSelected: (MyAreaTab) -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Outline)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MyAreaTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val count = if (tab == MyAreaTab.FAVORITES) favoritesCount else historyCount
                Box(
                    modifier = Modifier
                        .then(if (!isCompact) Modifier.weight(1f) else Modifier)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) AppColors.Brand else Color.Transparent)
                        .clickable { onTabSelected(tab) }
                        .padding(
                            horizontal = if (isCompact) 10.dp else 8.dp,
                            vertical = if (isCompact) 6.dp else 8.dp
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) AppColors.Canvas else AppColors.TextSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(tab.labelRes),
                            color = if (isSelected) AppColors.Canvas else AppColors.TextPrimary,
                            fontSize = if (isCompact) 11.sp else 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .background(
                                    color = if (isSelected) AppColors.Canvas.copy(alpha = 0.20f) else AppColors.BrandMuted,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "$count",
                                color = if (isSelected) AppColors.Canvas else AppColors.Brand,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubFilterChip(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
    count: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) AppColors.BrandMuted else AppColors.CanvasElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) AppColors.Brand else AppColors.Outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) AppColors.Brand else AppColors.TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (isSelected) AppColors.TextPrimary else AppColors.TextSecondary,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .background(
                        color = if (isSelected) AppColors.Brand.copy(alpha = 0.22f) else AppColors.Surface,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "$count",
                    color = if (isSelected) AppColors.Brand else AppColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun FavoritesTabContent(
    favoriteFilter: FavoriteSubFilter,
    channels: List<LiveStream>,
    movies: List<Movie>,
    series: List<Series>,
    isPortrait: Boolean,
    onChannelClick: (LiveStream) -> Unit,
    onMovieClick: (Movie) -> Unit,
    onSeriesClick: (Series) -> Unit,
    onToggleMovieFavorite: (Movie) -> Unit,
    onToggleSeriesFavorite: (Series) -> Unit
) {
    val totalCount = channels.size + movies.size + series.size
    val isEmpty = when (favoriteFilter) {
        FavoriteSubFilter.ALL -> totalCount == 0
        FavoriteSubFilter.CHANNELS -> channels.isEmpty()
        FavoriteSubFilter.MOVIES -> movies.isEmpty()
        FavoriteSubFilter.SERIES -> series.isEmpty()
    }

    if (isEmpty) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color(0x1400E5FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FavoriteBorder,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.my_area_fav_empty_title),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.my_area_fav_empty_desc),
                    color = Color(0xFFA0A5B5),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        when (favoriteFilter) {
            FavoriteSubFilter.CHANNELS -> {
                val channelCols = if (isPortrait) GridCells.Fixed(1) else GridCells.Fixed(2)
                LazyVerticalGrid(
                    columns = channelCols,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(channels, key = { "ch_${it.id}" }) { channel ->
                        MyAreaFavoriteChannelCard(
                            channel = channel,
                            onClick = { onChannelClick(channel) }
                        )
                    }
                }
            }

            FavoriteSubFilter.MOVIES -> {
                val movieColumns = if (isPortrait) GridCells.Fixed(3) else GridCells.Adaptive(minSize = 130.dp)
                LazyVerticalGrid(
                    columns = movieColumns,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(movies, key = { "m_${it.id}" }) { movie ->
                        MyAreaFavoriteMediaCard(
                            title = movie.name,
                            posterUrl = movie.streamIcon,
                            rating = movie.rating,
                            badgeText = stringResource(R.string.badge_movie),
                            badgeColor = Color(0xFF00E5FF),
                            onCardClick = { onMovieClick(movie) },
                            onRemoveFavorite = { onToggleMovieFavorite(movie) }
                        )
                    }
                }
            }

            FavoriteSubFilter.SERIES -> {
                val seriesColumns = if (isPortrait) GridCells.Fixed(3) else GridCells.Adaptive(minSize = 130.dp)
                LazyVerticalGrid(
                    columns = seriesColumns,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(series, key = { "s_${it.id}" }) { item ->
                        MyAreaFavoriteMediaCard(
                            title = item.name,
                            posterUrl = item.cover,
                            rating = item.rating,
                            badgeText = stringResource(R.string.badge_series),
                            badgeColor = Color(0xFFB388FF),
                            onCardClick = { onSeriesClick(item) },
                            onRemoveFavorite = { onToggleSeriesFavorite(item) }
                        )
                    }
                }
            }

            FavoriteSubFilter.ALL -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (movies.isNotEmpty()) {
                        item {
                            MyAreaSectionHeader(title = stringResource(R.string.my_area_fav_movies), count = movies.size)
                        }
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(movies, key = { "all_m_${it.id}" }) { movie ->
                                    Box(modifier = Modifier.width(if (isPortrait) 120.dp else 135.dp)) {
                                        MyAreaFavoriteMediaCard(
                                            title = movie.name,
                                            posterUrl = movie.streamIcon,
                                            rating = movie.rating,
                                            badgeText = stringResource(R.string.badge_movie),
                                            badgeColor = Color(0xFF00E5FF),
                                            onCardClick = { onMovieClick(movie) },
                                            onRemoveFavorite = { onToggleMovieFavorite(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (series.isNotEmpty()) {
                        item {
                            MyAreaSectionHeader(title = stringResource(R.string.my_area_fav_series), count = series.size)
                        }
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(series, key = { "all_s_${it.id}" }) { item ->
                                    Box(modifier = Modifier.width(if (isPortrait) 120.dp else 135.dp)) {
                                        MyAreaFavoriteMediaCard(
                                            title = item.name,
                                            posterUrl = item.cover,
                                            rating = item.rating,
                                            badgeText = stringResource(R.string.badge_series),
                                            badgeColor = Color(0xFFB388FF),
                                            onCardClick = { onSeriesClick(item) },
                                            onRemoveFavorite = { onToggleSeriesFavorite(item) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (channels.isNotEmpty()) {
                        item {
                            MyAreaSectionHeader(title = stringResource(R.string.my_area_live_channels), count = channels.size)
                        }
                        val channelChunks = channels.take(8).chunked(if (isPortrait) 1 else 2)
                        items(channelChunks) { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (channel in pair) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        MyAreaFavoriteChannelCard(
                                            channel = channel,
                                            onClick = { onChannelClick(channel) }
                                        )
                                    }
                                }
                                if (pair.size == 1 && !isPortrait) {
                                    Spacer(modifier = Modifier.weight(1f))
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
private fun MyAreaFavoriteMediaCard(
    title: String,
    posterUrl: String?,
    rating: Double,
    badgeText: String,
    badgeColor: Color,
    onCardClick: () -> Unit,
    onRemoveFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF131824),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
            ) {
                SubcomposeAsyncImage(
                    model = posterUrl,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    loading = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) },
                    error = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) }
                )

                // Gradient Scrim
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.85f)
                                )
                            )
                        )
                )

                // Top badges row: Rating & Remove from Fav
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (rating > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color.Black.copy(alpha = 0.7f),
                            border = BorderStroke(0.5.dp, Color(0xFFFFD700).copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = Color(0xFFFFD700),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = String.format(java.util.Locale.US, "%.1f", rating),
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    // Direct 1-tap unfavorite button
                    IconButton(
                        onClick = onRemoveFavorite,
                        modifier = Modifier
                            .size(28.dp)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = stringResource(R.string.fav_remove),
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // Type Badge on bottom-left
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .background(badgeColor.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        color = Color.Black,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // Title below poster
            Text(
                text = cleanStreamName(title),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun MyAreaFavoriteChannelCard(
    channel: LiveStream,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF131824),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Channel Logo
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.4f),
                    border = BorderStroke(0.5.dp, Color(0xFF00E5FF).copy(alpha = 0.3f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    if (!channel.streamIcon.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = channel.streamIcon,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                            loading = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.74f) },
                            error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.74f) }
                        )
                    } else {
                        MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.74f)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = channel.name,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(3.dp),
                            color = Color(0xFF00E5FF).copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "LIVE",
                                color = Color(0xFF00E5FF),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }

            Icon(
                imageVector = Icons.Default.PlayCircle,
                contentDescription = stringResource(R.string.action_play),
                tint = Color(0xFF00E5FF),
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun ContinueWatchingTabContent(
    historyFilter: HistorySubFilter,
    continueWatching: List<PlaybackHistory>,
    isPortrait: Boolean,
    onMovieClick: (PlaybackHistory) -> Unit,
    onSeriesClick: (PlaybackHistory) -> Unit,
    onRemove: (PlaybackHistory) -> Unit
) {
    val filtered = remember(continueWatching, historyFilter) {
        when (historyFilter) {
            HistorySubFilter.ALL -> continueWatching
            HistorySubFilter.MOVIES -> continueWatching.filter { it.type == "movie" }
            HistorySubFilter.SERIES -> continueWatching.filter { it.type == "series" || it.type == "series_episode" }
        }
    }

    if (filtered.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(Color(0x1500E5FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(36.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.cw_empty_title),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.cw_empty_desc),
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        val gridColumns = if (isPortrait) GridCells.Fixed(2) else GridCells.Adaptive(200.dp)

        LazyVerticalGrid(
            columns = gridColumns,
            contentPadding = PaddingValues(
                start = if (isPortrait) 16.dp else 20.dp,
                top = 6.dp,
                end = if (isPortrait) 16.dp else 20.dp,
                bottom = 32.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(if (isPortrait) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (isPortrait) 14.dp else 16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(
                filtered.distinctBy { "${it.providerId}_${it.type}_${it.streamId}_${it.id}" },
                key = { index, history -> "${history.providerId}_${history.type}_${history.streamId}_$index" }
            ) { _, history ->
                MyAreaContinueWatchingCard(
                    history = history,
                    onClick = {
                        if (history.type == "movie") {
                            onMovieClick(history)
                        } else {
                            onSeriesClick(history)
                        }
                    },
                    onRemove = { onRemove(history) }
                )
            }
        }
    }
}

@Composable
private fun MyAreaContinueWatchingCard(
    history: PlaybackHistory,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }
    var showMenu by remember { mutableStateOf(false) }

    val progress = if (history.durationMs > 0) {
        (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0f, 1f)
    } else 0f

    val isSeries = history.type == "series" || history.type == "series_episode"
    val seasonNum = remember(history.seasonNumber, history.name) {
        history.seasonNumber ?: extractSeasonNumber(history.name)
    }
    val episodeNum = remember(history.episodeNumber, history.name) {
        history.episodeNumber ?: extractEpisodeNumber(history.name)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF131824),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
            ) {
                // Backdrop / Thumbnail
                SubcomposeAsyncImage(
                    model = history.backdropUrl ?: history.posterUrl,
                    contentDescription = cleanTitle,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.88f),
                    contentScale = ContentScale.Crop,
                    loading = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) },
                    error = { MeemThumbnailPlaceholder(Modifier.fillMaxSize()) }
                )

                // Scrim overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.75f)
                                )
                            )
                        )
                )

                // Top Badges Row: Content Type & More Menu
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Type Badge
                    Box(
                        modifier = Modifier
                            .background(
                                if (isSeries) Color(0xFF7C4DFF).copy(alpha = 0.85f) else Color(0xFF00E5FF).copy(alpha = 0.85f),
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isSeries) stringResource(R.string.badge_series) else stringResource(R.string.badge_movie),
                            color = if (isSeries) Color.White else Color.Black,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    // Options Menu Button
                    Box {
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
                            modifier = Modifier.background(Color(0xFF131824))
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

                // Center Play Icon Indicator
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(32.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                        .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Bottom Progress Bar on the thumbnail
                if (progress > 0) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .align(Alignment.BottomCenter),
                        color = Color(0xFF00E5FF),
                        trackColor = Color.White.copy(alpha = 0.2f)
                    )
                }
            }

            // Bottom Content Information (Outside 16:9 box to prevent clipping)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Text(
                    text = cleanTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Season / Episode or Status badge
                    if (isSeries && (seasonNum != null || episodeNum != null)) {
                        val s = seasonNum ?: 1
                        val e = episodeNum ?: 1
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = Color(0xFF7C4DFF).copy(alpha = 0.2f),
                            border = BorderStroke(0.5.dp, Color(0xFF7C4DFF).copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = stringResource(R.string.cw_season_ep_short, s, e),
                                color = Color(0xFFD1B3FF),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    } else {
                        if (progress > 0f) {
                            val percent = (progress * 100).toInt()
                            Text(
                                text = "$percent%",
                                color = Color(0xFF00E5FF),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.cw_new_badge),
                                color = Color(0xFFA0A5B5),
                                fontSize = 9.5.sp
                            )
                        }
                    }

                    // Progress percentage or duration
                    if (progress > 0f && isSeries && (seasonNum != null || episodeNum != null)) {
                        val percent = (progress * 100).toInt()
                        Text(
                            text = "$percent%",
                            color = Color(0xFF00E5FF),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else if (history.durationMs > 0 && history.lastPositionMs > 0) {
                        val remainingMin = ((history.durationMs - history.lastPositionMs) / 60000).coerceAtLeast(1)
                        Text(
                            text = stringResource(R.string.cw_remaining_min, remainingMin),
                            color = Color(0xFFA0A5B5),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

private fun extractSeasonNumber(name: String): Int? {
    val regex = Regex("""(?i)(?:s|season|الموسم)\s*[:.]?\s*(\d+)""")
    return regex.find(name)?.groupValues?.get(1)?.toIntOrNull()
}

private fun extractEpisodeNumber(name: String): Int? {
    val regex = Regex("""(?i)(?:e|ep|episode|الحلقة)\s*[:.]?\s*(\d+)""")
    return regex.find(name)?.groupValues?.get(1)?.toIntOrNull()
}

@Composable
private fun MyAreaSectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.items_count, count),
            color = Color(0xFFA0A5B5),
            fontSize = 11.5.sp
        )
    }
}
