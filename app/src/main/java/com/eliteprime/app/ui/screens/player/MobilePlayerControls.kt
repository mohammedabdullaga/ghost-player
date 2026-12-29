package com.eliteprime.app.ui.screens.player

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.draw.alpha
import com.eliteprime.app.ui.theme.LocalBrandPalette
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.domain.model.VideoFormat
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

enum class PlayerContentType { MOVIE, SERIES, LIVE_TV }

private val NetflixLiveRed = Color(0xFFE50914)
private val NetflixMutedTint = Color(0xFFFF6B6B)
private val GlassSurfaceDark = Color(0xCC121418)
private val FrostedWhiteIdle = Color.White.copy(alpha = 0.12f)
private val FrostedWhiteBorder = Color.White.copy(alpha = 0.22f)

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
    tmdbLogoUrl: String? = null,
    subtitle: String? = null,
    videoFormat: VideoFormat = VideoFormat(0, 0, 0f, 0),
    showLiveCommentaryStudio: Boolean = false,
    commentaryStudioLabel: String? = null
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val isCompactPortrait = !isTv && LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    var isScrubberDragging by remember { mutableStateOf(false) }
    val backFocusRequester = remember { FocusRequester() }
    val playPauseFocusRequester = remember { FocusRequester() }
    val scrubberFocusRequester = remember { FocusRequester() }
    val aspectRatioFocusRequester = remember { FocusRequester() }
    val liveChannelSwitchFocusRequester = remember { FocusRequester() }
    val hasVodScrubber = contentType != PlayerContentType.LIVE_TV && duration > 0L

    LaunchedEffect(isControlsVisible) {
        if (isTv && isControlsVisible) {
            delay(200)
            runCatching {
                if (contentType == PlayerContentType.LIVE_TV) {
                    if (hasNextEpisode || hasPreviousEpisode) {
                        liveChannelSwitchFocusRequester.requestFocus()
                    } else {
                        aspectRatioFocusRequester.requestFocus()
                    }
                } else {
                    playPauseFocusRequester.requestFocus()
                }
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        val context = LocalContext.current
        val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
        val activity = context as? Activity
        val maxVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

        val scope = rememberCoroutineScope()
        var volumeHideJob by remember { mutableStateOf<Job?>(null) }
        var brightnessHideJob by remember { mutableStateOf<Job?>(null) }

        var volumeFraction by remember {
            mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
        }
        var brightnessFraction by remember {
            mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it in 0f..1f } ?: 0.5f)
        }
        var showVolumeIndicator by remember { mutableStateOf(false) }
        var showBrightnessIndicator by remember { mutableStateOf(false) }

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
            // Touch / gesture layer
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
                                    audioManager.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        (volumeFraction * maxVolume).toInt(),
                                        0
                                    )
                                    showVolumeIndicator = true
                                    volumeHideJob?.cancel()
                                    volumeHideJob = scope.launch {
                                        delay(1000)
                                        showVolumeIndicator = false
                                    }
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
                                    brightnessHideJob?.cancel()
                                    brightnessHideJob = scope.launch {
                                        delay(1000)
                                        showBrightnessIndicator = false
                                    }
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
                icon = if (volumeFraction <= 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                value = volumeFraction,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 48.dp)
            )
            GestureIndicator(
                visible = showBrightnessIndicator,
                icon = Icons.Rounded.BrightnessMedium,
                value = brightnessFraction,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 48.dp)
            )

            AnimatedVisibility(
                visible = isControlsVisible,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.fillMaxSize()
            ) {
                val primaryDownFromTop = when {
                    contentType == PlayerContentType.LIVE_TV && (hasNextEpisode || hasPreviousEpisode) -> liveChannelSwitchFocusRequester
                    contentType == PlayerContentType.LIVE_TV -> aspectRatioFocusRequester
                    else -> playPauseFocusRequester
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // Netflix-style cinema scrims: subtle center veil for VOD + soft top/bottom gradients
                    if (contentType != PlayerContentType.LIVE_TV) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.24f))
                        )
                    }

                    // Top smooth vignette
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.78f),
                                        Color.Black.copy(alpha = 0.32f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )

                    // Bottom smooth vignette
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (contentType == PlayerContentType.LIVE_TV) 176.dp else 188.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.38f),
                                        Color.Black.copy(alpha = 0.86f)
                                    )
                                )
                            )
                    )

                    // 1. TOP BAR — Light White, Borderless, Airy
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(horizontal = if (isTv) 32.dp else 20.dp, vertical = if (isTv) 22.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CleanIconAction(
                            icon = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.generic_close),
                            onClick = onClose,
                            onInteraction = onInteraction,
                            size = 42.dp,
                            iconSize = 24.dp,
                            modifier = Modifier
                                .focusRequester(backFocusRequester)
                                .focusProperties { down = primaryDownFromTop }
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CleanIconAction(
                                icon = Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.player_diagnostics),
                                onClick = onToggleDiagnostics,
                                onInteraction = onInteraction,
                                size = 38.dp,
                                iconSize = 20.dp,
                                modifier = Modifier.focusProperties { down = primaryDownFromTop }
                            )
                            if (!isTv) {
                                CleanIconAction(
                                    icon = Icons.Rounded.ScreenRotation,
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
                                        context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)
                                            .edit()
                                            .putString("preferred_orientation", targetPref)
                                            .apply()
                                    },
                                    onInteraction = onInteraction,
                                    size = 38.dp,
                                    iconSize = 20.dp
                                )
                                CleanIconAction(
                                    icon = Icons.Rounded.PictureInPictureAlt,
                                    contentDescription = stringResource(R.string.player_pip),
                                    onClick = onEnterPiP,
                                    onInteraction = onInteraction,
                                    size = 38.dp,
                                    iconSize = 20.dp
                                )
                            }
                        }
                    }

                    // 2. CENTER TRANSPORT CONTROLS (Movies & Series — Classic Netflix Open Center)
                    if (contentType != PlayerContentType.LIVE_TV) {
                        val downFromCenter = if (hasVodScrubber) scrubberFocusRequester else aspectRatioFocusRequester
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (isTv) 34.dp else 26.dp)
                        ) {
                            if (contentType == PlayerContentType.SERIES) {
                                NetflixTransportButton(
                                    icon = Icons.Rounded.SkipPrevious,
                                    contentDescription = stringResource(R.string.generic_previous),
                                    onClick = onPreviousEpisode,
                                    onInteraction = onInteraction,
                                    enabled = hasPreviousEpisode,
                                    buttonSize = 48.dp,
                                    iconSize = 28.dp,
                                    modifier = Modifier.focusProperties {
                                        up = backFocusRequester
                                        down = downFromCenter
                                    }
                                )
                            }

                            NetflixTransportButton(
                                icon = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.player_rewind_10),
                                onClick = onSeekBackward,
                                onInteraction = onInteraction,
                                buttonSize = 54.dp,
                                iconSize = 34.dp,
                                modifier = Modifier.focusProperties {
                                    up = backFocusRequester
                                    down = downFromCenter
                                }
                            )

                            NetflixHeroPlayPauseButton(
                                isPlaying = isPlaying,
                                onClick = onTogglePlayPause,
                                onInteraction = onInteraction,
                                modifier = Modifier
                                    .focusRequester(playPauseFocusRequester)
                                    .focusProperties {
                                        up = backFocusRequester
                                        down = downFromCenter
                                    }
                            )

                            NetflixTransportButton(
                                icon = Icons.Rounded.Forward10,
                                contentDescription = stringResource(R.string.player_forward_10),
                                onClick = onSeekForward,
                                onInteraction = onInteraction,
                                buttonSize = 54.dp,
                                iconSize = 34.dp,
                                modifier = Modifier.focusProperties {
                                    up = backFocusRequester
                                    down = downFromCenter
                                }
                            )

                            if (contentType == PlayerContentType.SERIES) {
                                NetflixTransportButton(
                                    icon = Icons.Rounded.SkipNext,
                                    contentDescription = stringResource(R.string.generic_next),
                                    onClick = onNextEpisode,
                                    onInteraction = onInteraction,
                                    enabled = hasNextEpisode,
                                    buttonSize = 48.dp,
                                    iconSize = 28.dp,
                                    modifier = Modifier.focusProperties {
                                        up = backFocusRequester
                                        down = downFromCenter
                                    }
                                )
                            }
                        }
                    }

                    // 3. BOTTOM BAR — Sleek Netflix Progress Bar + Neat Light-White Actions
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                horizontal = if (isTv) 36.dp else 22.dp,
                                vertical = if (isTv) 24.dp else 14.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (contentType == PlayerContentType.LIVE_TV) 10.dp else 8.dp)
                    ) {
                        if (contentType == PlayerContentType.LIVE_TV) {
                            // Live channel header row: logo + title + LIVE pill + quality + quick zapper
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (channelLogoUrl != null) {
                                    SubcomposeAsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(channelLogoUrl)
                                            .size(Size(120, 120))
                                            .precision(Precision.INEXACT)
                                            .build(),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(FrostedWhiteIdle)
                                            .border(1.dp, FrostedWhiteBorder, RoundedCornerShape(10.dp))
                                            .padding(4.dp),
                                        contentScale = ContentScale.Fit,
                                        loading = {
                                            Box(modifier = Modifier.fillMaxSize().background(FrostedWhiteIdle))
                                        },
                                        error = {
                                            Box(modifier = Modifier.fillMaxSize().background(FrostedWhiteIdle))
                                        }
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            color = Color.White,
                                            fontSize = if (isTv) 18.sp else 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        NetflixLiveBadge()
                                    }
                                    VideoQualityChips(videoFormat)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CleanIconAction(
                                        icon = Icons.Rounded.SkipPrevious,
                                        contentDescription = stringResource(R.string.generic_previous),
                                        onClick = onPreviousEpisode,
                                        onInteraction = onInteraction,
                                        size = 40.dp,
                                        iconSize = 22.dp,
                                        showSubtleFill = true,
                                        modifier = Modifier
                                            .focusRequester(liveChannelSwitchFocusRequester)
                                            .focusProperties {
                                                up = backFocusRequester
                                                down = aspectRatioFocusRequester
                                            }
                                    )
                                    CleanIconAction(
                                        icon = Icons.Rounded.SkipNext,
                                        contentDescription = stringResource(R.string.generic_next),
                                        onClick = onNextEpisode,
                                        onInteraction = onInteraction,
                                        size = 40.dp,
                                        iconSize = 22.dp,
                                        showSubtleFill = true,
                                        modifier = Modifier.focusProperties {
                                            up = backFocusRequester
                                            down = aspectRatioFocusRequester
                                        }
                                    )
                                }
                            }

                            // Crisp white live timeline bar with pulsing edge dot
                            NetflixLiveProgressLine(modifier = Modifier.fillMaxWidth())
                        } else {
                            // Netflix-style TMDB Title Logo anchored directly above the progress/seek bar
                            // on the bottom-start side (strictly tied to isControlsVisible, text fallback when uncached)
                            val titleOverlayAlpha by animateFloatAsState(
                                targetValue = if (isScrubberDragging) 0.20f else 1f,
                                animationSpec = tween(150),
                                label = "PlayerBottomLogoDragAlpha"
                            )
                            PlayerBottomTitleLogoOverlay(
                                title = title,
                                subtitle = subtitle,
                                tmdbLogoUrl = tmdbLogoUrl,
                                isTv = isTv,
                                isCompactPortrait = isCompactPortrait,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(titleOverlayAlpha)
                                    .padding(bottom = if (isTv) 6.dp else 4.dp)
                            )

                            if (duration > 0L) {
                                // Sleek Netflix-style pure white progress scrubber + tabular timestamps
                                NetflixProgressBar(
                                    currentPosition = currentPosition,
                                    duration = duration,
                                    onSeekToPosition = onSeekToPosition,
                                    onStepBackward = onSeekBackward,
                                    onStepForward = onSeekForward,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onInteraction = onInteraction,
                                    onDraggingChanged = { isScrubberDragging = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    scrubberModifier = Modifier
                                        .focusRequester(scrubberFocusRequester)
                                        .focusProperties {
                                            up = playPauseFocusRequester
                                            down = aspectRatioFocusRequester
                                        }
                                )
                            }
                        }

                        // Neat light-white utility action row
                        val upFromBottomActions = when {
                            contentType == PlayerContentType.LIVE_TV && (hasNextEpisode || hasPreviousEpisode) -> liveChannelSwitchFocusRequester
                            contentType == PlayerContentType.LIVE_TV -> backFocusRequester
                            hasVodScrubber -> scrubberFocusRequester
                            else -> playPauseFocusRequester
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f, fill = false),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 2.dp)
                            ) {
                                if (audioTrackCount > 0) {
                                    NetflixActionPill(
                                        icon = Icons.Rounded.Audiotrack,
                                        label = stringResource(R.string.player_audio),
                                        onClick = onOpenAudioTracks,
                                        onInteraction = onInteraction,
                                        modifier = Modifier.focusProperties { up = upFromBottomActions }
                                    )
                                }
                                if (subtitleTrackCount > 0) {
                                    NetflixActionPill(
                                        icon = Icons.Rounded.Subtitles,
                                        label = stringResource(R.string.player_subs),
                                        onClick = onOpenSubtitleTracks,
                                        onInteraction = onInteraction,
                                        modifier = Modifier.focusProperties { up = upFromBottomActions }
                                    )
                                }
                                if (contentType != PlayerContentType.LIVE_TV) {
                                    NetflixActionPill(
                                        icon = Icons.Rounded.GraphicEq,
                                        label = stringResource(R.string.player_audio_sync),
                                        onClick = onOpenAudioSync,
                                        onInteraction = onInteraction,
                                        modifier = Modifier.focusProperties { up = upFromBottomActions }
                                    )
                                } else if (showLiveCommentaryStudio) {
                                    NetflixActionPill(
                                        icon = Icons.Rounded.GraphicEq,
                                        label = commentaryStudioLabel?.takeIf { it.isNotBlank() }
                                            ?: stringResource(R.string.player_audio_sync),
                                        onClick = onOpenAudioSync,
                                        onInteraction = onInteraction,
                                        modifier = Modifier.focusProperties { up = upFromBottomActions }
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 2.dp)
                            ) {
                                NetflixActionPill(
                                    icon = Icons.Rounded.AspectRatio,
                                    label = localizedAspectLabel(aspectRatioLabel),
                                    onClick = onToggleAspectRatio,
                                    onInteraction = onInteraction,
                                    modifier = Modifier
                                        .focusRequester(aspectRatioFocusRequester)
                                        .focusProperties { up = upFromBottomActions }
                                )
                                NetflixActionPill(
                                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    label = stringResource(R.string.player_mute),
                                    onClick = onToggleMute,
                                    onInteraction = onInteraction,
                                    isActive = isMuted,
                                    activeColor = NetflixMutedTint,
                                    modifier = Modifier.focusProperties { up = upFromBottomActions }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Netflix-style in-player title centerpiece anchored directly above the seek bar on the bottom-start side.
 * Renders the cached TMDB title logo (`images.logos`) when available, with clean bold text fallback
 * and subtle season/episode metadata underneath.
 */
@Composable
private fun PlayerBottomTitleLogoOverlay(
    title: String,
    subtitle: String?,
    tmdbLogoUrl: String?,
    isTv: Boolean,
    isCompactPortrait: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var logoLoadFailed by remember(tmdbLogoUrl) { mutableStateOf(false) }
    val showTmdbLogo = !tmdbLogoUrl.isNullOrBlank() && !logoLoadFailed

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(if (isTv) 6.dp else 3.dp)
    ) {
        if (showTmdbLogo) {
            coil3.compose.AsyncImage(
                model = tmdbLogoUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart,
                onError = { logoLoadFailed = true },
                modifier = Modifier
                    .height(
                        when {
                            isTv -> 46.dp
                            isCompactPortrait -> 30.dp
                            else -> 38.dp
                        }
                    )
                    .widthIn(
                        max = when {
                            isTv -> 280.dp
                            isCompactPortrait -> 185.dp
                            else -> 230.dp
                        }
                    )
            )
        } else {
            Text(
                text = title,
                color = Color.White,
                fontSize = when {
                    isTv -> 22.sp
                    isCompactPortrait -> 16.sp
                    else -> 19.sp
                },
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = if (palette.isVelvetRose) palette.secondary.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.78f),
                fontSize = when {
                    isTv -> 13.5.sp
                    isCompactPortrait -> 11.5.sp
                    else -> 12.5.sp
                },
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.25.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Sleek Netflix-style light white progress scrubber:
 * - Thin 3.5dp rounded track at rest, smoothly expands to 6dp while dragging or TV-focused.
 * - Pure crisp white played fill over subtle translucent white inactive track.
 * - Pure white thumb dot with soft halo + floating white time preview chip while scrubbing.
 * - Full touch tap/drag AND Android TV D-Pad Left/Right scrubbing support.
 */
@Composable
private fun NetflixProgressBar(
    currentPosition: Long,
    duration: Long,
    onSeekToPosition: (Long) -> Unit,
    onStepBackward: () -> Unit,
    onStepForward: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onInteraction: () -> Unit,
    onDraggingChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
    scrubberModifier: Modifier = Modifier
) {
    val safeDuration = duration.coerceAtLeast(1L)
    val liveFraction = (currentPosition.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    LaunchedEffect(isDragging) {
        onDraggingChanged(isDragging)
    }
    var dragFraction by remember { mutableFloatStateOf(liveFraction) }
    var isFocused by remember { mutableStateOf(false) }

    val displayFraction = if (isDragging) dragFraction else liveFraction
    val displayPositionMs = if (isDragging) (dragFraction * safeDuration).toLong() else currentPosition
    val remainingMs = (safeDuration - displayPositionMs).coerceAtLeast(0L)

    val isExpanded = isDragging || isFocused
    val trackHeight by animateDpAsState(
        targetValue = if (isExpanded) 6.dp else 3.5.dp,
        animationSpec = tween(140),
        label = "ScrubberTrackHeight"
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isExpanded) 8.5.dp else 6.dp,
        animationSpec = tween(140),
        label = "ScrubberThumbRadius"
    )
    val haloRadius by animateDpAsState(
        targetValue = if (isExpanded) 15.dp else 0.dp,
        animationSpec = tween(140),
        label = "ScrubberHaloRadius"
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BoxWithConstraints(
            modifier = scrubberModifier
                .fillMaxWidth()
                .height(30.dp)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onInteraction()
                }
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                onInteraction()
                                onStepBackward()
                                true
                            }
                            Key.DirectionRight -> {
                                onInteraction()
                                onStepForward()
                                true
                            }
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                onInteraction()
                                onTogglePlayPause()
                                true
                            }
                            else -> false
                        }
                    } else false
                }
                .focusable()
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val tappedFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                        onInteraction()
                        onSeekToPosition((tappedFraction * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                            isDragging = true
                            onInteraction()
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                            onInteraction()
                        },
                        onDragEnd = {
                            val targetMs = (dragFraction * safeDuration).toLong()
                            isDragging = false
                            onSeekToPosition(targetMs)
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val barWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)

            // Floating crisp white time bubble above the scrubber while dragging
            if (isDragging) {
                val pillHalfWidthPx = with(density) { 34.dp.toPx() }
                val thumbX = (displayFraction * barWidthPx)
                    .coerceIn(pillHalfWidthPx, (barWidthPx - pillHalfWidthPx).coerceAtLeast(pillHalfWidthPx))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset {
                            IntOffset(
                                x = (thumbX - pillHalfWidthPx).roundToInt(),
                                y = -with(density) { 30.dp.roundToPx() }
                            )
                        }
                ) {
                    Text(
                        text = formatDuration(displayPositionMs),
                        color = Color.Black,
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            ) {
                val cy = size.height / 2f
                val strokePx = trackHeight.toPx()
                val padX = thumbRadius.toPx().coerceAtLeast(strokePx / 2f)
                val usableWidth = (size.width - padX * 2f).coerceAtLeast(1f)
                val startX = padX
                val endX = padX + usableWidth
                val activeEndX = startX + usableWidth * displayFraction

                // Inactive light-white translucent rail
                drawLine(
                    color = Color.White.copy(alpha = 0.26f),
                    start = Offset(startX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )

                // Active pure white played progress
                if (displayFraction > 0f) {
                    drawLine(
                        color = Color.White,
                        start = Offset(startX, cy),
                        end = Offset(activeEndX, cy),
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }

                // Soft outer halo on drag / TV focus
                val haloPx = haloRadius.toPx()
                if (haloPx > 0f) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.26f),
                        radius = haloPx,
                        center = Offset(activeEndX, cy)
                    )
                }

                // Pure white circular scrubber thumb
                drawCircle(
                    color = Color.White,
                    radius = thumbRadius.toPx(),
                    center = Offset(activeEndX, cy)
                )
            }
        }

        // Clean tabular timestamps row directly beneath the rail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatDuration(displayPositionMs),
                color = Color.White,
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                textAlign = TextAlign.Start
            )
            Text(
                text = "-${formatDuration(remainingMs)}",
                color = Color.White.copy(alpha = 0.72f),
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                ),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun NetflixLiveProgressLine(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "LiveLinePulse")
    val dotAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LiveEdgeDotAlpha"
    )

    Row(
        modifier = modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.35f),
                            Color.White.copy(alpha = 0.92f),
                            Color.White
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(NetflixLiveRed.copy(alpha = dotAlpha))
        )
    }
}

