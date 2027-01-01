package com.eliteprime.app.ui.tv.screens

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import com.eliteprime.app.ui.components.CategoryManagementDialog
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.ui.components.SilentCommentarySyncSurface
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import com.eliteprime.app.ui.theme.LocalBrandConfig
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.AsyncImage
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.components.AudioSyncBottomSheet
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.EPGProgram
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.domain.model.VideoFormat
import com.eliteprime.app.player.PlaybackState
import com.eliteprime.app.player.PlayerError
import com.eliteprime.app.player.PlayerRenderSurfaceType
import com.eliteprime.app.player.PlayerStats
import com.eliteprime.app.player.PlayerSurfaceResizeMode
import com.eliteprime.app.player.PlayerTrack
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.components.LiveChannelZapBanner
import com.eliteprime.app.ui.components.MeemThumbnailPlaceholder
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.live.LiveViewModel
import com.eliteprime.app.ui.screens.player.AspectRatio
import com.eliteprime.app.ui.screens.player.DiagnosticsOverlay
import com.eliteprime.app.ui.screens.player.MobilePlayerControls
import com.eliteprime.app.ui.screens.player.PlayerContentType
import com.eliteprime.app.ui.screens.player.PlayerTrackSelectionDialog
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.*
import com.eliteprime.app.ui.util.FocusRestoration
import com.eliteprime.app.util.DeviceRenderProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.*
import kotlin.math.roundToInt

private const val CATEGORIES_PANE_WEIGHT = 0.276f
private const val CHANNELS_PANE_WEIGHT = 0.324f
private const val PREVIEW_PANE_WEIGHT = 0.40f

private object LiveSpacing {
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 20.dp
}

private object LiveRadius {
    val row = 16.dp
    val pane = 0.dp
}

