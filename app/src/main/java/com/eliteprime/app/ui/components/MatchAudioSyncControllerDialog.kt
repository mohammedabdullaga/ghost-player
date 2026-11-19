package com.eliteprime.app.ui.components

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.eliteprime.app.R
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@Composable
fun TimeshiftWelcomeStudioDialog(
    onReady: () -> Unit,
    onDismiss: () -> Unit
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val readyButtonRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(150)
            try {
                readyButtonRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    BackHandler {
        onDismiss()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .wrapContentHeight()
                .padding(24.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xF00B0E14),
            border = BorderStroke(1.5.dp, Color(0xFF00E5FF))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x2200E5FF),
                    border = BorderStroke(1.dp, Color(0xFF00E5FF))
                ) {
                    Box(
                        modifier = Modifier.size(52.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎙️", fontSize = 24.sp)
                    }
                }

                Text(
                    text = stringResource(R.string.match_sync_studio_title),
                    color = Color(0xFF00E5FF),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = stringResource(R.string.match_sync_studio_desc),
                    color = Color.White,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                var isReadyFocused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onReady,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isReadyFocused) Color.White else Color(0xFF00E5FF),
                    border = BorderStroke(
                        width = if (isReadyFocused) 2.dp else 1.dp,
                        color = if (isReadyFocused) Color.Yellow else Color(0xFF00E5FF)
                    ),
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(44.dp)
                        .focusRequester(readyButtonRequester)
                        .onFocusChanged { isReadyFocused = it.isFocused }
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.match_sync_ready),
                            color = Color.Black,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun TopLeftZoomedPreviewPlayer(
    streamUrl: String,
    liveAudioInjectorManager: com.eliteprime.app.player.LiveAudioInjectorManager? = null,
    modifier: Modifier = Modifier
) {
    val secondaryPlayer = liveAudioInjectorManager?.secondaryPlayerFlow?.collectAsState()?.value
    val activeHoldStatus = liveAudioInjectorManager?.activeHoldStatus?.collectAsState()?.value
    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    DisposableEffect(liveAudioInjectorManager) {
        onDispose {
            playerViewRef?.let { view ->
                liveAudioInjectorManager?.unbindPreviewPlayerView(view)
            }
        }
    }

    // CRITICAL: .clip(RoundedCornerShape(8.dp)) applied FIRST before background/border to strictly mask overflow
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
            .border(1.5.dp, Color(0xFF00E5FF), RoundedCornerShape(8.dp))
    ) {
        if (streamUrl.isNotBlank() && liveAudioInjectorManager != null) {
            AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx).inflate(com.eliteprime.app.R.layout.player_texture, null) as PlayerView).apply {
                        useController = false
                        setKeepContentOnPlayerReset(true)
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        // 2x scale (50% zoom) anchored to top-left corner with downward offset
                        scaleX = 2.0f
                        scaleY = 2.0f
                        pivotX = 0f
                        pivotY = 0f
                        translationY = 58f
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        playerViewRef = this
                        liveAudioInjectorManager.bindPreviewPlayerView(this)
                    }
                },
                update = { view ->
                    playerViewRef = view
                    if (secondaryPlayer != null) {
                        liveAudioInjectorManager.bindPreviewPlayerView(view)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.match_sync_select_channel),
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (activeHoldStatus != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(6.dp))
                    .border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = activeHoldStatus,
                    color = Color(0xFF00E5FF),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (streamUrl.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color(0xCC000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.match_sync_ram_synced),
                    color = Color(0xFF00E5FF),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun MatchAudioSyncControllerOverlay(
    currentSelectedUrl: String,
    sources: List<CommentaryAudioSource> = CommentaryAudioSource.createTestSources(),
    currentDelayMs: Long,
    onSourceSelected: (String) -> Unit,
    onDelayChanged: (Long) -> Unit,
    onAdjustAudioSync: (Long) -> Unit = {},
    onResetAudioSync: () -> Unit = {},
    onHoldPrimaryStream: (Long) -> Unit = {},
    liveAudioInjectorManager: com.eliteprime.app.player.LiveAudioInjectorManager? = null,
    onApply: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val activeHoldStatus = liveAudioInjectorManager?.activeHoldStatus?.collectAsState()?.value

    BackHandler {
        onClose()
    }

    val initialFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(150)
            try {
                initialFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xF0080B11)) // Frosted dark glass
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                // Cyan top accent line
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(Color(0xFF00E5FF))
                        .align(Alignment.TopCenter)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.98f)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // LEFT SIDE: CONTROL PANEL
                    Column(
                        modifier = Modifier.weight(0.6f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "MATCH AUDIO & VIDEO SYNC STUDIO",
                                color = Color(0xFF00E5FF),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                            if (activeHoldStatus != null) {
                                Text(
                                    text = activeHoldStatus,
                                    color = Color.Yellow,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Audio Sources Chips (Top row - trap focus up)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties { up = FocusRequester.Cancel },
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sources.forEachIndexed { index, source ->
                                val isSelected = currentSelectedUrl == source.streamUrl
                                val req = if (index == 0) initialFocusRequester else remember { FocusRequester() }
                                CompactAudioChip(
                                    text = when {
                                        source.isDefault -> "Original"
                                        source.id == "208187" -> "beIN 1"
                                        source.id == "208189" -> "beIN 2"
                                        source.id == "208190" -> "beIN 3"
                                        source.id == "208191" -> "beIN 4"
                                        else -> source.name.take(8)
                                    },
                                    isSelected = isSelected,
                                    focusRequester = req,
                                    onClick = { onSourceSelected(source.streamUrl) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Delay Controller Row (Middle row - natural 2D spatial focus)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF141A26), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val sign = if (currentDelayMs > 0) "+" else ""
                            Text(
                                text = "$sign${String.format(java.util.Locale.US, "%.2f", currentDelayMs / 1000f)}s (Sync Offset)",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )

                            val stepActions = listOf(
                                "-5s" to { onAdjustAudioSync(-5000L) },
                                "-1s" to { onAdjustAudioSync(-1000L) },
                                "-0.5s" to { onAdjustAudioSync(-500L) },
                                "-0.25s" to { onAdjustAudioSync(-250L) },
                                "0s" to { onResetAudioSync() },
                                "+0.25s" to { onAdjustAudioSync(+250L) },
                                "+0.5s" to { onAdjustAudioSync(+500L) },
                                "+1s" to { onAdjustAudioSync(+1000L) },
                                "+5s" to { onAdjustAudioSync(+5000L) }
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                stepActions.forEach { (label, action) ->
                                    SmallStepButton(
                                        label = label,
                                        onClick = action
                                    )
                                }
                            }
                        }

                        // Hold Primary Video Stream Row (OBS Timeshift)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF141A26), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "HOLD VIDEO STREAM",
                                color = Color(0xFF00E5FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )

                            val holdActions = listOf(
                                "Pause 1s" to { onHoldPrimaryStream(1000L) },
                                "Pause 2s" to { onHoldPrimaryStream(2000L) },
                                "Pause 3s" to { onHoldPrimaryStream(3000L) },
                                "Pause 5s" to { onHoldPrimaryStream(5000L) },
                                "Clear" to {
                                    onHoldPrimaryStream(0L)
                                    onResetAudioSync()
                                }
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                holdActions.forEach { (label, action) ->
                                    SmallStepButton(
                                        label = label,
                                        isHighlight = label == "Clear",
                                        onClick = action
                                    )
                                }
                            }
                        }

                        // Action Buttons (Bottom row - trap focus down)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusProperties { down = FocusRequester.Cancel },
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            var isApplyFocused by remember { mutableStateOf(false) }
                            Surface(
                                onClick = onApply,
                                shape = RoundedCornerShape(8.dp),
                                color = if (isApplyFocused) Color.White else Color(0xFF00E5FF),
                                border = BorderStroke(
                                    width = if (isApplyFocused) 2.dp else 1.dp,
                                    color = if (isApplyFocused) Color.Yellow else Color(0xFF00E5FF)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .onFocusChanged { isApplyFocused = it.isFocused }
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "APPLY SYNC",
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }

                            var isCloseFocused by remember { mutableStateOf(false) }
                            Surface(
                                onClick = onClose,
                                shape = RoundedCornerShape(8.dp),
                                color = if (isCloseFocused) Color.White else Color(0x33FFFFFF),
                                border = BorderStroke(
                                    width = if (isCloseFocused) 2.dp else 1.dp,
                                    color = if (isCloseFocused) Color.Yellow else Color(0x66FFFFFF)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .onFocusChanged { isCloseFocused = it.isFocused }
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "CLOSE",
                                        color = if (isCloseFocused) Color.Black else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // RIGHT SIDE: ENLARGED ZOOMED PREVIEW PLAYER (40% WEIGHT)
                    Box(
                        modifier = Modifier
                            .weight(0.4f)
                            .height(180.dp)
                    ) {
                        TopLeftZoomedPreviewPlayer(
                            streamUrl = currentSelectedUrl,
                            liveAudioInjectorManager = liveAudioInjectorManager,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

// Backward compatibility alias
@Composable
fun MatchAudioSyncControllerDialog(
    currentSelectedUrl: String,
    sources: List<CommentaryAudioSource> = CommentaryAudioSource.createTestSources(),
    currentDelayMs: Long,
    onSourceSelected: (String) -> Unit,
    onDelayChanged: (Long) -> Unit,
    onAdjustAudioSync: (Long) -> Unit = {},
    onResetAudioSync: () -> Unit = {},
    onHoldPrimaryStream: (Long) -> Unit = {},
    liveAudioInjectorManager: com.eliteprime.app.player.LiveAudioInjectorManager? = null,
    onApply: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    MatchAudioSyncControllerOverlay(
        currentSelectedUrl = currentSelectedUrl,
        sources = sources,
        currentDelayMs = currentDelayMs,
        onSourceSelected = onSourceSelected,
        onDelayChanged = onDelayChanged,
        onAdjustAudioSync = onAdjustAudioSync,
        onResetAudioSync = onResetAudioSync,
        onHoldPrimaryStream = onHoldPrimaryStream,
        liveAudioInjectorManager = liveAudioInjectorManager,
        onApply = onApply,
        onClose = onClose,
        modifier = modifier
    )
}

@Composable
private fun CompactAudioChip(
    text: String,
    isSelected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = when {
            isFocused -> Color.White
            isSelected -> Color(0x3300E5FF)
            else -> Color(0xFF141A26)
        },
        border = BorderStroke(
            width = if (isFocused || isSelected) 1.5.dp else 1.dp,
            color = when {
                isFocused -> Color.Yellow
                isSelected -> Color(0xFF00E5FF)
                else -> Color(0x3300E5FF)
            }
        ),
        modifier = modifier
            .height(34.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (isFocused) Color.Black else if (isSelected) Color(0xFF00E5FF) else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SmallStepButton(
    label: String,
    isHighlight: Boolean = false,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = when {
            isFocused -> Color.White
            isHighlight -> Color(0x33FF6D00)
            else -> Color(0xFF1F293D)
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isFocused -> Color.Yellow
                isHighlight -> Color(0xFFFF6D00)
                else -> Color(0x3300E5FF)
            }
        ),
        modifier = modifier
            .height(28.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = when {
                    isFocused -> Color.Black
                    isHighlight -> Color(0xFFFF9100)
                    else -> Color.White
                },
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
