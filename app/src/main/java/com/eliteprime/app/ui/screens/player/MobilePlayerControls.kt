package com.eliteprime.app.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.util.isTelevisionDevice
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.layout.ContentScale
import com.eliteprime.app.domain.model.VideoFormat
import kotlinx.coroutines.delay
import java.util.Locale

enum class PlayerContentType { MOVIE, SERIES, LIVE_TV }

@Composable
fun MobilePlayerControls(
    isControlsVisible: Boolean,
    title: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    aspectRatioLabel: String,
    currentPosition: Long,
    duration: Long,
    subtitleTrackCount: Int,
    audioTrackCount: Int,
    onClose: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekBackward: () -> Unit,
    onSeekForward: () -> Unit,
    onSeekToPosition: (Long) -> Unit,
    onOpenSubtitleTracks: () -> Unit,
    onOpenAudioTracks: () -> Unit,
    onOpenAudioSync: () -> Unit = {},
    onToggleAspectRatio: () -> Unit,
    onEnterPiP: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleDiagnostics: () -> Unit,
    onInteraction: () -> Unit = {},
    modifier: Modifier = Modifier,
    contentType: PlayerContentType = PlayerContentType.MOVIE,
    hasNextEpisode: Boolean = false,
    hasPreviousEpisode: Boolean = false,
    onNextEpisode: () -> Unit = {},
    onPreviousEpisode: () -> Unit = {},
    channelLogoUrl: String? = null,
    videoFormat: VideoFormat = VideoFormat(0, 0, 0f, 0)
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val playPauseFocusRequester = remember { FocusRequester() }
    val audioSyncFocusRequester = remember { FocusRequester() }
    val liveChannelSwitchFocusRequester = remember { FocusRequester() }

    LaunchedEffect(isControlsVisible) {
        if (isTv && isControlsVisible) {
            delay(250)
            try {
                if (contentType == PlayerContentType.LIVE_TV) {
                    audioSyncFocusRequester.requestFocus()
                } else {
                    playPauseFocusRequester.requestFocus()
                }
            } catch (e: Exception) {}
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val context = LocalContext.current
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val activity = context as? Activity
        val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

        var volumeFraction by remember {
            mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
        }
        var brightnessFraction by remember {
            mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.5f)
        }
        var showVolumeIndicator by remember { mutableStateOf(false) }
        var showBrightnessIndicator by remember { mutableStateOf(false) }

        LaunchedEffect(showVolumeIndicator) {
            if (showVolumeIndicator) {
                delay(1000)
                showVolumeIndicator = false
            }
        }
        LaunchedEffect(showBrightnessIndicator) {
            if (showBrightnessIndicator) {
                delay(1000)
                showBrightnessIndicator = false
            }
        }

        // Never hold a stale window brightness override on Android TV, and restore system
        // brightness cleanly whenever leaving the player on mobile.
        DisposableEffect(activity, isTv) {
            if (isTv) {
                activity?.window?.let { window ->
                    if (window.attributes.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                        val params = window.attributes
                        params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = params
                    }
                }
            }
            onDispose {
                activity?.window?.let { window ->
                    if (window.attributes.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                        val params = window.attributes
                        params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                        window.attributes = params
                    }
                }
            }
        }

        Box(modifier = modifier.fillMaxSize()) {
            if (!isTv) {
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(onSeekBackward, contentType) {
                                detectTapGestures(
                                    onTap = { onToggleVisibility() },
                                    onDoubleTap = { if (contentType != PlayerContentType.LIVE_TV) onSeekBackward() }
                                )
                            }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val delta = -dragAmount / size.height.toFloat()
                                    volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (volumeFraction * maxVolume).toInt(), 0)
                                    showVolumeIndicator = true
                                    onInteraction()
                                }
                            }
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(onSeekForward, contentType) {
                                detectTapGestures(
                                    onTap = { onToggleVisibility() },
                                    onDoubleTap = { if (contentType != PlayerContentType.LIVE_TV) onSeekForward() }
                                )
                            }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures { change, dragAmount ->
                                    change.consume()
                                    val delta = -dragAmount / size.height.toFloat()
                                    brightnessFraction = (brightnessFraction + delta).coerceIn(0.02f, 1f)
                                    activity?.window?.let { window ->
                                        val params = window.attributes
                                        params.screenBrightness = brightnessFraction
                                        window.attributes = params
                                    }
                                    showBrightnessIndicator = true
                                    onInteraction()
                                }
                            }
                    )
                }
            } else {
                // On Android TV, allow simple pointer/air-mouse tap to toggle controls
                // without ever attaching brightness/volume drag gestures.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { onToggleVisibility() })
                        }
                )
            }

            GestureIndicator(
                visible = showVolumeIndicator,
                icon = if (volumeFraction <= 0f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                value = volumeFraction,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 48.dp)
            )
            GestureIndicator(
                visible = showBrightnessIndicator,
                icon = Icons.Default.BrightnessMedium,
                value = brightnessFraction,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 48.dp)
            )

            AnimatedVisibility(
                visible = isControlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(Color.Transparent)
                            .padding(horizontal = 20.dp, vertical = 20.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            val bottomTargetFocusRequester = if (contentType == PlayerContentType.LIVE_TV) liveChannelSwitchFocusRequester else playPauseFocusRequester

                            if (isTv) {
                                var isCloseFocused by remember { mutableStateOf(false) }
                                TvSurface(
                                    onClick = onClose,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .focusProperties { down = bottomTargetFocusRequester }
                                        .onFocusChanged {
                                            isCloseFocused = it.isFocused
                                            if (it.isFocused) onInteraction()
                                        },
                                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = Color(0xFF00E5FF).copy(alpha = 0.2f),
                                        focusedContainerColor = Color.White
                                    ),
                                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                                    border = ClickableSurfaceDefaults.border(
                                        border = Border(BorderStroke(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.7f))),
                                        focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.generic_close),
                                            tint = if (isCloseFocused) Color.Black else Color(0xFF00E5FF),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = onClose,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .background(Color(0xFF00E5FF).copy(alpha = 0.2f), CircleShape)
                                        .border(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.7f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.generic_close),
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PlayerTopIconButton(
                                    icon = Icons.Default.Info,
                                    contentDescription = stringResource(R.string.player_diagnostics),
                                    onClick = onToggleDiagnostics,
                                    onInteraction = onInteraction,
                                    modifier = Modifier.focusProperties { down = bottomTargetFocusRequester }
                                )
                                if (audioTrackCount > 0) {
                                    PlayerTopIconButton(
                                        icon = Icons.Default.Audiotrack,
                                        contentDescription = stringResource(R.string.player_audio),
                                        onClick = onOpenAudioTracks,
                                        onInteraction = onInteraction,
                                        modifier = Modifier.focusProperties { down = bottomTargetFocusRequester }
                                    )
                                }
                                PlayerAudioStudioButton(
                                    onClick = onOpenAudioSync,
                                    onInteraction = onInteraction,
                                    label = if (contentType == PlayerContentType.LIVE_TV) stringResource(R.string.player_audio_studio) else stringResource(R.string.player_audio_sync),
                                    modifier = Modifier
                                        .focusRequester(audioSyncFocusRequester)
                                        .focusProperties { down = bottomTargetFocusRequester }
                                )
                                if (subtitleTrackCount > 0) {
                                    PlayerTopIconButton(
                                        icon = Icons.Default.Subtitles,
                                        contentDescription = stringResource(R.string.player_subs),
                                        onClick = onOpenSubtitleTracks,
                                        onInteraction = onInteraction,
                                        modifier = Modifier.focusProperties { down = bottomTargetFocusRequester }
                                    )
                                }
                                PlayerAspectRatioChip(
                                    label = aspectRatioLabel, 
                                    onClick = onToggleAspectRatio,
                                    onInteraction = onInteraction,
                                    modifier = Modifier.focusProperties { down = bottomTargetFocusRequester }
                                )
                                PlayerTopIconButton(
                                    icon = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = stringResource(R.string.player_mute),
                                    onClick = onToggleMute,
                                    onInteraction = onInteraction,
                                    isActive = isMuted,
                                    activeColor = Color(0xFFFF5252),
                                    modifier = Modifier.focusProperties { down = bottomTargetFocusRequester }
                                )
                                if (!isTv) {
                                    PlayerTopIconButton(
                                        icon = Icons.Default.ScreenRotation,
                                        contentDescription = "Toggle Landscape / Portrait",
                                        onClick = {
                                            val orientation = activity?.requestedOrientation
                                            val newOrientation = if (orientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE || orientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE) {
                                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                            } else {
                                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                            }
                                            activity?.requestedOrientation = newOrientation
                                            val targetPref = if (newOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) "LANDSCAPE" else "PORTRAIT"
                                            context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                                                .edit()
                                                .putString("preferred_orientation", targetPref)
                                                .apply()
                                        },
                                        onInteraction = onInteraction
                                    )
                                    PlayerTopIconButton(
                                        icon = Icons.Default.PictureInPicture,
                                        contentDescription = stringResource(R.string.player_pip),
                                        onClick = onEnterPiP,
                                        onInteraction = onInteraction
                                    )
                                }
                            }
                        }
                    }

                    // Unified Bottom Control Container
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF0C101B).copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f))
                    ) {
                        if (contentType == PlayerContentType.LIVE_TV) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Channel logo
                                if (channelLogoUrl != null) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(channelLogoUrl)
                                            .size(Size(120, 120))
                                            .precision(Precision.INEXACT)
                                            .build(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF131824))
                                            .border(1.dp, Color(0x3300E5FF), RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Fit,
                                        loading = {
                                            Box(modifier = Modifier.size(42.dp).background(Color(0xFF131824)))
                                        },
                                        error = {
                                            Box(modifier = Modifier.size(42.dp).background(Color(0xFF131824)))
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                // Channel name + Live badge + quality chips
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        ModernLiveBadge()
                                    }
                                    VideoQualityChips(videoFormat)
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                // Quick channel switcher buttons
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PlayerControlButton(
                                        icon = Icons.Default.SkipPrevious,
                                        contentDescription = stringResource(R.string.generic_previous),
                                        onClick = onPreviousEpisode,
                                        onInteraction = onInteraction,
                                        containerColor = Color(0x2200E5FF),
                                        size = 38.dp,
                                        modifier = Modifier
                                            .focusRequester(liveChannelSwitchFocusRequester)
                                            .focusProperties { up = audioSyncFocusRequester }
                                    )
                                    PlayerControlButton(
                                        icon = Icons.Default.SkipNext,
                                        contentDescription = stringResource(R.string.generic_next),
                                        onClick = onNextEpisode,
                                        onInteraction = onInteraction,
                                        containerColor = Color(0x2200E5FF),
                                        size = 38.dp,
                                        modifier = Modifier.focusProperties { up = audioSyncFocusRequester }
                                    )
                                }
                            }
                        } else {
                            // Movies & Series: Two-tier layout
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Tier 1: Scrubber / Timeline Slider
                                if (duration > 0) {
                                    var sliderValue by remember(currentPosition, duration) {
                                        mutableFloatStateOf(currentPosition.toFloat() / duration.toFloat())
                                    }
                                    var isDragging by remember { mutableStateOf(false) }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = formatDuration(if (isDragging) (sliderValue * duration).toLong() else currentPosition),
                                            color = Color(0xFF00E5FF),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(48.dp),
                                            textAlign = TextAlign.Start
                                        )

                                        Slider(
                                            value = if (isDragging) sliderValue else (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f),
                                            onValueChange = {
                                                isDragging = true
                                                sliderValue = it
                                                onInteraction()
                                            },
                                            onValueChangeFinished = {
                                                isDragging = false
                                                onSeekToPosition((sliderValue * duration).toLong())
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = SliderDefaults.colors(
                                                thumbColor = Color(0xFF00E5FF),
                                                activeTrackColor = Color(0xFF00E5FF),
                                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                            )
                                        )

                                        Text(
                                            text = formatDuration(duration),
                                            color = Color.White.copy(alpha = 0.6f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(48.dp),
                                            textAlign = TextAlign.End
                                        )
                                    }
                                }

                                // Tier 2: Primary Control Buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                                    ) {
                                        if (contentType == PlayerContentType.SERIES) {
                                            PlayerControlButton(
                                                icon = Icons.Default.SkipPrevious,
                                                contentDescription = stringResource(R.string.generic_previous),
                                                onClick = onPreviousEpisode,
                                                onInteraction = onInteraction,
                                                enabled = hasPreviousEpisode,
                                                size = 40.dp
                                            )
                                        }

                                        PlayerControlButton(
                                            icon = Icons.Default.Replay10,
                                            contentDescription = stringResource(R.string.player_rewind_10),
                                            onClick = onSeekBackward,
                                            onInteraction = onInteraction,
                                            size = 42.dp
                                        )

                                        PlayerControlButton(
                                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = stringResource(R.string.player_play_pause),
                                            onClick = onTogglePlayPause,
                                            onInteraction = onInteraction,
                                            containerColor = Color(0xFF00E5FF),
                                            size = 52.dp,
                                            modifier = Modifier
                                                .focusRequester(playPauseFocusRequester)
                                                .focusProperties { up = audioSyncFocusRequester }
                                        )

                                        PlayerControlButton(
                                            icon = Icons.Default.Forward10,
                                            contentDescription = stringResource(R.string.player_forward_10),
                                            onClick = onSeekForward,
                                            onInteraction = onInteraction,
                                            size = 42.dp
                                        )

                                        if (contentType == PlayerContentType.SERIES) {
                                            PlayerControlButton(
                                                icon = Icons.Default.SkipNext,
                                                contentDescription = stringResource(R.string.generic_next),
                                                onClick = onNextEpisode,
                                                onInteraction = onInteraction,
                                                enabled = hasNextEpisode,
                                                size = 40.dp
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
}

@Composable
private fun PlayerControlButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    containerColor: Color = Color.White.copy(alpha = 0.08f),
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .size(size)
                .onFocusChanged { 
                    isFocused = it.isFocused 
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = containerColor,
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (isFocused) Color.Black else Color.White.copy(alpha = if (enabled) 0.9f else 0.2f),
                    modifier = Modifier.size(size * 0.55f)
                )
            }
        }
    } else {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier
                .size(size)
                .background(containerColor, CircleShape)
                .border(
                    1.dp,
                    if (containerColor == Color(0xFF00E5FF)) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.12f),
                    CircleShape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (containerColor == Color(0xFF00E5FF)) Color.Black else Color.White.copy(alpha = if (enabled) 1f else 0.3f),
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}

