package com.eliteprime.app.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eliteprime.app.R
import com.eliteprime.app.player.PlayerStats
import com.eliteprime.app.player.intro.ActiveSkipOverlay

@Composable
fun DiagnosticsOverlay(
    stats: PlayerStats,
    modifier: Modifier = Modifier
) {
    PlayerOverlayPanel(modifier = modifier.width(320.dp)) {
        Column(
            modifier = Modifier
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color(0x2600E5FF), CircleShape)
                        .border(1.dp, Color(0x6600E5FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = Color(0xFF00E5FF),
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.player_diagnostics_title),
                    color = Color(0xFF00E5FF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
            
            HorizontalDivider(color = Color(0x2600E5FF), modifier = Modifier.padding(vertical = 2.dp))
            
            DiagnosticRow(stringResource(R.string.diag_resolution), "${stats.width}x${stats.height}")
            DiagnosticRow("Color / HDR", stats.colorTransfer)
            DiagnosticRow(stringResource(R.string.diag_video_codec), stats.videoCodec)
            DiagnosticRow(stringResource(R.string.diag_audio_codec), stats.audioCodec)
            DiagnosticRow(stringResource(R.string.diag_bitrate), "${stats.videoBitrate / 1000} kbps")
            DiagnosticRow(stringResource(R.string.diag_dropped_frames), stats.droppedFrames.toString())
            DiagnosticRow(stringResource(R.string.diag_buffer), "${stats.bufferedDurationMs} ms")
            
            HorizontalDivider(color = Color(0x1AFFFFFF), modifier = Modifier.padding(vertical = 2.dp))
            
            DiagnosticRow(stringResource(R.string.diag_video_decoder), stats.videoDecoderName)
            DiagnosticRow(stringResource(R.string.diag_audio_decoder), stats.audioDecoderName)
        }
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color(0xFFA0A5B5), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PlayerOverlayPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        color = Color(0xFF0C101B).copy(alpha = 0.92f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.35f)),
        tonalElevation = 12.dp
    ) {
        content()
    }
}

/**
 * Touch & Android TV D-Pad focusable skip action pill for TheIntroDB v4 segments:
 * Skip Intro, Skip Recap, Skip Credits (post-credits jump), and Movie End Back/Exit.
 */
