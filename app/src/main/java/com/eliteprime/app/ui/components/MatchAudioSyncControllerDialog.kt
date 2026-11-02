package com.eliteprime.app.ui.components

import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun TopLeftZoomedPreviewPlayer(
    streamUrl: String,
    modifier: Modifier = Modifier,
    playAudio: Boolean = false
) {
    val context = LocalContext.current
    val previewPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
            volume = if (playAudio) 1f else 0f
        }
    }

    LaunchedEffect(streamUrl, playAudio) {
        previewPlayer.volume = if (playAudio) 1f else 0f
        if (streamUrl.isNotBlank()) {
            previewPlayer.setMediaItem(MediaItem.fromUri(streamUrl))
            previewPlayer.prepare()
            previewPlayer.play()
        }
    }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.release() }
    }

    // CRITICAL: .clip(RoundedCornerShape(8.dp)) applied FIRST before background/border to strictly mask overflow
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black)
            .border(1.5.dp, Color(0xFF00E5FF), RoundedCornerShape(8.dp))
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = previewPlayer
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    // 2x scale (50% zoom) anchored to top-left corner with further downward offset (+20%)
                    scaleX = 2.0f
                    scaleY = 2.0f
                    pivotX = 0f
                    pivotY = 0f
                    translationY = 58f
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun MatchAudioSyncControllerOverlay(
    currentSelectedUrl: String,
    sources: List<CommentaryAudioSource> = CommentaryAudioSource.createTestSources(),
    currentDelayMs: Long,
    onSourceSelected: (String) -> Unit,
    onDelayChanged: (Long) -> Unit,
    onApply: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(200)
            try {
                firstFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // Guaranteed full-screen container forcing the bottom strip strictly to the bottom center
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xE60B0E14)) // Frosted dark glass spanning full screen width
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                // Cyan top border line
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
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
                    // ==========================================
                    // LEFT SIDE: CONTROL PANEL (60% WEIGHT)
                    // ==========================================
                    Column(
                        modifier = Modifier.weight(0.6f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "MATCH AUDIO SYNC CONTROLLER",
                            color = Color(0xFF00E5FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )

                        // Audio Sources Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sources.forEachIndexed { index, source ->
                                val isSelected = currentSelectedUrl == source.streamUrl
                                val focusReq = if (index == 0) firstFocusRequester else null
                                CompactAudioChip(
                                    text = when {
                                        source.isDefault -> "Original"
                                        source.id == "crowd" -> "CROWD"
                                        source.id == "208187" -> "beIN 1"
                                        source.id == "208189" -> "beIN 2"
                                        source.id == "208190" -> "beIN 3"
                                        source.id == "208191" -> "beIN 4"
                                        else -> source.name.take(8)
                                    },
                                    isSelected = isSelected,
                                    focusRequester = focusReq,
                                    onClick = { onSourceSelected(source.streamUrl) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Delay Controller Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF141A26), RoundedCornerShape(6.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${currentDelayMs / 1000f}s (Audio Delay)",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                SmallStepButton("-5s") { onDelayChanged(currentDelayMs - 5000) }
                                SmallStepButton("-1s") { onDelayChanged(currentDelayMs - 1000) }
                                SmallStepButton("0s") { onDelayChanged(0L) }
                                SmallStepButton("+1s") { onDelayChanged(currentDelayMs + 1000) }
                                SmallStepButton("+5s") { onDelayChanged(currentDelayMs + 5000) }
                            }
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onApply,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("APPLY SYNC", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp),
                                onClick = onClose,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, Color(0x66FFFFFF))
                            ) {
                                Text("CLOSE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // ==========================================
                    // RIGHT SIDE: ENLARGED ZOOMED PREVIEW PLAYER (40% WEIGHT)
                    // ==========================================
                    Box(
                        modifier = Modifier
                            .weight(0.4f)
                            .height(160.dp) // Enlarged height for a larger preview view
                    ) {
                        TopLeftZoomedPreviewPlayer(
                            streamUrl = currentSelectedUrl,
                            modifier = Modifier.fillMaxSize(),
                            playAudio = currentSelectedUrl.isNotBlank()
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
            .height(36.dp)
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
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (isFocused) Color.White else Color(0xFF1F293D),
        border = BorderStroke(1.dp, if (isFocused) Color.Yellow else Color(0x3300E5FF)),
        modifier = Modifier
            .height(28.dp)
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
                color = if (isFocused) Color.Black else Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
