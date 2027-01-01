package com.eliteprime.app.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.eliteprime.app.R
import com.eliteprime.app.data.config.IntroMediaCache
import com.eliteprime.app.domain.model.BrandIntroConfig
import com.eliteprime.app.ui.theme.AppColors
import kotlinx.coroutines.delay

/**
 * Process-lifetime session guard so the opening intro plays once per cold launch
 * and never replays on orientation change or activity recreation.
 */
object OpeningIntroSessionGuard {
    @Volatile
    var hasShownThisSession: Boolean = false
}

/** True while [OpeningIntroOverlay] is mounted on top of the app shell. */
val LocalOpeningIntroActive = staticCompositionLocalOf { false }

/**
 * Full-screen opening intro splash supporting either an Image or Video asset configured in the
 * Cloudflare Control Panel.
 *
 * Guarantees:
 * - Strictly capped at [BrandIntroConfig.MAX_DURATION_SEC] (15 seconds max) via an authoritative
 *   deadline timer — even if a video is longer than 15s or stalls while buffering.
 * - Uses a standalone short-lived [ExoPlayer] completely isolated from main playback internals.
 * - Auto-dismisses immediately on media error so cold start is never blocked.
 * - Supports instant skip via D-pad Center/Enter/Back on TV or tapping the RTL-aware Skip pill.
 */
