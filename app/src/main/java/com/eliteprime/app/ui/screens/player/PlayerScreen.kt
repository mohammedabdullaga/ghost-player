package com.eliteprime.app.ui.screens.player

import android.app.Activity
import android.content.pm.ActivityInfo
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eliteprime.app.R
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eliteprime.app.MainActivity
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerSurfaceResizeMode
import com.eliteprime.app.player.PlayerTrack
import com.eliteprime.app.player.PlaybackState
import com.eliteprime.app.player.intro.ActiveSkipOverlay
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
    val retryStatus by viewModel.retryStatus.collectAsStateWithLifecycle()

    var showAudioSyncDialog by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }

    val isInPip by (activity as? MainActivity)?.pictureInPictureModeFlow?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(false) }
    val videoFormat by viewModel.videoFormat.collectAsStateWithLifecycle()

    val preferredOrientation by viewModel.preferredOrientation.collectAsStateWithLifecycle()

    val isTv = LocalContext.current.isTelevisionDevice()
    val trapFocusRequester = remember { FocusRequester() }

    val isFromPortrait = viewModel.from == "live_portrait" || viewModel.from == "catchup_portrait"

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
    // Restore orientation and hand back preview ownership as soon as the user leaves
    // so the previous screen doesn't briefly lay out in landscape or wait for disposal.
    val exitPlayer: () -> Unit = {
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

    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    val isAutoNextOverlayVisible = viewModel.type == "series" && autoNextCountdownSec != null && nextEpisode != null && !resumePrompt.show
    val isSkipActionOverlayVisible = activeSkipOverlay != null && !isAutoNextOverlayVisible && !resumePrompt.show
    val isAnyDialogOpen = showAudioDialog || showSubtitleDialog || showTimeshiftWelcomeStudio || showAudioSyncDialog
    val autoNextPlayFocusRequester = remember { FocusRequester() }
    val skipActionFocusRequester = remember { FocusRequester() }

    // Auto-focus logic for TV (only when no dialog or overlay is open)
    LaunchedEffect(
        showControls,
        resumePrompt.show,
        isAnyDialogOpen,
        isAutoNextOverlayVisible,
        isSkipActionOverlayVisible,
        activeSkipOverlay?.segmentId
    ) {
        if (isTv && !showControls && !resumePrompt.show && !isAnyDialogOpen) {
            delay(100) // Ensure UI has settled
            try {
                when {
                    isAutoNextOverlayVisible -> autoNextPlayFocusRequester.requestFocus()
                    isSkipActionOverlayVisible -> skipActionFocusRequester.requestFocus()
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
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.resumeOnForeground()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    val inPip = (activity as? MainActivity)?.isInPictureInPictureMode == true
                    if (!inPip) {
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

    BackHandler {
        if (isAutoNextOverlayVisible) {
            viewModel.cancelAutoNextEpisode()
        } else if (isSkipActionOverlayVisible && isTv && !showControls) {
            viewModel.dismissActiveSkipOverlay()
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
                    if (viewModel.type == "live") {
                        when (event.key) {
                            Key.ChannelUp, Key.PageUp -> {
                                viewModel.playNextEpisode()
                                return@onPreviewKeyEvent true
                            }
                            Key.ChannelDown, Key.PageDown -> {
                                viewModel.playPreviousEpisode()
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                }
                false
            }
    ) {
        // Video surface for both TV and Mobile
        val resizeMode = when (aspectRatio) {
            AspectRatio.FIT.modeName -> PlayerSurfaceResizeMode.FIT
            AspectRatio.ZOOM.modeName -> PlayerSurfaceResizeMode.ZOOM
            else -> PlayerSurfaceResizeMode.FILL
        }
        PlayerRenderView(
            playerEngine = playerEngine,
            globalPlayerState = null,
            resizeMode = resizeMode,
            modifier = Modifier.fillMaxSize()
        )

        // 1. Background Key Trap (TV only, when UI and dialogs are hidden)
        // D-pad Left/Right: seek, Center: show controls, Up/Down/CH+/CH-: channel switch for live
        if (isTv && !showControls && !resumePrompt.show && !isAnyDialogOpen && !isAutoNextOverlayVisible && !isSkipActionOverlayVisible) {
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
                                        viewModel.playNextEpisode()
                                    } else {
                                        viewModel.toggleControls()
                                    }
                                    true
                                }
                                Key.DirectionDown, Key.ChannelDown, Key.PageDown -> {
                                    if (viewModel.type == "live") {
                                        viewModel.playPreviousEpisode()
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
                        showTimeshiftWelcomeStudio = true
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
                onNextEpisode = { viewModel.playNextEpisode() },
                onPreviousEpisode = { viewModel.playPreviousEpisode() },
                channelLogoUrl = channelLogoUrl,
                videoFormat = videoFormat,
                modifier = Modifier.fillMaxSize()
            )

            // 3. Seek Indicator Overlay
            AnimatedVisibility(
                visible = seekAccumulator != 0,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (seekAccumulator > 0) Icons.Default.Forward10 else Icons.Default.Replay10,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = if (seekAccumulator > 0) "+${formatSeek(seekAccumulator)}" else formatSeek(seekAccumulator),
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black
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
                        onClick = { viewModel.retry() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(text = stringResource(R.string.player_retry), fontWeight = FontWeight.Bold)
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

            // Non-intrusive Foreign Sports Channel -> Auto Arabic Commentary Sync prompt
            val showForeignCommentaryBanner by viewModel.showForeignCommentaryBanner.collectAsState()
            AnimatedVisibility(
                visible = showForeignCommentaryBanner && viewModel.type == "live" && !showAudioSyncDialog,
                enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xEB0F141F),
                    border = BorderStroke(1.2.dp, Color(0xAAFFB300)),
                    tonalElevation = 10.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Audiotrack,
                            contentDescription = null,
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.player_foreign_commentary_prompt),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Button(
                            onClick = {
                                viewModel.dismissForeignCommentaryBanner()
                                showAudioSyncDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFFB300),
                                contentColor = Color(0xFF0B0E14)
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.player_foreign_commentary_enable),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dismissForeignCommentaryBanner() },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.generic_close),
                                tint = Color(0xFF9AA3B5),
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

            if (showTimeshiftWelcomeStudio && viewModel.type == "live") {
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

            LaunchedEffect(showAudioSyncDialog) {
                if (showAudioSyncDialog) {
                    viewModel.keepControlsOpen()
                }
            }

            if (showAudioSyncDialog) {
                if (viewModel.type == "live") {
                    val commentarySources by viewModel.commentarySources.collectAsState()
                    val currentUrl by viewModel.currentAudioSourceUrl.collectAsState()
                    val audioDelayMs by viewModel.commentaryAudioDelayMs.collectAsState()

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
                } else {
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
