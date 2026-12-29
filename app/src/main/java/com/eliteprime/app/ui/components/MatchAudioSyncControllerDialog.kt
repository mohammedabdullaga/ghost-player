package com.eliteprime.app.ui.components

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.eliteprime.app.player.AutoSyncUiState
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.Job
import com.eliteprime.app.domain.model.BrandCommentaryStudioConfig
import com.eliteprime.app.ui.theme.LocalBrandConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TimeshiftWelcomeStudioDialog(
    onReady: () -> Unit,
    onDismiss: () -> Unit,
    studioConfig: BrandCommentaryStudioConfig = LocalBrandConfig.current.commentaryStudio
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
                    text = studioConfig.resolvedTitle(stringResource(R.string.match_sync_studio_title)),
                    color = Color(0xFF00E5FF),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = studioConfig.resolvedWelcomeDescription(stringResource(R.string.match_sync_studio_desc)),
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
    val autoSyncState = liveAudioInjectorManager?.autoSyncState?.collectAsState()?.value ?: AutoSyncUiState.Idle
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

        val topBadgeText = activeHoldStatus ?: (autoSyncState as? AutoSyncUiState.Scanning)?.message
        val topBadgeColor = if (activeHoldStatus != null) Color(0xFF00E5FF) else Color(0xFF00E676)
        if (topBadgeText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp, start = 6.dp, end = 6.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(6.dp))
                    .border(1.dp, topBadgeColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = topBadgeText,
                    color = topBadgeColor,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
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
    modifier: Modifier = Modifier,
    initialShowManualControls: Boolean = false,
    studioConfig: BrandCommentaryStudioConfig = LocalBrandConfig.current.commentaryStudio
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val managerStudioConfig = liveAudioInjectorManager?.studioConfig?.collectAsState()?.value
    val effectiveStudioConfig = managerStudioConfig ?: studioConfig
    val activeHoldStatus = liveAudioInjectorManager?.activeHoldStatus?.collectAsState()?.value
    val autoSyncState = liveAudioInjectorManager?.autoSyncState?.collectAsState()?.value ?: AutoSyncUiState.Idle
    val isAutoSyncScanning = autoSyncState is AutoSyncUiState.Scanning

    var showManualControls by remember(effectiveStudioConfig.autoSyncEnabled) {
        mutableStateOf(initialShowManualControls || !effectiveStudioConfig.autoSyncEnabled)
    }
    var pendingDeltaMs by remember { mutableStateOf(0L) }
    val coroutineScope = rememberCoroutineScope()
    var debounceJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(effectiveStudioConfig.enabled) {
        if (!effectiveStudioConfig.enabled) {
            onClose()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            debounceJob?.cancel()
            liveAudioInjectorManager?.cancelAutoSync()
        }
    }

    BackHandler {
        debounceJob?.cancel()
        pendingDeltaMs = 0L
        liveAudioInjectorManager?.cancelAutoSync()
        onClose()
    }

    val initialFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        liveAudioInjectorManager?.refreshCommentarySourcesFromPanel(forceRefresh = true)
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
                    // LEFT SIDE: CONTROL PANEL (60% WEIGHT)
                    Column(
                        modifier = Modifier.weight(0.6f),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = effectiveStudioConfig.resolvedTitle(
                                    stringResource(R.string.match_sync_studio_title)
                                ).uppercase(),
                                color = Color(0xFF00E5FF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            val headerStatusText: String? = when {
                                activeHoldStatus != null -> activeHoldStatus
                                autoSyncState is AutoSyncUiState.Scanning -> autoSyncState.message
                                autoSyncState is AutoSyncUiState.Success -> autoSyncState.message
                                autoSyncState is AutoSyncUiState.Error -> autoSyncState.message
                                else -> null
                            }
                            val headerStatusColor: Color = when {
                                activeHoldStatus != null -> Color.Yellow
                                autoSyncState is AutoSyncUiState.Scanning -> Color(0xFF00E676)
                                autoSyncState is AutoSyncUiState.Success -> Color(0xFF00E676)
                                autoSyncState is AutoSyncUiState.Error -> Color(0xFFF472B6)
                                else -> Color.Yellow
                            }
                            if (headerStatusText != null) {
                                Text(
                                    text = headerStatusText,
                                    color = headerStatusColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }

                        // Audio Sources Chips (Clean 2 rows of 4 compact chips)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val chunkedSources = sources.chunked(4)
                            chunkedSources.forEachIndexed { rowIndex, rowSources ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (rowIndex == 0) Modifier.focusProperties { up = FocusRequester.Cancel }
                                            else Modifier
                                        ),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    rowSources.forEachIndexed { colIndex, source ->
                                        val isSelected = currentSelectedUrl == source.streamUrl
                                        val req = if (rowIndex == 0 && colIndex == 0) initialFocusRequester else remember { FocusRequester() }
                                        CompactAudioChip(
                                            text = getSourceDisplayName(source),
                                            isSelected = isSelected,
                                            focusRequester = req,
                                            onClick = { onSourceSelected(source.streamUrl) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(4 - rowSources.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // Sync Mode Selector: Auto Sync (when enabled in Control Panel) + Manual Sync
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (effectiveStudioConfig.autoSyncEnabled) {
                                val canAutoSync = currentSelectedUrl.isNotBlank() && liveAudioInjectorManager != null
                                var isAutoSyncFocused by remember { mutableStateOf(false) }
                                Surface(
                                    onClick = {
                                        if (pendingDeltaMs != 0L) {
                                            val delta = pendingDeltaMs
                                            pendingDeltaMs = 0L
                                            debounceJob?.cancel()
                                            onAdjustAudioSync(delta)
                                        }
                                        liveAudioInjectorManager?.toggleAutoSync()
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isAutoSyncFocused -> Color.White
                                        isAutoSyncScanning -> Color(0xFF00D2C4)
                                        canAutoSync -> Color(0xFF00C853)
                                        else -> Color(0x22FFFFFF)
                                    },
                                    border = BorderStroke(
                                        width = if (isAutoSyncFocused) 2.dp else 1.dp,
                                        color = when {
                                            isAutoSyncFocused -> Color.Yellow
                                            isAutoSyncScanning -> Color(0xFF00E5FF)
                                            canAutoSync -> Color(0xFF00E676)
                                            else -> Color(0x44FFFFFF)
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp)
                                        .onFocusChanged { isAutoSyncFocused = it.isFocused }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isAutoSyncScanning) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(12.dp),
                                                strokeWidth = 1.8.dp,
                                                color = if (isAutoSyncFocused) Color.Black else Color.White
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = if (isAutoSyncScanning) {
                                                stringResource(R.string.auto_sync_scanning_button)
                                            } else {
                                                stringResource(R.string.auto_sync_button)
                                            },
                                            color = when {
                                                isAutoSyncFocused -> Color.Black
                                                isAutoSyncScanning -> Color.White
                                                canAutoSync -> Color.Black
                                                else -> Color(0xAAFFFFFF)
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Black,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            var isManualSyncFocused by remember { mutableStateOf(false) }
                            val offsetSuffix = if (!showManualControls && currentDelayMs != 0L) {
                                val sign = if (currentDelayMs > 0L) "+" else ""
                                " ($sign${String.format(java.util.Locale.US, "%.1f", currentDelayMs / 1000f)}s)"
                            } else {
                                ""
                            }
                            Surface(
                                onClick = { showManualControls = !showManualControls },
                                shape = RoundedCornerShape(8.dp),
                                color = when {
                                    isManualSyncFocused -> Color.White
                                    showManualControls -> Color(0x3300E5FF)
                                    else -> Color(0xFF141A26)
                                },
                                border = BorderStroke(
                                    width = if (isManualSyncFocused || showManualControls) 1.5.dp else 1.dp,
                                    color = when {
                                        isManualSyncFocused -> Color.Yellow
                                        showManualControls -> Color(0xFF00E5FF)
                                        else -> Color(0x5500E5FF)
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(32.dp)
                                    .onFocusChanged { isManualSyncFocused = it.isFocused }
                            ) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (showManualControls) {
                                            "${stringResource(R.string.manual_sync_hide_button)} ▴"
                                        } else {
                                            "${stringResource(R.string.manual_sync_button)}$offsetSuffix ▾"
                                        },
                                        color = when {
                                            isManualSyncFocused -> Color.Black
                                            showManualControls -> Color(0xFF00E5FF)
                                            else -> Color.White
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Expandable Manual Sync Controls (Hidden by default for a clean Studio UI)
                        AnimatedVisibility(
                            visible = showManualControls,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                // Delay Controller Row (Audio +/- with 500ms step and click accumulation debounce)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF141A26), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val displayedDelayMs = currentDelayMs + pendingDeltaMs
                                    val sign = if (displayedDelayMs > 0) "+" else ""
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "$sign${String.format(java.util.Locale.US, "%.2f", displayedDelayMs / 1000f)}s (Sync Offset)",
                                            color = if (displayedDelayMs != 0L) Color(0xFF00E5FF) else Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (pendingDeltaMs != 0L) {
                                            val pendingSign = if (pendingDeltaMs > 0) "+" else ""
                                            Text(
                                                text = "($pendingSign${String.format(java.util.Locale.US, "%.1f", pendingDeltaMs / 1000f)}s)",
                                                color = Color.Yellow,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val stepMs = effectiveStudioConfig.defaultDelayStepMs.toLong()
                                        val stepSecondsLabel = formatDelayStepSeconds(stepMs)
                                        SmallStepButton(
                                            label = "- ${stepSecondsLabel}s (Delay)",
                                            onClick = {
                                                pendingDeltaMs -= stepMs
                                                debounceJob?.cancel()
                                                debounceJob = coroutineScope.launch {
                                                    delay(500)
                                                    val delta = pendingDeltaMs
                                                    pendingDeltaMs = 0L
                                                    if (delta != 0L) {
                                                        onAdjustAudioSync(delta)
                                                    }
                                                }
                                            }
                                        )
                                        SmallStepButton(
                                            label = "Reset (0s)",
                                            isHighlight = currentDelayMs != 0L || pendingDeltaMs != 0L,
                                            onClick = {
                                                debounceJob?.cancel()
                                                pendingDeltaMs = 0L
                                                onResetAudioSync()
                                            }
                                        )
                                        SmallStepButton(
                                            label = "+ ${stepSecondsLabel}s (Forward)",
                                            onClick = {
                                                pendingDeltaMs += stepMs
                                                debounceJob?.cancel()
                                                debounceJob = coroutineScope.launch {
                                                    delay(500)
                                                    val delta = pendingDeltaMs
                                                    pendingDeltaMs = 0L
                                                    if (delta != 0L) {
                                                        onAdjustAudioSync(delta)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }

                                // Hold Primary Video Stream Row (OBS Timeshift)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF141A26), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "HOLD VIDEO STREAM",
                                        color = Color(0xFF00E5FF),
                                        fontSize = 10.5.sp,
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
                                onClick = {
                                    if (pendingDeltaMs != 0L) {
                                        val delta = pendingDeltaMs
                                        pendingDeltaMs = 0L
                                        debounceJob?.cancel()
                                        onAdjustAudioSync(delta)
                                    }
                                    liveAudioInjectorManager?.cancelAutoSync()
                                    onApply()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isApplyFocused) Color.White else Color(0xFF00E5FF),
                                border = BorderStroke(
                                    width = if (isApplyFocused) 2.dp else 1.dp,
                                    color = if (isApplyFocused) Color.Yellow else Color(0xFF00E5FF)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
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
                                onClick = {
                                    debounceJob?.cancel()
                                    pendingDeltaMs = 0L
                                    liveAudioInjectorManager?.cancelAutoSync()
                                    onClose()
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isCloseFocused) Color.White else Color(0x33FFFFFF),
                                border = BorderStroke(
                                    width = if (isCloseFocused) 2.dp else 1.dp,
                                    color = if (isCloseFocused) Color.Yellow else Color(0x66FFFFFF)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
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

                    // RIGHT SIDE: ENLARGED ZOOMED PREVIEW PLAYER (40% WEIGHT, EXACT 180.dp OLD SIZE)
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
    modifier: Modifier = Modifier,
    studioConfig: BrandCommentaryStudioConfig = LocalBrandConfig.current.commentaryStudio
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
        modifier = modifier,
        studioConfig = studioConfig
    )
}

private fun formatDelayStepSeconds(stepMs: Long): String {
    val secs = stepMs / 1000f
    return when {
        stepMs % 1000L == 0L -> (stepMs / 1000L).toString()
        stepMs % 100L == 0L -> String.format(java.util.Locale.US, "%.1f", secs)
        else -> String.format(java.util.Locale.US, "%.2f", secs)
    }
}

private fun getSourceDisplayName(source: CommentaryAudioSource): String {
    return when {
        source.isDefault -> "Original"
        source.shortLabel.isNotBlank() -> source.shortLabel.trim().take(12)
        source.name.contains("beIN", ignoreCase = true) -> {
            val num = Regex("\\d+").find(source.name)?.value ?: ""
            if (num.isNotEmpty()) "beIN $num" else source.name.take(10)
        }
        source.name.contains("STARZ", ignoreCase = true) -> {
            val num = Regex("\\d+").find(source.name)?.value ?: ""
            if (num.isNotEmpty()) "STARZ $num" else source.name.take(10)
        }
        source.name.contains("SSC", ignoreCase = true) -> {
            val num = Regex("\\d+").find(source.name)?.value ?: ""
            if (num.isNotEmpty()) "SSC $num" else source.name.take(10)
        }
        else -> source.name.take(12)
    }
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
        shape = RoundedCornerShape(6.dp),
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
            .height(24.dp)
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
                fontSize = 10.sp,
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
            isHighlight -> Color(0x2E00D2C4)
            else -> Color(0xFF1F293D)
        },
        border = BorderStroke(
            width = 1.dp,
            color = when {
                isFocused -> Color.Yellow
                isHighlight -> Color(0xFF00D2C4)
                else -> Color(0x3300E5FF)
            }
        ),
        modifier = modifier
            .height(24.dp)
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
                    isHighlight -> Color(0xFF00E5FF)
                    else -> Color.White
                },
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Preview(name = "Studio - Clean (Auto / Manual Choice)", widthDp = 960, heightDp = 260, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun MatchAudioSyncStudioCleanPreview() {
    MatchAudioSyncControllerOverlay(
        currentSelectedUrl = "",
        currentDelayMs = -2500L,
        onSourceSelected = {},
        onDelayChanged = {},
        onApply = {},
        onClose = {},
        initialShowManualControls = false
    )
}

@Preview(name = "Studio - Manual Controls Expanded", widthDp = 960, heightDp = 260, showBackground = true, backgroundColor = 0xFF000000)
@Composable
private fun MatchAudioSyncStudioManualPreview() {
    MatchAudioSyncControllerOverlay(
        currentSelectedUrl = "",
        currentDelayMs = -2500L,
        onSourceSelected = {},
        onDelayChanged = {},
        onApply = {},
        onClose = {},
        initialShowManualControls = true
    )
}

/**
 * Transient, visually-invisible 16:9 TextureView host mounted ONLY for the ~3-5 second window
 * when a 5-minute periodic or post-buffer silent OCR check needs video frames from the secondary
 * commentary ExoPlayer while [MatchAudioSyncControllerDialog] is closed.
 *
 * Uses `alpha = 0.005f` (visually invisible) rather than `0f` so Android HWUI / Amlogic
 * TextureLayers continue dispatching `onFrameAvailable` updates during silent OCR capture.
 * Zero views are mounted during normal playback when `isSilentCaptureSurfaceNeeded` is false.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun SilentCommentarySyncSurface(
    liveAudioInjectorManager: com.eliteprime.app.player.LiveAudioInjectorManager,
    modifier: Modifier = Modifier
) {
    val isNeeded by liveAudioInjectorManager.isSilentCaptureSurfaceNeeded.collectAsState()
    val secondaryPlayer by liveAudioInjectorManager.secondaryPlayerFlow.collectAsState()

    if (!isNeeded || secondaryPlayer == null) return

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    DisposableEffect(liveAudioInjectorManager) {
        onDispose {
            playerViewRef?.let { view ->
                liveAudioInjectorManager.unbindSilentCaptureView(view)
            }
            playerViewRef = null
        }
    }

    Box(
        modifier = modifier
            .size(320.dp, 180.dp)
            .alpha(0.005f)
            .focusable(false)
    ) {
        AndroidView(
            factory = { ctx ->
                (android.view.LayoutInflater.from(ctx).inflate(com.eliteprime.app.R.layout.player_texture, null) as PlayerView).apply {
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                    isClickable = false
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    setKeepContentOnPlayerReset(true)
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    playerViewRef = this
                    liveAudioInjectorManager.bindSilentCaptureView(this)
                }
            },
            update = { view ->
                playerViewRef = view
                liveAudioInjectorManager.bindSilentCaptureView(view)
            },
            onRelease = { view ->
                liveAudioInjectorManager.unbindSilentCaptureView(view)
                if (playerViewRef === view) {
                    playerViewRef = null
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .focusable(false)
        )
    }
}

