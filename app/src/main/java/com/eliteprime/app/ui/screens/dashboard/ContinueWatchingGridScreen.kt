package com.eliteprime.app.ui.screens.dashboard

import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import com.eliteprime.app.ui.tv.screens.QualityBadge
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

import androidx.annotation.StringRes

enum class ContinueWatchingFilter(@param:StringRes val labelRes: Int, val icon: ImageVector) {
    ALL(R.string.filter_all, Icons.Rounded.History),
    MOVIES(R.string.filter_movies, Icons.Default.Movie),
    SERIES(R.string.filter_series, Icons.Default.Tv)
}

@Composable
fun ContinueWatchingGridScreen(
    onBack: () -> Unit,
    onNavigateToMovieDetails: (Long) -> Unit,
    onNavigateToSeriesDetails: (Long) -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToLiveTv: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isTv = LocalContext.current.isTelevisionDevice()
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    var selectedFilter by remember { mutableStateOf(ContinueWatchingFilter.ALL) }
    var historyToDelete by remember { mutableStateOf<PlaybackHistory?>(null) }
    var showClearAllDialog by remember { mutableStateOf(false) }

    val isSyncing by viewModel.isSyncing.collectAsState()

    val moviesCount = remember(uiState.continueWatching) {
        uiState.continueWatching.count { it.type == "movie" }
    }
    val seriesCount = remember(uiState.continueWatching) {
        uiState.continueWatching.count { it.type == "series" || it.type == "series_episode" }
    }
    val totalCount = uiState.continueWatching.size

    val filteredHistory = remember(uiState.continueWatching, selectedFilter) {
        when (selectedFilter) {
            ContinueWatchingFilter.ALL -> uiState.continueWatching
            ContinueWatchingFilter.MOVIES -> uiState.continueWatching.filter { it.type == "movie" }
            ContinueWatchingFilter.SERIES -> uiState.continueWatching.filter { it.type == "series" || it.type == "series_episode" }
        }
    }

    val itemFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    var initialFocusDone by remember { mutableStateOf(false) }

    LaunchedEffect(filteredHistory) {
        if (isTv && filteredHistory.isNotEmpty() && !initialFocusDone) {
            repeat(10) {
                try {
                    val firstId = filteredHistory.first().id
                    itemFocusRequesters[firstId]?.requestFocus()
                    initialFocusDone = true
                    return@LaunchedEffect
                } catch (_: Exception) {}
                delay(50)
            }
        }
    }

    BackHandler { onBack() }

    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val syncFailedMsg = stringResource(R.string.sync_failed_toast)
    val resources = context.resources

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            // 1. In Landscape Mobile: Top Navigation Bar
            if (!isPortrait && !isTv) {
                MobileTopBar(
                    activeTab = null,
                    isScrolled = false,
                    onTabSelected = { tab ->
                        when (tab) {
                            MobileNavTab.HOME -> onNavigateToHome()
                            MobileNavTab.LIVE -> onNavigateToLiveTv()
                            MobileNavTab.RADAR -> onNavigateToRadar()
                            MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                            MobileNavTab.MOVIES -> onNavigateToMovies()
                            MobileNavTab.SERIES -> onNavigateToSeries()
                            MobileNavTab.MY_AREA -> onNavigateToFavorites()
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

            // 2. Header and Filter Controls
            if (isPortrait) {
                // Portrait Header: Back Button, Title, Count Badge, and Clear All Action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color(0x26FFFFFF), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_continue_watching),
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (totalCount > 0) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0x2600E5FF), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.items_count, totalCount),
                                    color = Color(0xFF00E5FF),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { showClearAllDialog = true },
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(0x1AFF5252), CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteSweep,
                                    contentDescription = stringResource(R.string.cw_clear_all),
                                    tint = Color(0xFFFF5252),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Filter Chips Row
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ContinueWatchingFilter.entries.toTypedArray()) { filter ->
                        ContinueWatchingFilterChip(
                            filter = filter,
                            isSelected = selectedFilter == filter,
                            count = when (filter) {
                                ContinueWatchingFilter.ALL -> totalCount
                                ContinueWatchingFilter.MOVIES -> moviesCount
                                ContinueWatchingFilter.SERIES -> seriesCount
                            },
                            onClick = { selectedFilter = filter }
                        )
                    }
                }
            } else {
                // Landscape Header: Back button, Title, Count, Clear All, and Horizontal Filter Chips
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
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(34.dp)
                                .background(Color(0x26FFFFFF), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.home_continue_watching),
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (totalCount > 0) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0x2600E5FF), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$totalCount",
                                    color = Color(0xFF00E5FF),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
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
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(start = 12.dp)
                    ) {
                        items(ContinueWatchingFilter.entries.toTypedArray()) { filter ->
                            ContinueWatchingFilterChip(
                                filter = filter,
                                isSelected = selectedFilter == filter,
                                count = when (filter) {
                                    ContinueWatchingFilter.ALL -> totalCount
                                    ContinueWatchingFilter.MOVIES -> moviesCount
                                    ContinueWatchingFilter.SERIES -> seriesCount
                                },
                                onClick = { selectedFilter = filter }
                            )
                        }
                    }
                }
            }

            // 3. Grid Content
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
            ) {
                if (filteredHistory.isEmpty()) {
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
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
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
                    val gridColumns = when {
                        isTv -> GridCells.Fixed(4)
                        isPortrait -> GridCells.Fixed(2)
                        else -> GridCells.Adaptive(200.dp)
                    }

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
                            filteredHistory.distinctBy { "${it.providerId}_${it.type}_${it.streamId}_${it.id}" },
                            key = { index, history -> "${history.providerId}_${history.type}_${history.streamId}_$index" }
                        ) { _, history ->
                            val focusRequester = itemFocusRequesters.getOrPut(history.streamId) { FocusRequester() }
                            ContinueWatchingGridCard(
                                history = history,
                                modifier = Modifier.focusRequester(focusRequester),
                                isTv = isTv,
                                onClick = {
                                    when (history.type) {
                                        "movie" -> onNavigateToMovieDetails(history.streamId)
                                        "series", "series_episode" -> {
                                            val seriesId = history.seriesId ?: history.streamId
                                            onNavigateToSeriesDetails(seriesId)
                                        }
                                        else -> onNavigateToMovieDetails(history.streamId)
                                    }
                                },
                                onRemove = { historyToDelete = history }
                            )
                        }
                    }
                }
            }
        }

        // Delete Single Item Confirmation Dialog
        if (historyToDelete != null) {
            val entry = historyToDelete!!
            if (isTv) {
                TvConfirmDialog(
                    title = stringResource(R.string.history_remove_title),
                    message = stringResource(R.string.history_remove_msg, entry.name),
                    confirmText = stringResource(R.string.generic_remove),
                    confirmColor = Color(0xFFFF5252),
                    icon = Icons.Default.Delete,
                    onConfirm = {
                        viewModel.removeFromHistory(entry)
                        historyToDelete = null
                    },
                    onDismiss = { historyToDelete = null }
                )
            } else {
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
        }

        // Clear All History Confirmation Dialog
        if (showClearAllDialog) {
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
                            Toast.makeText(context, resources.getString(R.string.cw_cleared_toast), Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.cw_clear_all),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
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
private fun ContinueWatchingFilterChip(
    filter: ContinueWatchingFilter,
    isSelected: Boolean,
    count: Int,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) Color(0xFF00E5FF).copy(alpha = 0.15f) else Color(0x1AFFFFFF),
        border = BorderStroke(
            1.dp,
            if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = filter.icon,
                contentDescription = null,
                tint = if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(filter.labelRes),
                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f),
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .background(
                            if (isSelected) Color(0xFF00E5FF) else Color(0x33FFFFFF),
                            CircleShape
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "$count",
                        color = if (isSelected) Color.Black else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCardContent(
    history: PlaybackHistory,
    cleanTitle: String,
    isSeries: Boolean,
    progress: Float,
    isTv: Boolean,
    onRemove: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val languageTag = remember(history.name) { extractLanguageTag(history.name) }
    val qualityTag = remember(history.name) { extractQualityTag(history.name) }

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
                .alpha(0.85f),
            contentScale = ContentScale.Crop,
            loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
            error = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) }
        )

        // Scrim overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        // Top Badges Row: Content Type & More Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // 4K Ultra HD Badge / Quality Tag
                QualityBadge(
                    qualityTag = qualityTag
                )

                // Type Badge
                Box(
                    modifier = Modifier
                        .background(
                            Color.Black.copy(alpha = 0.65f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(if (isSeries) R.string.badge_series else R.string.badge_movie),
                        color = if (isSeries) Color(0xFFB388FF) else Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Options Menu Button
            if (!isTv) {
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(28.dp)
                            .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.action_options),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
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
        }

        // Center Play Icon Indicator
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(34.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color(0xFF00E5FF),
                modifier = Modifier.size(22.dp)
            )
        }

        // Bottom Content Information
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (languageTag != null) {
                    Surface(
                        color = Color(0xFFA855F7),
                        shape = RoundedCornerShape(3.dp),
                        modifier = Modifier.padding(end = 5.dp)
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
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isSeries && (history.seasonNumber != null || history.episodeNumber != null)) {
                val s = history.seasonNumber ?: 1
                val e = history.episodeNumber ?: 1
                Text(
                    text = stringResource(R.string.cw_season_episode, s, e),
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }

        // Bottom Progress Bar
        if (progress > 0) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .align(Alignment.BottomCenter),
                color = Color(0xFF00E5FF),
                trackColor = Color.White.copy(alpha = 0.2f)
            )
        }
    }
}

@Composable
private fun ContinueWatchingGridCard(
    history: PlaybackHistory,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }

    val progress = if (history.durationMs > 0) {
        (history.lastPositionMs.toFloat() / history.durationMs).coerceIn(0f, 1f)
    } else 0f

    val isSeries = history.type == "series" || history.type == "series_episode"

    if (isTv) {
        var suppressClick by remember { mutableStateOf(false) }
        TvSurface(
            onClick = {
                if (!suppressClick) {
                    onClick()
                }
                suppressClick = false
            },
            onLongClick = {
                suppressClick = true
                onRemove()
            },
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color(0xFF00E5FF)))
            )
        ) {
            ContinueWatchingCardContent(
                history = history,
                cleanTitle = cleanTitle,
                isSeries = isSeries,
                progress = progress,
                isTv = true,
                onRemove = onRemove
            )
        }
    } else {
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
            ContinueWatchingCardContent(
                history = history,
                cleanTitle = cleanTitle,
                isSeries = isSeries,
                progress = progress,
                isTv = false,
                onRemove = onRemove
            )
        }
    }
}
