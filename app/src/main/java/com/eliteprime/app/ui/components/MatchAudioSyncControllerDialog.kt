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
import androidx.compose.ui.focus.focusProperties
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
        if (streamUrl.isNotBlank() && !com.eliteprime.app.util.VpnSecurityGuard.isSecurityViolated(context)) {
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

    // Focus requesters for each group / interactive element
    val chipRequesters = remember(sources.size) { List(sources.size) { FocusRequester() } }
    val stepRequesters = remember { List(7) { FocusRequester() } }
    val applyButtonRequester = remember { FocusRequester() }
    val closeButtonRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(150)
            try {
                // Focus on currently selected source chip, or the first one
                val selectedIndex = sources.indexOfFirst { it.streamUrl == currentSelectedUrl }
                if (selectedIndex >= 0 && selectedIndex < chipRequesters.size) {
                    chipRequesters[selectedIndex].requestFocus()
                } else if (chipRequesters.isNotEmpty()) {
                    chipRequesters[0].requestFocus()
                }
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
                    // ==========================================
                    // LEFT SIDE: CONTROL PANEL (60% WEIGHT)
                    // ==========================================
                    Column(
                        modifier = Modifier.weight(0.6f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "MATCH AUDIO SYNC CONTROLLER",
                            color = Color(0xFF00E5FF),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )

                        // Audio Sources Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            sources.forEachIndexed { index, source ->
                                val isSelected = currentSelectedUrl == source.streamUrl
                                val req = chipRequesters.getOrNull(index) ?: remember { FocusRequester() }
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
                                    focusRequester = req,
                                    onClick = { onSourceSelected(source.streamUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusProperties {
                                            // D-pad down from chips goes to delay row (center button or proportional)
                                            val targetStepIndex = (index * stepRequesters.size / sources.size.coerceAtLeast(1))
                                                .coerceIn(0, stepRequesters.size - 1)
                                            down = stepRequesters[targetStepIndex]
                                            if (index > 0) left = chipRequesters[index - 1]
                                            if (index < chipRequesters.size - 1) right = chipRequesters[index + 1]
                                        }
                                )
                            }
                        }

                        // Delay Controller Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF141A26), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${currentDelayMs / 1000f}s (Audio Delay)",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )

                            val stepActions = listOf(
                                "-5s" to { onDelayChanged(currentDelayMs - 5000) },
                                "-1s" to { onDelayChanged(currentDelayMs - 1000) },
                                "-0.5s" to { onDelayChanged(currentDelayMs - 500) },
                                "0s" to { onDelayChanged(0L) },
                                "+0.5s" to { onDelayChanged(currentDelayMs + 500) },
                                "+1s" to { onDelayChanged(currentDelayMs + 1000) },
                                "+5s" to { onDelayChanged(currentDelayMs + 5000) }
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                stepActions.forEachIndexed { idx, (label, action) ->
                                    val req = stepRequesters[idx]
                                    SmallStepButton(
                                        label = label,
                                        focusRequester = req,
                                        onClick = action,
                                        modifier = Modifier.focusProperties {
                                            // Up goes back to corresponding chip
                                            val targetChipIndex = (idx * sources.size / stepActions.size)
                                                .coerceIn(0, (sources.size - 1).coerceAtLeast(0))
                                            if (targetChipIndex < chipRequesters.size) {
                                                up = chipRequesters[targetChipIndex]
                                            }
                                            // Down goes to Apply or Close
                                            down = if (idx < 4) applyButtonRequester else closeButtonRequester
                                            if (idx > 0) left = stepRequesters[idx - 1]
                                            if (idx < stepRequesters.size - 1) right = stepRequesters[idx + 1]
                                        }
                                    )
                                }
                            }
                        }

                        // Action Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                                    .height(38.dp)
                                    .focusRequester(applyButtonRequester)
                                    .onFocusChanged { isApplyFocused = it.isFocused }
                                    .focusProperties {
                                        up = stepRequesters[2] // Point up to negative delay center
                                        right = closeButtonRequester
                                    }
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "APPLY SYNC",
                                        color = if (isApplyFocused) Color.Black else Color.Black,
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
                                    .height(38.dp)
                                    .focusRequester(closeButtonRequester)
                                    .onFocusChanged { isCloseFocused = it.isFocused }
                                    .focusProperties {
                                        up = stepRequesters[5] // Point up to positive delay center
                                        left = applyButtonRequester
                                    }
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

                    // ==========================================
                    // RIGHT SIDE: ENLARGED ZOOMED PREVIEW PLAYER (40% WEIGHT)
                    // ==========================================
                    Box(
                        modifier = Modifier
                            .weight(0.4f)
                            .height(170.dp)
                    ) {
                        TopLeftZoomedPreviewPlayer(
                            streamUrl = currentSelectedUrl,
                            modifier = Modifier.fillMaxSize(),
                            playAudio = false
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
            width = if (isFocused || isSelected) 2.dp else 1.dp,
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
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(6.dp),
        color = if (isFocused) Color.White else Color(0xFF1F293D),
        border = BorderStroke(
            width = if (isFocused) 2.dp else 1.dp,
            color = if (isFocused) Color.Yellow else Color(0x3300E5FF)
        ),
        modifier = modifier
            .height(32.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (isFocused) Color.Black else Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