@OptIn(UnstableApi::class)
@Composable
fun OpeningIntroOverlay(
    intro: BrandIntroConfig,
    isTv: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mediaUrl = intro.resolvedMediaUrl()
    val mediaType = intro.resolvedMediaType()
    if (!intro.isPlayable() || mediaUrl == null) {
        LaunchedEffect(Unit) { onFinished() }
        return
    }

    val context = LocalContext.current
    val cachedVideoFile = remember(mediaUrl, mediaType) {
        if (mediaType == BrandIntroConfig.MEDIA_TYPE_VIDEO) {
            IntroMediaCache.getCachedVideoFile(context, mediaUrl)
        } else {
            null
        }
    }
    val playbackUri = remember(cachedVideoFile, mediaUrl) {
        cachedVideoFile?.let { Uri.fromFile(it).toString() } ?: mediaUrl
    }
    val isLocalVideo = cachedVideoFile != null

    // Hard 15-second ceiling regardless of remote payload
    val maxDurationMs = intro.resolvedDurationMs().coerceIn(1_000L, BrandIntroConfig.MAX_DURATION_SEC * 1_000L)
    val bufferingTimeoutMs = if (isLocalVideo || mediaType == BrandIntroConfig.MEDIA_TYPE_IMAGE) 4_500L else 8_500L

    var isDismissing by remember { mutableStateOf(false) }
    var mediaReady by remember(playbackUri) { mutableStateOf(false) }
    var showBufferingSpinner by remember(playbackUri) { mutableStateOf(false) }
    val overlayAlpha by animateFloatAsState(
        targetValue = if (isDismissing) 0f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "introFadeOut"
    )
    val progress = remember(playbackUri) { Animatable(0f) }
    val skipFocusRequester = remember { FocusRequester() }
    var isSkipFocused by remember { mutableStateOf(false) }

    val triggerDismiss: () -> Unit = remember {
        {
            if (!isDismissing) {
                isDismissing = true
            }
        }
    }

    LaunchedEffect(playbackUri, isLocalVideo, maxDurationMs) {
        Log.i(
            "OpeningIntro",
            "Starting opening intro: type=$mediaType, localCache=$isLocalVideo, durationMs=$maxDurationMs"
        )
    }

    BackHandler(enabled = !isDismissing) {
        triggerDismiss()
    }

    // Complete fade-out then invoke onFinished cleanly
    LaunchedEffect(isDismissing) {
        if (isDismissing) {
            delay(230L)
            onFinished()
        }
    }

    // Safety buffering watchdog: dismiss if first frame/image never arrives within timeout
    LaunchedEffect(playbackUri, mediaReady) {
        if (!mediaReady) {
            delay(300L)
            if (!mediaReady) {
                showBufferingSpinner = true
            }
            val remainingTimeout = (bufferingTimeoutMs - 300L).coerceAtLeast(1_000L)
            delay(remainingTimeout)
            if (!mediaReady) {
                Log.w("OpeningIntro", "Intro media did not render within ${bufferingTimeoutMs}ms; dismissing")
                triggerDismiss()
            }
        } else {
            showBufferingSpinner = false
        }
    }

    // Authoritative playback countdown: starts ONLY after the first frame/image actually renders
    // so buffering never cuts into visible intro playback time.
    LaunchedEffect(playbackUri, maxDurationMs, mediaReady) {
        if (mediaReady) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = maxDurationMs.toInt(), easing = LinearEasing)
            )
            triggerDismiss()
        }
    }

    // Claim focus on TV so D-pad events never leak behind the splash overlay
    LaunchedEffect(isTv) {
        if (isTv) {
            runCatching { skipFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .alpha(overlayAlpha)
            .background(AppColors.Canvas)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Back,
                        Key.Escape,
                        Key.DirectionCenter,
                        Key.Enter,
                        Key.NumPadEnter,
                        Key.Spacebar -> {
                            triggerDismiss()
                            return@onPreviewKeyEvent true
                        }
                        else -> return@onPreviewKeyEvent true
                    }
                }
                true
            }
    ) {
        if (!mediaReady && showBufferingSpinner) {
            CircularProgressIndicator(
                color = AppColors.Brand,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
            )
        }

        when (mediaType) {
            BrandIntroConfig.MEDIA_TYPE_VIDEO -> {
                IntroVideoSurface(
                    videoUrl = playbackUri,
                    onFirstFrameRendered = { mediaReady = true },
                    onEndedOrError = triggerDismiss,
                    modifier = Modifier.fillMaxSize()
                )
            }
            BrandIntroConfig.MEDIA_TYPE_IMAGE -> {
                val imageScale = 1f + (progress.value * 0.045f)
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(mediaUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { mediaReady = true },
                    onError = { triggerDismiss() },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = imageScale
                            scaleY = imageScale
                        }
                )
            }
        }

        // Discreet RTL-aware Skip pill (TopEnd -> TopRight in LTR, TopLeft in Arabic RTL)
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = if (isTv) 28.dp else 44.dp, end = if (isTv) 36.dp else 20.dp)
                .focusRequester(skipFocusRequester)
                .onFocusChanged { isSkipFocused = it.isFocused }
                .focusable()
                .clickable(onClick = triggerDismiss),
            shape = CircleShape,
            color = Color.Black.copy(alpha = if (isSkipFocused) 0.78f else 0.52f),
            border = BorderStroke(
                width = if (isSkipFocused) 2.dp else 1.dp,
                color = if (isSkipFocused) AppColors.Brand else Color.White.copy(alpha = 0.28f)
            )
        ) {
            Text(
                text = stringResource(R.string.intro_skip),
                color = Color.White,
                fontSize = if (isTv) 13.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp)
            )
        }

        // Subtle bottom progress bar reflecting the remaining <=15s intro time
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp)
                .background(Color.White.copy(alpha = 0.14f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(AppColors.Brand)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun IntroVideoSurface(
    videoUrl: String,
    onFirstFrameRendered: () -> Unit,
    onEndedOrError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exoPlayer = remember(videoUrl) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
            setMediaItem(MediaItem.fromUri(videoUrl))
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                onFirstFrameRendered()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    onEndedOrError()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                onEndedOrError()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching { exoPlayer.stop() }
            runCatching { exoPlayer.release() }
        }
    }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                player = exoPlayer
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                setShutterBackgroundColor(AndroidColor.TRANSPARENT)
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        },
        modifier = modifier
    )
}
