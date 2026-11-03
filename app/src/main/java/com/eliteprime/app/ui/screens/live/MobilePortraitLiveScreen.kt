package com.eliteprime.app.ui.screens.live

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.ArenaBottomNavigationBar
import com.eliteprime.app.ui.components.ArenaCleanMobileTopBar
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class LiveCategory(
    val id: String,
    val name: String,
    val iconEmoji: String = "",
    val channelCount: Int,
    val channels: List<ChannelItem>
)

data class ChannelItem(
    val id: String,
    val channelNumber: String,
    val name: String,
    val quality: String = "4K UHD",
    val logoUrl: String? = null,
    val epgData: String? = null
)

fun extractResolutionBadge(channelName: String): String? {
    val regex = Regex("""\b(4K|UHD|FHD|HD|SD|RAW)\b""", RegexOption.IGNORE_CASE)
    return regex.find(channelName)?.value?.uppercase()
}

@Composable
fun MobilePortraitLiveScreen(
    viewModel: LiveViewModel = hiltViewModel(),
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val previewChannel by viewModel.previewChannel.collectAsState()
    val isPlayerPlaying by viewModel.playerEngine.isPlaying.collectAsState()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsState()
    val playerStats by viewModel.playerEngine.playerStats.collectAsState()
    val expandedCategoryIds = remember { mutableStateMapOf<String, Boolean>() }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showAudioSyncSheet by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val activity = context as? Activity
    val isTv = remember(context) { context.isTelevisionDevice() }
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    var allLiveCategories by remember { mutableStateOf<List<LiveCategory>>(emptyList()) }

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val globalMode by viewModel.globalPlayerState.mode.collectAsState()
    // Set when the user taps the fullscreen button so the lifecycle/dispose handlers below
    // don't stop the shared PlayerEngine that the fullscreen PlayerScreen is about to use.
    val openingFullscreen = remember { mutableStateOf(false) }
    fun isHandingOffToFullscreen(): Boolean =
        openingFullscreen.value || viewModel.globalPlayerState.mode.value == PlayerViewMode.FULLSCREEN

    DisposableEffect(lifecycleOwner, activity, isTv) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (!isTv && activity != null) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    viewModel.preferenceRepository.setPreferredOrientation("PORTRAIT")
                }
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                if (!isHandingOffToFullscreen()) {
                    viewModel.stopPlayback()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!isHandingOffToFullscreen()) {
                viewModel.stopPlayback()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!isTv && activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            viewModel.preferenceRepository.setPreferredOrientation("PORTRAIT")
        }
        val mapped = viewModel.getLiveCategoriesWithChannels()
        allLiveCategories = mapped
    }

    val activeChannel = previewChannel?.let {
        ChannelItem(it.id.toString(), "1", it.name)
    } ?: allLiveCategories.firstOrNull()?.channels?.firstOrNull()

    // Returning from fullscreen: PlayerViewModel enters PREVIEW mode (or HIDDEN).
    // Ensure openingFullscreen flag resets, sync current playing stream, and playback resumes if stopped.
    LaunchedEffect(globalMode) {
        if (globalMode == PlayerViewMode.PREVIEW || globalMode == PlayerViewMode.HIDDEN) {
            openingFullscreen.value = false
            val currentStreamId = viewModel.playerEngine.prepareStatus.value?.streamId
            val channel = if (currentStreamId != null) {
                viewModel.getLiveStream(currentStreamId)
            } else {
                previewChannel ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
            }
            if (channel != null) {
                if (!viewModel.playerEngine.isPlaying.value) {
                    viewModel.previewChannel(channel)
                } else if (previewChannel?.id != channel.id) {
                    viewModel.syncPlayingChannel(channel)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0E14))
    ) {
        // A. TOP LIVE PLAYER (16:9 RATIO) - REAL EXOPLAYER
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
                .clickable {
                    val stream = previewChannel
                        ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
                    if (stream != null) {
                        viewModel.previewChannel(stream)
                        openingFullscreen.value = true
                        onPlayChannelInternal(stream, onNavigate)
                    }
                }
        ) {
            // Only render the inline surface while NOT in fullscreen. In fullscreen the
            // GlobalPlayerHost owns the video surface; keeping this view bound would steal
            // the surface back (and release it on dispose), leaving the fullscreen player black.
            if (globalMode != PlayerViewMode.FULLSCREEN) {
                PlayerRenderView(
                    playerEngine = viewModel.playerEngine,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Player overlay buttons (Bottom End)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Audio Commentary Sync Button
                val isCommentaryInjecting by viewModel.isCommentaryInjecting.collectAsState()
                IconButton(
                    onClick = { showTimeshiftWelcomeStudio = true },
                    modifier = Modifier
                        .size(36.dp)
                        .background(
                            if (isCommentaryInjecting) Color(0xFF00E5FF).copy(alpha = 0.25f)
                            else Color.Black.copy(alpha = 0.5f),
                            CircleShape
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "الصوتيات والتعليق",
                        tint = if (isCommentaryInjecting) Color(0xFF00E5FF) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Fullscreen Overlay Icon
                IconButton(
                    onClick = {
                        val stream = previewChannel
                            ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
                        if (stream != null) {
                            viewModel.previewChannel(stream)
                            openingFullscreen.value = true
                            onPlayChannelInternal(stream, onNavigate)
                        }
                    },
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(Icons.Default.Fullscreen, "Fullscreen", tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }

            // B. MINI PLAYING INFO & TIMELINE BAR
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111622))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "الآن: ${activeChannel?.name ?: "اختر قناة للبث"}",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                val displayFps = if (videoFormat.frameRate > 0) videoFormat.frameRate.toInt() else 0
                val displayBitrate = if (playerStats.videoBitrate > 100_000) playerStats.videoBitrate else videoFormat.bitrate
                val bitrateText = if (displayBitrate > 0) {
                    val mbps = displayBitrate / 1_000_000f
                    if (mbps >= 1f) String.format(java.util.Locale.US, "%.1f Mbps", mbps)
                    else "${displayBitrate / 1000} Kbps"
                } else "LIVE"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // FPS Badge
                    Box(
                        modifier = Modifier
                            .background(Color(0x2600E5FF), RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0x5500E5FF), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (displayFps > 0) "FPS: $displayFps" else "FPS: --",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // BITRATE Badge
                    Box(
                        modifier = Modifier
                            .background(Color(0x2600E5FF), RoundedCornerShape(4.dp))
                            .border(1.dp, Color(0x5500E5FF), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "BITRATE: $bitrateText",
                            color = Color(0xFF00E5FF),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Resolution Badge
                    if (videoFormat.width > 0 && videoFormat.height > 0) {
                        Box(
                            modifier = Modifier
                                .background(Color(0x1AFFFFFF), RoundedCornerShape(4.dp))
                                .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${videoFormat.width}x${videoFormat.height}",
                                color = Color(0xFFA0A5B5),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // C. CATEGORY HEADER & "COLLAPSE ALL" ACTION
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        val visibleKey = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
                        val targetCatId = if (visibleKey != null && visibleKey.startsWith("cat_")) {
                            visibleKey.removePrefix("cat_")
                        } else if (visibleKey != null && visibleKey.startsWith("ch_")) {
                            val chId = visibleKey.removePrefix("ch_")
                            allLiveCategories.firstOrNull { cat -> cat.channels.any { it.id == chId } }?.id
                        } else {
                            selectedCategoryId
                        }
                        val targetIndex = if (targetCatId != null) {
                            val idx = allLiveCategories.indexOfFirst { it.id == targetCatId }
                            if (idx >= 0) idx else 0
                        } else {
                            0
                        }
                        expandedCategoryIds.clear()
                        coroutineScope.launch {
                            lazyListState.scrollToItem(targetIndex)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.UnfoldLess, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Text("طي الكل (Collapse All)", color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "الباقات والقنوات (CATEGORIES)",
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // D. EXPANDABLE ACCORDION LIST
            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allLiveCategories.forEach { category ->
                    val isExpanded = expandedCategoryIds[category.id] == true
                    val isSelected = selectedCategoryId == category.id

                    item(key = "cat_${category.id}") {
                        CategoryAccordionHeader(
                            category = category,
                            isExpanded = isExpanded,
                            isSelected = isSelected,
                            onToggle = {
                                selectedCategoryId = category.id
                                expandedCategoryIds[category.id] = !isExpanded
                            }
                        )
                    }

                    if (isExpanded) {
                        items(category.channels, key = { "ch_${it.id}" }) { channel ->
                            val isCurrentStreaming = previewChannel != null && previewChannel?.id?.toString() == channel.id
                            ChannelAccordionRow(
                                channel = channel,
                                isPlaying = isCurrentStreaming || (activeChannel?.id == channel.id && isPlayerPlaying),
                                onClick = {
                                    viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                        if (isCurrentStreaming) {
                                            openingFullscreen.value = true
                                            onPlayChannelInternal(stream, onNavigate)
                                        } else {
                                            viewModel.previewChannel(stream)
                                            viewModel.confirmChannel(stream)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        if (showTimeshiftWelcomeStudio) {
            TimeshiftWelcomeStudioDialog(
                onReady = {
                    showTimeshiftWelcomeStudio = false
                    showAudioSyncSheet = true
                },
                onDismiss = {
                    showTimeshiftWelcomeStudio = false
                }
            )
        }

        if (showAudioSyncSheet) {
            val commentarySources by viewModel.commentarySources.collectAsState()
            val currentUrl by viewModel.currentAudioSourceUrl.collectAsState()
            val audioDelayMs by viewModel.audioDelayMs.collectAsState()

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
                onApply = { showAudioSyncSheet = false },
                onClose = { showAudioSyncSheet = false }
            )
        }
    }

private fun onPlayChannelInternal(channel: LiveStream, onNavigate: (String) -> Unit) {
    onNavigate("player/${channel.id}/live/${URLEncoder.encode(channel.name, "UTF-8")}?from=live_portrait")
}

@Composable
fun CategoryAccordionHeader(
    category: LiveCategory,
    isExpanded: Boolean,
    isSelected: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) Color(0x1F00E5FF) else (if (isExpanded) Color(0xFF16222F) else Color(0xFF141923)),
        border = BorderStroke(
            width = if (isSelected || isExpanded) 1.5.dp else 1.dp,
            color = if (isSelected || isExpanded) Color(0xFF00E5FF) else Color(0x1AFFFFFF)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Category Name & Emoji
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                if (category.iconEmoji.isNotEmpty()) {
                    Text(category.iconEmoji, fontSize = 14.sp)
                }
                Text(
                    text = category.name,
                    color = if (isSelected) Color(0xFF00E5FF) else Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right: Channel Count & Expand Arrow
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${category.channelCount} قناة",
                    color = Color(0xFFA0A5B5),
                    fontSize = 11.sp
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (isSelected || isExpanded) Color(0xFF00E5FF) else Color(0x8AFFFFFF),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ChannelAccordionRow(
    channel: ChannelItem,
    isPlaying: Boolean,
    onClick: () -> Unit
) {
    val resolutionBadge = remember(channel.name) { extractResolutionBadge(channel.name) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (isPlaying) Color(0x2B00E5FF) else Color(0xFF0F131C),
        border = BorderStroke(
            width = 1.dp,
            color = if (isPlaying) Color(0xFF00E5FF) else Color(0x0FFFFFFF)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 2.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (isPlaying) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Playing",
                    tint = Color(0xFF00E5FF),
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Spacer(modifier = Modifier.width(18.dp))
            }

            Text(
                text = cleanStreamName(channel.name),
                color = if (isPlaying) Color(0xFF00E5FF) else Color.White,
                fontSize = 12.5.sp,
                fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (resolutionBadge != null) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF202736), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = resolutionBadge,
                            color = if (resolutionBadge == "4K" || resolutionBadge == "UHD") Color(0xFFFFD54F) else Color(0xFF00E5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = channel.channelNumber,
                    color = Color(0xFF8E95A5),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