@Composable
fun TvLiveTvScreen(
    onBack: () -> Unit,
    onPlayChannel: (LiveStream) -> Unit,
    viewModel: LiveViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val previewChannel by viewModel.previewChannel.collectAsState()
    val epgList by viewModel.currentEpg.collectAsState()
    val selectedReorderIds by viewModel.selectedReorderCategoryIds.collectAsState()
    val reorderCategories by viewModel.reorderCategories.collectAsState()
    var showCategoryManagementDialog by remember { mutableStateOf(false) }
    val globalMode by viewModel.globalPlayerState.mode.collectAsState()
    val resizeMode by viewModel.globalPlayerState.resizeMode.collectAsState()

    val playbackState by viewModel.playerEngine.playbackState.collectAsStateWithLifecycle()
    val isPlaying by viewModel.playerEngine.isPlaying.collectAsStateWithLifecycle()
    val isMuted by viewModel.playerEngine.isMuted.collectAsStateWithLifecycle()
    val currentPosition by viewModel.playerEngine.currentPosition.collectAsStateWithLifecycle()
    val duration by viewModel.playerEngine.duration.collectAsStateWithLifecycle()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsStateWithLifecycle()
    val playerStats by viewModel.playerEngine.playerStats.collectAsStateWithLifecycle()
    val retryStatus by viewModel.playerEngine.retryStatus.collectAsStateWithLifecycle()
    val playerError by viewModel.playerEngine.error.collectAsStateWithLifecycle(initialValue = null)
    val audioTracks by viewModel.playerEngine.availableAudioTracks.collectAsStateWithLifecycle()
    val subtitleTracks by viewModel.playerEngine.availableSubtitleTracks.collectAsStateWithLifecycle()

    var showAddGroupDialog by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var selectedChannelForOptions by remember { mutableStateOf<LiveStream?>(null) }
    var selectedCategoryForOptions by remember { mutableStateOf<Category?>(null) }

    val lastFocusedCategoryIdRef = remember { object { var value: Long? = null } }
    val lastFocusedChannelIdRef = remember { object { var value: Long? = null } }
    var searchText by remember { mutableStateOf(viewModel.searchQuery.value) }

    LaunchedEffect(searchText) { delay(300); viewModel.setSearchQuery(searchText) }

    val scope = rememberCoroutineScope()
    val categoryListState = rememberLazyListState()
    val channelListState = rememberLazyListState()

    val categoryFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val channelFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val addGroupFocusRequester = remember { FocusRequester() }
    val searchBarFocusRequester = remember { FocusRequester() }
    val searchInputFocusRequester = remember { FocusRequester() }
    val fsButtonRequester = remember { FocusRequester() }
    val favButtonRequester = remember { FocusRequester() }
    val reorderButtonRequester = remember { FocusRequester() }
    val audioSyncButtonRequester = remember { FocusRequester() }
    val fullscreenTrapFocusRequester = remember { FocusRequester() }

    var activePane by remember { mutableStateOf("CHANNEL") }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    // Inline Fullscreen state: resizes the single persistent SurfaceView in-place (YouTube style)
    // so the hardware decoder never disconnects/reconnects surfaces and TvLiveTvScreen never unmounts!
    var isFullScreen by remember { mutableStateOf(false) }
    var showFullscreenControls by remember { mutableStateOf(false) }
    var showFullscreenDiagnostics by remember { mutableStateOf(false) }
    var showFullscreenAudioDialog by remember { mutableStateOf(false) }
    var showFullscreenSubtitleDialog by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }
    var fullscreenInteractionTick by remember { mutableIntStateOf(0) }
    var zapBannerTick by remember { mutableIntStateOf(0) }
    var showZapBanner by remember { mutableStateOf(false) }

    LaunchedEffect(zapBannerTick) {
        if (zapBannerTick > 0) {
            showZapBanner = true
            delay(2500L)
            showZapBanner = false
        }
    }

    val triggerChannelZap: (Int) -> Unit = { delta ->
        viewModel.switchChannelRelative(delta)
        zapBannerTick++
    }

    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var previewLeftPx by remember { mutableIntStateOf(0) }
    var previewTopPx by remember { mutableIntStateOf(0) }
    var previewWidthPx by remember { mutableIntStateOf(0) }
    var previewHeightPx by remember { mutableIntStateOf(0) }

    var showAudioSyncDialog by remember { mutableStateOf(false) }
    val brandConfig = LocalBrandConfig.current
    val studioConfig = brandConfig.commentaryStudio
    val isStudioAvailable = studioConfig.isAvailableInApp()
    val studioButtonLabel = studioConfig.resolvedButtonLabel(stringResource(R.string.player_audio_sync))
    val openCommentaryStudio: () -> Unit = {
        if (isStudioAvailable) {
            if (studioConfig.showWelcomeDialog) {
                showTimeshiftWelcomeStudio = true
            } else {
                showAudioSyncDialog = true
            }
        }
    }
    LaunchedEffect(isStudioAvailable) {
        if (!isStudioAvailable) {
            showTimeshiftWelcomeStudio = false
            showAudioSyncDialog = false
        }
    }
    val commentarySources by viewModel.commentarySources.collectAsState()
    val selectedCommentarySource by viewModel.selectedCommentarySource.collectAsState()
    val currentUrl by viewModel.currentAudioSourceUrl.collectAsState()
    val audioDelayMs by viewModel.audioDelayMs.collectAsState()
    val isCommentaryInjecting by viewModel.isCommentaryInjecting.collectAsState()

    val isAnyFullscreenDialogOpen = showAudioSyncDialog || showTimeshiftWelcomeStudio || showFullscreenAudioDialog || showFullscreenSubtitleDialog
    val isAnyPopupOpen = showAddGroupDialog || selectedChannelForOptions != null || selectedCategoryForOptions != null || isAnyFullscreenDialogOpen || showCategoryManagementDialog
    var showExitDialog by remember { mutableStateOf(false) }

    val focusCategory: (Long?) -> Unit = { preferredCatId ->
        val cats = uiState.categories
        if (cats.isNotEmpty()) {
            val targetId = preferredCatId
                ?.takeIf { id -> cats.any { it.id == id } }
                ?: uiState.selectedCategory?.id?.takeIf { id -> cats.any { it.id == id } }
                ?: lastFocusedCategoryIdRef.value?.takeIf { id -> cats.any { it.id == id } }
                ?: cats.first().id
            val idx = cats.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
            scope.launch {
                val isVisible = categoryListState.layoutInfo.visibleItemsInfo.any { it.index == idx }
                if (!isVisible) {
                    runCatching { categoryListState.scrollToItem(idx) }
                    delay(40)
                }
                val req = categoryFocusRequesters[targetId]
                    ?: categoryListState.layoutInfo.visibleItemsInfo.firstOrNull()?.let { info ->
                        cats.getOrNull(info.index)?.let { categoryFocusRequesters[it.id] }
                    }
                runCatching { req?.requestFocus() }
            }
        }
    }

    val focusChannel: (Long?) -> Unit = { preferredChId ->
        val chs = uiState.filteredChannels
        if (chs.isNotEmpty()) {
            val targetId = preferredChId
                ?.takeIf { id -> chs.any { it.id == id } }
                ?: lastFocusedChannelIdRef.value?.takeIf { id -> chs.any { it.id == id } }
                ?: previewChannel?.id?.takeIf { id -> chs.any { it.id == id } }
                ?: chs.first().id
            val idx = chs.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
            scope.launch {
                val isVisible = channelListState.layoutInfo.visibleItemsInfo.any { it.index == idx }
                if (!isVisible) {
                    runCatching { channelListState.scrollToItem(idx) }
                    delay(40)
                }
                val req = channelFocusRequesters[targetId]
                    ?: channelListState.layoutInfo.visibleItemsInfo.firstOrNull()?.let { info ->
                        chs.getOrNull(info.index)?.let { channelFocusRequesters[it.id] }
                    }
                runCatching { req?.requestFocus() }
            }
        } else {
            runCatching { searchBarFocusRequester.requestFocus() }
        }
    }

    val launchFullScreen: (LiveStream) -> Unit = { channel ->
        viewModel.confirmChannel(channel)
        if (previewChannel?.id != channel.id) {
            viewModel.previewChannel(channel)
        }
        showFullscreenControls = false
        isFullScreen = true
        viewModel.globalPlayerState.enterFullScreen(viewModel.playerEngine)
    }

    val exitFullScreen: () -> Unit = {
        showFullscreenControls = false
        showFullscreenDiagnostics = false
        showFullscreenAudioDialog = false
        showFullscreenSubtitleDialog = false
        showTimeshiftWelcomeStudio = false
        isFullScreen = false
        viewModel.globalPlayerState.enterPreview(viewModel.playerEngine)
        viewModel.playerEngine.play()
    }

    val activity = LocalContext.current as? Activity
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    val focusManager = LocalTvFocusManager.current
    LaunchedEffect(isAnyPopupOpen, isFullScreen) {
        focusManager.value = isAnyPopupOpen || isFullScreen
    }

    // Initial focus when entering TvLiveTvScreen
    LaunchedEffect(uiState.categories.size, uiState.filteredChannels.size) {
        if (!hasRequestedInitialFocus && !isFullScreen && !isAnyPopupOpen) {
            if (uiState.filteredChannels.isNotEmpty()) {
                hasRequestedInitialFocus = true
                val savedCatId = viewModel.lastFocusedCategoryId.value
                if (savedCatId != null && uiState.selectedCategory?.id != savedCatId) {
                    uiState.categories.find { it.id == savedCatId }?.let {
                        viewModel.selectCategoryForRestore(it)
                    }
                }
                delay(60)
                focusChannel(viewModel.lastFocusedItemId.value ?: previewChannel?.id ?: uiState.filteredChannels.first().id)
            } else if (uiState.categories.isNotEmpty() && !uiState.isLoading) {
                hasRequestedInitialFocus = true
                delay(60)
                focusCategory(uiState.selectedCategory?.id ?: uiState.categories.first().id)
            }
        }
    }

    // Focus handling when transitioning into or out of inline Fullscreen
    var wasFullScreen by remember { mutableStateOf(false) }
    LaunchedEffect(isFullScreen) {
        if (isFullScreen) {
            wasFullScreen = true
            delay(80)
            if (!showFullscreenControls && !isAnyFullscreenDialogOpen) {
                try { fullscreenTrapFocusRequester.requestFocus() } catch (_: Exception) {}
            }
        } else if (wasFullScreen) {
            wasFullScreen = false
            delay(50)
            focusChannel(previewChannel?.id ?: lastFocusedChannelIdRef.value ?: viewModel.lastFocusedItemId.value)
        }
    }

    // Auto-hide fullscreen OSD after 5s of inactivity
    LaunchedEffect(isFullScreen, showFullscreenControls, fullscreenInteractionTick, isCommentaryInjecting, isAnyFullscreenDialogOpen) {
        if (isFullScreen && showFullscreenControls && !isCommentaryInjecting && !isAnyFullscreenDialogOpen) {
            delay(5000)
            showFullscreenControls = false
        }
    }

    // Keep background key trap focused when fullscreen controls/dialogs close
    LaunchedEffect(isFullScreen, showFullscreenControls, isAnyFullscreenDialogOpen) {
        if (isFullScreen && !showFullscreenControls && !isAnyFullscreenDialogOpen) {
            delay(80)
            try { fullscreenTrapFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    val allowInitialAutoPreview = remember { !viewModel.consumeSuppressAutoPreview() }

    LaunchedEffect(uiState.filteredChannels) {
        if (allowInitialAutoPreview && previewChannel == null && uiState.filteredChannels.isNotEmpty()) {
            val first = uiState.filteredChannels.first()
            viewModel.previewChannel(first)
        }
    }

    // Observe the Activity lifecycle (not NavBackStackEntry) so backgrounding the app pauses cleanly
    val activityLifecycleOwner = activity as? LifecycleOwner
    if (activityLifecycleOwner != null) {
        DisposableEffect(activityLifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> {
                        if (previewChannel != null && !viewModel.playerEngine.isPlaying.value) {
                            viewModel.playerEngine.play()
                        }
                    }
                    Lifecycle.Event.ON_STOP -> {
                        if (activity.isInPictureInPictureMode != true) {
                            viewModel.playerEngine.pause()
                        }
                    }
                    else -> {}
                }
            }
            activityLifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                activityLifecycleOwner.lifecycle.removeObserver(observer)
            }
        }
    }

    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            focusManager.value = false
            viewModel.globalPlayerState.hide()
            viewModel.playerEngine.stop()
        }
    }

    BackHandler {
        when {
            showAudioSyncDialog -> showAudioSyncDialog = false
            showTimeshiftWelcomeStudio -> showTimeshiftWelcomeStudio = false
            showFullscreenAudioDialog -> showFullscreenAudioDialog = false
            showFullscreenSubtitleDialog -> showFullscreenSubtitleDialog = false
            showCategoryManagementDialog -> {
                showCategoryManagementDialog = false
                viewModel.exitCategoryReorderMode()
            }
            isFullScreen -> {
                if (showFullscreenControls) {
                    showFullscreenControls = false
                } else {
                    exitFullScreen()
                }
            }
            isAnyPopupOpen -> {
                showAddGroupDialog = false
                selectedChannelForOptions = null
                selectedCategoryForOptions = null
            }
            uiState.isCategoryReorderMode -> viewModel.exitCategoryReorderMode()
            uiState.isChannelReorderMode -> viewModel.exitChannelReorderMode()
            else -> onBack()
        }
    }

    var wasPopupOpen by remember { mutableStateOf(false) }
    LaunchedEffect(isAnyPopupOpen) {
        if (isAnyPopupOpen) {
            wasPopupOpen = true
        } else if (wasPopupOpen && !isFullScreen) {
            wasPopupOpen = false
            delay(40)
            if (activePane == "CATEGORY") {
                focusCategory(lastFocusedCategoryIdRef.value ?: uiState.selectedCategory?.id)
            } else {
                focusChannel(lastFocusedChannelIdRef.value ?: previewChannel?.id)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Canvas)
            .onPreviewKeyEvent { event ->
                if (isFullScreen && !isAnyFullscreenDialogOpen && event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.ChannelUp, Key.PageUp -> {
                            triggerChannelZap(1)
                            return@onPreviewKeyEvent true
                        }
                        Key.ChannelDown, Key.PageDown -> {
                            triggerChannelZap(-1)
                            return@onPreviewKeyEvent true
                        }
                        Key.DirectionUp -> if (!showFullscreenControls) {
                            triggerChannelZap(1)
                            return@onPreviewKeyEvent true
                        }
                        Key.DirectionDown -> if (!showFullscreenControls) {
                            triggerChannelZap(-1)
                            return@onPreviewKeyEvent true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionLeft, Key.DirectionRight -> if (!showFullscreenControls) {
                            showZapBanner = false
                            showFullscreenControls = true
                            fullscreenInteractionTick++
                            return@onPreviewKeyEvent true
                        }
                    }
                }
                false
            }
            .onGloballyPositioned { coords ->
                rootOffsetInWindow = coords.positionInWindow()
            }
    ) {
        // --- LAYER 1: 3-PANE LIVE TV GUIDE (Kept mounted at fixed size when fullscreen so 0ms return & 0 recomposition) ---
        TvGlassPane(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (isFullScreen) 0f else 1f }
                .focusProperties {
                    if (isFullScreen || isAnyPopupOpen) {
                        onEnter = { cancelFocusChange() }
                    }
                }
                .focusGroup(),
            backgroundColor = AppColors.Canvas,
            borderColor = TvColors.GlassBorder,
            shape = RoundedCornerShape(LiveRadius.pane)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp)
            ) {
                // --- 1. MODERN CATEGORIES PANE ---
                Column(
                    modifier = Modifier
                        .weight(if (uiState.isCategoryReorderMode) 0.45f else CATEGORIES_PANE_WEIGHT)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF131926), Color(0xFF0E131D))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .background(Color.White.copy(alpha = 0.03f))
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0x1F00E5FF))
                                    .border(1.dp, Color(0x4000E5FF), RoundedCornerShape(9.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderCopy,
                                    contentDescription = null,
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (uiState.isCategoryReorderMode) stringResource(R.string.group_reorder) else stringResource(R.string.generic_groups),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.live_categories_count, uiState.categories.size),
                                    color = Color(0xFF8A94A6),
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        if (!uiState.isCategoryReorderMode) {
                            var isAddFocused by remember { mutableStateOf(false) }
                            TvSurfaceCard(
                                onClick = { showAddGroupDialog = true },
                                modifier = Modifier
                                    .size(34.dp)
                                    .focusRequester(addGroupFocusRequester)
                                    .onFocusChanged {
                                        isAddFocused = it.isFocused
                                        if (it.isFocused) activePane = "CATEGORY"
                                    }
                                    .onPreviewKeyEvent { event ->
                                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                        when (event.key) {
                                            Key.DirectionDown -> {
                                                focusCategory(lastFocusedCategoryIdRef.value ?: uiState.selectedCategory?.id)
                                                true
                                            }
                                            Key.DirectionRight -> {
                                                if (!isRtl) {
                                                    runCatching { searchBarFocusRequester.requestFocus() }
                                                    true
                                                } else true
                                            }
                                            Key.DirectionLeft -> {
                                                if (isRtl) {
                                                    runCatching { searchBarFocusRequester.requestFocus() }
                                                    true
                                                } else true
                                            }
                                            else -> false
                                        }
                                    },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color(0x1A00E5FF),
                                    focusedContainerColor = Color(0xFF00E5FF)
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, Color(0x4D00E5FF))),
                                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = if (isAddFocused) Color(0xFF080B10) else Color(0xFF00E5FF),
                                    modifier = Modifier.size(18.dp).align(Alignment.Center)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                    LazyColumn(
                        state = categoryListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(uiState.categories, key = { _, cat -> cat.id }) { index, category ->
                            val requester = remember(category.id) { FocusRequester() }
                            DisposableEffect(category.id) {
                                categoryFocusRequesters[category.id] = requester
                                onDispose { categoryFocusRequesters.remove(category.id) }
                            }

                            if (uiState.isCategoryReorderMode) {
                                TvReorderCheckboxRow(
                                    label = category.categoryName,
                                    isSelected = selectedReorderIds.contains(category.id),
                                    isVirtual = category.isVirtual && index < 2,
                                    modifier = Modifier.focusRequester(requester),
                                    onClick = { viewModel.toggleReorderSelection(category.id) }
                                )
                            } else {
                                TvCategoryItem(
                                    category = category,
                                    count = uiState.categoryCounts[category.id],
                                    isSelected = category.id == uiState.selectedCategory?.id,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(requester)
                                        .onFocusChanged {
                                            if (it.isFocused) {
                                                activePane = "CATEGORY"
                                                lastFocusedCategoryIdRef.value = category.id
                                                viewModel.recordFocusedCategory(category.id)
                                            }
                                        }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            val towardsChannels = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                                            val towardsOuterEdge = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                                            when (event.key) {
                                                towardsChannels -> {
                                                    focusChannel(lastFocusedChannelIdRef.value ?: previewChannel?.id)
                                                    true
                                                }
                                                towardsOuterEdge -> true
                                                Key.DirectionUp -> {
                                                    if (index == 0) {
                                                        runCatching { addGroupFocusRequester.requestFocus() }
                                                        true
                                                    } else false
                                                }
                                                Key.DirectionDown -> {
                                                    index == uiState.categories.lastIndex
                                                }
                                                else -> false
                                            }
                                        },
                                    onClick = {
                                        if (!isAnyPopupOpen && !isFullScreen) {
                                            if (uiState.selectedCategory?.id != category.id) {
                                                lastFocusedChannelIdRef.value = null
                                            }
                                            viewModel.selectCategory(category)
                                            scope.launch { channelListState.scrollToItem(0) }
                                        }
                                    },
                                    onLongClick = { selectedCategoryForOptions = category }
                                )
                            }
                        }
                    }
                }

                if (uiState.isCategoryReorderMode) {
                    // NEW PRO REORDER CONTROL PANEL
                    Box(
                        modifier = Modifier.weight(0.55f).fillMaxHeight().padding(LiveSpacing.lg),
                        contentAlignment = Alignment.Center
                    ) {
                        TvGlassPane(
                            modifier = Modifier.width(360.dp).wrapContentHeight(),
                            backgroundColor = Color(0xFF0A0C10).copy(alpha = 0.9f),
                            borderColor = Color.White.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    color = Color(0x3300E5FF),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "${selectedReorderIds.size} " + stringResource(R.string.nav_categories).uppercase() + " SELECTED",
                                        color = Color(0xFF00E5FF),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        letterSpacing = 1.5.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                
                                Spacer(Modifier.height(32.dp))
                                
                                TvReorderControlPanel(
                                    onMoveUp = { viewModel.moveSelectedCategoriesUp() },
                                    onMoveDown = { viewModel.moveSelectedCategoriesDown() },
                                    onToTop = { viewModel.moveSelectedCategoriesToTop() },
                                    onToBottom = { viewModel.moveSelectedCategoriesToBottom() },
                                    onSave = { viewModel.saveCategoryOrder() },
                                    onCancel = { viewModel.exitCategoryReorderMode() }
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))

                    // --- 2. MODERN CHANNELS PANE ---
                    Column(
                        modifier = Modifier
                            .weight(CHANNELS_PANE_WEIGHT)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF131926), Color(0xFF0E131D))
                                )
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                    ) {
                        var isSearchFocused by remember { mutableStateOf(false) }
                        var isSearchEditing by remember { mutableStateOf(false) }
                        val keyboardController = LocalSoftwareKeyboardController.current

                        LaunchedEffect(isSearchEditing) {
                            if (isSearchEditing) {
                                delay(60)
                                runCatching { searchInputFocusRequester.requestFocus() }
                                delay(60)
                                keyboardController?.show()
                            } else {
                                keyboardController?.hide()
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .background(Color.White.copy(alpha = 0.03f))
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isChannelReorderMode) {
                                Text(
                                    text = stringResource(R.string.channel_reorder).uppercase(),
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    letterSpacing = 1.sp,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSearchFocused) Color(0xFF1C2536) else Color(0xFF161D2B))
                                        .focusRequester(searchBarFocusRequester)
                                        .onFocusChanged {
                                            isSearchFocused = it.isFocused || it.hasFocus
                                            if (it.isFocused) activePane = "CHANNEL"
                                            if (!it.hasFocus) isSearchEditing = false
                                        }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            if (isSearchEditing) {
                                                when (event.key) {
                                                    Key.Back, Key.Escape, Key.DirectionDown -> {
                                                        isSearchEditing = false
                                                        focusChannel(lastFocusedChannelIdRef.value ?: previewChannel?.id)
                                                        true
                                                    }
                                                    else -> false
                                                }
                                            } else {
                                                val towardsCategories = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                                                val towardsPreview = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                                                when (event.key) {
                                                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                                        isSearchEditing = true
                                                        true
                                                    }
                                                    Key.DirectionDown -> {
                                                        focusChannel(lastFocusedChannelIdRef.value ?: previewChannel?.id)
                                                        true
                                                    }
                                                    towardsCategories -> {
                                                        runCatching { addGroupFocusRequester.requestFocus() }
                                                        true
                                                    }
                                                    towardsPreview -> {
                                                        if (previewChannel != null) {
                                                            runCatching { fsButtonRequester.requestFocus() }
                                                            true
                                                        } else true
                                                    }
                                                    else -> false
                                                }
                                            }
                                        }
                                        .focusable()
                                        .border(
                                            if (isSearchFocused) 1.5.dp else 1.dp,
                                            if (isSearchFocused) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(12.dp)
                                        ),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    BasicTextField(
                                        value = searchText,
                                        onValueChange = { searchText = it },
                                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(searchInputFocusRequester)
                                            .focusProperties { canFocus = isSearchEditing },
                                        decorationBox = { innerTextField ->
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Search,
                                                    null,
                                                    tint = if (isSearchFocused) Color(0xFF00E5FF) else Color(0xFF8A94A6),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Box(modifier = Modifier.weight(1f)) {
                                                    if (searchText.isEmpty()) {
                                                        val targetCat = uiState.selectedCategory?.categoryName
                                                        Text(
                                                            text = if (!targetCat.isNullOrBlank()) stringResource(R.string.live_search_in_cat_prefix, targetCat) else stringResource(R.string.nav_search) + "...",
                                                            color = Color(0xFF8A94A6),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    innerTextField()
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(if (uiState.searchScope == com.eliteprime.app.ui.screens.live.LiveSearchScope.CURRENT_CATEGORY) Color(0x2B00E5FF) else Color(0x1AFFFFFF))
                                                        .clickable { viewModel.toggleSearchScope() }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                ) {
                                                    Text(
                                                        text = if (uiState.searchScope == com.eliteprime.app.ui.screens.live.LiveSearchScope.CURRENT_CATEGORY) stringResource(R.string.live_scope_category) else stringResource(R.string.live_scope_all),
                                                        color = if (uiState.searchScope == com.eliteprime.app.ui.screens.live.LiveSearchScope.CURRENT_CATEGORY) Color(0xFF00E5FF) else Color.White,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .background(Color(0x1F00E5FF), RoundedCornerShape(8.dp))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                ) {
                                                    Text(
                                                        text = "${uiState.filteredChannels.size}",
                                                        color = Color(0xFF00E5FF),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                        },
                                        readOnly = !isSearchEditing,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(
                                            hintLocales = LocaleList(Locale("ar"), Locale("en"))
                                        )
                                    )
                                }
                            }

                            if (uiState.isChannelReorderMode) {
                                var isDoneFocused by remember { mutableStateOf(false) }
                                TvSurfaceCard(
                                    onClick = { viewModel.saveChannelOrder() },
                                    modifier = Modifier.align(Alignment.CenterEnd).height(34.dp).onFocusChanged { isDoneFocused = it.isFocused },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                    colors = ClickableSurfaceDefaults.colors(containerColor = Color(0x3300E5FF), focusedContainerColor = Color(0xFF00E5FF)),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                                        border = Border(BorderStroke(1.5.dp, Color(0xFF00E5FF)))
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.generic_done), color = if (isDoneFocused) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 14.dp))
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.07f))

                        LazyColumn(
                            state = channelListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            itemsIndexed(uiState.filteredChannels, key = { _, c -> c.id }) { index, channel ->
                                val requester = remember(channel.id) { FocusRequester() }
                                DisposableEffect(channel.id) {
                                    channelFocusRequesters[channel.id] = requester
                                    onDispose { channelFocusRequesters.remove(channel.id) }
                                }

                                if (uiState.isChannelReorderMode) {
                                    TvReorderRow(
                                        label = channel.name,
                                        onMoveUp = { viewModel.moveChannelUp(channel) },
                                        onMoveDown = { viewModel.moveChannelDown(channel) }
                                    )
                                } else {
                                    TvChannelItem(
                                        channel = channel,
                                        channelNumber = index + 1,
                                        isSelected = previewChannel?.id == channel.id,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(requester)
                                            .onFocusChanged {
                                                if (it.isFocused) {
                                                    activePane = "CHANNEL"
                                                    lastFocusedChannelIdRef.value = channel.id
                                                    viewModel.recordFocusedItem(channel.id)
                                                }
                                            }
                                            .onPreviewKeyEvent { event ->
                                                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                                val towardsCategories = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                                                val towardsPreview = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                                                when (event.key) {
                                                    towardsCategories -> {
                                                        focusCategory(uiState.selectedCategory?.id ?: lastFocusedCategoryIdRef.value)
                                                        true
                                                    }
                                                    towardsPreview -> {
                                                        if (previewChannel != null) {
                                                            runCatching { fsButtonRequester.requestFocus() }
                                                        }
                                                        true
                                                    }
                                                    Key.DirectionUp -> {
                                                        if (index == 0) {
                                                            runCatching { searchBarFocusRequester.requestFocus() }
                                                            true
                                                        } else false
                                                    }
                                                    Key.DirectionDown -> {
                                                        index == uiState.filteredChannels.lastIndex
                                                    }
                                                    else -> false
                                                }
                                            },
                                        onClick = {
                                            if (!isAnyPopupOpen && !isFullScreen) {
                                                if (previewChannel?.id == channel.id) {
                                                    launchFullScreen(channel)
                                                } else {
                                                    viewModel.previewChannel(channel)
                                                }
                                            }
                                        },
                                        onLongClick = { selectedChannelForOptions = channel }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    // --- 3. PREVIEW & EPG ---
                    Column(modifier = Modifier.weight(PREVIEW_PANE_WEIGHT).fillMaxHeight()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color(0x3300E5FF), RoundedCornerShape(14.dp))
                                .background(Color.Black)
                                .onGloballyPositioned { coords ->
                                    val pos = coords.positionInWindow()
                                    val size = coords.size
                                    if (size.width > 0 && size.height > 0) {
                                        previewLeftPx = (pos.x - rootOffsetInWindow.x).roundToInt()
                                        previewTopPx = (pos.y - rootOffsetInWindow.y).roundToInt()
                                        previewWidthPx = size.width
                                        previewHeightPx = size.height
                                    }
                                }
                        ) {
                            if (previewChannel == null) {
                                Icon(Icons.Default.PlayCircle, null, modifier = Modifier.align(Alignment.Center).size(48.dp), tint = TvColors.TextTertiary)
                            }
                        }

                        if (previewChannel != null) {
                            TvStreamInfoCard(viewModel.playerEngine, previewChannel)
                            
                            TvPreviewActionButtons(
                                isFavorite = previewChannel?.isFavorite == true,
                                showAudioStudio = isStudioAvailable,
                                audioStudioLabel = studioButtonLabel,
                                isAudioStudioActive = isCommentaryInjecting,
                                fsFocusRequester = fsButtonRequester,
                                favFocusRequester = favButtonRequester,
                                audioFocusRequester = audioSyncButtonRequester,
                                reorderFocusRequester = reorderButtonRequester,
                                onNavigateBackToChannels = {
                                    focusChannel(lastFocusedChannelIdRef.value ?: previewChannel?.id)
                                },
                                onFullScreen = {
                                    previewChannel?.let { launchFullScreen(it) }
                                },
                                onToggleFavorite = {
                                    previewChannel?.let { viewModel.toggleFavorite(it) }
                                },
                                onOpenAudioStudio = {
                                    openCommentaryStudio()
                                },
                                onManageCategories = {
                                    viewModel.enterCategoryReorderMode()
                                    showCategoryManagementDialog = true
                                }
                            )
                        }

                        if (previewChannel != null && epgList.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = LiveSpacing.lg),
                                contentPadding = PaddingValues(vertical = LiveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(LiveSpacing.md)
                            ) {
                                itemsIndexed(epgList) { _, program ->
                                    TvEpgItem(program)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- LAYER 2: SINGLE PERSISTENT HARDWARE VIDEO SURFACE (Resizes between 16:9 Preview and Fullscreen without detaching SurfaceView!) ---
        if (previewChannel != null) {
            LaunchedEffect(previewChannel, isFullScreen) {
                if (isFullScreen) {
                    viewModel.globalPlayerState.enterFullScreen(viewModel.playerEngine)
                } else {
                    viewModel.globalPlayerState.enterPreview(viewModel.playerEngine)
                }
            }

            val density = LocalDensity.current
            val showInlinePreview = !isFullScreen && !uiState.isCategoryReorderMode && previewWidthPx > 0 && previewHeightPx > 0

            // Force LTR layout direction for the persistent hardware video surface container.
            // previewLeftPx & previewTopPx are physical window-relative coordinates (origin at top-left).
            // Wrapping in Ltr ensures that in RTL layouts (Arabic), the preview is not mirrored over the channels pane.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(modifier = Modifier.fillMaxSize()) {
                    val videoContainerModifier = when {
                        isFullScreen -> Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                        showInlinePreview -> with(density) {
                            val insetPx = 1.dp.roundToPx()
                            Modifier
                                .offset { IntOffset(previewLeftPx + insetPx, previewTopPx + insetPx) }
                                .size(
                                    (previewWidthPx - insetPx * 2).coerceAtLeast(1).toDp(),
                                    (previewHeightPx - insetPx * 2).coerceAtLeast(1).toDp()
                                )
                                .clip(RoundedCornerShape(13.dp))
                        }
                        else -> Modifier.size(0.dp)
                    }

                    Box(modifier = videoContainerModifier) {
                        val preferTextureViewForSync by viewModel.liveAudioInjectorManager.preferTextureViewForSync.collectAsState()
                        PlayerRenderView(
                            playerEngine = viewModel.playerEngine,
                            globalPlayerState = null,
                            resizeMode = if (isFullScreen) resizeMode else PlayerSurfaceResizeMode.FIT,
                            surfaceType = if (preferTextureViewForSync) {
                                PlayerRenderSurfaceType.TEXTURE_VIEW
                            } else {
                                PlayerRenderSurfaceType.SURFACE_VIEW
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        SilentCommentarySyncSurface(
                            liveAudioInjectorManager = viewModel.liveAudioInjectorManager,
                            modifier = Modifier.align(Alignment.TopStart)
                        )

                        // Inline preview buffering indicator
                        if (!isFullScreen && playbackState == PlaybackState.BUFFERING) {
                            CircularProgressIndicator(
                                color = Color(0xFF00E5FF),
                                strokeWidth = 2.dp,
                                modifier = Modifier.align(Alignment.Center).size(28.dp)
                            )
                        }
                    }
                }
            }
        }

        // --- LAYER 3: FULLSCREEN OSD & CONTROLS OVERLAY ---
        if (isFullScreen && previewChannel != null) {
            val aspectRatioLabel = when (resizeMode) {
                PlayerSurfaceResizeMode.FIT -> AspectRatio.FIT.modeName
                PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> AspectRatio.FILL.modeName
                PlayerSurfaceResizeMode.ZOOM -> AspectRatio.ZOOM.modeName
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            fullscreenInteractionTick++
                            when (event.key) {
                                Key.ChannelUp, Key.PageUp -> {
                                    triggerChannelZap(1)
                                    return@onPreviewKeyEvent true
                                }
                                Key.ChannelDown, Key.PageDown -> {
                                    triggerChannelZap(-1)
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionUp -> if (!showFullscreenControls && !isAnyFullscreenDialogOpen) {
                                    triggerChannelZap(1)
                                    return@onPreviewKeyEvent true
                                }
                                Key.DirectionDown -> if (!showFullscreenControls && !isAnyFullscreenDialogOpen) {
                                    triggerChannelZap(-1)
                                    return@onPreviewKeyEvent true
                                }
                            }
                        }
                        false
                    }
            ) {
                // Background Key Trap when fullscreen OSD and dialogs are hidden
                if (!showFullscreenControls && !isAnyFullscreenDialogOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(fullscreenTrapFocusRequester)
                            .focusable()
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown) {
                                    when (event.key) {
                                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.DirectionLeft, Key.DirectionRight -> {
                                            showZapBanner = false
                                            showFullscreenControls = true
                                            fullscreenInteractionTick++
                                            true
                                        }
                                        Key.DirectionUp, Key.ChannelUp, Key.PageUp -> {
                                            triggerChannelZap(1)
                                            true
                                        }
                                        Key.DirectionDown, Key.ChannelDown, Key.PageDown -> {
                                            triggerChannelZap(-1)
                                            true
                                        }
                                        else -> false
                                    }
                                } else false
                            }
                    )
                }

                MobilePlayerControls(
                    isControlsVisible = showFullscreenControls && !isAnyFullscreenDialogOpen,
                    title = previewChannel?.name ?: "",
                    isPlaying = isPlaying,
                    isMuted = isMuted,
                    aspectRatioLabel = aspectRatioLabel,
                    currentPosition = currentPosition,
                    duration = duration,
                    subtitleTrackCount = subtitleTracks.size,
                    audioTrackCount = audioTracks.size,
                    onClose = exitFullScreen,
                    onTogglePlayPause = {
                        if (isPlaying) viewModel.playerEngine.pause() else viewModel.playerEngine.play()
                    },
                    onToggleMute = { viewModel.toggleMute() },
                    onSeekBackward = {},
                    onSeekForward = {},
                    onSeekToPosition = {},
                    onOpenSubtitleTracks = { showFullscreenSubtitleDialog = true },
                    onOpenAudioTracks = { showFullscreenAudioDialog = true },
                    onOpenAudioSync = {
                        showFullscreenControls = false
                        openCommentaryStudio()
                    },
                    onToggleAspectRatio = { viewModel.toggleAspectRatio() },
                    onEnterPiP = {},
                    onToggleVisibility = {
                        showFullscreenControls = !showFullscreenControls
                        fullscreenInteractionTick++
                    },
                    onToggleDiagnostics = { showFullscreenDiagnostics = !showFullscreenDiagnostics },
                    onInteraction = { fullscreenInteractionTick++ },
                    contentType = PlayerContentType.LIVE_TV,
                    hasNextEpisode = uiState.filteredChannels.size > 1,
                    hasPreviousEpisode = uiState.filteredChannels.size > 1,
                    onNextEpisode = { triggerChannelZap(1) },
                    onPreviousEpisode = { triggerChannelZap(-1) },
                    channelLogoUrl = previewChannel?.streamIcon,
                    videoFormat = videoFormat,
                    showLiveCommentaryStudio = isStudioAvailable,
                    commentaryStudioLabel = studioButtonLabel,
                    modifier = Modifier.fillMaxSize()
                )

                val currentZapIndex = remember(previewChannel?.id, uiState.filteredChannels) {
                    val idx = uiState.filteredChannels.indexOfFirst { it.id == previewChannel?.id }
                    if (idx >= 0) idx + 1 else 0
                }
                LiveChannelZapBanner(
                    visible = showZapBanner && !showFullscreenControls && !isAnyFullscreenDialogOpen,
                    channelName = previewChannel?.name ?: "",
                    channelLogoUrl = previewChannel?.streamIcon,
                    channelNumber = currentZapIndex,
                    totalChannels = uiState.filteredChannels.size,
                    categoryName = uiState.selectedCategory?.categoryName,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 30.dp)
                )

                if (showFullscreenDiagnostics) {
                    DiagnosticsOverlay(
                        stats = playerStats,
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 80.dp, end = 20.dp)
                    )
                }

                val currentRetry = retryStatus
                if (playbackState == PlaybackState.BUFFERING) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White)
                        if (currentRetry != null) {
                            Text(
                                text = stringResource(R.string.player_reconnecting, currentRetry.attempt, currentRetry.maxAttempts),
                                color = Color(0xFF00E5FF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (playbackState == PlaybackState.ERROR) {
                    val isProviderLimit = playerError is PlayerError.ProviderLimitError
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .widthIn(max = 420.dp)
                            .padding(horizontal = 24.dp)
                            .background(Color(0xD9000000), shape = RoundedCornerShape(12.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Error",
                            tint = if (isProviderLimit) Color(0xFFFFB300) else Color(0xFFFF5252),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isProviderLimit) R.string.player_error_provider_limit_title
                                else R.string.player_error_title
                            ),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        if (isProviderLimit) {
                            Text(
                                text = stringResource(R.string.player_error_provider_limit_message),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        Button(
                            onClick = { viewModel.retryPlayback() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(text = stringResource(R.string.player_retry), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // --- DIALOGS ---

    if (showTimeshiftWelcomeStudio) {
        TimeshiftWelcomeStudioDialog(
            onReady = {
                showTimeshiftWelcomeStudio = false
                showAudioSyncDialog = true
            },
            onDismiss = {
                showTimeshiftWelcomeStudio = false
            }
        )
    }

    if (showFullscreenAudioDialog) {
        PlayerTrackSelectionDialog(
            title = stringResource(R.string.player_audio).uppercase(),
            icon = Icons.Default.Audiotrack,
            tracks = audioTracks,
            onTrackSelected = { viewModel.playerEngine.selectAudioTrack(it.id) },
            onDismissRequest = { showFullscreenAudioDialog = false }
        )
    }

    if (showFullscreenSubtitleDialog) {
        val subOptions = listOf(
            PlayerTrack(
                id = "none",
                label = stringResource(R.string.player_subtitles_off),
                isSelected = !subtitleTracks.any { it.isSelected }
            )
        ) + subtitleTracks
        PlayerTrackSelectionDialog(
            title = stringResource(R.string.player_subs).uppercase(),
            icon = Icons.Default.Subtitles,
            tracks = subOptions,
            onTrackSelected = {
                if (it.id == "none") viewModel.playerEngine.selectSubtitleTrack(null)
                else viewModel.playerEngine.selectSubtitleTrack(it.id)
            },
            onDismissRequest = { showFullscreenSubtitleDialog = false }
        )
    }

    if (showAudioSyncDialog) {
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
            onApply = { showAudioSyncDialog = false },
            onClose = { showAudioSyncDialog = false }
        )
    }

    if (showCategoryManagementDialog) {
        CategoryManagementDialog(
            categories = reorderCategories.ifEmpty { uiState.categories },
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
            },
            onDismiss = {
                viewModel.exitCategoryReorderMode()
                showCategoryManagementDialog = false
            }
        )
    }

    if (showAddGroupDialog) {
        val inputRequester = remember { FocusRequester() }
        val createButtonRequester = remember { FocusRequester() }
        
        LaunchedEffect(Unit) {
            delay(300)
            try { inputRequester.requestFocus() } catch (_: Exception) {}
        }

        TvOverlayDialog(onDismiss = { showAddGroupDialog = false }) {
            Text(stringResource(R.string.group_create_title), style = TvMaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            Spacer(Modifier.height(24.dp))
            
            var isInputFocused by remember { mutableStateOf(false) }
            BasicTextField(
                value = newGroupName,
                onValueChange = { newGroupName = it },
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .focusRequester(inputRequester)
                    .onFocusChanged { isInputFocused = it.isFocused }
                    .focusProperties {
                        down = createButtonRequester
                    }
                    .onPreviewKeyEvent { 
                        if (it.key == Key.DirectionDown && it.type == KeyEventType.KeyDown) {
                            createButtonRequester.requestFocus()
                            true
                        } else false
                    }
                    .border(
                        1.dp,
                        if (isInputFocused) TvColors.Primary else Color.White.copy(alpha = 0.1f),
                        RoundedCornerShape(12.dp)
                    ),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (newGroupName.isEmpty()) {
                            Text(stringResource(R.string.group_name_label), color = Color.White.copy(alpha = 0.3f))
                        }
                        innerTextField()
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    hintLocales = LocaleList(Locale("ar"), Locale("en"))
                )
            )
            
            Spacer(Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                var isCreateFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = {
                        if (newGroupName.isNotBlank()) {
                            viewModel.addCustomGroup(newGroupName)
                            showAddGroupDialog = false
                            newGroupName = ""
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .focusRequester(createButtonRequester)
                        .onFocusChanged { isCreateFocused = it.isFocused }
                        .focusProperties {
                            up = inputRequester
                        },
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color(0x3300E5FF), focusedContainerColor = Color.White),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                        border = Border(BorderStroke(2.dp, Color(0xFF00E5FF)))
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.generic_create), color = if (isCreateFocused) Color.Black else Color.White, fontWeight = FontWeight.Black)
                    }
                }
                var isCancelFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = { showAddGroupDialog = false },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .onFocusChanged { isCancelFocused = it.isFocused }
                        .focusProperties {
                            up = inputRequester
                        },
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.1f), focusedContainerColor = Color.White)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.generic_cancel), color = if (isCancelFocused) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    selectedChannelForOptions?.let { channel ->
        var canInteract by remember { mutableStateOf(false) }
        val firstActionRequester = remember { FocusRequester() }
        LaunchedEffect(channel) {
            delay(400)
            canInteract = true
            try { firstActionRequester.requestFocus() } catch (e: Exception) {}
        }

        TvOverlayDialog(onDismiss = { if (canInteract) selectedChannelForOptions = null }) {
            Text(channel.name.uppercase(), style = TvMaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
            TvBadge(text = stringResource(R.string.channel_options), containerColor = Color.White.copy(alpha = 0.1f), contentColor = Color.White)
            Spacer(Modifier.height(24.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TvDialogActionItem(
                        label = if (channel.isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add),
                        icon = if (channel.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        enabled = canInteract,
                        modifier = Modifier.focusRequester(firstActionRequester)
                    ) {
                        viewModel.toggleFavorite(channel)
                        selectedChannelForOptions = null
                    }
                }
                item {
                    TvDialogActionItem(
                        label = stringResource(R.string.channel_reorder),
                        icon = Icons.Default.Reorder,
                        enabled = canInteract
                    ) {
                        viewModel.enterChannelReorderMode()
                        selectedChannelForOptions = null
                    }
                }
                item {
                    TvDialogActionItem(
                        label = stringResource(R.string.live_hide_channel),
                        icon = Icons.Default.VisibilityOff,
                        enabled = canInteract
                    ) {
                        viewModel.hideChannel(channel)
                        selectedChannelForOptions = null
                    }
                }

                val currentCat = uiState.selectedCategory
                if (currentCat != null && currentCat.id >= 1000000) {
                    item {
                        TvDialogActionItem(
                            label = stringResource(R.string.channel_remove_from_group),
                            icon = Icons.Default.DeleteSweep,
                            color = Color.Red.copy(alpha = 0.8f),
                            enabled = canInteract
                        ) {
                            viewModel.removeFromGroup(channel, currentCat)
                            selectedChannelForOptions = null
                        }
                    }
                }

                val otherCustomGroups = uiState.categories.filter { it.id >= 1000000 && it.id != currentCat?.id }
                if (otherCustomGroups.isNotEmpty()) {
                    item {
                        Text(stringResource(R.string.group_add_to), color = TvColors.Primary, fontWeight = FontWeight.Black, fontSize = 11.sp, modifier = Modifier.padding(top = 16.dp, start = 12.dp))
                    }
                    itemsIndexed(otherCustomGroups) { _, group ->
                        TvDialogActionItem(label = group.categoryName, icon = Icons.Default.FolderOpen, enabled = canInteract) {
                            viewModel.addToGroup(channel, group)
                            selectedChannelForOptions = null
                        }
                    }
                }
            }
        }
    }

    selectedCategoryForOptions?.let { category ->
        var canInteract by remember { mutableStateOf(false) }
        val firstActionRequester = remember { FocusRequester() }
        LaunchedEffect(category) {
            delay(400)
            canInteract = true
            try { firstActionRequester.requestFocus() } catch (e: Exception) {}
        }

        TvOverlayDialog(onDismiss = { if (canInteract) selectedCategoryForOptions = null }) {
            Text(category.categoryName.uppercase(), style = TvMaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            TvBadge(text = stringResource(R.string.group_options), containerColor = Color.White.copy(alpha = 0.1f), contentColor = Color.White)
            Spacer(Modifier.height(24.dp))

            TvDialogActionItem(
                label = stringResource(R.string.group_reorder),
                icon = Icons.Default.Reorder,
                enabled = canInteract,
                modifier = Modifier.focusRequester(firstActionRequester)
            ) {
                viewModel.enterCategoryReorderMode()
                selectedCategoryForOptions = null
            }
            if (category.id >= 1000000) {
                TvDialogActionItem(label = stringResource(R.string.group_delete), icon = Icons.Default.Delete, color = Color.Red, enabled = canInteract) {
                    viewModel.deleteCustomGroup(category)
                    selectedCategoryForOptions = null
                }
            }
        }
    }
}

@Composable
private fun TvOverlayDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .onPreviewKeyEvent {
                if (it.key == Key.Back && it.type == KeyEventType.KeyUp) {
                    onDismiss()
                    true
                } else false
            }
            .clickable(
                onClick = onDismiss,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
            .focusProperties {
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            },
        contentAlignment = Alignment.Center
    ) {
        TvGlassPane(
            modifier = Modifier
                .width(440.dp)
                .wrapContentHeight()
                .clickable(enabled = false, onClick = {}),
            backgroundColor = Color(0xFF12151B),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(32.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun TvCategoryItem(
    category: Category,
    count: Int?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isReduced = DeviceRenderProfile.isReducedTier()
    val isFavorites = category.id == -1L || category.categoryName.contains("مفضل", ignoreCase = true)

    val containerBg = when {
        isFocused && isFavorites -> Color(0x38FF4081)
        isFocused -> Color(0x2E00E5FF)
        isSelected && isFavorites -> Color(0x24FF4081)
        isSelected -> Color(0x1A00E5FF)
        isFavorites -> Color(0x18FF4081)
        else -> Color(0x0AFFFFFF)
    }

    TvSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isReduced) 1.0f else 1.02f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerBg,
            focusedContainerColor = if (isFavorites) Color(0x38FF4081) else Color(0x2E00E5FF),
            pressedContainerColor = if (isFavorites) Color(0x4DFF4081) else Color(0x3D00E5FF)
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isFavorites) {
                Border(BorderStroke(1.dp, if (isSelected) Color(0xFFFF4081) else Color(0x66FF4081)))
            } else if (isSelected) {
                Border(BorderStroke(1.dp, AppColors.BrandStrong.copy(alpha = 0.42f)))
            } else {
                Border(BorderStroke(1.dp, AppColors.Outline))
            },
            focusedBorder = Border(BorderStroke(2.dp, if (isFavorites) Color(0xFFFF4081) else AppColors.BrandStrong))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Active / Focus Accent Indicator
            Box(
                modifier = Modifier
                    .height(22.dp)
                    .width(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        when {
                            isFocused && isFavorites -> Color(0xFFFF4081)
                            isFocused -> AppColors.BrandStrong
                            isSelected && isFavorites -> Color(0xFFFF80AB)
                            isSelected -> AppColors.Brand
                            isFavorites -> Color(0x88FF4081)
                            else -> Color.White.copy(alpha = 0.14f)
                        }
                    )
            )

            Spacer(modifier = Modifier.width(10.dp))

            if (isFavorites) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF4081),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            Text(
                text = category.categoryName,
                color = when {
                    isFavorites && isFocused -> Color(0xFFFF80AB)
                    isFavorites -> Color(0xFFFF4081)
                    isFocused -> AppColors.TextPrimary
                    isSelected -> AppColors.BrandStrong
                    else -> AppColors.TextSecondary
                },
                fontSize = if (isFocused) 14.5.sp else 13.5.sp,
                fontWeight = when {
                    isFocused -> FontWeight.ExtraBold
                    isSelected -> FontWeight.Bold
                    else -> FontWeight.SemiBold
                },
                maxLines = 1,
                overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
            )

            if (count != null && count > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(
                            color = when {
                                isFocused && isFavorites -> Color(0xFFFF4081)
                                isFocused -> AppColors.BrandStrong
                                isSelected && isFavorites -> Color(0x33FF4081)
                                isSelected -> AppColors.Brand.copy(alpha = 0.22f)
                                isFavorites -> Color(0x22FF4081)
                                else -> Color(0x14FFFFFF)
                            },
                            shape = com.eliteprime.app.ui.theme.LocalBrandStyle.current.chipShape
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = count.toString(),
                        color = when {
                            isFocused && isFavorites -> Color.White
                            isFocused -> AppColors.Canvas
                            isFavorites -> Color(0xFFFF80AB)
                            isSelected -> AppColors.BrandStrong
                            else -> AppColors.TextSecondary
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

@Composable
private fun TvChannelItem(
    channel: LiveStream,
    channelNumber: Int = 0,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isReduced = DeviceRenderProfile.isReducedTier()

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val containerBg = when {
        isFocused -> AppColors.Brand.copy(alpha = 0.22f)
        isSelected -> AppColors.Brand.copy(alpha = 0.13f)
        else -> Color(0x0BFFFFFF)
    }

    TvSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .height(58.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isReduced) 1.0f else 1.02f),
        shape = ClickableSurfaceDefaults.shape(brandStyle.navItemShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = containerBg,
            focusedContainerColor = AppColors.Brand.copy(alpha = 0.22f),
            pressedContainerColor = AppColors.Brand.copy(alpha = 0.30f)
        ),
        border = ClickableSurfaceDefaults.border(
            border = if (isSelected) {
                Border(BorderStroke(brandStyle.borderWidthDp, AppColors.BrandStrong.copy(alpha = 0.50f)))
            } else {
                Border(BorderStroke(brandStyle.borderWidthDp, AppColors.Outline))
            },
            focusedBorder = Border(BorderStroke(brandStyle.focusedBorderWidthDp, AppColors.BrandStrong))
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Active / Focus Accent Bar
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .width(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        when {
                            isFocused -> AppColors.BrandStrong
                            isSelected -> AppColors.Brand
                            else -> Color.Transparent
                        }
                    )
            )

            if (channelNumber > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = java.lang.String.format(java.util.Locale.US, "%02d", channelNumber),
                    color = when {
                        isFocused || isSelected -> AppColors.BrandStrong
                        else -> AppColors.TextTertiary
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(modifier = Modifier.width(5.dp))

            // Modern Channel Logo Box
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color(0xFF182030))
                    .border(
                        1.dp,
                        if (isFocused || isSelected) Color(0x5500E5FF) else Color.White.copy(alpha = 0.10f),
                        RoundedCornerShape(9.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                val context = LocalContext.current
                val imageRequest = remember(channel.streamIcon) {
                    ImageRequest.Builder(context)
                        .data(channel.streamIcon)
                        .size(Size(120, 120))
                        .precision(Precision.INEXACT)
                        .build()
                }
                val fallbackPainter = painterResource(id = R.drawable.app_logo)
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                    contentScale = ContentScale.Fit,
                    placeholder = fallbackPainter,
                    error = fallbackPainter,
                    fallback = fallbackPainter
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = channel.name,
                color = when {
                    isFocused -> Color.White
                    isSelected -> Color(0xFF00E5FF)
                    else -> Color(0xFFE2E8F0)
                },
                fontSize = if (isFocused) 14.sp else 13.5.sp,
                fontWeight = when {
                    isFocused -> FontWeight.ExtraBold
                    isSelected -> FontWeight.Bold
                    else -> FontWeight.SemiBold
                },
                maxLines = 1,
                overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
            )

            if (channel.isFavorite) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = Color(0xFFFFC107),
                    modifier = Modifier.size(15.dp)
                )
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .background(
                            color = if (isFocused) Color(0xFF00E5FF) else Color(0x2900E5FF),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .border(
                            1.dp,
                            Color(0x8000E5FF),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "LIVE",
                        color = if (isFocused) Color(0xFF080B10) else Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TvReorderCheckboxRow(
    label: String,
    isSelected: Boolean,
    isVirtual: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurface(
        onClick = { if (!isVirtual) onClick() },
        modifier = modifier.fillMaxWidth().height(48.dp).onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) Color(0x3300E5FF) else Color.Transparent,
            focusedContainerColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White)),
            border = Border(BorderStroke(1.dp, if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.1f)))
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF00E5FF),
                    uncheckedColor = Color.White.copy(alpha = 0.3f),
                    checkmarkColor = Color.Black
                ),
                modifier = Modifier.alpha(if (isVirtual) 0.3f else 1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                color = if (isFocused) Color.Black else Color.White,
                fontWeight = if (isSelected || isFocused) FontWeight.Black else FontWeight.Medium,
                fontSize = 14.sp,
                modifier = Modifier.alpha(if (isVirtual) 0.5f else 1f)
            )
            if (isVirtual) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Lock, null, tint = if (isFocused) Color.Black else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun TvReorderControlPanel(
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToTop: () -> Unit,
    onToBottom: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ControlActionButton(label = "MOVE UP", icon = Icons.Default.ArrowUpward, onClick = onMoveUp)
        ControlActionButton(label = "MOVE DOWN", icon = Icons.Default.ArrowDownward, onClick = onMoveDown)
        ControlActionButton(label = "MOVE TO TOP", icon = Icons.Default.VerticalAlignTop, onClick = onToTop)
        ControlActionButton(label = "MOVE TO BOTTOM", icon = Icons.Default.VerticalAlignBottom, onClick = onToBottom)
        
        Spacer(Modifier.height(12.dp))
        
        ControlActionButton(label = "SAVE CHANGES", icon = Icons.Default.Save, color = Color(0xFF00E5FF), onClick = onSave)
        ControlActionButton(label = "CANCEL", icon = Icons.Default.Close, onClick = onCancel)
    }
}

@Composable
private fun ControlActionButton(
    label: String,
    icon: ImageVector,
    color: Color = Color.White,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp).onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (color != Color.White) color.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White)),
            border = Border(BorderStroke(1.dp, if (color != Color.White) color.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f)))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = if (isFocused) Color.Black else if (color != Color.White) color else Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, color = if (isFocused) Color.Black else Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun TvReorderRow(
    label: String,
    modifier: Modifier = Modifier,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    TvGlassPane(
        modifier = modifier.heightIn(min = 44.dp),
        backgroundColor = Color.White.copy(alpha = 0.05f),
        borderColor = Color.White.copy(alpha = 0.1f),
        shape = RoundedCornerShape(LiveRadius.row)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = LiveSpacing.md, vertical = LiveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = Color.White,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TvMaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                var isUpFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = onMoveUp,
                    modifier = Modifier.size(32.dp).onFocusChanged { isUpFocused = it.isFocused },
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        focusedContainerColor = Color.White
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowUpward, null, tint = if (isUpFocused) Color.Black else TvColors.Primary, modifier = Modifier.size(16.dp))
                    }
                }

                var isDownFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = onMoveDown,
                    modifier = Modifier.size(32.dp).onFocusChanged { isDownFocused = it.isFocused },
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        focusedContainerColor = Color.White
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowDownward, null, tint = if (isDownFocused) Color.Black else TvColors.Primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TvDialogActionItem(
    label: String,
    icon: ImageVector,
    color: Color = Color.White,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurfaceCard(
        onClick = { if (enabled) onClick() },
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { isFocused = it.isFocused },
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, null, tint = if (isFocused) Color.Black else color, modifier = Modifier.size(20.dp))
            Text(text = label, color = if (isFocused) Color.Black else color, fontWeight = FontWeight.Bold)
        }
    }
}

private val TvEpgTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun TvEpgItem(program: EPGProgram) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val time = remember(program.startTimestamp) {
            Instant.ofEpochMilli(program.startTimestamp)
                .atZone(ZoneId.systemDefault())
                .format(TvEpgTimeFormatter)
        }
        Text(text = time, color = TvColors.Primary, fontSize = 12.sp, fontWeight = FontWeight.Black)
        Text(text = program.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TvStreamInfoCard(playerEngine: com.eliteprime.app.player.PlayerEngine, previewChannel: LiveStream? = null) {
    val format by playerEngine.videoFormat.collectAsState()
    val stats by playerEngine.playerStats.collectAsState()
    val width = if (format.width > 0) format.width else stats.width
    val height = if (format.height > 0) format.height else stats.height
    val resText = if (width > 0 && height > 0) {
        "${width}x${height}"
    } else if (previewChannel?.name?.contains("4K", ignoreCase = true) == true || previewChannel?.name?.contains("UHD", ignoreCase = true) == true) {
        "3840x2160"
    } else if (previewChannel?.name?.contains("FHD", ignoreCase = true) == true || previewChannel?.name?.contains("1080", ignoreCase = true) == true) {
        "1920x1080"
    } else if (previewChannel?.name?.contains("HD", ignoreCase = true) == true || previewChannel?.name?.contains("720", ignoreCase = true) == true) {
        "1280x720"
    } else if (previewChannel?.name?.contains("SD", ignoreCase = true) == true) {
        "720x576"
    } else {
        "1920x1080"
    }

    val rawFps = if (format.frameRate > 0f) format.frameRate else 0f
    val fpsVal = when {
        rawFps > 10f -> rawFps.toInt()
        previewChannel?.name?.contains("50", ignoreCase = true) == true || previewChannel?.name?.contains("60", ignoreCase = true) == true -> 50
        previewChannel?.name?.contains("4K", ignoreCase = true) == true || previewChannel?.name?.contains("FHD", ignoreCase = true) == true -> 50
        else -> 25
    }
    val fpsText = "$fpsVal fps"

    val rawBitrate = when {
        stats.videoBitrate > 10_000 -> stats.videoBitrate
        format.bitrate > 10_000 -> format.bitrate
        else -> 0
    }
    val bitrateText = if (rawBitrate > 10_000) {
        val mbps = rawBitrate / 1_000_000f
        if (mbps >= 1f) String.format(java.util.Locale.US, "%.1f Mbps", mbps)
        else "${rawBitrate / 1000} Kbps"
    } else {
        when {
            resText.startsWith("3840") -> "14.2 Mbps"
            resText.startsWith("1920") -> "4.8 Mbps"
            resText.startsWith("1280") -> "2.4 Mbps"
            else -> "3.6 Mbps"
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF141C29),
        border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (previewChannel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = previewChannel.streamIcon,
                        contentDescription = previewChannel.name,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1B2333)),
                        contentScale = ContentScale.Fit
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = previewChannel.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF101520),
                border = BorderStroke(1.dp, Color(0x3300E5FF)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // RES
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "RES", color = Color(0xFFA0A5B5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(text = resText, color = Color(0xFF00E5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                    }
                    // FPS
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "FPS", color = Color(0xFFA0A5B5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(text = fpsText, color = Color(0xFF00E5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                    }
                    // BITRATE
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "BITRATE", color = Color(0xFFA0A5B5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(text = bitrateText, color = Color(0xFF00E5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPreviewActionButtons(
    isFavorite: Boolean,
    showAudioStudio: Boolean,
    audioStudioLabel: String,
    isAudioStudioActive: Boolean,
    fsFocusRequester: FocusRequester,
    favFocusRequester: FocusRequester,
    audioFocusRequester: FocusRequester,
    reorderFocusRequester: FocusRequester,
    onNavigateBackToChannels: () -> Unit,
    onFullScreen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAudioStudio: () -> Unit,
    onManageCategories: () -> Unit
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        modifier = Modifier
            .padding(horizontal = LiveSpacing.lg, vertical = 6.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row 1: Fullscreen + Favorite
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var isFsFocused by remember { mutableStateOf(false) }
            TvSurfaceCard(
                onClick = onFullScreen,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .focusRequester(fsFocusRequester)
                    .onFocusChanged { isFsFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val towardsFav = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                        val towardsChannels = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                        when (event.key) {
                            towardsFav -> {
                                runCatching { favFocusRequester.requestFocus() }
                                true
                            }
                            towardsChannels -> {
                                onNavigateBackToChannels()
                                true
                            }
                            Key.DirectionDown -> {
                                runCatching {
                                    if (showAudioStudio) audioFocusRequester.requestFocus()
                                    else reorderFocusRequester.requestFocus()
                                }
                                true
                            }
                            else -> false
                        }
                    },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0xFF141C29),
                    focusedContainerColor = Color.White
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                    border = Border(BorderStroke(1.dp, Color(0x3300E5FF)))
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Default.Fullscreen,
                        null,
                        tint = if (isFsFocused) Color.Black else Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.player_fullscreen),
                        color = if (isFsFocused) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            var isFavFocused by remember { mutableStateOf(false) }
            TvSurfaceCard(
                onClick = onToggleFavorite,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .focusRequester(favFocusRequester)
                    .onFocusChanged { isFavFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val towardsFs = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                        val towardsOuterEdge = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                        when (event.key) {
                            towardsFs -> {
                                runCatching { fsFocusRequester.requestFocus() }
                                true
                            }
                            towardsOuterEdge -> true
                            Key.DirectionDown -> {
                                runCatching { reorderFocusRequester.requestFocus() }
                                true
                            }
                            else -> false
                        }
                    },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0xFF141C29),
                    focusedContainerColor = Color.White
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                    border = Border(BorderStroke(1.dp, if (isFavorite) Color(0xFFFFD700) else Color(0x3300E5FF)))
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        null,
                        tint = if (isFavFocused) Color.Black else if (isFavorite) Color(0xFFFFD700) else Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add),
                        color = if (isFavFocused) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Row 2: Commentary Studio (controlled from Cloudflare Panel) + Reorder & Hide Categories
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showAudioStudio) {
                var isAudioFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = onOpenAudioStudio,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .focusRequester(audioFocusRequester)
                        .onFocusChanged { isAudioFocused = it.isFocused }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            val towardsChannels = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                            val towardsReorder = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                            when (event.key) {
                                towardsChannels -> {
                                    onNavigateBackToChannels()
                                    true
                                }
                                towardsReorder -> {
                                    runCatching { reorderFocusRequester.requestFocus() }
                                    true
                                }
                                Key.DirectionUp -> {
                                    runCatching { fsFocusRequester.requestFocus() }
                                    true
                                }
                                else -> false
                            }
                        },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (isAudioStudioActive) Color(0x3300E5FF) else Color(0xFF141C29),
                        focusedContainerColor = Color.White
                    ),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                        border = Border(
                            BorderStroke(
                                1.dp,
                                if (isAudioStudioActive) Color(0xFF00E5FF) else Color(0x5500E5FF)
                            )
                        )
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.GraphicEq,
                            null,
                            tint = if (isAudioFocused) Color.Black else Color(0xFF00E5FF),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            audioStudioLabel,
                            color = if (isAudioFocused) Color.Black else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            var isReorderFocused by remember { mutableStateOf(false) }
            TvSurfaceCard(
                onClick = onManageCategories,
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .focusRequester(reorderFocusRequester)
                    .onFocusChanged { isReorderFocused = it.isFocused }
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val towardsChannels = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                        val towardsOuterEdge = if (isRtl) Key.DirectionLeft else Key.DirectionRight
                        when (event.key) {
                            towardsChannels -> {
                                if (showAudioStudio) {
                                    runCatching { audioFocusRequester.requestFocus() }
                                } else {
                                    onNavigateBackToChannels()
                                }
                                true
                            }
                            towardsOuterEdge -> true
                            Key.DirectionUp -> {
                                runCatching {
                                    if (showAudioStudio) favFocusRequester.requestFocus()
                                    else fsFocusRequester.requestFocus()
                                }
                                true
                            }
                            else -> false
                        }
                    },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color(0xFF141C29),
                    focusedContainerColor = Color.White
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                    border = Border(BorderStroke(1.dp, Color(0x3300E5FF)))
                )
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Default.SwapVert,
                        null,
                        tint = if (isReorderFocused) Color.Black else Color(0xFF00E5FF),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        stringResource(R.string.cat_mgmt_title),
                        color = if (isReorderFocused) Color.Black else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TechnicalTag(label: String, value: String, icon: ImageVector) {
    Column(
        modifier = Modifier
            .widthIn(min = 85.dp)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(TvColors.Primary.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TvColors.Primary,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black
        )
    }
}
