package com.eliteprime.app.ui.screens.live

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import com.eliteprime.app.ui.components.CategoryManagementDialog
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.util.SearchTextNormalizer
import com.eliteprime.app.ui.components.SilentCommentarySyncSurface
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import com.eliteprime.app.ui.theme.AppColors
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.player.PlayerRenderSurfaceType
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.ArenaBottomNavigationBar
import com.eliteprime.app.ui.components.ArenaCleanMobileTopBar
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class LiveCategory(
    val id: String,
    val name: String,
    val iconEmoji: String = "",
    val channelCount: Int,
    val channels: List<ChannelItem>
)

data class ChannelItem(
    val id: String,
    val channelNumber: String,
    val name: String,
    val quality: String = "4K UHD",
    val logoUrl: String? = null,
    val epgData: String? = null,
    val isFavorite: Boolean = false
)

fun extractResolutionBadge(channelName: String): String? {
    val regex = Regex("""\b(4K|UHD|FHD|HD|SD|RAW)\b""", RegexOption.IGNORE_CASE)
    return regex.find(channelName)?.value?.uppercase()
}

@Composable
fun MobilePortraitLiveScreen(
    viewModel: LiveViewModel = hiltViewModel(),
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewChannel by viewModel.previewChannel.collectAsState()
    val isPlayerPlaying by viewModel.playerEngine.isPlaying.collectAsState()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsState()
    val playerStats by viewModel.playerEngine.playerStats.collectAsState()
    val expandedCategoryIds = remember { mutableStateMapOf<String, Boolean>() }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showAudioSyncSheet by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }
    var showCategoryManagementDialog by remember { mutableStateOf(false) }

    val reorderCategories by viewModel.reorderCategories.collectAsState()
    val selectedReorderIds by viewModel.selectedReorderCategoryIds.collectAsState()

    val context = LocalContext.current
    val activity = context as? Activity
    val isTv = remember(context) { context.isTelevisionDevice() }
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    var allLiveCategories by remember { mutableStateOf<List<LiveCategory>>(emptyList()) }

    var isChannelSearchOpen by remember { mutableStateOf(false) }
    var channelSearchQuery by remember { mutableStateOf("") }
    var searchCategoryScopeId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = isChannelSearchOpen) {
        isChannelSearchOpen = false
    }

    val allUniqueChannels = remember(allLiveCategories) {
        allLiveCategories.flatMap { it.channels }.distinctBy { it.id }
    }
    val candidateChannels = remember(searchCategoryScopeId, allLiveCategories, allUniqueChannels) {
        if (searchCategoryScopeId != null) {
            allLiveCategories.firstOrNull { it.id == searchCategoryScopeId }?.channels ?: allUniqueChannels
        } else {
            allUniqueChannels
        }
    }
    val searchResults = remember(channelSearchQuery, candidateChannels) {
        if (channelSearchQuery.isBlank()) {
            candidateChannels
        } else {
            val prepared = SearchTextNormalizer.prepareQuery(channelSearchQuery)
            if (prepared.isEmpty) candidateChannels
            else candidateChannels.filter { SearchTextNormalizer.matchesQuery(it.name, prepared) }
        }
    }

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val globalMode by viewModel.globalPlayerState.mode.collectAsState()
    // Set when the user taps the fullscreen button so the lifecycle/dispose handlers below
    // don't stop the shared PlayerEngine that the fullscreen PlayerScreen is about to use.
    val openingFullscreen = remember { mutableStateOf(false) }
    fun isHandingOffToFullscreen(): Boolean =
        openingFullscreen.value || viewModel.globalPlayerState.mode.value == PlayerViewMode.FULLSCREEN

    DisposableEffect(lifecycleOwner, activity, isTv) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (!isTv && activity != null) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    viewModel.preferenceRepository.setPreferredOrientation("PORTRAIT")
                }
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (!isHandingOffToFullscreen()) {
                    viewModel.stopPlayback()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!isHandingOffToFullscreen()) {
                viewModel.stopPlayback()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!isTv && activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            viewModel.preferenceRepository.setPreferredOrientation("PORTRAIT")
        }
        val mapped = viewModel.getLiveCategoriesWithChannels()
        allLiveCategories = mapped
    }

    val activeChannel = previewChannel?.let {
        ChannelItem(it.id.toString(), "1", it.name)
    } ?: allLiveCategories.firstOrNull()?.channels?.firstOrNull()

    // Returning from fullscreen: PlayerViewModel enters PREVIEW mode (or HIDDEN).
    // Ensure openingFullscreen flag resets, sync current playing stream, and playback resumes if stopped.
    LaunchedEffect(globalMode) {
        if (globalMode == PlayerViewMode.PREVIEW || globalMode == PlayerViewMode.HIDDEN) {
            openingFullscreen.value = false
            val currentStreamId = viewModel.playerEngine.prepareStatus.value?.streamId
            val channel = if (currentStreamId != null) {
                viewModel.getLiveStream(currentStreamId)
            } else {
                previewChannel ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
            }
            if (channel != null) {
                if (!viewModel.playerEngine.isPlaying.value) {
                    viewModel.previewChannel(channel)
                } else if (previewChannel?.id != channel.id) {
                    viewModel.syncPlayingChannel(channel)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        // A. TOP LIVE PLAYER (16:9 RATIO) - REAL EXOPLAYER
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clickable {
                    val stream = previewChannel
                        ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
                    if (stream != null) {
                        viewModel.previewChannel(stream)
                        openingFullscreen.value = true
                        onPlayChannelInternal(stream, onNavigate)
                    }
                }
        ) {
            // Only render the inline surface while NOT in fullscreen. In fullscreen the
            // GlobalPlayerHost owns the video surface; keeping this view bound would steal
            // the surface back (and release it on dispose), leaving the fullscreen player black.
            val preferTextureViewForSync by viewModel.liveAudioInjectorManager.preferTextureViewForSync.collectAsState()
            if (globalMode != PlayerViewMode.FULLSCREEN) {
                PlayerRenderView(
                    playerEngine = viewModel.playerEngine,
                    surfaceType = if (preferTextureViewForSync) {
                        PlayerRenderSurfaceType.TEXTURE_VIEW
                    } else {
                        PlayerRenderSurfaceType.SURFACE_VIEW
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            SilentCommentarySyncSurface(
                liveAudioInjectorManager = viewModel.liveAudioInjectorManager,
                modifier = Modifier.align(Alignment.TopStart)
            )

            // Player overlay buttons (Bottom End)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Audio Commentary Sync Studio Button (Orange Pill)
                Surface(
                    onClick = { showTimeshiftWelcomeStudio = true },
                    modifier = Modifier.height(34.dp),
                    color = AppColors.ArenaOrange,
                    shape = RoundedCornerShape(17.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    shadowElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = stringResource(R.string.player_audio_studio),
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_audio_studio),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                // Fullscreen Overlay Icon
                IconButton(
                    onClick = {
                        val stream = previewChannel
                            ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
                        if (stream != null) {
                            viewModel.previewChannel(stream)
                            openingFullscreen.value = true
                            onPlayChannelInternal(stream, onNavigate)
                        }
                    },
                    modifier = Modifier
                        .size(34.dp)
                        .background(Color(0xFF131824).copy(alpha = 0.85f), CircleShape)
                        .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                ) {
                    Icon(Icons.Default.Fullscreen, "Fullscreen", tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }
        }

            // B. MINI PLAYING INFO & TIMELINE BAR
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111622))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.live_now_playing_prefix,
                        activeChannel?.name ?: stringResource(R.string.live_select_channel_play)
                    ),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val displayFps = if (videoFormat.frameRate > 0) videoFormat.frameRate.toInt() else 0
                val displayBitrate = if (playerStats.videoBitrate > 100_000) playerStats.videoBitrate else videoFormat.bitrate
                val bitrateText = if (displayBitrate > 0) {
                    val mbps = displayBitrate / 1_000_000f
                    if (mbps >= 1f) String.format(java.util.Locale.US, "%.1f Mbps", mbps)
                    else "${displayBitrate / 1000} Kbps"
                } else "LIVE"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // FPS Badge
                    Box(
                        modifier = Modifier
                            .background(Color(0x2600E5FF), RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0x5500E5FF), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (displayFps > 0) "FPS: $displayFps" else "FPS: --",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // BITRATE Badge
                    Box(
                        modifier = Modifier
                            .background(Color(0x2600E5FF), RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0x5500E5FF), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "BITRATE: $bitrateText",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Resolution Badge
                    if (videoFormat.width > 0 && videoFormat.height > 0) {
                        Box(
                            modifier = Modifier
                                .background(Color(0x1AFFFFFF), RoundedCornerShape(4.dp))
                                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${videoFormat.width}x${videoFormat.height}",
                                color = Color(0xFFA0A5B5),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Lower Area (Categories List + Search Popup Overlay)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // C. CATEGORY HEADER & ACTION BUTTONS
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Collapse All Button ("طي الكل") - Compact and space-saving
                        Button(
                            onClick = {
                                val visibleKey = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
                                val targetCatId = if (visibleKey != null && visibleKey.startsWith("cat_")) {
                                    visibleKey.removePrefix("cat_")
                                } else if (visibleKey != null && visibleKey.startsWith("ch_")) {
                                    val chId = visibleKey.removePrefix("ch_")
                                    allLiveCategories.firstOrNull { cat -> cat.channels.any { it.id == chId } }?.id
                                } else {
                                    selectedCategoryId
                                }
                                val targetIndex = if (targetCatId != null) {
                                    val idx = allLiveCategories.indexOfFirst { it.id == targetCatId }
                                    if (idx >= 0) idx else 0
                                } else {
                                    0
                                }
                                expandedCategoryIds.clear()
                                coroutineScope.launch {
                                    lazyListState.scrollToItem(targetIndex)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.UnfoldLess, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                                Text(
                                    text = stringResource(R.string.live_collapse_all),
                                    color = Color.Black,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        // 2. Channel Search Button (Between Collapse and Reorder)
                        Button(
                            onClick = {
                                searchCategoryScopeId = selectedCategoryId
                                channelSearchQuery = ""
                                isChannelSearchOpen = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF192233)),
                            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.live_search_channels),
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.live_search_channels),
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 3. Reorder & Hide Categories Button
                        Button(
                            onClick = {
                                viewModel.enterCategoryReorderMode()
                                showCategoryManagementDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.ArenaOrange),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = null,
                                    tint = Color.Black,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.live_reorder_hide),
                                    color = Color.Black,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // D. EXPANDABLE ACCORDION LIST
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        allLiveCategories.forEach { category ->
                            val isExpanded = expandedCategoryIds[category.id] == true
                            val isSelected = selectedCategoryId == category.id

                            item(key = "cat_${category.id}") {
                                CategoryAccordionHeader(
                                    category = category,
                                    isExpanded = isExpanded,
                                    isSelected = isSelected,
                                    onToggle = {
                                        selectedCategoryId = category.id
                                        expandedCategoryIds[category.id] = !isExpanded
                                    },
                                    onSearchClick = {
                                        selectedCategoryId = category.id
                                        searchCategoryScopeId = category.id
                                        channelSearchQuery = ""
                                        isChannelSearchOpen = true
                                    }
                                )
                            }

                            if (isExpanded) {
                                if (category.channels.isEmpty()) {
                                    item(key = "empty_${category.id}") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(if (category.id == "favorites") R.string.live_no_fav_channels else R.string.live_no_cat_channels),
                                                color = Color.White.copy(alpha = 0.5f),
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                } else {
                                    items(category.channels, key = { "ch_${it.id}" }) { channel ->
                                        val isCurrentStreaming = previewChannel != null && previewChannel?.id?.toString() == channel.id
                                        ChannelAccordionRow(
                                            channel = channel,
                                            isPlaying = isCurrentStreaming || (activeChannel?.id == channel.id && isPlayerPlaying),
                                            onClick = {
                                                viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                                    if (isCurrentStreaming) {
                                                        openingFullscreen.value = true
                                                        onPlayChannelInternal(stream, onNavigate)
                                                    } else {
                                                        viewModel.previewChannel(stream)
                                                        viewModel.confirmChannel(stream)
                                                    }
                                                }
                                            },
                                            onToggleFavorite = {
                                                viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                                    viewModel.toggleFavorite(stream)
                                                    coroutineScope.launch {
                                                        allLiveCategories = viewModel.getLiveCategoriesWithChannels()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // E. CHANNEL SEARCH POPUP WINDOW OVERLAY (Over categories, keeping top player 100% visible & previewing)
                if (isChannelSearchOpen) {
                    val activeScopeCategory = allLiveCategories.firstOrNull { it.id == searchCategoryScopeId }
                    val activeSelectedCat = allLiveCategories.firstOrNull { it.id == selectedCategoryId }

                    ChannelSearchPopup(
                        searchQuery = channelSearchQuery,
                        onSearchQueryChange = { channelSearchQuery = it },
                        channels = searchResults,
                        currentlyPlayingId = previewChannel?.id?.toString() ?: activeChannel?.id,
                        scopeCategoryName = activeScopeCategory?.name,
                        onSetScopeCategory = { catId -> searchCategoryScopeId = catId },
                        availableCategoryName = activeSelectedCat?.name,
                        availableCategoryId = activeSelectedCat?.id,
                        onChannelClick = { channel ->
                            viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                viewModel.previewChannel(stream)
                                viewModel.confirmChannel(stream)
                            }
                        },
                        onToggleFavorite = { channel ->
                            viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                viewModel.toggleFavorite(stream)
                                coroutineScope.launch {
                                    allLiveCategories = viewModel.getLiveCategoriesWithChannels()
                                }
                            }
                        },
                        onClose = {
                            isChannelSearchOpen = false
                            channelSearchQuery = ""
                            searchCategoryScopeId = null
                        }
                    )
                }
            }
        }

        if (showTimeshiftWelcomeStudio) {
            TimeshiftWelcomeStudioDialog(
                onReady = {
                    showTimeshiftWelcomeStudio = false
                    showAudioSyncSheet = true
                },
                onDismiss = {
                    showTimeshiftWelcomeStudio = false
                }
            )
        }

        if (showAudioSyncSheet) {
            val commentarySources by viewModel.commentarySources.collectAsState()
            val currentUrl by viewModel.currentAudioSourceUrl.collectAsState()
            val audioDelayMs by viewModel.audioDelayMs.collectAsState()

            MatchAudioSyncControllerDialog(
                currentSelectedUrl = currentUrl,
                sources = commentarySources,
                currentDelayMs = audioDelayMs,
                onSourceSelected = { viewModel.switchAudioSource(it) },
                onDelayChanged = { viewModel.setAudioDelay(it) },
                onAdjustAudioSync = { viewModel.adjustAudioSync(it) },
                onResetAudioSync = { viewModel.resetAudioSync() },
                onHoldPrimaryStream = { viewModel.holdPrimaryStream(it) },
                liveAudioInjectorManager = viewModel.liveAudioInjectorManager,
                onApply = { showAudioSyncSheet = false },
                onClose = { showAudioSyncSheet = false }
            )
        }

        if (showCategoryManagementDialog) {
            CategoryManagementDialog(
                categories = reorderCategories.ifEmpty {
                    allLiveCategories.map {
                        Category(id = it.id.toLongOrNull() ?: 0L, categoryName = it.name)
                    }
                },
                selectedIds = selectedReorderIds,
                onToggleSelect = { viewModel.toggleReorderSelection(it) },
                onSelectAll = { viewModel.selectAllReorderCategories() },
                onClearSelect = { viewModel.clearReorderSelection() },
                onMoveUp = { viewModel.moveSelectedCategoriesUp() },
                onMoveDown = { viewModel.moveSelectedCategoriesDown() },
                onMoveToTop = { viewModel.moveSelectedCategoriesToTop() },
                onMoveToBottom = { viewModel.moveSelectedCategoriesToBottom() },
                onToggleHide = { viewModel.toggleHideSelectedCategories() },
                onToggleSingleHide = { viewModel.toggleCategoryHidden(it) },
                onSave = {
                    viewModel.saveCategoryOrder()
                    showCategoryManagementDialog = false
                    coroutineScope.launch {
                        allLiveCategories = viewModel.getLiveCategoriesWithChannels()
                    }
                },
                onDismiss = {
                    viewModel.exitCategoryReorderMode()
                    showCategoryManagementDialog = false
                }
            )
        }
    }

private fun onPlayChannelInternal(channel: LiveStream, onNavigate: (String) -> Unit) {
    onNavigate("player/${channel.id}/live/${URLEncoder.encode(channel.name, "UTF-8")}?from=live_portrait")
}

@Composable
fun CategoryAccordionHeader(
    category: LiveCategory,
    isExpanded: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit,
    onSearchClick: (() -> Unit)? = null
) {
    val isFavorites = category.id == "favorites" || category.id == "-1" || category.name.contains("مفضل", ignoreCase = true)

    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(10.dp),
        color = when {
            isFavorites && isSelected -> Color(0x2BFF4081)
            isFavorites && isExpanded -> Color(0x1FFF4081)
            isFavorites -> Color(0xFF1E1423)
            isSelected -> Color(0x1F00E5FF)
            isExpanded -> Color(0xFF16222F)
            else -> Color(0xFF141923)
        },
        border = BorderStroke(
            width = if (isSelected || isExpanded || isFavorites) 1.5.dp else 1.dp,
            color = when {
                isFavorites && (isSelected || isExpanded) -> Color(0xFFFF4081)
                isFavorites -> Color(0x66FF4081)
                isSelected || isExpanded -> Color(0xFF00E5FF)
                else -> Color(0x1AFFFFFF)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Category Name & Icon
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (isFavorites) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = stringResource(R.string.nav_favorites),
                        tint = Color(0xFFFF4081),
                        modifier = Modifier.size(17.dp)
                    )
                } else if (category.iconEmoji.isNotEmpty()) {
                    Text(category.iconEmoji, fontSize = 14.sp)
                }
                Text(
                    text = category.name,
                    color = when {
                        isFavorites -> if (isSelected) Color(0xFFFF80AB) else Color(0xFFFF4081)
                        isSelected -> Color(0xFF00E5FF)
                        else -> Color.White
                    },
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: Category Search, Channel Count & Expand Arrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onSearchClick != null && isExpanded) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(0x2600E5FF))
                            .clickable { onSearchClick() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.live_search_in_this_cat),
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.live_channels_count, category.channelCount),
                    color = if (isFavorites) Color(0xFFFF80AB) else Color(0xFFA0A5B5),
                    fontSize = 11.sp,
                    fontWeight = if (isFavorites) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = when {
                        isFavorites -> Color(0xFFFF4081)
                        isSelected || isExpanded -> Color(0xFF00E5FF)
                        else -> Color(0x8AFFFFFF)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ChannelAccordionRow(
    channel: ChannelItem,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null
) {
    val resolutionBadge = remember(channel.name) { extractResolutionBadge(channel.name) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (isPlaying) Color(0x2B00E5FF) else Color(0xFF0F131C),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) Color(0xFF00E5FF) else Color(0x0FFFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isPlaying) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Playing",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Spacer(modifier = Modifier.width(18.dp))
            }

            Text(
                text = cleanStreamName(channel.name),
                color = if (isPlaying) Color(0xFF00E5FF) else Color.White,
                fontSize = 12.5.sp,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (resolutionBadge != null) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF202736), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = resolutionBadge,
                            color = if (resolutionBadge == "4K" || resolutionBadge == "UHD") Color(0xFFFFD54F) else Color(0xFF00E5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (onToggleFavorite != null) {
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = if (channel.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = stringResource(R.string.nav_favorites),
                            tint = if (channel.isFavorite) Color(0xFFFF4081) else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Text(
                    text = channel.channelNumber,
                    color = Color(0xFF8E95A5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ChannelSearchPopup(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    channels: List<ChannelItem>,
    currentlyPlayingId: String?,
    scopeCategoryName: String?,
    onSetScopeCategory: (String?) -> Unit,
    availableCategoryName: String?,
    availableCategoryId: String?,
    onChannelClick: (ChannelItem) -> Unit,
    onToggleFavorite: (ChannelItem) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0F1522),
        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f)),
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Header: Search Input Bar & Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Search Input Box
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF171F2F))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (scopeCategoryName != null) stringResource(R.string.live_search_in_cat_prefix, scopeCategoryName) else stringResource(R.string.live_search_any_channel),
                                color = Color.White.copy(alpha = 0.4f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(Color(0xFF00E5FF)),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Close Button
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1F293D))
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.live_close_search),
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Filter Scope Chips (Category vs All Channels)
            val effectiveTargetCatName = scopeCategoryName ?: availableCategoryName

            if (effectiveTargetCatName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Category Chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (scopeCategoryName != null) Color(0x3300E5FF) else Color(0xFF171F2F))
                            .border(
                                1.dp,
                                if (scopeCategoryName != null) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                if (scopeCategoryName == null && availableCategoryId != null) {
                                    onSetScopeCategory(availableCategoryId)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.live_cat_prefix, effectiveTargetCatName),
                            color = if (scopeCategoryName != null) Color(0xFF00E5FF) else Color(0xFFA0A5B5),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // All Channels Chip
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (scopeCategoryName == null) Color(0x3300E5FF) else Color(0xFF171F2F))
                            .border(
                                1.dp,
                                if (scopeCategoryName == null) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.1f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { onSetScopeCategory(null) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.live_all_channels),
                            color = if (scopeCategoryName == null) Color(0xFF00E5FF) else Color(0xFFA0A5B5),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(8.dp))

            // Sub-header: Results counter and helper text
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.live_tap_preview_above),
                    color = Color(0xFF8A94A6),
                    fontSize = 10.5.sp,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .background(Color(0x2200E5FF), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.live_channels_count, channels.size),
                        color = Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            )
            Spacer(Modifier.height(6.dp))

            // Results List
            if (channels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 40.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.live_no_matching_results),
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    contentPadding = PaddingValues(bottom = 8.dp)
                ) {
                    items(channels, key = { "search_ch_${it.id}" }) { channel ->
                        val isPlaying = currentlyPlayingId == channel.id
                        ChannelAccordionRow(
                            channel = channel,
                            isPlaying = isPlaying,
                            onClick = { onChannelClick(channel) },
                            onToggleFavorite = { onToggleFavorite(channel) }
                        )
                    }
                }
            }
        }
    }
}
