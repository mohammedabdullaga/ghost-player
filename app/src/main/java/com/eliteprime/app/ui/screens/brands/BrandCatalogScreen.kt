package com.eliteprime.app.ui.screens.brands

import android.app.Activity
import android.content.res.Configuration
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eliteprime.app.ui.components.MeemFastImage
import com.eliteprime.app.R
import com.eliteprime.app.data.model.BeinShelfTab
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.data.model.BrandChannelGroupingEngine
import com.eliteprime.app.data.model.BrandChannelListEntry
import com.eliteprime.app.data.model.BrandQualityFilter
import com.eliteprime.app.data.model.BrandQualityPriority
import com.eliteprime.app.data.model.BrandResolvedChannel
import com.eliteprime.app.data.model.StreamQuality
import com.eliteprime.app.player.PlaybackState
import com.eliteprime.app.player.PlayerRenderSurfaceType
import com.eliteprime.app.player.PlayerSurfaceResizeMode
import com.eliteprime.app.player.PlayerTrack
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.BrandArtworkCard
import com.eliteprime.app.ui.components.LiveChannelZapBanner
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.screens.player.AspectRatio
import com.eliteprime.app.ui.screens.player.DiagnosticsOverlay
import com.eliteprime.app.ui.screens.player.MobilePlayerControls
import com.eliteprime.app.ui.screens.player.PlayerContentType
import com.eliteprime.app.ui.screens.player.PlayerTrackSelectionDialog
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.MeemTvPillChip
import com.eliteprime.app.ui.tv.core.LocalTvFocusManager
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Unified Brand Directory (`explore_all`) and Brand Channel Browser screen for Android TV & Mobile.
 * - Single expandable vertical channel list (multi-feed channels grouped as click-to-dropdown shortcuts
 *   like `beIN Sports 1`, `beIN Sports 2`, `MBC 1`, `DAZN 1`, etc.; single-feed channels kept flat).
 * - Live Channel Preview pane on the right (TV & Landscape) or top 16:9 player (Mobile Portrait),
 *   using existing Xtream playback URL resolution & shared PlayerEngine untouched.
 * - TV D-pad focus lands directly on the first channel row (or first/last-selected brand card in
 *   directory mode) instead of the top-left Back button, and restores cleanly when returning from fullscreen.
 */