@Composable
private fun ModernLiveBadge() {
    val infiniteTransition = rememberInfiniteTransition(label = "LivePulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulsingDot"
    )

    Box(
        modifier = Modifier
            .background(Color(0x33FF1744), RoundedCornerShape(4.dp))
            .border(1.dp, Color(0x77FF1744), RoundedCornerShape(4.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF1744).copy(alpha = alpha))
            )
            Text(
                text = stringResource(R.string.badge_live),
                color = Color(0xFFFF5252),
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun VideoQualityChips(fmt: VideoFormat) {
    val chips = buildList {
        if (fmt.height > 0) {
            val label = when {
                fmt.height >= 2160 -> "4K"
                fmt.height >= 1080 -> "1080p"
                fmt.height >= 720 -> "720p"
                fmt.height >= 480 -> "${fmt.height}p"
                else -> "${fmt.height}p"
            }
            add(label)
        }
        if (fmt.bitrate > 0) {
            val mbps = fmt.bitrate / 1_000_000f
            add(if (mbps >= 1f) String.format(Locale.US, "%.1f Mbps", mbps) else "${fmt.bitrate / 1000} kbps")
        }
        if (fmt.frameRate > 0) {
            add("%.0f fps".format(fmt.frameRate))
        }
    }
    if (chips.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        chips.forEach { label ->
            Box(
                modifier = Modifier
                    .background(Color(0x2600E5FF), RoundedCornerShape(4.dp))
                    .border(1.dp, Color(0x5500E5FF), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = label,
                    color = Color(0xFF00E5FF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PlayerAspectRatioChip(
    label: String,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val localizedLabel = when (label.lowercase()) {
        "fit" -> stringResource(R.string.player_aspect_fit)
        "fill", "stretch" -> stringResource(R.string.player_aspect_fill)
        "zoom" -> stringResource(R.string.player_aspect_zoom)
        else -> label
    }

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = onClick,
            modifier = modifier
                .height(40.dp)
                .onFocusChanged { 
                    isFocused = it.isFocused 
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF131824).copy(alpha = 0.85f),
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.AspectRatio, contentDescription = null, tint = if (isFocused) Color.Black else Color.White, modifier = Modifier.size(16.dp))
                Text(localizedLabel, color = if (isFocused) Color.Black else Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier.height(40.dp),
            color = Color(0xFF131824).copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(localizedLabel, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PlayerAudioStudioButton(
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    label: String = stringResource(R.string.player_audio_studio),
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = onClick,
            modifier = modifier
                .height(40.dp)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFFA855F7),
                focusedContainerColor = Color(0xFFC084FC),
                pressedContainerColor = Color(0xFF7E22CE)
            ),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.3f))),
                focusedBorder = Border(BorderStroke(2.5.dp, Color.White))
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier.height(40.dp),
            color = Color(0xFFA855F7),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun GestureIndicator(visible: Boolean, icon: ImageVector, value: Float, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Surface(
            color = Color(0xFF0C101B).copy(alpha = 0.85f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.25f))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp).width(48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, contentDescription = null, tint = Color(0xFF00E5FF), modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(64.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(value.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFF00E5FF))
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${(value * 100).toInt()}%",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MobileResumePrompt(
    title: String,
    positionMs: Long,
    onStartOver: () -> Unit,
    onResume: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val resumeButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(500)
            try {
                resumeButtonFocusRequester.requestFocus()
            } catch (e: Exception) {}
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .padding(16.dp),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0C101B),
                border = BorderStroke(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.4f)),
                tonalElevation = 24.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color(0xFF00E5FF).copy(alpha = 0.15f), CircleShape)
                                .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        Column {
                            Text(
                                text = stringResource(R.string.player_resume_title),
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = title,
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF00E5FF).copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.player_resume_at_format, formatDuration(positionMs)),
                                color = Color(0xFF00E5FF),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isTv) {
                            TvSurface(
                                onClick = onStartOver,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color.White.copy(alpha = 0.05f),
                                    focusedContainerColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White)))
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.player_resume_start_over).uppercase(), color = Color.Unspecified, fontWeight = FontWeight.Bold)
                                }
                            }

                            TvSurface(
                                onClick = onResume,
                                modifier = Modifier.weight(1.2f).height(48.dp).focusRequester(resumeButtonFocusRequester),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color(0xFF00E5FF),
                                    focusedContainerColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(2.dp, Color.White)))
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.player_resume_btn).uppercase(), color = Color.Black, fontWeight = FontWeight.Black)
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onStartOver,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White.copy(alpha = 0.6f))
                                    Text(
                                        text = stringResource(R.string.player_resume_start_over).uppercase(),
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Button(
                                onClick = onResume,
                                modifier = Modifier.weight(1.2f).height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF), contentColor = Color.Black),
                                shape = RoundedCornerShape(14.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp), tint = Color.Black)
                                    Text(
                                        text = stringResource(R.string.player_resume_btn).uppercase(),
                                        color = Color.Black,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.sp,
                                        fontSize = 12.sp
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

@Composable
private fun PlayerTopIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    activeColor: Color = Color(0xFF00E5FF)
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = onClick,
            modifier = modifier.size(40.dp).onFocusChanged { 
                isFocused = it.isFocused 
                if (it.isFocused) onInteraction()
            },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isActive) activeColor.copy(alpha = 0.25f) else Color(0xFF131824).copy(alpha = 0.85f),
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, if (isActive) activeColor.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f))),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = contentDescription,
                    tint = if (isFocused) Color.Black else if (isActive) activeColor else Color.White,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    } else {
        IconButton(
            onClick = onClick,
            modifier = modifier
                .size(40.dp)
                .background(
                    if (isActive) activeColor.copy(alpha = 0.22f) else Color(0xFF131824).copy(alpha = 0.85f),
                    CircleShape
                )
                .border(
                    1.dp,
                    if (isActive) activeColor.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f),
                    CircleShape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) activeColor else Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hours = minutes / 60
    val remainingMinutes = minutes % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, remainingMinutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", remainingMinutes, seconds)
    }
}
