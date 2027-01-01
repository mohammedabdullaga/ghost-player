package com.eliteprime.app.ui.screens.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Build
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eliteprime.app.R
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.ui.components.SilentCommentarySyncSurface
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import com.eliteprime.app.ui.theme.LocalBrandConfig
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eliteprime.app.MainActivity
import androidx.compose.ui.text.style.TextAlign
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerError
import com.eliteprime.app.player.PlayerRenderSurfaceType
import com.eliteprime.app.player.PlayerSurfaceResizeMode
import com.eliteprime.app.player.PlayerTrack
import com.eliteprime.app.player.PlaybackState
import com.eliteprime.app.player.intro.ActiveSkipOverlay
import com.eliteprime.app.ui.components.LiveChannelZapBanner
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    playerEngine: PlayerEngine,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    
    val title by viewModel.title.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val currentPosition by viewModel.currentPosition.collectAsStateWithLifecycle()
    val duration by viewModel.duration.collectAsStateWithLifecycle()
    val showControls by viewModel.showControls.collectAsStateWithLifecycle()
    val isMuted by viewModel.isMuted.collectAsStateWithLifecycle()
    val aspectRatio by viewModel.aspectRatio.collectAsStateWithLifecycle()
    val showDiagnostics by viewModel.showDiagnostics.collectAsStateWithLifecycle()
    val stats by viewModel.playerStats.collectAsStateWithLifecycle()
    val audioDelayMs by viewModel.audioDelayMs.collectAsStateWithLifecycle()
    val subtitleDelayMs by viewModel.subtitleDelayMs.collectAsStateWithLifecycle()
    val resumePrompt by viewModel.resumePrompt.collectAsStateWithLifecycle()
    val hasNextEpisode by viewModel.hasNextEpisode.collectAsStateWithLifecycle()
    val hasPreviousEpisode by viewModel.hasPreviousEpisode.collectAsStateWithLifecycle()
    val nextEpisode by viewModel.nextEpisode.collectAsStateWithLifecycle()
    val autoNextCountdownSec by viewModel.autoNextCountdownSec.collectAsStateWithLifecycle()
    val activeSkipOverlay by viewModel.activeSkipOverlay.collectAsStateWithLifecycle()
    val skipOverlayCountdownSec by viewModel.skipOverlayCountdownSec.collectAsStateWithLifecycle()
    val seekAccumulator by viewModel.seekAccumulator.collectAsStateWithLifecycle()
    val preventStandby by viewModel.preventStandby.collectAsStateWithLifecycle()
    val channelLogoUrl by viewModel.channelLogoUrl.collectAsStateWithLifecycle()
    val liveChannelNumber by viewModel.liveChannelNumber.collectAsStateWithLifecycle()
    val liveChannelTotal by viewModel.liveChannelTotal.collectAsStateWithLifecycle()
    val retryStatus by viewModel.retryStatus.collectAsStateWithLifecycle()
    val playerError by playerEngine.error.collectAsStateWithLifecycle(initialValue = null)

    var zapBannerTick by remember { mutableIntStateOf(0) }
    var showZapBanner by remember { mutableStateOf(false) }
    LaunchedEffect(zapBannerTick) {
        if (zapBannerTick > 0) {
            showZapBanner = true
            delay(2500L)
            showZapBanner = false
        }
    }
    val triggerLiveZap: (Boolean) -> Unit = { next ->
        if (next) viewModel.playNextEpisode() else viewModel.playPreviousEpisode()
        zapBannerTick++
    }

    var showAudioSyncDialog by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }

    val isInPip by (activity as? MainActivity)?.pictureInPictureModeFlow?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val videoFormat by viewModel.videoFormat.collectAsStateWithLifecycle()

    val preferredOrientation by viewModel.preferredOrientation.collectAsStateWithLifecycle()

    val isTv = LocalContext.current.isTelevisionDevice()
    val trapFocusRequester = remember { FocusRequester() }

    val isFromPortrait = viewModel.from == "live_portrait" || viewModel.from == "catchup_portrait" || viewModel.from == "brand_portrait"

    // Phones: fullscreen playback starts in landscape. On exit, restore to the user's
    // preferred orientation (portrait by default, or landscape if saved in preferences).
    val restoreOrientation = remember(activity, isTv, preferredOrientation, isFromPortrait) {
        {
            if (!isTv && activity != null) {
                if (isFromPortrait) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    viewModel.preferenceRepository.setPreferredOrientation("PORTRAIT")
                } else if (preferredOrientation == "LANDSCAPE") {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                }
            }
        }
    }
    DisposableEffect(activity, isTv) {
        if (!isTv) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose { restoreOrientation() }
    }
    var isExiting by remember { mutableStateOf(false) }

    // Restore orientation and hand back preview ownership as soon as the user leaves
    // so the previous screen doesn't briefly lay out in landscape or wait for disposal.
    val exitPlayer: () -> Unit = {
        isExiting = true
        restoreOrientation()
        viewModel.onPlayerScreenDisposed()
        onBack()
    }

    LaunchedEffect(videoFormat, isInPip) {
        if (!isInPip && !isTv) {
            (activity as? MainActivity)?.updatePipState(
                enabled = true,
                width = videoFormat.width,
                height = videoFormat.height
            )
        }
    }

    val audioTracks by playerEngine.availableAudioTracks.collectAsStateWithLifecycle()
    val subtitleTracks by playerEngine.availableSubtitleTracks.collectAsStateWithLifecycle()
    val tmdbLogoUrl by viewModel.tmdbLogoUrl.collectAsStateWithLifecycle()
    val episodeSubtitle by viewModel.episodeSubtitle.collectAsStateWithLifecycle()

    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    val brandConfig = LocalBrandConfig.current
    val studioConfig = brandConfig.commentaryStudio
    val isLiveStudioAvailable = viewModel.type == "live" && studioConfig.isAvailableInApp()
    val studioButtonLabel = studioConfig.resolvedButtonLabel(stringResource(R.string.player_audio_sync))
    val openLiveCommentaryStudio: () -> Unit = {
        if (isLiveStudioAvailable) {
            if (studioConfig.showWelcomeDialog) {
                showTimeshiftWelcomeStudio = true
            } else {
                showAudioSyncDialog = true
            }
        }
    }
    LaunchedEffect(isLiveStudioAvailable) {
        if (viewModel.type == "live" && !isLiveStudioAvailable) {
            showTimeshiftWelcomeStudio = false
            showAudioSyncDialog = false
        }
    }

    val showForeignCommentaryBanner by viewModel.showForeignCommentaryBanner.collectAsStateWithLifecycle()
    val isAutoNextOverlayVisible = viewModel.type == "series" && autoNextCountdownSec != null && nextEpisode != null && !resumePrompt.show
    val isSkipActionOverlayVisible = activeSkipOverlay != null && !isAutoNextOverlayVisible && !resumePrompt.show
    val isAnyDialogOpen = showAudioDialog || showSubtitleDialog || showTimeshiftWelcomeStudio || showAudioSyncDialog
    val isForeignCommentaryBannerVisible = showForeignCommentaryBanner && isLiveStudioAvailable && studioConfig.autoPromptForeignChannels && !isAnyDialogOpen
    val isPlaybackError = playbackState == PlaybackState.ERROR
    val autoNextPlayFocusRequester = remember { FocusRequester() }
    val skipActionFocusRequester = remember { FocusRequester() }
    val foreignBannerEnableFocusRequester = remember { FocusRequester() }
    val retryFocusRequester = remember { FocusRequester() }

    // Auto-dismiss foreign commentary sync banner after 5 seconds if the user does not interact with it
    LaunchedEffect(isForeignCommentaryBannerVisible) {
        if (isForeignCommentaryBannerVisible) {
            if (isTv) {
                delay(120)
                runCatching { foreignBannerEnableFocusRequester.requestFocus() }
                delay(4_880L)
            } else {
                delay(5_000L)
            }
            viewModel.dismissForeignCommentaryBanner()
        }
    }

    // Auto-focus logic for TV (only when no dialog or overlay is open and not exiting)
    LaunchedEffect(
        isExiting,
        showControls,
        resumePrompt.show,
        isAnyDialogOpen,
        isPlaybackError,
        isAutoNextOverlayVisible,
        isSkipActionOverlayVisible,
        isForeignCommentaryBannerVisible,
        activeSkipOverlay?.segmentId
    ) {
        if (!isExiting && isTv && !showControls && !resumePrompt.show && !isAnyDialogOpen) {
            delay(100) // Ensure UI has settled
            if (isExiting) return@LaunchedEffect
            try {
                when {
                    isPlaybackError -> retryFocusRequester.requestFocus()
                    isAutoNextOverlayVisible -> autoNextPlayFocusRequester.requestFocus()
                    isSkipActionOverlayVisible -> skipActionFocusRequester.requestFocus()
                    isForeignCommentaryBannerVisible -> foreignBannerEnableFocusRequester.requestFocus()
                    else -> trapFocusRequester.requestFocus()
                }
            } catch (_: Exception) {}
        }
    }

    // Observe the Activity's lifecycle rather than NavBackStackEntry's LocalLifecycleOwner
    // so popping PlayerScreen from the backstack does not fire ON_PAUSE/ON_STOP and pause
    // the shared preview player.
    val lifecycleOwner = (activity as? androidx.lifecycle.LifecycleOwner) ?: LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var hasBeenPaused = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (hasBeenPaused) {
                        hasBeenPaused = false
                        viewModel.resumeOnForeground()
                    }
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val inPip = (activity as? MainActivity)?.isInPictureInPictureMode == true
                    if (!inPip) {
                        hasBeenPaused = true
                        try {
                            playerEngine.pause()
                        } catch (e: Exception) {
                            Log.e("PlayerScreen", "Error pausing player on lifecycle event", e)
                        }
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(preventStandby) {
        if (preventStandby) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        viewModel.claimFullScreen()
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            (activity as? MainActivity)?.updatePipState(false, 0, 0)
            viewModel.onPlayerScreenDisposed()
        }
    }

    // Dynamically enable HDR window color mode ONLY while playing HDR10/HLG/Dolby Vision content,
    // and always restore COLOR_MODE_DEFAULT when switching to SDR or leaving the player.
    DisposableEffect(activity, stats.isHdr) {
        val window = activity?.window
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val targetColorMode = if (stats.isHdr) {
                ActivityInfo.COLOR_MODE_HDR
            } else {
                ActivityInfo.COLOR_MODE_DEFAULT
            }
            if (window.colorMode != targetColorMode) {
                runCatching { window.colorMode = targetColorMode }
            }
        }
        onDispose {
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (window.colorMode != ActivityInfo.COLOR_MODE_DEFAULT) {
                    runCatching { window.colorMode = ActivityInfo.COLOR_MODE_DEFAULT }
                }
            }
        }
    }

    BackHandler {
        if (isAutoNextOverlayVisible) {
            viewModel.cancelAutoNextEpisode()
        } else if (isSkipActionOverlayVisible && isTv && !showControls) {
            viewModel.dismissActiveSkipOverlay()
        } else if (isForeignCommentaryBannerVisible && isTv) {
            viewModel.dismissForeignCommentaryBanner()
        } else if (!isTv) {
            exitPlayer()
        } else if (showControls) {
            viewModel.toggleControls()
        } else {
            exitPlayer()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black) 
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    viewModel.onUserAction()
                    if (viewModel.type == "live" && !isAnyDialogOpen && !resumePrompt.show && !isPlaybackError) {
                        when (event.key) {
                            Key.ChannelUp, Key.PageUp -> {
                                triggerLiveZap(true)
                                return@onPreviewKeyEvent true
                            }
                            Key.ChannelDown, Key.PageDown -> {
                                triggerLiveZap(false)
                                return@onPreviewKeyEvent true
                            }
                            Key.DirectionUp -> if (!showControls) {
                                triggerLiveZap(true)
                                return@onPreviewKeyEvent true
                            }
                            Key.DirectionDown -> if (!showControls) {
                                triggerLiveZap(false)
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                }
                false
            }
    ) {
        // Video surface for both TV and Mobile
        val preferTextureViewForSync by viewModel.liveAudioInjectorManager.preferTextureViewForSync.collectAsState()
        val resizeMode = when (aspectRatio) {
            AspectRatio.FIT.modeName -> PlayerSurfaceResizeMode.FIT
            AspectRatio.ZOOM.modeName -> PlayerSurfaceResizeMode.ZOOM
            else -> PlayerSurfaceResizeMode.FILL
        }
        PlayerRenderView(
            playerEngine = playerEngine,
            globalPlayerState = null,
            resizeMode = resizeMode,
            surfaceType = if (viewModel.type == "live" && preferTextureViewForSync) {
                PlayerRenderSurfaceType.TEXTURE_VIEW
            } else {
                PlayerRenderSurfaceType.SURFACE_VIEW
            },
            modifier = Modifier.fillMaxSize()
        )

        if (viewModel.type == "live") {
            SilentCommentarySyncSurface(
                liveAudioInjectorManager = viewModel.liveAudioInjectorManager,
                modifier = Modifier.align(Alignment.TopStart)
            )
        }

        // 1. Background Key Trap (TV only, when UI and dialogs are hidden)
        // D-pad Left/Right: seek, Center: show controls, Up/Down/CH+/CH-: channel switch for live
        if (isTv && !showControls && !resumePrompt.show && !isAnyDialogOpen && !isPlaybackError && !isAutoNextOverlayVisible && !isSkipActionOverlayVisible && !isForeignCommentaryBannerVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(trapFocusRequester)
                    .focusable()
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when (event.key) {
                                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                    viewModel.toggleControls()
                                    true
                                }
                                Key.DirectionLeft -> {
                                    viewModel.accumulateSeek(-10)
                                    true
                                }
                                Key.DirectionRight -> {
                                    viewModel.accumulateSeek(10)
                                    true
                                }
                                Key.DirectionUp, Key.ChannelUp, Key.PageUp -> {
                                    if (viewModel.type == "live") {
                                        triggerLiveZap(true)
                                    } else {
                                        viewModel.toggleControls()
                                    }
                                    true
                                }
                                Key.DirectionDown, Key.ChannelDown, Key.PageDown -> {
                                    if (viewModel.type == "live") {
                                        triggerLiveZap(false)
                                    } else {
                                        viewModel.toggleControls()
                                    }
                                    true
                                }
                                else -> false
                            }
                        } else false
                    }
            )
        }

        if (!isInPip) {
            // 2. Control Layer (hidden when a dialog/sync studio is open so it never steals D-Pad focus)
            MobilePlayerControls(
                isControlsVisible = showControls && !isAnyDialogOpen,
                title = title,
                isPlaying = isPlaying,
                isMuted = isMuted,
                aspectRatioLabel = aspectRatio,
                currentPosition = currentPosition,
                duration = duration,
                subtitleTrackCount = subtitleTracks.size,
                audioTrackCount = audioTracks.size,
                onClose = exitPlayer,
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onToggleMute = { viewModel.toggleMute() },
                onSeekBackward = { viewModel.seekBackward() },
                onSeekForward = { viewModel.seekForward() },
                onSeekToPosition = { viewModel.seekTo(it) },
                onOpenSubtitleTracks = { showSubtitleDialog = true },
                onOpenAudioTracks = { showAudioDialog = true },
                onOpenAudioSync = {
                    if (viewModel.type == "live") {
                        openLiveCommentaryStudio()
                    } else {
                        showAudioSyncDialog = true
                    }
                },
                onToggleAspectRatio = { viewModel.toggleAspectRatio() },
                onEnterPiP = { viewModel.enterPip(activity) },
                onToggleVisibility = { viewModel.toggleControls() },
                onToggleDiagnostics = { viewModel.toggleDiagnostics() },
                onInteraction = { viewModel.onUserAction() },
                contentType = when (viewModel.type) {
                    "live" -> PlayerContentType.LIVE_TV
                    "series" -> PlayerContentType.SERIES
                    else -> PlayerContentType.MOVIE
                },
                hasNextEpisode = hasNextEpisode,
                hasPreviousEpisode = hasPreviousEpisode,
                onNextEpisode = {
                    if (viewModel.type == "live") triggerLiveZap(true) else viewModel.playNextEpisode()
                },
                onPreviousEpisode = {
                    if (viewModel.type == "live") triggerLiveZap(false) else viewModel.playPreviousEpisode()
                },
                channelLogoUrl = channelLogoUrl,
                tmdbLogoUrl = tmdbLogoUrl,
                subtitle = episodeSubtitle,
                videoFormat = videoFormat,
                showLiveCommentaryStudio = isLiveStudioAvailable,
                commentaryStudioLabel = studioButtonLabel,
                modifier = Modifier.fillMaxSize()
            )

            if (viewModel.type == "live") {
                LiveChannelZapBanner(
                    visible = showZapBanner && !showControls && !isAnyDialogOpen && !resumePrompt.show && !isPlaybackError,
                    channelName = title,
                    channelLogoUrl = channelLogoUrl,
                    channelNumber = liveChannelNumber,
                    totalChannels = liveChannelTotal,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 30.dp)
                )
            }

            // 3. Seek Indicator Overlay (Netflix-style frosted pill)
            AnimatedVisibility(
                visible = seekAccumulator != 0,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    color = Color(0xCC121418),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (seekAccumulator > 0) Icons.Default.Forward10 else Icons.Default.Replay10,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = if (seekAccumulator > 0) "+${formatSeek(seekAccumulator)}" else formatSeek(seekAccumulator),
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // 4. Loading / Diagnostics / Resume
            if (showDiagnostics) {
                DiagnosticsOverlay(
                    stats = stats,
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
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(38.dp)
                    )
                    if (currentRetry != null) {
                        Text(
                            text = stringResource(R.string.player_reconnecting, currentRetry.attempt, currentRetry.maxAttempts),
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (playbackState == PlaybackState.ERROR) {
                val isProviderLimit = playerError is PlayerError.ProviderLimitError
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 420.dp)
                        .padding(horizontal = 24.dp),
                    color = Color(0xE614161B),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isProviderLimit) Color(0x66FFB300) else Color.White.copy(alpha = 0.18f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Error",
                            tint = if (isProviderLimit) Color(0xFFFFB300) else Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isProviderLimit) R.string.player_error_provider_limit_title
                                else R.string.player_error_title
                            ),
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                        if (isProviderLimit) {
                            Text(
                                text = stringResource(R.string.player_error_provider_limit_message),
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        var isRetryFocused by remember { mutableStateOf(false) }
                        Button(
                            onClick = { viewModel.retry() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRetryFocused) Color(0xFF00E5FF) else Color.White,
                                contentColor = Color.Black
                            ),
                            border = if (isRetryFocused) BorderStroke(2.dp, Color.White) else null,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .focusRequester(retryFocusRequester)
                                .onFocusChanged { isRetryFocused = it.isFocused }
                        ) {
                            Text(text = stringResource(R.string.player_retry), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (resumePrompt.show) {
                MobileResumePrompt(
                    title = resumePrompt.title,
                    positionMs = resumePrompt.positionMs,
                    onStartOver = { viewModel.dismissResumePrompt(false) },
                    onResume = { viewModel.dismissResumePrompt(true) },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // TheIntroDB v4 Skip Action Overlay (Skip Intro / Skip Recap / Skip Credits / Movie Back-Exit)
            val currentSkipOverlay = activeSkipOverlay
            AnimatedVisibility(
                visible = isSkipActionOverlayVisible && currentSkipOverlay != null,
                enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 2 }),
                exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 2 }),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = if (showControls) 114.dp else 32.dp)
            ) {
                if (currentSkipOverlay != null) {
                    SkipSegmentActionButton(
                        overlay = currentSkipOverlay,
                        onClick = {
                            if (currentSkipOverlay is ActiveSkipOverlay.MovieEndExit) {
                                viewModel.performActiveSkipAction()
                                exitPlayer()
                            } else {
                                viewModel.performActiveSkipAction()
                            }
                        },
                        focusRequester = skipActionFocusRequester,
                        countdownSec = skipOverlayCountdownSec,
                        onDismiss = { viewModel.dismissActiveSkipOverlay() },
                        onDpadLeft = { viewModel.accumulateSeek(-10) },
                        onDpadRight = { viewModel.accumulateSeek(10) },
                        onDpadUpOrDown = { viewModel.toggleControls() }
                    )
                }
            }

            // Auto Next Episode Countdown Card (Series VOD)
            val upcomingEp = nextEpisode
            val countdown = autoNextCountdownSec
            AnimatedVisibility(
                visible = isAutoNextOverlayVisible && upcomingEp != null && countdown != null,
                enter = fadeIn() + slideInHorizontally(initialOffsetX = { it / 2 }),
                exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it / 2 }),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = if (showControls) 114.dp else 32.dp)
            ) {
                if (upcomingEp != null && countdown != null) {
                    val episodeBadge = if (upcomingEp.seasonNumber > 0 || upcomingEp.episodeNumber > 0) {
                        java.lang.String.format(java.util.Locale.US, "S%02dE%02d • ", upcomingEp.seasonNumber.coerceAtLeast(1), upcomingEp.episodeNumber.coerceAtLeast(1))
                    } else ""
                    AutoNextEpisodeOverlayCard(
                        episodeTitle = upcomingEp.title,
                        episodeBadge = episodeBadge,
                        countdownSec = countdown,
                        playNowFocusRequester = autoNextPlayFocusRequester,
                        onPlayNow = { viewModel.playNextEpisode() },
                        onCancel = { viewModel.cancelAutoNextEpisode() }
                    )
                }
            }

            // Panel-controlled foreign sports channel Arabic commentary prompt banner
            AnimatedVisibility(
                visible = isForeignCommentaryBannerVisible,
                enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp, start = 20.dp, end = 20.dp)
            ) {
                var isEnableFocused by remember { mutableStateOf(false) }
                var isCloseFocused by remember { mutableStateOf(false) }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xEB121620),
                    border = BorderStroke(
                        width = if (isEnableFocused || isCloseFocused) 1.8.dp else 1.2.dp,
                        color = if (isEnableFocused || isCloseFocused) Color(0xFF00E5FF) else Color(0xAA00D2C4)
                    ),
                    tonalElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .focusGroup(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = Color(0xFF00E5FF),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_foreign_commentary_prompt),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isEnableFocused) Color(0xFF00E5FF) else Color(0xFF00D2C4),
                            border = if (isEnableFocused) BorderStroke(2.dp, Color.White) else null,
                            modifier = Modifier
                                .height(34.dp)
                                .focusRequester(foreignBannerEnableFocusRequester)
                                .onFocusChanged { isEnableFocused = it.isFocused }
                                .clickable {
                                    viewModel.dismissForeignCommentaryBanner()
                                    openLiveCommentaryStudio()
                                }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.player_foreign_commentary_enable),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (isCloseFocused) Color(0x33FFFFFF) else Color.Transparent)
                                .then(
                                    if (isCloseFocused) Modifier.border(2.dp, Color.White, CircleShape)
                                    else Modifier
                                )
                                .onFocusChanged { isCloseFocused = it.isFocused }
                                .clickable { viewModel.dismissForeignCommentaryBanner() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.generic_close),
                                tint = if (isCloseFocused) Color.White else Color(0xFF9AA3B5),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (showAudioDialog) {
                PlayerTrackSelectionDialog(
                    title = stringResource(R.string.player_audio).uppercase(),
                    icon = Icons.Default.Audiotrack,
                    tracks = audioTracks,
                    onTrackSelected = { viewModel.selectAudioTrack(it.id) },
                    onDismissRequest = { showAudioDialog = false },
                    showSyncController = viewModel.type != "live",
                    syncTabLabel = stringResource(R.string.player_audio_sync),
                    currentDelayMs = audioDelayMs,
                    onAdjustDelay = { viewModel.adjustAudioDelay(it) },
                    onResetDelay = { viewModel.resetAudioDelay() }
                )
            }

            LaunchedEffect(showAudioSyncDialog) {
                if (showAudioSyncDialog) {
                    viewModel.keepControlsOpen()
                }
            }

            if (viewModel.type == "live" && showTimeshiftWelcomeStudio) {
                TimeshiftWelcomeStudioDialog(
                    onReady = {
                        showTimeshiftWelcomeStudio = false
                        showAudioSyncDialog = true
                    },
                    onDismiss = {
                        showTimeshiftWelcomeStudio = false
                    },
                    studioConfig = studioConfig
                )
            }

            if (showAudioSyncDialog && viewModel.type == "live") {
                val commentarySources by viewModel.commentarySources.collectAsStateWithLifecycle()
                val currentUrl by viewModel.currentAudioSourceUrl.collectAsStateWithLifecycle()
                val commentaryDelayMs by viewModel.commentaryAudioDelayMs.collectAsStateWithLifecycle()

                MatchAudioSyncControllerDialog(
                    currentSelectedUrl = currentUrl,
                    sources = commentarySources,
                    currentDelayMs = commentaryDelayMs,
                    onSourceSelected = { viewModel.switchAudioSource(it) },
                    onDelayChanged = { viewModel.setAudioDelay(it) },
                    onAdjustAudioSync = { viewModel.adjustAudioSync(it) },
                    onResetAudioSync = { viewModel.resetAudioSync() },
                    onHoldPrimaryStream = { viewModel.holdPrimaryStream(it) },
                    liveAudioInjectorManager = viewModel.liveAudioInjectorManager,
                    onApply = { showAudioSyncDialog = false },
                    onClose = { showAudioSyncDialog = false },
                    studioConfig = studioConfig
                )
            }

            if (showAudioSyncDialog && viewModel.type != "live") {
                PlayerAudioSyncDialog(
                    currentDelayMs = audioDelayMs,
                    onAdjustDelay = { viewModel.adjustAudioDelay(it) },
                    onResetDelay = { viewModel.resetAudioDelay() },
                    onHoldVideoOnly = { viewModel.holdVodVideoOnly(it) },
                    currentSubtitleDelayMs = subtitleDelayMs,
                    onAdjustSubtitleDelay = { viewModel.adjustSubtitleDelay(it) },
                    onResetSubtitleDelay = { viewModel.resetSubtitleDelay() },
                    hasSubtitles = subtitleTracks.isNotEmpty(),
                    onDismissRequest = { showAudioSyncDialog = false }
                )
            }

            if (showSubtitleDialog) {
                val subOptions = listOf(PlayerTrack(id = "none", label = stringResource(R.string.player_subtitles_off), isSelected = !subtitleTracks.any { it.isSelected })) + subtitleTracks
                PlayerTrackSelectionDialog(
                    title = stringResource(R.string.player_subs).uppercase(),
                    icon = Icons.Default.Subtitles,
                    tracks = subOptions,
                    onTrackSelected = { 
                        if (it.id == "none") viewModel.selectSubtitleTrack(null)
                        else viewModel.selectSubtitleTrack(it.id)
                    },
                    onDismissRequest = { showSubtitleDialog = false },
                    showSyncController = true,
                    currentDelayMs = subtitleDelayMs,
                    onAdjustDelay = { viewModel.adjustSubtitleDelay(it) },
                    onResetDelay = { viewModel.resetSubtitleDelay() }
                )
            }
        }
    }
}

private fun formatSeek(seconds: Int): String {
    val absSec = Math.abs(seconds)
    if (absSec < 60) return "${seconds}s"
    val mins = absSec / 60
    val secs = absSec % 60
    val sign = if (seconds < 0) "-" else ""
    return if (secs == 0) "$sign${mins}m" else "$sign${mins}m ${secs}s"
}