@Composable
fun BrandCatalogScreen(
    isTv: Boolean,
    onBack: () -> Unit,
    onPlayChannel: (streamId: Long, title: String, fromPortrait: Boolean) -> Unit,
    viewModel: BrandCatalogViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val globalMode by viewModel.globalPlayerState.mode.collectAsState()
    val resizeMode by viewModel.globalPlayerState.resizeMode.collectAsState()
    val playbackState by viewModel.playerEngine.playbackState.collectAsStateWithLifecycle()
    val isPlayerPlaying by viewModel.playerEngine.isPlaying.collectAsStateWithLifecycle()
    val isMuted by viewModel.playerEngine.isMuted.collectAsStateWithLifecycle()
    val currentPosition by viewModel.playerEngine.currentPosition.collectAsStateWithLifecycle()
    val duration by viewModel.playerEngine.duration.collectAsStateWithLifecycle()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsStateWithLifecycle()
    val playerStats by viewModel.playerEngine.playerStats.collectAsStateWithLifecycle()
    val retryStatus by viewModel.playerEngine.retryStatus.collectAsStateWithLifecycle()
    val audioTracks by viewModel.playerEngine.availableAudioTracks.collectAsStateWithLifecycle()
    val subtitleTracks by viewModel.playerEngine.availableSubtitleTracks.collectAsStateWithLifecycle()

    val activity = LocalContext.current as? Activity
    val configuration = LocalConfiguration.current
    val isPortraitMobile = !isTv && configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // TV Focus management state
    val channelListState = rememberLazyListState()
    val directoryGridState = rememberLazyGridState()
    val channelFocusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val directoryFocusRequesters = remember { mutableStateMapOf<String, FocusRequester>() }
    val previewFullscreenFocusRequester = remember { FocusRequester() }
    val fullscreenTrapFocusRequester = remember { FocusRequester() }

    // Proven Live TV inline Fullscreen state (TV & Mobile Landscape):
    // Resizes the single persistent SurfaceView in-place (YouTube / TvLiveTvScreen style)
    // so the hardware decoder never detaches surfaces, BrandCatalogScreen never unmounts,
    // and entering/exiting fullscreen is 0ms with zero stream reconnect.
    var isFullScreen by remember { mutableStateOf(false) }
    var showFullscreenControls by remember { mutableStateOf(false) }
    var showFullscreenDiagnostics by remember { mutableStateOf(false) }
    var showFullscreenAudioDialog by remember { mutableStateOf(false) }
    var showFullscreenSubtitleDialog by remember { mutableStateOf(false) }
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

    val isAnyFullscreenDialogOpen = showFullscreenAudioDialog || showFullscreenSubtitleDialog
    val tvFocusManager = LocalTvFocusManager.current
    LaunchedEffect(isTv, isFullScreen, isAnyFullscreenDialogOpen) {
        if (isTv) {
            tvFocusManager.value = isFullScreen || isAnyFullscreenDialogOpen
        }
    }

    val focusActiveChannelRow: () -> Boolean = {
        val targetKey = viewModel.lastFocusedListKey
            ?.takeIf { channelFocusRequesters.containsKey(it) }
            ?: uiState.groupedEntries.firstOrNull()?.stableKey
        val req = targetKey?.let { channelFocusRequesters[it] }
        if (req != null) {
            try {
                req.requestFocus()
                true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    val focusPreviewControls: () -> Boolean = {
        if (uiState.previewChannel != null) {
            try {
                previewFullscreenFocusRequester.requestFocus()
                true
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }
    }

    // Track fullscreen handoff (used on Mobile when opening dedicated PlayerScreen)
    val openingFullscreen = remember { mutableStateOf(false) }
    fun isHandingOffToFullscreen(): Boolean =
        openingFullscreen.value || viewModel.globalPlayerState.mode.value == PlayerViewMode.FULLSCREEN

    val launchFullscreen: (BrandResolvedChannel) -> Unit = { channel ->
        if (!isTv) {
            if (uiState.previewChannel?.streamId != channel.streamId) {
                viewModel.previewChannel(channel)
            }
            openingFullscreen.value = true
            // Claim FULLSCREEN immediately before navigating so both Portrait and Landscape
            // inline preview surfaces unbind before PlayerScreen mounts and rotates to landscape.
            viewModel.globalPlayerState.enterFullScreen(viewModel.playerEngine)
            onPlayChannel(channel.streamId, channel.displayName, isPortraitMobile)
        } else {
            if (uiState.previewChannel?.streamId != channel.streamId) {
                viewModel.previewChannel(channel)
            }
            showFullscreenControls = false
            isFullScreen = true
            viewModel.globalPlayerState.enterFullScreen(viewModel.playerEngine)
        }
    }

    val exitInlineFullscreen: () -> Unit = {
        showFullscreenControls = false
        showFullscreenDiagnostics = false
        showFullscreenAudioDialog = false
        showFullscreenSubtitleDialog = false
        isFullScreen = false
        viewModel.globalPlayerState.enterPreview(viewModel.playerEngine)
        viewModel.playerEngine.play()
    }

    val onChannelSelected: (BrandResolvedChannel) -> Unit = { channel ->
        if (!isFullScreen && !isAnyFullscreenDialogOpen) {
            val isAlreadyPreviewing = uiState.previewChannel?.streamId == channel.streamId
            if (isAlreadyPreviewing) {
                launchFullscreen(channel)
            } else {
                viewModel.previewChannel(channel)
            }
        }
    }

    // Close inline fullscreen if we switch back to directory mode
    LaunchedEffect(uiState.isDirectoryMode) {
        if (uiState.isDirectoryMode && isFullScreen) {
            isFullScreen = false
            showFullscreenControls = false
            showFullscreenDiagnostics = false
            showFullscreenAudioDialog = false
            showFullscreenSubtitleDialog = false
        }
    }

    // TV Initial / Restored focus for Brand Channel List -> land on first channel (never Back button)
    LaunchedEffect(
        isTv,
        uiState.isDirectoryMode,
        uiState.activeBrand?.key,
        uiState.isLoading,
        uiState.groupedEntries.isNotEmpty()
    ) {
        if (isTv && !isFullScreen && !uiState.isDirectoryMode && !uiState.isLoading && uiState.groupedEntries.isNotEmpty()) {
            val savedKey = viewModel.lastFocusedListKey
            val targetKey = savedKey ?: uiState.groupedEntries.first().stableKey
            val targetIdx = uiState.groupedEntries.indexOfFirst { it.stableKey == targetKey }
            if (targetIdx > 0) {
                val alreadyVisible = channelListState.layoutInfo.visibleItemsInfo.any { it.index == targetIdx }
                if (!alreadyVisible) {
                    channelListState.scrollToItem(targetIdx)
                }
            }
            repeat(12) { attempt ->
                delay(35)
                val req = channelFocusRequesters[targetKey]
                    ?: if (targetIdx < 0 || attempt >= 8) {
                        channelFocusRequesters[uiState.groupedEntries.first().stableKey]
                    } else {
                        null
                    }
                if (req != null) {
                    val focused = try {
                        req.requestFocus()
                        true
                    } catch (_: Exception) {
                        false
                    }
                    if (focused) return@LaunchedEffect
                }
            }
        }
    }

    // TV Initial / Restored focus for All Brands Directory -> land on last-opened or first brand card
    LaunchedEffect(isTv, uiState.isDirectoryMode) {
        if (isTv && uiState.isDirectoryMode) {
            val targetKey = viewModel.lastDirectoryBrandKey
                ?: BrandCatalogRegistry.SHOWCASE_BRANDS.first().key
            val targetIdx = BrandCatalogRegistry.ALL_DIRECTORY_BRANDS
                .indexOfFirst { it.key == targetKey }
                .coerceAtLeast(0)
            directoryGridState.scrollToItem(targetIdx)
            repeat(12) {
                delay(35)
                val req = directoryFocusRequesters[targetKey]
                    ?: directoryFocusRequesters[BrandCatalogRegistry.SHOWCASE_BRANDS.first().key]
                if (req != null) {
                    val focused = try {
                        req.requestFocus()
                        true
                    } catch (_: Exception) {
                        false
                    }
                    if (focused) return@LaunchedEffect
                }
            }
        }
    }

    // Focus handling when transitioning into or out of inline Fullscreen (matches TvLiveTvScreen)
    var wasInlineFullScreen by remember { mutableStateOf(false) }
    LaunchedEffect(isFullScreen) {
        if (isFullScreen) {
            wasInlineFullScreen = true
            delay(80)
            if (!showFullscreenControls && !isAnyFullscreenDialogOpen) {
                try { fullscreenTrapFocusRequester.requestFocus() } catch (_: Exception) {}
            }
        } else if (wasInlineFullScreen) {
            wasInlineFullScreen = false
            if (isTv && !uiState.isDirectoryMode) {
                repeat(10) {
                    delay(40)
                    if (focusActiveChannelRow()) return@LaunchedEffect
                }
            }
        }
    }

    // Auto-hide fullscreen OSD after 5s of inactivity
    LaunchedEffect(isFullScreen, showFullscreenControls, fullscreenInteractionTick, isAnyFullscreenDialogOpen) {
        if (isFullScreen && showFullscreenControls && !isAnyFullscreenDialogOpen) {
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

    // Mobile: Resume preview cleanly when returning from dedicated PlayerScreen (no reconnect)
    LaunchedEffect(globalMode, isTv) {
        if (!isTv && (globalMode == PlayerViewMode.PREVIEW || globalMode == PlayerViewMode.HIDDEN)) {
            openingFullscreen.value = false
            viewModel.resumePreviewIfNeeded()
        }
    }

    // Lifecycle handling matching TvLiveTvScreen (pause on app background, resume smoothly on foreground)
    val lifecycleOwner = (activity as? LifecycleOwner) ?: LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isTv) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!isTv) {
                        if (!isHandingOffToFullscreen()) {
                            viewModel.stopPreviewForLifecycle()
                        }
                    } else if (activity?.isInPictureInPictureMode != true) {
                        viewModel.playerEngine.pause()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (!isTv) {
                        if (!isHandingOffToFullscreen()) {
                            viewModel.resumePreviewIfNeeded()
                        }
                    } else if (uiState.previewChannel != null && !viewModel.playerEngine.isPlaying.value) {
                        viewModel.playerEngine.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (isTv) tvFocusManager.value = false
            if (!isHandingOffToFullscreen()) {
                viewModel.globalPlayerState.hide()
                viewModel.stopPreviewForLifecycle()
            }
        }
    }

    val handleNavigateBack: () -> Unit = {
        when {
            showFullscreenAudioDialog -> showFullscreenAudioDialog = false
            showFullscreenSubtitleDialog -> showFullscreenSubtitleDialog = false
            isFullScreen -> {
                if (showFullscreenControls) {
                    showFullscreenControls = false
                } else {
                    exitInlineFullscreen()
                }
            }
            viewModel.handleBack() -> Unit
            else -> {
                viewModel.clearPreview()
                onBack()
            }
        }
    }

    BackHandler(onBack = handleNavigateBack)

    val horizontalPadding = if (isTv) 28.dp else 14.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(AppColors.Canvas, AppColors.CanvasElevated, AppColors.Canvas)
                )
            )
            .onPreviewKeyEvent { event ->
                if (!isPortraitMobile && isFullScreen && !isAnyFullscreenDialogOpen && event.type == KeyEventType.KeyDown) {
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
        // --- LAYER 1: BRAND BROWSER UI (Kept mounted at fixed size when inline fullscreen for 0ms return & 0 reconnect) ---
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isTv) Modifier.statusBarsPadding() else Modifier)
        ) {
            BrandCatalogTopBar(
                uiState = uiState,
                isTv = isTv,
                horizontalPadding = horizontalPadding,
                onBack = handleNavigateBack,
                onOpenAllBrands = { viewModel.openAllBrandsDirectory() }
            )

            if (uiState.isDirectoryMode) {
                BrandDirectoryGrid(
                    brandCounts = uiState.brandCounts,
                    isTv = isTv,
                    horizontalPadding = horizontalPadding,
                    gridState = directoryGridState,
                    itemFocusRequesters = directoryFocusRequesters,
                    onBrandClick = { key -> viewModel.openBrand(key) }
                )
            } else if (isPortraitMobile) {
                // MOBILE PORTRAIT: Top 16:9 Live Preview -> Quality Chips & Search -> Single Expandable List
                PortraitChannelPreviewPlayer(
                    previewChannel = uiState.previewChannel,
                    viewModel = viewModel,
                    globalMode = globalMode,
                    isHandingOffToFullscreen = openingFullscreen.value,
                    isPlayerPlaying = isPlayerPlaying,
                    isMuted = isMuted,
                    onOpenFullscreen = { ch -> launchFullscreen(ch) },
                    onToggleMute = { viewModel.toggleMute() }
                )

                Spacer(modifier = Modifier.height(8.dp))

                BrandQualityFilterBar(
                    brandKey = uiState.activeBrand?.key.orEmpty(),
                    selectedBeinTab = uiState.selectedBeinTab,
                    beinTabCounts = uiState.beinTabCounts,
                    selectedQuality = uiState.selectedQuality,
                    qualityCounts = uiState.qualityCounts,
                    qualityPriority = uiState.qualityPriority,
                    showSecondaryQualityFilters = uiState.showSecondaryQualityFilters,
                    searchQuery = uiState.searchQuery,
                    brandTitle = uiState.activeBrand?.displayName.orEmpty(),
                    isTv = false,
                    horizontalPadding = horizontalPadding,
                    onSelectBeinTab = { viewModel.selectBeinTab(it) },
                    onSelectQuality = { viewModel.selectQualityFilter(it) },
                    onToggleQualityPriority = { viewModel.toggleQualityPriority() },
                    onToggleSecondaryQualityFilters = { viewModel.toggleSecondaryQualityFilters() },
                    onSearchQueryChange = { viewModel.updateSearchQuery(it) }
                )

                BrandSingleChannelListPane(
                    uiState = uiState,
                    isTv = false,
                    isRtl = isRtl,
                    horizontalPadding = horizontalPadding,
                    bottomPadding = 24.dp,
                    listState = channelListState,
                    rowFocusRequesters = channelFocusRequesters,
                    onRowFocused = { key -> viewModel.lastFocusedListKey = key },
                    onMoveToPreview = { false },
                    onToggleGroup = { viewModel.toggleGroupExpanded(it) },
                    onChannelClick = onChannelSelected,
                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            } else {
                // TV & MOBILE LANDSCAPE: Filter Bar + 2-Pane Split (Left Single Channel List | Right Live Preview)
                BrandQualityFilterBar(
                    brandKey = uiState.activeBrand?.key.orEmpty(),
                    selectedBeinTab = uiState.selectedBeinTab,
                    beinTabCounts = uiState.beinTabCounts,
                    selectedQuality = uiState.selectedQuality,
                    qualityCounts = uiState.qualityCounts,
                    qualityPriority = uiState.qualityPriority,
                    showSecondaryQualityFilters = uiState.showSecondaryQualityFilters,
                    searchQuery = uiState.searchQuery,
                    brandTitle = uiState.activeBrand?.displayName.orEmpty(),
                    isTv = isTv,
                    horizontalPadding = horizontalPadding,
                    onSelectBeinTab = { viewModel.selectBeinTab(it) },
                    onSelectQuality = { viewModel.selectQualityFilter(it) },
                    onToggleQualityPriority = { viewModel.toggleQualityPriority() },
                    onToggleSecondaryQualityFilters = { viewModel.toggleSecondaryQualityFilters() },
                    onSearchQueryChange = { viewModel.updateSearchQuery(it) }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = horizontalPadding),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 18.dp else 12.dp)
                ) {
                    // LEFT PANE: Single vertical expandable channel list
                    BrandSingleChannelListPane(
                        uiState = uiState,
                        isTv = isTv,
                        isRtl = isRtl,
                        horizontalPadding = 0.dp,
                        bottomPadding = if (isTv) 32.dp else 72.dp,
                        listState = channelListState,
                        rowFocusRequesters = channelFocusRequesters,
                        onRowFocused = { key -> viewModel.lastFocusedListKey = key },
                        onMoveToPreview = focusPreviewControls,
                        onToggleGroup = { viewModel.toggleGroupExpanded(it) },
                        onChannelClick = onChannelSelected,
                        onToggleFavorite = { viewModel.toggleFavorite(it) },
                        modifier = Modifier
                            .weight(0.49f)
                            .fillMaxHeight()
                    )

                    // RIGHT PANE: Preview slot (measures window coords for Layer 2 persistent surface) + Info/Controls
                    SideChannelPreviewPane(
                        previewChannel = uiState.previewChannel,
                        isMuted = isMuted,
                        videoWidth = if (videoFormat.width > 0) videoFormat.width else playerStats.width,
                        videoHeight = if (videoFormat.height > 0) videoFormat.height else playerStats.height,
                        frameRate = videoFormat.frameRate,
                        bitrate = if (playerStats.videoBitrate > 10_000) playerStats.videoBitrate else videoFormat.bitrate,
                        isTv = isTv,
                        isRtl = isRtl,
                        rootOffsetInWindow = rootOffsetInWindow,
                        onPreviewBoundsChanged = { left, top, width, height ->
                            previewLeftPx = left
                            previewTopPx = top
                            previewWidthPx = width
                            previewHeightPx = height
                        },
                        fullscreenFocusRequester = previewFullscreenFocusRequester,
                        onMoveBackToList = focusActiveChannelRow,
                        onOpenFullscreen = { ch -> launchFullscreen(ch) },
                        onToggleMute = { viewModel.toggleMute() },
                        onToggleFavorite = { ch -> viewModel.toggleFavorite(ch.streamId) },
                        modifier = Modifier
                            .weight(0.51f)
                            .fillMaxHeight()
                            .padding(bottom = if (isTv) 18.dp else 70.dp)
                    )
                }
            }
        }

        // --- LAYER 2: SINGLE PERSISTENT HARDWARE VIDEO SURFACE (TV & Landscape, exact TvLiveTvScreen pattern) ---
        // Resizes between 16:9 Preview and Fullscreen on TV without detaching SurfaceView.
        // On Mobile, never mount Layer 2 while handing off to PlayerScreen (especially during
        // Portrait -> Landscape rotation when isPortraitMobile flips to false while still on backstack),
        // otherwise this PlayerRenderView steals the ExoPlayer surface from PlayerScreen (frozen video, audio only).
        val activePreviewChannel = uiState.previewChannel
        val canMountLayer2Preview = isTv || (!openingFullscreen.value && globalMode != PlayerViewMode.FULLSCREEN)
        if (!isPortraitMobile && !uiState.isDirectoryMode && activePreviewChannel != null && canMountLayer2Preview) {
            LaunchedEffect(activePreviewChannel.streamId, isFullScreen, isTv) {
                if (isTv) {
                    if (isFullScreen) {
                        viewModel.globalPlayerState.enterFullScreen(viewModel.playerEngine)
                    } else {
                        viewModel.globalPlayerState.enterPreview(viewModel.playerEngine)
                    }
                } else if (!openingFullscreen.value && viewModel.globalPlayerState.mode.value != PlayerViewMode.FULLSCREEN) {
                    viewModel.globalPlayerState.enterPreview(viewModel.playerEngine)
                }
            }

            val density = LocalDensity.current
            val showInlinePreview = !isFullScreen && previewWidthPx > 0 && previewHeightPx > 0

            // Force LTR so physical window-relative previewLeftPx/previewTopPx are never mirrored in Arabic RTL.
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
                                .clip(RoundedCornerShape(15.dp))
                        }
                        else -> Modifier.size(0.dp)
                    }

                    val previewTapInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = videoContainerModifier.then(
                            if (!isTv && showInlinePreview) {
                                Modifier.clickable(
                                    interactionSource = previewTapInteraction,
                                    indication = null
                                ) { launchFullscreen(activePreviewChannel) }
                            } else {
                                Modifier
                            }
                        )
                    ) {
                        PlayerRenderView(
                            playerEngine = viewModel.playerEngine,
                            globalPlayerState = null,
                            resizeMode = if (isFullScreen) resizeMode else PlayerSurfaceResizeMode.FIT,
                            surfaceType = PlayerRenderSurfaceType.SURFACE_VIEW,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Inline preview overlays drawn cleanly above the persistent SurfaceView
                        if (showInlinePreview) {
                            if (playbackState == PlaybackState.BUFFERING || !isPlayerPlaying) {
                                CircularProgressIndicator(
                                    color = AppColors.Brand,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .align(Alignment.Center)
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(AppColors.Live)
                                )
                                Text(
                                    text = stringResource(R.string.radar_channel_quality_live),
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (!isTv) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(10.dp)
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.68f))
                                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                        .clickable { launchFullscreen(activePreviewChannel) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Fullscreen,
                                        contentDescription = stringResource(R.string.brand_watch_fullscreen),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- LAYER 3: FULLSCREEN OSD & CONTROLS OVERLAY (exact TvLiveTvScreen pattern) ---
        if (!isPortraitMobile && isFullScreen && activePreviewChannel != null) {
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
                    title = activePreviewChannel.displayName,
                    isPlaying = isPlayerPlaying,
                    isMuted = isMuted,
                    aspectRatioLabel = aspectRatioLabel,
                    currentPosition = currentPosition,
                    duration = duration,
                    subtitleTrackCount = subtitleTracks.size,
                    audioTrackCount = audioTracks.size,
                    onClose = exitInlineFullscreen,
                    onTogglePlayPause = {
                        if (isPlayerPlaying) viewModel.playerEngine.pause() else viewModel.playerEngine.play()
                    },
                    onToggleMute = { viewModel.toggleMute() },
                    onSeekBackward = {},
                    onSeekForward = {},
                    onSeekToPosition = {},
                    onOpenSubtitleTracks = { showFullscreenSubtitleDialog = true },
                    onOpenAudioTracks = { showFullscreenAudioDialog = true },
                    onOpenAudioSync = {},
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
                    channelLogoUrl = activePreviewChannel.streamIcon,
                    videoFormat = videoFormat,
                    modifier = Modifier.fillMaxSize()
                )

                val currentZapIndex = remember(activePreviewChannel.streamId, uiState.filteredChannels) {
                    val idx = uiState.filteredChannels.indexOfFirst { it.streamId == activePreviewChannel.streamId }
                    if (idx >= 0) idx + 1 else 0
                }
                LiveChannelZapBanner(
                    visible = showZapBanner && !showFullscreenControls && !isAnyFullscreenDialogOpen,
                    channelName = activePreviewChannel.displayName,
                    channelLogoUrl = activePreviewChannel.streamIcon,
                    channelNumber = currentZapIndex,
                    totalChannels = uiState.filteredChannels.size,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 30.dp)
                )

                if (showFullscreenDiagnostics) {
                    DiagnosticsOverlay(
                        stats = playerStats,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 80.dp, end = 20.dp)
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
                                color = AppColors.Brand,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (playbackState == PlaybackState.ERROR) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color(0xCC000000), shape = RoundedCornerShape(12.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Error",
                            tint = Color(0xFFFF5252),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_error_title),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Button(
                            onClick = { viewModel.retryPlayback() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Brand,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(text = stringResource(R.string.player_retry), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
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
}

@Composable
private fun BrandSingleChannelListPane(
    uiState: BrandCatalogUiState,
    isTv: Boolean,
    isRtl: Boolean,
    horizontalPadding: Dp,
    bottomPadding: Dp,
    listState: LazyListState,
    rowFocusRequesters: MutableMap<String, FocusRequester>,
    onRowFocused: (String) -> Unit,
    onMoveToPreview: () -> Boolean,
    onToggleGroup: (String) -> Unit,
    onChannelClick: (BrandResolvedChannel) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        when {
            uiState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = AppColors.Brand,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            uiState.groupedEntries.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = horizontalPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LiveTv,
                            contentDescription = null,
                            tint = AppColors.TextTertiary,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = stringResource(R.string.brand_no_channels),
                            color = AppColors.TextSecondary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            else -> {
                val previewId = uiState.previewChannel?.streamId
                val towardsPreviewKey = if (isRtl) Key.DirectionLeft else Key.DirectionRight

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = 4.dp,
                        bottom = bottomPadding
                    ),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    uiState.groupedEntries.forEach { entry ->
                        when (entry) {
                            is BrandChannelListEntry.Group -> {
                                val isExpanded = entry.stableKey in uiState.expandedGroupKeys
                                val hasActiveFeed = previewId != null &&
                                    entry.channels.any { it.streamId == previewId }

                                item(key = entry.stableKey) {
                                    val requester = remember(entry.stableKey) { FocusRequester() }
                                    DisposableEffect(entry.stableKey) {
                                        rowFocusRequesters[entry.stableKey] = requester
                                        onDispose { rowFocusRequesters.remove(entry.stableKey) }
                                    }

                                    BrandGroupHeaderRow(
                                        group = entry,
                                        isExpanded = isExpanded,
                                        hasActiveFeed = hasActiveFeed,
                                        isTv = isTv,
                                        focusRequester = requester,
                                        onFocused = { onRowFocused(entry.stableKey) },
                                        towardsPreviewKey = towardsPreviewKey,
                                        onMoveToPreview = onMoveToPreview,
                                        onToggle = { onToggleGroup(entry.stableKey) }
                                    )
                                }

                                if (isExpanded) {
                                    items(
                                        items = entry.channels,
                                        key = { "${entry.stableKey}_ch_${it.streamId}_${it.categoryId}" }
                                    ) { feed ->
                                        val childKey = "${entry.stableKey}_ch_${feed.streamId}_${feed.categoryId}"
                                        val requester = remember(childKey) { FocusRequester() }
                                        DisposableEffect(childKey) {
                                            rowFocusRequesters[childKey] = requester
                                            onDispose { rowFocusRequesters.remove(childKey) }
                                        }

                                        val isPlayingThis = previewId == feed.streamId
                                        BrandGroupChildRow(
                                            channel = feed,
                                            groupTitle = entry.title,
                                            isPlaying = isPlayingThis,
                                            isTv = isTv,
                                            focusRequester = requester,
                                            onFocused = { onRowFocused(childKey) },
                                            towardsPreviewKey = towardsPreviewKey,
                                            onMoveToPreview = onMoveToPreview,
                                            onClick = { onChannelClick(feed) },
                                            onToggleFavorite = { onToggleFavorite(feed.streamId) }
                                        )
                                    }
                                }
                            }

                            is BrandChannelListEntry.Single -> {
                                item(key = entry.stableKey) {
                                    val requester = remember(entry.stableKey) { FocusRequester() }
                                    DisposableEffect(entry.stableKey) {
                                        rowFocusRequesters[entry.stableKey] = requester
                                        onDispose { rowFocusRequesters.remove(entry.stableKey) }
                                    }

                                    val isPlayingThis = previewId == entry.channel.streamId
                                    BrandSingleChannelRow(
                                        title = entry.title,
                                        channel = entry.channel,
                                        isPlaying = isPlayingThis,
                                        isTv = isTv,
                                        focusRequester = requester,
                                        onFocused = { onRowFocused(entry.stableKey) },
                                        towardsPreviewKey = towardsPreviewKey,
                                        onMoveToPreview = onMoveToPreview,
                                        onClick = { onChannelClick(entry.channel) },
                                        onToggleFavorite = { onToggleFavorite(entry.channel.streamId) }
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

/**
 * Compact click-to-dropdown shortcut row (e.g., `beIN Sports 1`, `beIN Sports 2`, `MBC 1`, `DAZN 1`)
 * matching the Mobile Portrait Live TV accordion interaction with bigger logo & bigger title in a slim row.
 */
@Composable
private fun BrandGroupHeaderRow(
    group: BrandChannelListEntry.Group,
    isExpanded: Boolean,
    hasActiveFeed: Boolean,
    isTv: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    towardsPreviewKey: Key,
    onMoveToPreview: () -> Boolean,
    onToggle: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.985f
            isFocused -> if (isTv) 1.02f else 1.01f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "brandGroupScale"
    )

    val shape = RoundedCornerShape(12.dp)
    val bgColor = when {
        isFocused -> AppColors.SurfaceElevated
        isExpanded -> Color(0xFF152230)
        hasActiveFeed -> AppColors.BrandMuted
        else -> AppColors.Surface.copy(alpha = 0.94f)
    }
    val borderColor = when {
        isFocused -> AppColors.Brand
        isExpanded || hasActiveFeed -> AppColors.Brand.copy(alpha = 0.65f)
        else -> AppColors.Outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused || isExpanded || hasActiveFeed) 1.6.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onPreviewKeyEvent { event ->
                if (isTv && event.type == KeyEventType.KeyDown && event.key == towardsPreviewKey) {
                    onMoveToPreview()
                } else {
                    false
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onToggle
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BrandChannelLogoThumb(
            logoUrl = group.logoUrl,
            contentDescription = group.title,
            size = if (isTv) 52.dp else 46.dp,
            isActive = isFocused || hasActiveFeed || isExpanded
        )

        Text(
            text = group.title,
            color = if (hasActiveFeed || isExpanded) AppColors.BrandStrong else AppColors.TextPrimary,
            fontSize = if (isTv) 16.5.sp else 15.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChannelQualityBadges(
                feedTags = group.bestFeedTags,
                isUnverifiedEightK = group.hasUnverifiedEightK,
                conflict = group.hasConflict
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isExpanded || hasActiveFeed) AppColors.BrandMuted else AppColors.CanvasElevated)
                    .border(
                        width = 0.8.dp,
                        color = if (isExpanded || hasActiveFeed) AppColors.Brand.copy(alpha = 0.45f) else AppColors.Outline,
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${group.channels.size}",
                    color = if (isExpanded || hasActiveFeed) AppColors.Brand else AppColors.TextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = if (isFocused || isExpanded || hasActiveFeed) AppColors.Brand else AppColors.TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Indented dropdown feed row inside an expanded brand channel group.
 */
@Composable
private fun BrandGroupChildRow(
    channel: BrandResolvedChannel,
    groupTitle: String,
    isPlaying: Boolean,
    isTv: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    towardsPreviewKey: Key,
    onMoveToPreview: () -> Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val feedLabel = remember(channel.streamId, channel.rawName, groupTitle) {
        BrandChannelGroupingEngine.formatVariantFeedLabel(channel, groupTitle)
    }

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.985f
            isFocused -> if (isTv) 1.02f else 1.01f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "brandChildScale"
    )

    val shape = RoundedCornerShape(10.dp)
    val bgColor = when {
        isFocused -> AppColors.SurfaceElevated
        isPlaying -> AppColors.BrandMuted
        else -> Color(0xFF0F141E)
    }
    val borderColor = when {
        isFocused -> AppColors.Brand
        isPlaying -> AppColors.Brand.copy(alpha = 0.75f)
        else -> AppColors.Outline.copy(alpha = 0.7f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused || isPlaying) 1.5.dp else 0.9.dp,
                color = borderColor,
                shape = shape
            )
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onPreviewKeyEvent { event ->
                if (isTv && event.type == KeyEventType.KeyDown && event.key == towardsPreviewKey) {
                    onMoveToPreview()
                } else {
                    false
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isPlaying) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = AppColors.Brand,
                modifier = Modifier.size(18.dp)
            )
        }

        BrandChannelLogoThumb(
            logoUrl = channel.streamIcon,
            contentDescription = channel.displayName,
            size = if (isTv) 44.dp else 40.dp,
            isActive = isPlaying || isFocused
        )

        Text(
            text = feedLabel,
            color = if (isPlaying) AppColors.BrandStrong else AppColors.TextPrimary,
            fontSize = if (isTv) 14.5.sp else 14.sp,
            fontWeight = if (isPlaying || isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ChannelQualityBadges(
                feedTags = channel.feedTags,
                isUnverifiedEightK = channel.isUnverifiedEightKTag,
                conflict = channel.conflict
            )
            if (!isTv) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (channel.isFavorite) AppColors.Live else AppColors.TextTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact flat row for standalone (non-grouped) channels with larger logo and larger title.
 */
@Composable
private fun BrandSingleChannelRow(
    title: String,
    channel: BrandResolvedChannel,
    isPlaying: Boolean,
    isTv: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    towardsPreviewKey: Key,
    onMoveToPreview: () -> Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.985f
            isFocused -> if (isTv) 1.02f else 1.01f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "brandSingleScale"
    )

    val shape = RoundedCornerShape(12.dp)
    val bgColor = when {
        isFocused -> AppColors.SurfaceElevated
        isPlaying -> AppColors.BrandMuted
        else -> AppColors.Surface.copy(alpha = 0.92f)
    }
    val borderColor = when {
        isFocused -> AppColors.Brand
        isPlaying -> AppColors.Brand.copy(alpha = 0.72f)
        else -> AppColors.Outline
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused || isPlaying) 1.6.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .focusRequester(focusRequester)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .onPreviewKeyEvent { event ->
                if (isTv && event.type == KeyEventType.KeyDown && event.key == towardsPreviewKey) {
                    onMoveToPreview()
                } else {
                    false
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BrandChannelLogoThumb(
            logoUrl = channel.streamIcon,
            contentDescription = title,
            size = if (isTv) 52.dp else 46.dp,
            isActive = isFocused || isPlaying
        )

        Text(
            text = title,
            color = if (isPlaying) AppColors.BrandStrong else AppColors.TextPrimary,
            fontSize = if (isTv) 16.sp else 15.sp,
            fontWeight = if (isFocused || isPlaying) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ChannelQualityBadges(
                feedTags = channel.feedTags,
                isUnverifiedEightK = channel.isUnverifiedEightKTag,
                conflict = channel.conflict
            )
            if (isPlaying) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(20.dp)
                )
            } else if (!isTv) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (channel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (channel.isFavorite) AppColors.Live else AppColors.TextTertiary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandChannelLogoThumb(
    logoUrl: String?,
    contentDescription: String,
    size: Dp,
    isActive: Boolean
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(AppColors.CanvasElevated)
            .border(
                width = if (isActive) 1.2.dp else 0.8.dp,
                color = if (isActive) AppColors.Brand.copy(alpha = 0.65f) else AppColors.Outline,
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        MeemFastImage(
            url = logoUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
            targetWidthPx = 160,
            targetHeightPx = 160,
            logoScale = 0.70f
        )
    }
}

/**
 * Right-side live channel preview pane for TV & Mobile Landscape (replaces the old 2nd list column).
 */
@Composable
private fun SideChannelPreviewPane(
    previewChannel: BrandResolvedChannel?,
    isMuted: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    frameRate: Float,
    bitrate: Int,
    isTv: Boolean,
    isRtl: Boolean,
    rootOffsetInWindow: Offset,
    onPreviewBoundsChanged: (left: Int, top: Int, width: Int, height: Int) -> Unit,
    fullscreenFocusRequester: FocusRequester,
    onMoveBackToList: () -> Boolean,
    onOpenFullscreen: (BrandResolvedChannel) -> Unit,
    onToggleMute: () -> Unit,
    onToggleFavorite: (BrandResolvedChannel) -> Unit,
    modifier: Modifier = Modifier
) {
    val towardsListKey = if (isRtl) Key.DirectionRight else Key.DirectionLeft

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 16:9 Live Preview Slot (exact TvLiveTvScreen pattern: reports window coords to Layer 2 persistent surface)
        val previewInteraction = remember { MutableInteractionSource() }
        val isPreviewFocused by previewInteraction.collectIsFocusedAsState()
        val videoShape = RoundedCornerShape(16.dp)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(videoShape)
                .background(Color.Black)
                .border(
                    width = if (isPreviewFocused) 2.2.dp else 1.2.dp,
                    color = if (isPreviewFocused) AppColors.Brand else AppColors.Outline,
                    shape = videoShape
                )
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInWindow()
                    val size = coords.size
                    if (size.width > 0 && size.height > 0) {
                        onPreviewBoundsChanged(
                            (pos.x - rootOffsetInWindow.x).roundToInt(),
                            (pos.y - rootOffsetInWindow.y).roundToInt(),
                            size.width,
                            size.height
                        )
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (isTv && event.type == KeyEventType.KeyDown && event.key == towardsListKey) {
                        onMoveBackToList()
                    } else {
                        false
                    }
                }
                .clickable(
                    interactionSource = previewInteraction,
                    indication = null,
                    enabled = previewChannel != null
                ) {
                    previewChannel?.let(onOpenFullscreen)
                }
        ) {
            if (previewChannel == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = AppColors.TextTertiary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = stringResource(R.string.brand_select_channel_preview),
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Channel Info + Stream Stats + Action Buttons
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = AppColors.Surface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, AppColors.Outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (previewChannel != null) {
                val cleanTitle = remember(previewChannel.streamId, previewChannel.rawName, previewChannel.displayName) {
                    BrandChannelGroupingEngine
                        .canonicalGroupKeyAndTitle(previewChannel.rawName, previewChannel.brandKey)
                        .second
                        .ifBlank { BrandChannelGroupingEngine.cleanSingleTitle(previewChannel.displayName, previewChannel.brandKey) }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BrandChannelLogoThumb(
                            logoUrl = previewChannel.streamIcon,
                            contentDescription = cleanTitle,
                            size = if (isTv) 52.dp else 44.dp,
                            isActive = true
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = cleanTitle,
                                color = AppColors.TextPrimary,
                                fontSize = if (isTv) 17.sp else 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ChannelQualityBadges(
                                    feedTags = previewChannel.feedTags,
                                    isUnverifiedEightK = previewChannel.isUnverifiedEightKTag,
                                    conflict = previewChannel.conflict
                                )
                                if (videoWidth > 0 && videoHeight > 0) {
                                    Text(
                                        text = "${videoWidth}×${videoHeight}" +
                                            (if (frameRate > 10f) " · ${frameRate.toInt()}fps" else "") +
                                            (if (bitrate > 100_000) String.format(Locale.US, " · %.1f Mbps", bitrate / 1_000_000f) else ""),
                                        color = AppColors.TextTertiary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = stringResource(R.string.brand_tap_again_fullscreen),
                                        color = AppColors.TextTertiary,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    LazyRow(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "preview_action_fs") {
                            MeemTvPillChip(
                                label = stringResource(R.string.brand_watch_fullscreen),
                                selected = true,
                                onClick = { onOpenFullscreen(previewChannel) },
                                icon = Icons.Default.Fullscreen,
                                focusRequester = fullscreenFocusRequester,
                                modifier = Modifier.onPreviewKeyEvent { event ->
                                    if (isTv && event.type == KeyEventType.KeyDown && event.key == towardsListKey) {
                                        onMoveBackToList()
                                    } else {
                                        false
                                    }
                                }
                            )
                        }

                        item(key = "preview_action_mute") {
                            MeemTvPillChip(
                                label = if (isMuted) "Unmute" else "Mute",
                                selected = false,
                                onClick = onToggleMute,
                                icon = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
                            )
                        }

                        item(key = "preview_action_fav") {
                            MeemTvPillChip(
                                label = if (previewChannel.isFavorite) "Saved" else "Favorite",
                                selected = previewChannel.isFavorite,
                                onClick = { onToggleFavorite(previewChannel) },
                                icon = if (previewChannel.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.brand_select_channel_preview),
                        color = AppColors.TextTertiary,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

/**
 * Framed Ghost Editorial 16:9 Live Preview Stage for Mobile Portrait.
 */
@Composable
private fun PortraitChannelPreviewPlayer(
    previewChannel: BrandResolvedChannel?,
    viewModel: BrandCatalogViewModel,
    globalMode: PlayerViewMode,
    isHandingOffToFullscreen: Boolean,
    isPlayerPlaying: Boolean,
    isMuted: Boolean,
    onOpenFullscreen: (BrandResolvedChannel) -> Unit,
    onToggleMute: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
        shape = RoundedCornerShape(18.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Outline),
        shadowElevation = 8.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clickable(enabled = previewChannel != null) {
                    previewChannel?.let(onOpenFullscreen)
                }
        ) {
            if (previewChannel != null && !isHandingOffToFullscreen && globalMode != PlayerViewMode.FULLSCREEN) {
                PlayerRenderView(
                    playerEngine = viewModel.playerEngine,
                    surfaceType = PlayerRenderSurfaceType.SURFACE_VIEW,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (previewChannel == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = AppColors.TextTertiary,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = stringResource(R.string.brand_select_channel_preview),
                        color = AppColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                }
            }

            if (previewChannel != null && !isPlayerPlaying) {
                CircularProgressIndicator(
                    color = AppColors.Brand,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.Center)
                )
            }

            if (previewChannel != null) {
                val cleanTitle = remember(previewChannel.streamId, previewChannel.rawName, previewChannel.displayName) {
                    BrandChannelGroupingEngine
                        .canonicalGroupKeyAndTitle(previewChannel.rawName, previewChannel.brandKey)
                        .second
                        .ifBlank { BrandChannelGroupingEngine.cleanSingleTitle(previewChannel.displayName, previewChannel.brandKey) }
                }

                // Top-start LIVE indicator pill
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Canvas.copy(alpha = 0.72f),
                    border = BorderStroke(0.8.dp, AppColors.Outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(AppColors.Live)
                        )
                        Text(
                            text = "LIVE",
                            color = AppColors.TextPrimary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, AppColors.Canvas.copy(alpha = 0.88f))
                            )
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = cleanTitle,
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Surface(
                        onClick = onToggleMute,
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.CanvasElevated.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, AppColors.Outline),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = AppColors.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = { onOpenFullscreen(previewChannel) },
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.BrandMuted,
                        border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.55f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Fullscreen,
                                contentDescription = stringResource(R.string.brand_watch_fullscreen),
                                tint = AppColors.Brand,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BrandCatalogTopBar(
    uiState: BrandCatalogUiState,
    isTv: Boolean,
    horizontalPadding: Dp,
    onBack: () -> Unit,
    onOpenAllBrands: () -> Unit
) {
    val activeTitle = when {
        uiState.isDirectoryMode -> stringResource(R.string.brand_explore_all_title)
        uiState.activeBrand?.isOther == true -> stringResource(R.string.brand_other_channels)
        else -> uiState.activeBrand?.displayName ?: stringResource(R.string.brand_explore_all_title)
    }

    val countBadge = if (uiState.isDirectoryMode) {
        "${BrandCatalogRegistry.ALL_DIRECTORY_BRANDS.size}"
    } else {
        NumberFormat.getIntegerInstance(Locale.getDefault()).format(uiState.filteredChannels.size)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = if (isTv) 16.dp else 10.dp,
                bottom = 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BrandBackIconButton(onClick = onBack, isTv = isTv)

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = activeTitle,
                    color = AppColors.TextPrimary,
                    fontSize = if (isTv) 22.sp else 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.BrandMuted,
                    border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = countBadge,
                        color = AppColors.Brand,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (!uiState.isDirectoryMode) {
            MeemTvPillChip(
                label = stringResource(R.string.brand_explore_all_title),
                selected = false,
                onClick = onOpenAllBrands,
                icon = Icons.Default.GridView
            )
        }
    }
}

@Composable
private fun BrandBackIconButton(
    onClick: () -> Unit,
    isTv: Boolean
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "brandBackScale"
    )

    Box(
        modifier = Modifier
            .size(if (isTv) 42.dp else 38.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(if (isFocused) AppColors.Brand else AppColors.Surface)
            .border(
                width = if (isFocused) 1.8.dp else 1.dp,
                color = if (isFocused) AppColors.Focus else AppColors.Outline,
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.generic_back),
            tint = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun BrandDirectoryGrid(
    brandCounts: Map<String, Int>,
    isTv: Boolean,
    horizontalPadding: Dp,
    gridState: LazyGridState,
    itemFocusRequesters: MutableMap<String, FocusRequester>,
    onBrandClick: (String) -> Unit
) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (isTv) 204.dp else 156.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = 8.dp,
            bottom = if (isTv) 48.dp else 96.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp)
    ) {
        items(
            items = BrandCatalogRegistry.SHOWCASE_BRANDS,
            key = { "dir_brand_${it.key}" }
        ) { brand ->
            val requester = remember(brand.key) { FocusRequester() }
            DisposableEffect(brand.key) {
                itemFocusRequesters[brand.key] = requester
                onDispose { itemFocusRequesters.remove(brand.key) }
            }
            BrandArtworkCard(
                brand = brand,
                onClick = { onBrandClick(brand.key) },
                isTv = isTv,
                focusRequester = requester,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Dedicated `other` bucket card inside `explore_all` (kept off the Home shelf)
        item(key = "dir_brand_other") {
            val otherKey = BrandCatalogRegistry.KEY_OTHER
            val requester = remember(otherKey) { FocusRequester() }
            DisposableEffect(otherKey) {
                itemFocusRequesters[otherKey] = requester
                onDispose { itemFocusRequesters.remove(otherKey) }
            }
            val otherCount = brandCounts[otherKey]
                ?: BrandCatalogRegistry.OTHER_BRAND.defaultCount
            OtherChannelsDirectoryCard(
                channelCount = otherCount,
                isTv = isTv,
                focusRequester = requester,
                onClick = { onBrandClick(otherKey) }
            )
        }
    }
}

@Composable
private fun OtherChannelsDirectoryCard(
    channelCount: Int,
    isTv: Boolean,
    focusRequester: FocusRequester,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> if (isTv) 1.06f else 1.03f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "otherCardScale"
    )

    val shape = RoundedCornerShape(16.dp)
    val formattedCount = remember(channelCount) {
        NumberFormat.getIntegerInstance(Locale.getDefault()).format(channelCount)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isFocused) 16.dp else 6.dp,
                shape = shape,
                ambientColor = if (isFocused) AppColors.Brand else AppColors.Canvas,
                spotColor = if (isFocused) AppColors.BrandStrong else AppColors.Canvas
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(AppColors.Surface, AppColors.CanvasElevated)
                )
            )
            .border(
                width = if (isFocused) 2.2.dp else 1.dp,
                color = if (isFocused) AppColors.Brand else AppColors.Outline,
                shape = shape
            )
            .focusRequester(focusRequester)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.LiveTv,
                contentDescription = null,
                tint = AppColors.Brand,
                modifier = Modifier.size(if (isTv) 28.dp else 24.dp)
            )
            Text(
                text = stringResource(R.string.brand_other_channels),
                color = AppColors.TextPrimary,
                fontSize = if (isTv) 15.sp else 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = AppColors.BrandMuted
            ) {
                Text(
                    text = formattedCount,
                    color = AppColors.Brand,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun BrandQualityFilterBar(
    brandKey: String,
    selectedBeinTab: BeinShelfTab,
    beinTabCounts: Map<BeinShelfTab, Int>,
    selectedQuality: BrandQualityFilter,
    qualityCounts: Map<BrandQualityFilter, Int>,
    qualityPriority: BrandQualityPriority,
    showSecondaryQualityFilters: Boolean,
    searchQuery: String,
    brandTitle: String,
    isTv: Boolean,
    horizontalPadding: Dp,
    onSelectBeinTab: (BeinShelfTab) -> Unit,
    onSelectQuality: (BrandQualityFilter) -> Unit,
    onToggleQualityPriority: () -> Unit,
    onToggleSecondaryQualityFilters: () -> Unit,
    onSearchQueryChange: (String) -> Unit
) {
    val isBein = brandKey.equals("bein", ignoreCase = true)
    val showQualityChips = !isBein || selectedBeinTab == BeinShelfTab.ALL
    val sdCount = qualityCounts[BrandQualityFilter.SD] ?: 0
    val hasRawAndUhd = (qualityCounts[BrandQualityFilter.RAW] ?: 0) > 0 &&
        (qualityCounts[BrandQualityFilter.UHD] ?: 0) > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isBein) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = BeinShelfTab.entries,
                    key = { "bein_tab_${it.name}" }
                ) { tab ->
                    val count = beinTabCounts[tab]
                    val label = when (tab) {
                        BeinShelfTab.SPORTS -> stringResource(R.string.brand_bein_tab_sports)
                        BeinShelfTab.UHD -> stringResource(R.string.brand_bein_tab_uhd)
                        BeinShelfTab.RAW_8K -> stringResource(R.string.brand_bein_tab_raw_8k)
                        BeinShelfTab.ENTERTAINMENT -> stringResource(R.string.brand_bein_tab_entertainment)
                        BeinShelfTab.ALL -> stringResource(R.string.brand_filter_all)
                    }
                    val badge = count?.let { NumberFormat.getIntegerInstance(Locale.getDefault()).format(it) }
                    MeemTvPillChip(
                        label = label,
                        selected = selectedBeinTab == tab,
                        onClick = { onSelectBeinTab(tab) },
                        badge = badge
                    )
                }
            }
        }

        if (showQualityChips) {
            val visiblePrimaryFilters = remember(qualityCounts, selectedQuality) {
                BrandQualityFilter.PRIMARY_FILTERS.filter { filter ->
                    filter == BrandQualityFilter.ALL ||
                        filter == selectedQuality ||
                        (qualityCounts[filter] ?: 0) > 0
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = visiblePrimaryFilters,
                    key = { it.name }
                ) { filter ->
                    val count = qualityCounts[filter]
                    val label = if (filter == BrandQualityFilter.ALL) {
                        stringResource(R.string.brand_filter_all)
                    } else {
                        filter.label
                    }
                    val badge = count?.let { NumberFormat.getIntegerInstance(Locale.getDefault()).format(it) }
                    MeemTvPillChip(
                        label = label,
                        selected = selectedQuality == filter,
                        onClick = { onSelectQuality(filter) },
                        badge = badge
                    )
                }

                // Secondary / collapsed SD filter chip when SD channels exist
                if (sdCount > 0) {
                    if (showSecondaryQualityFilters || selectedQuality == BrandQualityFilter.SD) {
                        item(key = BrandQualityFilter.SD.name) {
                            val badge = NumberFormat.getIntegerInstance(Locale.getDefault()).format(sdCount)
                            MeemTvPillChip(
                                label = BrandQualityFilter.SD.label,
                                selected = selectedQuality == BrandQualityFilter.SD,
                                onClick = { onSelectQuality(BrandQualityFilter.SD) },
                                badge = badge
                            )
                        }
                    } else {
                        item(key = "expand_sd_secondary") {
                            MeemTvPillChip(
                                label = stringResource(R.string.brand_filter_more_sd),
                                selected = false,
                                onClick = {
                                    onToggleSecondaryQualityFilters()
                                    onSelectQuality(BrandQualityFilter.SD)
                                }
                            )
                        }
                    }
                }

                // Configurable RAW / UHD top-tier sort preference when both exist
                if (hasRawAndUhd) {
                    item(key = "quality_sort_priority") {
                        val priorityLabel = if (qualityPriority == BrandQualityPriority.RAW_FIRST) {
                            stringResource(R.string.brand_sort_raw_first)
                        } else {
                            stringResource(R.string.brand_sort_uhd_first)
                        }
                        MeemTvPillChip(
                            label = priorityLabel,
                            selected = false,
                            onClick = onToggleQualityPriority
                        )
                    }
                }
            }
        }

        if (!isTv) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Surface)
                    .border(1.dp, AppColors.Outline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = AppColors.TextTertiary,
                    modifier = Modifier.size(17.dp)
                )
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = stringResource(R.string.brand_search_hint, brandTitle),
                            color = AppColors.TextTertiary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = AppColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(AppColors.Brand),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = AppColors.TextSecondary,
                        modifier = Modifier
                            .size(17.dp)
                            .clickable { onSearchQueryChange("") }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelQualityBadges(
    feedTags: Set<StreamQuality>,
    isUnverifiedEightK: Boolean,
    conflict: Boolean
) {
    val badgesToShow = remember(feedTags) {
        if (StreamQuality.SD in feedTags) {
            listOf(StreamQuality.SD)
        } else {
            val ordered = listOf(
                StreamQuality.RAW,
                StreamQuality.UHD,
                StreamQuality.HEVC,
                StreamQuality.HD
            ).filter { it in feedTags }
            ordered.take(2)
        }
    }

    for (tag in badgesToShow) {
        QualityBadgePill(quality = tag.label)
    }

    when {
        isUnverifiedEightK -> UnverifiedTagBadge(label = stringResource(R.string.brand_unverified_8k_tag))
        conflict -> UnverifiedTagBadge(label = stringResource(R.string.brand_unverified_tag))
    }
}

@Composable
private fun QualityBadgePill(quality: String) {
    val (bg, fg, border) = when (quality) {
        "RAW" -> Triple(
            Color(0xFF10B981).copy(alpha = 0.16f),
            Color(0xFF34D399),
            Color(0xFF10B981).copy(alpha = 0.48f)
        )
        "UHD", "4K" -> Triple(
            AppColors.BrandMuted,
            AppColors.BrandStrong,
            AppColors.Brand.copy(alpha = 0.55f)
        )
        "HEVC", "FHD" -> Triple(
            AppColors.Info.copy(alpha = 0.14f),
            AppColors.Info,
            AppColors.Info.copy(alpha = 0.38f)
        )
        "HD" -> Triple(
            AppColors.SurfaceEmphasis,
            AppColors.TextSecondary,
            AppColors.Outline
        )
        else -> Triple(
            AppColors.CanvasElevated,
            AppColors.TextTertiary,
            AppColors.Outline
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.8.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = quality,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
        )
    }
}

@Composable
private fun UnverifiedTagBadge(
    label: String = stringResource(R.string.brand_unverified_tag)
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(AppColors.Warning.copy(alpha = 0.13f))
            .border(0.8.dp, AppColors.Warning.copy(alpha = 0.40f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            tint = AppColors.Warning,
            modifier = Modifier.size(10.dp)
        )
        Text(
            text = label,
            color = AppColors.Warning,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