@Composable
fun SkipSegmentActionButton(
    overlay: ActiveSkipOverlay,
    onClick: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    countdownSec: Int? = null,
    onDismiss: (() -> Unit)? = null,
    onDpadLeft: () -> Unit = {},
    onDpadRight: () -> Unit = {},
    onDpadUpOrDown: () -> Unit = {}
) {
    var isFocused by remember { mutableStateOf(false) }
    var isCancelFocused by remember { mutableStateOf(false) }

    val baseLabel = when (overlay) {
        is ActiveSkipOverlay.SkipIntro -> stringResource(R.string.player_skip_intro)
        is ActiveSkipOverlay.SkipRecap -> stringResource(R.string.player_skip_recap)
        is ActiveSkipOverlay.SkipCredits -> stringResource(R.string.player_skip_credits)
        is ActiveSkipOverlay.MovieEndExit -> stringResource(R.string.player_back_exit)
    }
    val label = if (countdownSec != null) "$baseLabel • ${countdownSec}s" else baseLabel
    val icon = when (overlay) {
        is ActiveSkipOverlay.MovieEndExit -> Icons.AutoMirrored.Filled.ExitToApp
        is ActiveSkipOverlay.SkipIntro,
        is ActiveSkipOverlay.SkipRecap,
        is ActiveSkipOverlay.SkipCredits -> Icons.Default.FastForward
    }
    val isExitStyle = overlay is ActiveSkipOverlay.MovieEndExit
    val showCancelButton = countdownSec != null && onDismiss != null

    val containerColor = when {
        isFocused -> Color(0xFF00E5FF)
        isExitStyle -> Color(0xCC10141D)
        else -> Color(0xE60C101B)
    }
    val contentColor = if (isFocused) Color.Black else Color.White
    val iconTint = when {
        isFocused -> Color.Black
        isExitStyle -> Color.White.copy(alpha = 0.9f)
        else -> Color(0xFF00E5FF)
    }
    val borderColor = when {
        isFocused -> Color.White
        isExitStyle -> Color.White.copy(alpha = 0.45f)
        else -> Color(0xFF00E5FF).copy(alpha = 0.8f)
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(14.dp),
            color = containerColor,
            border = BorderStroke(if (isFocused) 2.5.dp else 1.5.dp, borderColor),
            shadowElevation = if (isFocused) 14.dp else 8.dp,
            modifier = Modifier
                .heightIn(min = 46.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { isFocused = it.isFocused }
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        when (event.key) {
                            Key.DirectionLeft -> {
                                onDpadLeft()
                                true
                            }
                            Key.DirectionRight -> {
                                if (!showCancelButton) {
                                    onDpadRight()
                                    true
                                } else {
                                    false
                                }
                            }
                            Key.DirectionUp, Key.DirectionDown -> {
                                onDpadUpOrDown()
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = label,
                    color = contentColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1
                )
            }
        }

        if (showCancelButton) {
            Surface(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                color = if (isCancelFocused) Color.White else Color(0xCC10141D),
                border = BorderStroke(
                    width = if (isCancelFocused) 2.dp else 1.dp,
                    color = if (isCancelFocused) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.35f)
                ),
                shadowElevation = if (isCancelFocused) 12.dp else 6.dp,
                modifier = Modifier
                    .size(46.dp)
                    .onFocusChanged { isCancelFocused = it.isFocused }
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.DirectionUp || event.key == Key.DirectionDown)
                        ) {
                            onDpadUpOrDown()
                            true
                        } else {
                            false
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.generic_cancel),
                        tint = if (isCancelFocused) Color.Black else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Touch & Android TV D-Pad focusable Next Episode countdown overlay card.
 */
@Composable
fun AutoNextEpisodeOverlayCard(
    episodeTitle: String,
    episodeBadge: String,
    countdownSec: Int,
    playNowFocusRequester: FocusRequester,
    onPlayNow: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isPlayFocused by remember { mutableStateOf(false) }
    var isCancelFocused by remember { mutableStateOf(false) }

    Surface(
        color = Color(0xE610141D),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.65f)),
        shadowElevation = 12.dp,
        modifier = modifier.widthIn(min = 280.dp, max = 380.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = null,
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.player_next_episode_in, countdownSec),
                    color = Color(0xFF00E5FF),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "$episodeBadge$episodeTitle",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onPlayNow,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isPlayFocused) Color.White else Color(0xFF00E5FF),
                    border = BorderStroke(
                        width = if (isPlayFocused) 2.dp else 1.dp,
                        color = if (isPlayFocused) Color(0xFF00E5FF) else Color(0xFF00E5FF)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .focusRequester(playNowFocusRequester)
                        .onFocusChanged { isPlayFocused = it.isFocused }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_play_now),
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onCancel,
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCancelFocused) Color.White else Color(0x26FFFFFF),
                    border = BorderStroke(
                        width = if (isCancelFocused) 2.dp else 1.dp,
                        color = if (isCancelFocused) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .onFocusChanged { isCancelFocused = it.isFocused }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.generic_cancel),
                            color = if (isCancelFocused) Color.Black else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Skip Intro & Next Episode Overlays", showBackground = true, backgroundColor = 0xFF080A10)
@Composable
private fun SkipOverlaysPreview() {
    val focusRequester = remember { FocusRequester() }
    Column(
        modifier = Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.End
    ) {
        SkipSegmentActionButton(
            overlay = ActiveSkipOverlay.SkipIntro("intro:284000:292000", 292000L),
            onClick = {},
            focusRequester = focusRequester,
            countdownSec = 3,
            onDismiss = {}
        )
        SkipSegmentActionButton(
            overlay = ActiveSkipOverlay.SkipRecap("recap:0:45000", 45000L),
            onClick = {},
            focusRequester = focusRequester,
            countdownSec = 2,
            onDismiss = {}
        )
        SkipSegmentActionButton(
            overlay = ActiveSkipOverlay.SkipCredits("credits_skip:7200000:7350000", 7350000L),
            onClick = {},
            focusRequester = focusRequester,
            countdownSec = 3,
            onDismiss = {}
        )
        SkipSegmentActionButton(
            overlay = ActiveSkipOverlay.MovieEndExit("credits_exit:8177000"),
            onClick = {},
            focusRequester = focusRequester
        )
        AutoNextEpisodeOverlayCard(
            episodeTitle = "The Finale",
            episodeBadge = "S02E19 • ",
            countdownSec = 3,
            playNowFocusRequester = focusRequester,
            onPlayNow = {},
            onCancel = {}
        )
    }
}