@Composable
private fun NetflixHeroPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    val desc = stringResource(R.string.player_play_pause)

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = {
                onInteraction()
                onClick()
            },
            modifier = modifier
                .size(68.dp)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.White.copy(alpha = 0.18f),
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.2.dp, Color.White.copy(alpha = 0.35f))),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = if (isFocused) Color.Black else Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
    } else {
        Surface(
            onClick = {
                onInteraction()
                onClick()
            },
            modifier = modifier.size(66.dp),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.18f),
            border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.35f))
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = desc,
                    tint = Color.White,
                    modifier = Modifier.size(38.dp)
                )
            }
        }
    }
}

@Composable
private fun NetflixTransportButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    enabled: Boolean = true,
    buttonSize: Dp = 52.dp,
    iconSize: Dp = 32.dp,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = {
                onInteraction()
                onClick()
            },
            enabled = enabled,
            modifier = modifier
                .size(buttonSize)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.14f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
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
                    tint = if (isFocused) Color.Black else Color.White.copy(alpha = if (enabled) 0.94f else 0.25f),
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    } else {
        IconButton(
            onClick = {
                onInteraction()
                onClick()
            },
            enabled = enabled,
            modifier = modifier.size(buttonSize)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = if (enabled) 0.95f else 0.28f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
private fun CleanIconAction(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    showSubtleFill: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val idleContainer = if (showSubtleFill) FrostedWhiteIdle else Color.Transparent
    val idleBorder = if (showSubtleFill) BorderStroke(1.dp, FrostedWhiteBorder) else null

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        TvSurface(
            onClick = {
                onInteraction()
                onClick()
            },
            modifier = modifier
                .size(size)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.12f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = idleContainer,
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            border = ClickableSurfaceDefaults.border(
                border = idleBorder?.let { Border(it) } ?: Border.None,
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = if (isFocused) Color.Black else Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    } else {
        Surface(
            onClick = {
                onInteraction()
                onClick()
            },
            modifier = modifier.size(size),
            shape = CircleShape,
            color = idleContainer,
            border = idleBorder
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = Color.White.copy(alpha = 0.94f),
                    modifier = Modifier.size(iconSize)
                )
            }
        }
    }
}

@Composable
private fun NetflixActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    activeColor: Color = Color.White
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val pillShape = RoundedCornerShape(999.dp)

    if (isTv) {
        var isFocused by remember { mutableStateOf(false) }
        val contentTint by animateColorAsState(
            targetValue = when {
                isFocused -> Color.Black
                isActive -> activeColor
                else -> Color.White.copy(alpha = 0.9f)
            },
            label = "ActionPillTint"
        )
        TvSurface(
            onClick = {
                onInteraction()
                onClick()
            },
            modifier = modifier
                .height(36.dp)
                .onFocusChanged {
                    isFocused = it.isFocused
                    if (it.isFocused) onInteraction()
                },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isActive) activeColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f),
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(pillShape),
            border = ClickableSurfaceDefaults.border(
                border = if (isActive) Border(BorderStroke(1.dp, activeColor.copy(alpha = 0.55f))) else Border.None,
                focusedBorder = Border(BorderStroke(1.5.dp, Color.White))
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    color = contentTint,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    } else {
        val tint = if (isActive) activeColor else Color.White.copy(alpha = 0.92f)
        Surface(
            onClick = {
                onInteraction()
                onClick()
            },
            modifier = modifier.height(36.dp),
            shape = pillShape,
            color = if (isActive) activeColor.copy(alpha = 0.16f) else Color.Transparent,
            border = if (isActive) BorderStroke(1.dp, activeColor.copy(alpha = 0.45f)) else null
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    color = tint,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun localizedAspectLabel(label: String): String = when (label.lowercase(Locale.US)) {
    "fit" -> stringResource(R.string.player_aspect_fit)
    "fill", "stretch" -> stringResource(R.string.player_aspect_fill)
    "zoom" -> stringResource(R.string.player_aspect_zoom)
    else -> label
}

@Composable
private fun NetflixLiveBadge() {
    val infiniteTransition = rememberInfiniteTransition(label = "LivePulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulsingDot"
    )

    Row(
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(NetflixLiveRed.copy(alpha = alpha))
        )
        Text(
            text = stringResource(R.string.badge_live),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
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
                else -> "${fmt.height}p"
            }
            add(label)
        }
        if (fmt.bitrate > 0) {
            val mbps = fmt.bitrate / 1_000_000f
            add(if (mbps >= 1f) String.format(Locale.US, "%.1f Mbps", mbps) else "${fmt.bitrate / 1000} kbps")
        }
        if (fmt.frameRate > 0) {
            add("%.0f fps".format(Locale.US, fmt.frameRate))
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
                    .background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(5.dp))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = label,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun GestureIndicator(
    visible: Boolean,
    icon: ImageVector,
    value: Float,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Surface(
            color = GlassSurfaceDark,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .width(44.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(68.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(value.coerceIn(0f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "${(value * 100).toInt()}%",
                    color = Color.White,
                    style = TextStyle(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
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
            delay(400)
            runCatching { resumeButtonFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .padding(20.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xF014161B),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                tonalElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(Color.White.copy(alpha = 0.12f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column {
                            Text(
                                text = stringResource(R.string.player_resume_title),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = title,
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color.White.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.player_resume_at_format, formatDuration(positionMs)),
                                color = Color.White,
                                style = TextStyle(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isTv) {
                            var isStartOverFocused by remember { mutableStateOf(false) }
                            var isResumeFocused by remember { mutableStateOf(false) }

                            TvSurface(
                                onClick = onStartOver,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                                    .onFocusChanged { isStartOverFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color.White.copy(alpha = 0.12f),
                                    focusedContainerColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))),
                                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                )
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(R.string.player_resume_start_over),
                                        color = if (isStartOverFocused) Color.Black else Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                }
                            }

                            TvSurface(
                                onClick = onResume,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(46.dp)
                                    .focusRequester(resumeButtonFocusRequester)
                                    .onFocusChanged { isResumeFocused = it.isFocused },
                                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = Color.White,
                                    focusedContainerColor = Color.White
                                ),
                                border = ClickableSurfaceDefaults.border(
                                    focusedBorder = Border(BorderStroke(2.5.dp, Color.White.copy(alpha = 0.9f)))
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.player_resume_btn),
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        } else {
                            OutlinedButton(
                                onClick = onStartOver,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp),
                                        tint = Color.White.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        text = stringResource(R.string.player_resume_start_over),
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }

                            Button(
                                onClick = onResume,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(46.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = Color.Black
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                        tint = Color.Black
                                    )
                                    Text(
                                        text = stringResource(R.string.player_resume_btn),
                                        color = Color.Black,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

private fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val hours = minutes / 60L
    val remainingMinutes = minutes % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, remainingMinutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", remainingMinutes, seconds)
    }
}

@Preview(
    name = "Netflix Style VOD Player Controls",
    showBackground = true,
    backgroundColor = 0xFF1A2230,
    widthDp = 820,
    heightDp = 390
)
@Composable
private fun NetflixVodPlayerControlsPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF283548), Color(0xFF141923), Color(0xFF2D2434))
                )
            )
    ) {
        MobilePlayerControls(
            isControlsVisible = true,
            title = "Interstellar — S01 E04",
            isPlaying = true,
            isMuted = false,
            aspectRatioLabel = "FIT",
            currentPosition = 1_542_000L,
            duration = 5_400_000L,
            subtitleTrackCount = 3,
            audioTrackCount = 2,
            onClose = {},
            onTogglePlayPause = {},
            onToggleMute = {},
            onSeekBackward = {},
            onSeekForward = {},
            onSeekToPosition = {},
            onOpenSubtitleTracks = {},
            onOpenAudioTracks = {},
            onOpenAudioSync = {},
            onToggleAspectRatio = {},
            onEnterPiP = {},
            onToggleVisibility = {},
            onToggleDiagnostics = {},
            contentType = PlayerContentType.SERIES,
            hasNextEpisode = true,
            hasPreviousEpisode = true
        )
    }
}

@Preview(
    name = "Netflix Style Live TV Player Controls",
    showBackground = true,
    backgroundColor = 0xFF16221C,
    widthDp = 820,
    heightDp = 390
)
@Composable
private fun NetflixLivePlayerControlsPreview() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1B3A2A), Color(0xFF10241A), Color(0xFF1A2630))
                )
            )
    ) {
        MobilePlayerControls(
            isControlsVisible = true,
            title = "beIN SPORTS 1 RAW",
            isPlaying = true,
            isMuted = false,
            aspectRatioLabel = "FILL",
            currentPosition = 0L,
            duration = 0L,
            subtitleTrackCount = 1,
            audioTrackCount = 2,
            onClose = {},
            onTogglePlayPause = {},
            onToggleMute = {},
            onSeekBackward = {},
            onSeekForward = {},
            onSeekToPosition = {},
            onOpenSubtitleTracks = {},
            onOpenAudioTracks = {},
            onToggleAspectRatio = {},
            onEnterPiP = {},
            onToggleVisibility = {},
            onToggleDiagnostics = {},
            contentType = PlayerContentType.LIVE_TV,
            hasNextEpisode = true,
            hasPreviousEpisode = true,
            videoFormat = VideoFormat(width = 3840, height = 2160, frameRate = 50f, bitrate = 12_400_000)
        )
    }
}
