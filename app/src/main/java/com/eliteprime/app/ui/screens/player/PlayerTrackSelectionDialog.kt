package com.eliteprime.app.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eliteprime.app.R
import com.eliteprime.app.player.PlayerTrack
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay

@Composable
fun PlayerTrackSelectionDialog(
    title: String,
    icon: ImageVector = Icons.Default.Subtitles,
    tracks: List<PlayerTrack>,
    onTrackSelected: (PlayerTrack) -> Unit,
    onDismissRequest: () -> Unit,
    showSyncController: Boolean = false,
    syncTabLabel: String? = null,
    currentDelayMs: Long = 0,
    onAdjustDelay: (Long) -> Unit = {},
    onResetDelay: () -> Unit = {}
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val layoutDirection = LocalLayoutDirection.current
    val initialFocusRequester = remember { FocusRequester() }
    val syncFocusRequester = remember { FocusRequester() }
    val footerCloseFocusRequester = remember { FocusRequester() }
    val resolvedSyncLabel = syncTabLabel ?: stringResource(R.string.player_subs_sync)

    val isAnyTrackSelected = remember(tracks) { tracks.any { it.isSelected && it.id != "none" } }
    val initialTrackTarget = remember(tracks) { tracks.firstOrNull { it.isSelected } ?: tracks.firstOrNull() }
    var currentTab by remember { mutableStateOf(0) } // 0 = Tracks, 1 = Sync

    LaunchedEffect(currentTab, tracks.isEmpty()) {
        if (isTv) {
            delay(150)
            runCatching {
                when {
                    currentTab == 1 && showSyncController && isAnyTrackSelected -> syncFocusRequester.requestFocus()
                    currentTab == 0 && tracks.isNotEmpty() -> initialFocusRequester.requestFocus()
                    else -> footerCloseFocusRequester.requestFocus()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Surface(
                modifier = Modifier
                    .widthIn(min = 300.dp, max = 460.dp)
                    .fillMaxWidth(0.92f)
                    .heightIn(max = 520.dp),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF0C101B),
                border = BorderStroke(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.4f)),
                tonalElevation = 24.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header with Icon & Title & Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF00E5FF).copy(alpha = 0.15f), CircleShape)
                                    .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = Color(0xFF00E5FF),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = title,
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                        }

                        var isCloseIconFocused by remember { mutableStateOf(false) }
                        IconButton(
                            onClick = onDismissRequest,
                            modifier = Modifier
                                .size(34.dp)
                                .onFocusChanged { isCloseIconFocused = it.isFocused }
                                .background(
                                    if (isCloseIconFocused) Color(0xFF00E5FF).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                    CircleShape
                                )
                                .border(
                                    width = if (isCloseIconFocused) 1.5.dp else 0.dp,
                                    color = if (isCloseIconFocused) Color(0xFF00E5FF) else Color.Transparent,
                                    shape = CircleShape
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.generic_close),
                                tint = if (isCloseIconFocused) Color.White else Color.White.copy(alpha = 0.8f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = Color(0xFF00E5FF).copy(alpha = 0.2f))

                    // Optional Tabs when Sync controller is available (Audio or Subtitles)
                    if (showSyncController) {
                        var isTracksTabFocused by remember { mutableStateOf(false) }
                        var isSyncTabFocused by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF131824))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Tracks Tab
                            Surface(
                                onClick = { currentTab = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .onFocusChanged { isTracksTabFocused = it.isFocused },
                                shape = RoundedCornerShape(9.dp),
                                color = if (currentTab == 0) Color(0xFF00E5FF) else if (isTracksTabFocused) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                                border = if (isTracksTabFocused) BorderStroke(1.5.dp, Color.White) else null
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (currentTab == 0) Color.Black else Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (icon == Icons.Default.Audiotrack) {
                                                R.string.player_audio_tracks
                                            } else {
                                                R.string.player_subs_tracks
                                            }
                                        ),
                                        color = if (currentTab == 0) Color.Black else Color.White.copy(alpha = 0.7f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            // Sync Tab
                            Surface(
                                onClick = { currentTab = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .onFocusChanged { isSyncTabFocused = it.isFocused },
                                shape = RoundedCornerShape(9.dp),
                                color = if (currentTab == 1) Color(0xFF00E5FF) else if (isSyncTabFocused) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                                border = if (isSyncTabFocused) BorderStroke(1.5.dp, Color.White) else null
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        tint = if (currentTab == 1) Color.Black else Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = resolvedSyncLabel + if (currentDelayMs != 0L) " (${if (currentDelayMs > 0) "+" else ""}${currentDelayMs}ms)" else "",
                                        color = if (currentTab == 1) Color.Black else Color.White.copy(alpha = 0.7f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    // Main Content Area with Bounded Weight & Smooth Scrolling
                    val isAudioSyncMode = icon == Icons.Default.Audiotrack
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        if (currentTab == 0 || !showSyncController) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 280.dp)
                                ) {
                                    items(tracks) { track ->
                                        val isInitial = initialTrackTarget == track
                                        TrackItem(
                                            track = track,
                                            modifier = if (isInitial) Modifier.focusRequester(initialFocusRequester) else Modifier,
                                            onClick = {
                                                onTrackSelected(track)
                                                onDismissRequest()
                                            }
                                        )
                                    }
                                }

                                // Quick link to sync if tracks are active
                                if (showSyncController && isAnyTrackSelected) {
                                    var isQuickSyncFocused by remember { mutableStateOf(false) }
                                    Surface(
                                        onClick = { currentTab = 1 },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isQuickSyncFocused) Color(0xFF00E5FF).copy(alpha = 0.16f) else Color(0xFF131824),
                                        border = BorderStroke(
                                            width = if (isQuickSyncFocused) 1.5.dp else 1.dp,
                                            color = if (isQuickSyncFocused) Color(0xFF00E5FF) else Color(0x3300E5FF)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(36.dp)
                                            .onFocusChanged { isQuickSyncFocused = it.isFocused }
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Sync,
                                                    contentDescription = null,
                                                    tint = Color(0xFF00E5FF),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    resolvedSyncLabel,
                                                    color = Color(0xFF00E5FF),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = "${if (currentDelayMs > 0) "+" else ""}${currentDelayMs}ms",
                                                    color = Color.White.copy(alpha = 0.7f),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = Color.White.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Sync Controller tab (Audio or Subtitle)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SubtitleSyncController(
                                    currentDelayMs = currentDelayMs,
                                    isEnabled = isAnyTrackSelected,
                                    isAudioSync = isAudioSyncMode,
                                    onAdjustDelay = onAdjustDelay,
                                    onResetDelay = onResetDelay,
                                    focusRequester = syncFocusRequester
                                )

                                if (!isAnyTrackSelected) {
                                    Surface(
                                        color = Color(0x1AEF5350),
                                        border = BorderStroke(1.dp, Color(0x40EF5350)),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = stringResource(R.string.subs_select_first_sync),
                                            color = Color(0xFFEF5350),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Footer button
                    var isFooterCloseFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = onDismissRequest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFooterCloseFocused) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.08f),
                            contentColor = if (isFooterCloseFocused) Color.Black else Color.White
                        ),
                        border = if (isFooterCloseFocused) BorderStroke(1.5.dp, Color.White) else null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp)
                            .focusRequester(footerCloseFocusRequester)
                            .onFocusChanged { isFooterCloseFocused = it.isFocused }
                    ) {
                        Text(
                            text = stringResource(R.string.generic_close).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SubtitleSyncController(
    currentDelayMs: Long,
    isEnabled: Boolean,
    isAudioSync: Boolean = false,
    onAdjustDelay: (Long) -> Unit,
    onResetDelay: () -> Unit,
    focusRequester: FocusRequester
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isEnabled) 1f else 0.45f),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Centered Counter Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF131824),
            border = BorderStroke(1.5.dp, if (currentDelayMs != 0L && isEnabled) Color(0xFF00E5FF) else Color(0x3300E5FF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${if (currentDelayMs > 0) "+" else ""}${currentDelayMs}ms",
                    color = if (currentDelayMs == 0L || !isEnabled) Color.White else Color(0xFF00E5FF),
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                
                Text(
                    text = stringResource(
                        if (isAudioSync) {
                            when {
                                !isEnabled -> R.string.subs_disabled_now
                                currentDelayMs < 0 -> R.string.player_audio_delayed
                                currentDelayMs > 0 -> R.string.player_audio_advanced
                                else -> R.string.player_audio_synced
                            }
                        } else {
                            when {
                                !isEnabled -> R.string.subs_disabled_now
                                currentDelayMs > 0 -> R.string.subs_delayed
                                currentDelayMs < 0 -> R.string.subs_advanced
                                else -> R.string.subs_perfectly_synced
                            }
                        }
                    ),
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Adjust Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SyncStepButton(
                label = "-250",
                enabled = isEnabled,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                onClick = { onAdjustDelay(-250) }
            )
            SyncStepButton(
                label = "-50",
                enabled = isEnabled,
                modifier = Modifier.weight(1f),
                onClick = { onAdjustDelay(-50) }
            )
            
            // Reset Button
            SyncStepButton(
                label = "0ms",
                enabled = isEnabled && currentDelayMs != 0L,
                modifier = Modifier.weight(1.3f),
                onClick = onResetDelay
            )
            
            SyncStepButton(
                label = "+50",
                enabled = isEnabled,
                modifier = Modifier.weight(1f),
                onClick = { onAdjustDelay(50) }
            )
            SyncStepButton(
                label = "+250",
                enabled = isEnabled,
                modifier = Modifier.weight(1f),
                onClick = { onAdjustDelay(250) }
            )
        }

        // Video Hold without stopping Audio (shown in Audio Sync tab)
        if (isAudioSync) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF131824),
                border = BorderStroke(1.dp, Color(0x3300E5FF)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.player_hold_video_only),
                        color = Color(0xFF00E5FF),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SyncStepButton(
                            label = stringResource(R.string.player_hold_video_1s),
                            enabled = isEnabled,
                            modifier = Modifier.weight(1f),
                            onClick = { onAdjustDelay(1000L) }
                        )
                        SyncStepButton(
                            label = stringResource(R.string.player_hold_video_2s),
                            enabled = isEnabled,
                            modifier = Modifier.weight(1f),
                            onClick = { onAdjustDelay(2000L) }
                        )
                        SyncStepButton(
                            label = stringResource(R.string.player_hold_video_3s),
                            enabled = isEnabled,
                            modifier = Modifier.weight(1f),
                            onClick = { onAdjustDelay(3000L) }
                        )
                        SyncStepButton(
                            label = stringResource(R.string.player_hold_video_5s),
                            enabled = isEnabled,
                            modifier = Modifier.weight(1f),
                            onClick = { onAdjustDelay(5000L) }
                        )
                        SyncStepButton(
                            label = stringResource(R.string.player_hold_video_clear),
                            enabled = isEnabled && currentDelayMs != 0L,
                            modifier = Modifier.weight(1f),
                            onClick = onResetDelay
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncStepButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = { if (enabled) onClick() },
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = when {
            isFocused -> Color(0x3300E5FF)
            else -> Color(0xFF131824)
        },
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = if (isFocused) Color(0xFF00E5FF) else Color(0x3300E5FF)
        ),
        modifier = modifier
            .height(36.dp)
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (isFocused || label == "0ms") Color(0xFF00E5FF) else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun TrackItem(
    track: PlayerTrack,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isOff = track.id == "none"

    Surface(
        onClick = onClick,
        color = when {
            isFocused -> Color(0x3300E5FF)
            track.isSelected -> Color(0x2600E5FF)
            isOff -> Color(0xFF161B26)
            else -> Color(0xFF131824)
        },
        border = BorderStroke(
            width = if (isFocused || track.isSelected) 1.5.dp else 1.dp,
            color = when {
                isFocused || track.isSelected -> Color(0xFF00E5FF)
                isOff -> Color(0x40EF5350)
                else -> Color(0x26FFFFFF)
            }
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (isOff) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(
                                if (track.isSelected) Color(0xFF00E5FF).copy(alpha = 0.2f) else Color(0x26EF5350),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = if (track.isSelected) Color(0xFF00E5FF) else Color(0xFFEF5350),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(Color.White.copy(alpha = 0.06f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Subtitles,
                            contentDescription = null,
                            tint = if (track.isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.7f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Column {
                    Text(
                        text = track.label,
                        color = when {
                            track.isSelected || isFocused -> Color(0xFF00E5FF)
                            isOff -> Color(0xFFFF8A80)
                            else -> Color.White
                        },
                        fontWeight = if (track.isSelected || isFocused || isOff) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.5.sp
                    )
                    if (isOff) {
                        Text(
                            text = stringResource(R.string.subs_disable_on_screen),
                            color = Color(0xFFA0A5B5),
                            fontSize = 10.5.sp
                        )
                    } else if (!track.language.isNullOrBlank()) {
                        Text(
                            text = track.language.uppercase(),
                            color = Color(0xFFA0A5B5),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (track.isSelected) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .background(Color(0xFF00E5FF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}


@Composable
fun PlayerAudioSyncDialog(
    currentDelayMs: Long,
    onAdjustDelay: (Long) -> Unit,
    onResetDelay: () -> Unit,
    onHoldVideoOnly: (Long) -> Unit = { if (it <= 0L) onResetDelay() else onAdjustDelay(it) },
    currentSubtitleDelayMs: Long = 0L,
    onAdjustSubtitleDelay: (Long) -> Unit = {},
    onResetSubtitleDelay: () -> Unit = {},
    hasSubtitles: Boolean = true,
    onDismissRequest: () -> Unit
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val initialFocusRequester = remember { FocusRequester() }
    var currentTab by remember { mutableStateOf(0) } // 0 = Audio Sync, 1 = Subtitle Sync

    LaunchedEffect(Unit) {
        if (isTv) {
            delay(200)
            try {
                initialFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val activeDelayMs = if (currentTab == 0) currentDelayMs else currentSubtitleDelayMs
    val onActiveAdjust: (Long) -> Unit = if (currentTab == 0) onAdjustDelay else onAdjustSubtitleDelay
    val onActiveReset: () -> Unit = if (currentTab == 0) onResetDelay else onResetSubtitleDelay

    Dialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0C101B),
            border = BorderStroke(1.5.dp, Color(0xFF00E5FF).copy(alpha = 0.4f)),
            tonalElevation = 24.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .background(Color(0xFF00E5FF).copy(alpha = 0.15f), CircleShape)
                                .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = Color(0xFF00E5FF),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.player_vod_audio_sync_title),
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.generic_close),
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFF00E5FF).copy(alpha = 0.2f))

                // Tabs: Audio Sync vs Subtitle Sync
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF131824))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Audio Sync Tab
                    Surface(
                        onClick = { currentTab = 0 },
                        modifier = Modifier.weight(1f).height(36.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = if (currentTab == 0) Color(0xFF00E5FF) else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Audiotrack,
                                contentDescription = null,
                                tint = if (currentTab == 0) Color.Black else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.player_audio_sync) + if (currentDelayMs != 0L) " (${if (currentDelayMs > 0) "+" else ""}${currentDelayMs}ms)" else "",
                                color = if (currentTab == 0) Color.Black else Color.White.copy(alpha = 0.7f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Subtitle Sync Tab
                    Surface(
                        onClick = { currentTab = 1 },
                        modifier = Modifier.weight(1f).height(36.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = if (currentTab == 1) Color(0xFF00E5FF) else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Subtitles,
                                contentDescription = null,
                                tint = if (currentTab == 1) Color.Black else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.player_subs_sync) + if (currentSubtitleDelayMs != 0L) " (${if (currentSubtitleDelayMs > 0) "+" else ""}${currentSubtitleDelayMs}ms)" else "",
                                color = if (currentTab == 1) Color.Black else Color.White.copy(alpha = 0.7f),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // Delay Display Badge
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF131824),
                    border = BorderStroke(1.5.dp, if (activeDelayMs != 0L) Color(0xFF00E5FF) else Color(0x3300E5FF)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.player_audio_sync_ms, activeDelayMs),
                            color = if (activeDelayMs == 0L) Color.White else Color(0xFF00E5FF),
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = stringResource(
                                if (currentTab == 0) {
                                    when {
                                        activeDelayMs < 0 -> R.string.player_audio_delayed
                                        activeDelayMs > 0 -> R.string.player_audio_advanced
                                        else -> R.string.player_audio_synced
                                    }
                                } else {
                                    when {
                                        activeDelayMs > 0 -> R.string.subs_delayed
                                        activeDelayMs < 0 -> R.string.subs_advanced
                                        else -> R.string.subs_perfectly_synced
                                    }
                                }
                            ),
                            color = Color(0xFFA0A5B5),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Adjust Controls (- delays audio, + forwards audio)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AudioDelayStepButton(
                        label = "-250ms",
                        modifier = Modifier.weight(1f).focusRequester(initialFocusRequester),
                        onClick = { onActiveAdjust(-250L) }
                    )
                    AudioDelayStepButton(
                        label = "-50ms",
                        modifier = Modifier.weight(1f),
                        onClick = { onActiveAdjust(-50L) }
                    )
                    AudioDelayStepButton(
                        label = "+50ms",
                        modifier = Modifier.weight(1f),
                        onClick = { onActiveAdjust(50L) }
                    )
                    AudioDelayStepButton(
                        label = "+250ms",
                        modifier = Modifier.weight(1f),
                        onClick = { onActiveAdjust(250L) }
                    )
                }

                // Video Hold without stopping Audio (shown in Audio Sync tab)
                if (currentTab == 0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF131824),
                        border = BorderStroke(1.dp, Color(0x3300E5FF)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.player_hold_video_only),
                                color = Color(0xFF00E5FF),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AudioDelayStepButton(
                                    label = stringResource(R.string.player_hold_video_1s),
                                    modifier = Modifier.weight(1f),
                                    onClick = { onHoldVideoOnly(1000L) }
                                )
                                AudioDelayStepButton(
                                    label = stringResource(R.string.player_hold_video_2s),
                                    modifier = Modifier.weight(1f),
                                    onClick = { onHoldVideoOnly(2000L) }
                                )
                                AudioDelayStepButton(
                                    label = stringResource(R.string.player_hold_video_3s),
                                    modifier = Modifier.weight(1f),
                                    onClick = { onHoldVideoOnly(3000L) }
                                )
                                AudioDelayStepButton(
                                    label = stringResource(R.string.player_hold_video_5s),
                                    modifier = Modifier.weight(1f),
                                    onClick = { onHoldVideoOnly(5000L) }
                                )
                                AudioDelayStepButton(
                                    label = stringResource(R.string.player_hold_video_clear),
                                    isHighlight = true,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onHoldVideoOnly(0L) }
                                )
                            }
                        }
                    }
                }

                // Actions: Reset & Done
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onActiveReset,
                        border = BorderStroke(1.dp, Color(0x5500E5FF)),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF00E5FF)),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.player_audio_sync_reset).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    Button(
                        onClick = onDismissRequest,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF00E5FF),
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.generic_done).uppercase(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioDelayStepButton(
    label: String,
    isHighlight: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = when {
            isFocused -> Color(0x3300E5FF)
            isHighlight -> Color(0x2E00D2C4)
            else -> Color(0xFF131824)
        },
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 1.dp,
            color = when {
                isFocused -> Color(0xFF00E5FF)
                isHighlight -> Color(0xFF00D2C4)
                else -> Color(0x3300E5FF)
            }
        ),
        modifier = modifier
            .height(38.dp)
            .onFocusChanged { isFocused = it.isFocused }
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = when {
                    isFocused -> Color(0xFF00E5FF)
                    isHighlight -> Color(0xFF00E5FF)
                    else -> Color.White
                },
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            )
        }
    }
}
