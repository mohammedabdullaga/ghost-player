package com.eliteprime.app.ui.screens.live

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.ui.components.CategoryManagementDialog
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.util.SearchTextNormalizer
import com.eliteprime.app.ui.components.SilentCommentarySyncSurface
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import com.eliteprime.app.ui.theme.AppColors
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.player.PlayerRenderSurfaceType
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.DynamicBrandCardsRow
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.theme.LocalBrandConfig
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
    val epgData: String? = null,
    val isFavorite: Boolean = false
)

fun extractResolutionBadge(channelName: String): String? {
    val regex = Regex("""\b(4K|UHD|FHD|HD|SD|RAW)\b""", RegexOption.IGNORE_CASE)
    return regex.find(channelName)?.value?.uppercase()
}

@Composable
fun MobilePortraitLiveScreen(
    viewModel: LiveViewModel = hiltViewModel(),
    onNavigate: (String) -> Unit,
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val previewChannel by viewModel.previewChannel.collectAsState()
    val isPlayerPlaying by viewModel.playerEngine.isPlaying.collectAsState()
    val isMuted by viewModel.playerEngine.isMuted.collectAsState()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsState()
    val playerStats by viewModel.playerEngine.playerStats.collectAsState()
    val expandedCategoryIds = remember { mutableStateMapOf<String, Boolean>() }
    var selectedCategoryId by remember { mutableStateOf<String?>(null) }
    var showAudioSyncSheet by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }
    var showCategoryManagementDialog by remember { mutableStateOf(false) }

    val reorderCategories by viewModel.reorderCategories.collectAsState()
    val selectedReorderIds by viewModel.selectedReorderCategoryIds.collectAsState()

    val context = LocalContext.current
    val activity = context as? Activity
    val isTv = remember(context) { context.isTelevisionDevice() }
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    var allLiveCategories by remember { mutableStateOf<List<LiveCategory>>(emptyList()) }

    var isChannelSearchOpen by remember { mutableStateOf(false) }
    var channelSearchQuery by remember { mutableStateOf("") }
    var searchCategoryScopeId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = isChannelSearchOpen) {
        isChannelSearchOpen = false
    }

    val allUniqueChannels = remember(allLiveCategories) {
        allLiveCategories.flatMap { it.channels }.distinctBy { it.id }
    }
    val candidateChannels = remember(searchCategoryScopeId, allLiveCategories, allUniqueChannels) {
        if (searchCategoryScopeId != null) {
            allLiveCategories.firstOrNull { it.id == searchCategoryScopeId }?.channels ?: allUniqueChannels
        } else {
            allUniqueChannels
        }
    }
    val searchResults = remember(channelSearchQuery, candidateChannels) {
        if (channelSearchQuery.isBlank()) {
            candidateChannels
        } else {
            val prepared = SearchTextNormalizer.prepareQuery(channelSearchQuery)
            if (prepared.isEmpty) candidateChannels
            else candidateChannels.filter { SearchTextNormalizer.matchesQuery(it.name, prepared) }
        }
    }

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
        ChannelItem(it.id.toString(), "1", it.name, logoUrl = it.streamIcon)
    } ?: allLiveCategories.firstOrNull()?.channels?.firstOrNull()

    val allowInitialAutoPreview = remember { !viewModel.consumeSuppressAutoPreview() }

    // Returning from fullscreen: PlayerViewModel enters PREVIEW mode (or HIDDEN).
    // Ensure openingFullscreen flag resets, sync current playing stream, and playback resumes if stopped.
    // On cold-launch restore, skip auto-streaming the first channel until the user picks one.
    LaunchedEffect(globalMode) {
        if (globalMode == PlayerViewMode.PREVIEW || globalMode == PlayerViewMode.HIDDEN) {
            openingFullscreen.value = false
            val currentStreamId = viewModel.playerEngine.prepareStatus.value?.streamId
            val channel = if (currentStreamId != null) {
                viewModel.getLiveStream(currentStreamId)
            } else if (previewChannel != null || allowInitialAutoPreview) {
                previewChannel ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
            } else {
                null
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
            .background(AppColors.Canvas)
            .statusBarsPadding()
    ) {
        // A. GHOST EDITORIAL FRAMED 16:9 LIVE PREVIEW STAGE + TELEMETRY STRIP
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(20.dp),
            color = AppColors.CanvasElevated,
            border = BorderStroke(1.dp, AppColors.Outline),
            shadowElevation = 10.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                    val preferTextureViewForSync by viewModel.liveAudioInjectorManager.preferTextureViewForSync.collectAsState()
                    if (globalMode != PlayerViewMode.FULLSCREEN) {
                        PlayerRenderView(
                            playerEngine = viewModel.playerEngine,
                            surfaceType = if (preferTextureViewForSync) {
                                PlayerRenderSurfaceType.TEXTURE_VIEW
                            } else {
                                PlayerRenderSurfaceType.SURFACE_VIEW
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    SilentCommentarySyncSurface(
                        liveAudioInjectorManager = viewModel.liveAudioInjectorManager,
                        modifier = Modifier.align(Alignment.TopStart)
                    )

                    // Top-start LIVE pill
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Canvas.copy(alpha = 0.72f),
                        border = BorderStroke(0.8.dp, AppColors.Outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.Live)
                            )
                            Text(
                                text = "LIVE",
                                color = AppColors.TextPrimary,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }

                    // Bottom Scrim: Now Playing Title + Mute & Fullscreen Glass Pill Controls
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, AppColors.Canvas.copy(alpha = 0.88f))
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeChannel?.let { cleanStreamName(it.name) }
                                ?: stringResource(R.string.live_select_channel_play),
                            color = AppColors.TextPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        val portraitStudioConfig = LocalBrandConfig.current.commentaryStudio
                        val isPortraitStudioAvailable = portraitStudioConfig.isAvailableInApp()
                        val portraitStudioLabel = portraitStudioConfig.resolvedButtonLabel(
                            stringResource(R.string.player_audio_sync)
                        )
                        LaunchedEffect(isPortraitStudioAvailable) {
                            if (!isPortraitStudioAvailable) {
                                showTimeshiftWelcomeStudio = false
                                showAudioSyncSheet = false
                            }
                        }

                        if (isPortraitStudioAvailable && (previewChannel != null || activeChannel != null)) {
                            Surface(
                                onClick = {
                                    if (portraitStudioConfig.showWelcomeDialog) {
                                        showTimeshiftWelcomeStudio = true
                                    } else {
                                        showAudioSyncSheet = true
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = AppColors.CanvasElevated.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.6f)),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = portraitStudioLabel,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = portraitStudioLabel,
                                        color = AppColors.TextPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Quick Mute Pill
                        Surface(
                            onClick = { viewModel.playerEngine.toggleMute() },
                            shape = RoundedCornerShape(12.dp),
                            color = AppColors.CanvasElevated.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, AppColors.Outline),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = AppColors.TextPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Fullscreen Pill
                        Surface(
                            onClick = {
                                val stream = previewChannel
                                    ?: activeChannel?.let { ch -> viewModel.getLiveStream(ch.id.toLongOrNull() ?: 0L) }
                                if (stream != null) {
                                    viewModel.previewChannel(stream)
                                    openingFullscreen.value = true
                                    onPlayChannelInternal(stream, onNavigate)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = AppColors.BrandMuted,
                            border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.55f)),
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Fullscreen",
                                    tint = AppColors.Brand,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // B. INTEGRATED TELEMETRY STRIP
                HorizontalDivider(color = AppColors.Divider, thickness = 1.dp)
                val displayFps = if (videoFormat.frameRate > 0) videoFormat.frameRate.toInt() else 0
                val displayBitrate = if (playerStats.videoBitrate > 100_000) playerStats.videoBitrate else videoFormat.bitrate
                val bitrateText = if (displayBitrate > 0) {
                    val mbps = displayBitrate / 1_000_000f
                    if (mbps >= 1f) String.format(java.util.Locale.US, "%.1f Mbps", mbps)
                    else "${displayBitrate / 1000} Kbps"
                } else "LIVE"

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiveTelemetryPill(
                        label = if (displayFps > 0) "FPS $displayFps" else "FPS --",
                        accent = true
                    )
                    LiveTelemetryPill(
                        label = bitrateText,
                        accent = true
                    )
                    if (videoFormat.width > 0 && videoFormat.height > 0) {
                        LiveTelemetryPill(
                            label = "${videoFormat.width}×${videoFormat.height}",
                            accent = false
                        )
                    }
                }
            }
        }

        // Lower Area (Categories List + Search Popup Overlay)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // C. GHOST EDITORIAL PILL TOOLBAR (Search | Collapse All | Reorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Search Pill (Primary, flexible width)
                    Surface(
                        onClick = {
                            searchCategoryScopeId = selectedCategoryId
                            channelSearchQuery = ""
                            isChannelSearchOpen = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = AppColors.CanvasElevated,
                        border = BorderStroke(1.dp, AppColors.Outline),
                        modifier = Modifier
                            .height(38.dp)
                            .weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.live_search_channels),
                                tint = AppColors.Brand,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.live_search_channels),
                                color = AppColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // 2. Collapse All Pill
                    Surface(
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
                        shape = RoundedCornerShape(14.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(1.dp, AppColors.Outline),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.UnfoldLess,
                                contentDescription = null,
                                tint = AppColors.Brand,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.live_collapse_all),
                                color = AppColors.TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // 3. Reorder & Hide Categories Pill
                    Surface(
                        onClick = {
                            viewModel.enterCategoryReorderMode()
                            showCategoryManagementDialog = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = AppColors.BrandMuted,
                        border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.45f)),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = null,
                                tint = AppColors.Brand,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.live_reorder_hide),
                                color = AppColors.Brand,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // D. LIVE NETWORK BRAND CARDS + EXPANDABLE ACCORDION LIST
                val brandConfig = LocalBrandConfig.current
                val isKidsProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
                val liveBrandCards = remember(brandConfig, isKidsProfile) {
                    val base = brandConfig.liveBrandCards()
                    if (isKidsProfile) com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(base, brandConfig.kidsProfile) else base
                }
                LazyColumn(
                    state = lazyListState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (liveBrandCards.isNotEmpty()) {
                        item(key = "portrait_live_cf_brand_cards") {
                            DynamicBrandCardsRow(
                                cards = liveBrandCards,
                                onCardClick = onDynamicBrandCardClick,
                                title = stringResource(R.string.home_explore_by_brand),
                                isTv = false,
                                horizontalPadding = 0.dp,
                                cardWidth = 132.dp
                            )
                        }
                    }
                    allLiveCategories.distinctBy { it.id }.forEachIndexed { index, category ->
                        val isExpanded = expandedCategoryIds[category.id] == true
                        val isSelected = selectedCategoryId == category.id

                        item(key = "cat_${category.id}_$index") {
                            CategoryAccordionHeader(
                                category = category,
                                isExpanded = isExpanded,
                                isSelected = isSelected,
                                onToggle = {
                                    selectedCategoryId = category.id
                                    expandedCategoryIds[category.id] = !isExpanded
                                },
                                onSearchClick = {
                                    selectedCategoryId = category.id
                                    searchCategoryScopeId = category.id
                                    channelSearchQuery = ""
                                    isChannelSearchOpen = true
                                }
                            )
                        }

                        if (isExpanded) {
                            if (category.channels.isEmpty()) {
                                item(key = "empty_${category.id}_$index") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(if (category.id == "favorites") R.string.live_no_fav_channels else R.string.live_no_cat_channels),
                                            color = AppColors.TextTertiary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            } else {
                                items(category.channels.distinctBy { it.id }, key = { "ch_${it.id}" }) { channel ->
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
                                        },
                                        onToggleFavorite = {
                                            viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                                                viewModel.toggleFavorite(stream)
                                                coroutineScope.launch {
                                                    allLiveCategories = viewModel.getLiveCategoriesWithChannels()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // E. CHANNEL SEARCH POPUP WINDOW OVERLAY (Over categories, keeping top player 100% visible & previewing)
            if (isChannelSearchOpen) {
                val activeScopeCategory = allLiveCategories.firstOrNull { it.id == searchCategoryScopeId }
                val activeSelectedCat = allLiveCategories.firstOrNull { it.id == selectedCategoryId }

                ChannelSearchPopup(
                    searchQuery = channelSearchQuery,
                    onSearchQueryChange = { channelSearchQuery = it },
                    channels = searchResults,
                    currentlyPlayingId = previewChannel?.id?.toString() ?: activeChannel?.id,
                    scopeCategoryName = activeScopeCategory?.name,
                    onSetScopeCategory = { catId -> searchCategoryScopeId = catId },
                    availableCategoryName = activeSelectedCat?.name,
                    availableCategoryId = activeSelectedCat?.id,
                    onChannelClick = { channel ->
                        viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                            viewModel.previewChannel(stream)
                            viewModel.confirmChannel(stream)
                        }
                    },
                    onToggleFavorite = { channel ->
                        viewModel.getLiveStream(channel.id.toLongOrNull() ?: 0L)?.let { stream ->
                            viewModel.toggleFavorite(stream)
                            coroutineScope.launch {
                                allLiveCategories = viewModel.getLiveCategoriesWithChannels()
                            }
                        }
                    },
                    onClose = {
                        isChannelSearchOpen = false
                        channelSearchQuery = ""
                        searchCategoryScopeId = null
                    }
                )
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

    if (showCategoryManagementDialog) {
        CategoryManagementDialog(
            categories = reorderCategories.ifEmpty {
                allLiveCategories.map {
                    Category(id = it.id.toLongOrNull() ?: 0L, categoryName = it.name)
                }
            },
            selectedIds = selectedReorderIds,
            onToggleSelect = { viewModel.toggleReorderSelection(it) },
            onSelectAll = { viewModel.selectAllReorderCategories() },
            onClearSelect = { viewModel.clearReorderSelection() },
            onMoveUp = { viewModel.moveSelectedCategoriesUp() },
            onMoveDown = { viewModel.moveSelectedCategoriesDown() },
            onMoveToTop = { viewModel.moveSelectedCategoriesToTop() },
            onMoveToBottom = { viewModel.moveSelectedCategoriesToBottom() },
            onToggleHide = { viewModel.toggleHideSelectedCategories() },
            onToggleSingleHide = { viewModel.toggleCategoryHidden(it) },
            onSave = {
                viewModel.saveCategoryOrder()
                showCategoryManagementDialog = false
                coroutineScope.launch {
                    allLiveCategories = viewModel.getLiveCategoriesWithChannels()
                }
            },
            onDismiss = {
                viewModel.exitCategoryReorderMode()
                showCategoryManagementDialog = false
            }
        )
    }
}

@Composable
private fun LiveTelemetryPill(
    label: String,
    accent: Boolean
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (accent) AppColors.BrandMuted else AppColors.Surface,
        border = BorderStroke(
            width = 0.8.dp,
            color = if (accent) AppColors.Brand.copy(alpha = 0.40f) else AppColors.Outline
        )
    ) {
        Text(
            text = label,
            color = if (accent) AppColors.Brand else AppColors.TextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp)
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
    onToggle: () -> Unit,
    onSearchClick: (() -> Unit)? = null
) {
    val isFavorites = category.id == "favorites" || category.id == "-1" || category.name.contains("مفضل", ignoreCase = true)
    val isActive = isSelected || isExpanded
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(200),
        label = "catChevronRotation"
    )

    val containerBrush = when {
        isFavorites && isActive -> Brush.horizontalGradient(
            listOf(AppColors.Live.copy(alpha = 0.22f), AppColors.CanvasElevated)
        )
        isFavorites -> Brush.horizontalGradient(
            listOf(AppColors.Live.copy(alpha = 0.11f), AppColors.CanvasElevated)
        )
        isActive -> Brush.horizontalGradient(
            listOf(AppColors.Brand.copy(alpha = 0.18f), AppColors.CanvasElevated)
        )
        else -> Brush.horizontalGradient(
            listOf(AppColors.CanvasElevated, AppColors.CanvasElevated)
        )
    }

    val borderColor = when {
        isFavorites && isActive -> AppColors.Live
        isFavorites -> AppColors.Live.copy(alpha = 0.40f)
        isActive -> AppColors.Brand.copy(alpha = 0.65f)
        else -> AppColors.Outline
    }

    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(if (isActive || isFavorites) 1.2.dp else 0.9.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(containerBrush)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            // Leading Category Icon Tile
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when {
                            isFavorites -> AppColors.Live.copy(alpha = 0.16f)
                            isActive -> AppColors.BrandMuted
                            else -> AppColors.Surface
                        }
                    )
                    .border(
                        width = 0.85.dp,
                        color = when {
                            isFavorites -> AppColors.Live.copy(alpha = 0.45f)
                            isActive -> AppColors.Brand.copy(alpha = 0.50f)
                            else -> AppColors.Outline
                        },
                        shape = RoundedCornerShape(11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isFavorites -> Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = stringResource(R.string.nav_favorites),
                        tint = AppColors.Live,
                        modifier = Modifier.size(18.dp)
                    )
                    category.iconEmoji.isNotEmpty() -> Text(
                        text = category.iconEmoji,
                        fontSize = 16.sp
                    )
                    else -> Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = if (isActive) AppColors.Brand else AppColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Middle: Category Title + Subtitle Count
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = category.name,
                    color = if (isFavorites) AppColors.Live else AppColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.live_channels_count, category.channelCount),
                    color = when {
                        isFavorites -> AppColors.Live.copy(alpha = 0.80f)
                        isActive -> AppColors.Brand
                        else -> AppColors.TextTertiary
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            // Trailing: In-Category Search Pill + Animated Expand Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onSearchClick != null && isExpanded) {
                    Surface(
                        onClick = onSearchClick,
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.45f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = stringResource(R.string.live_search_in_this_cat),
                                tint = AppColors.Brand,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isFavorites && isExpanded -> AppColors.Live.copy(alpha = 0.22f)
                                isExpanded -> AppColors.BrandMuted
                                else -> AppColors.Surface
                            }
                        )
                        .border(
                            0.8.dp,
                            when {
                                isFavorites && isExpanded -> AppColors.Live.copy(alpha = 0.55f)
                                isExpanded -> AppColors.Brand.copy(alpha = 0.55f)
                                else -> AppColors.Outline
                            },
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = when {
                            isFavorites -> AppColors.Live
                            isActive -> AppColors.Brand
                            else -> AppColors.TextSecondary
                        },
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
        }
    }
}

@Composable
fun ChannelAccordionRow(
    channel: ChannelItem,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null
) {
    val resolutionBadge = remember(channel.name) { extractResolutionBadge(channel.name) }
    val cleanTitle = remember(channel.name) { cleanStreamName(channel.name).ifBlank { channel.name } }

    val rowBrush = if (isPlaying) {
        Brush.horizontalGradient(
            listOf(AppColors.Brand.copy(alpha = 0.20f), AppColors.CanvasElevated)
        )
    } else {
        Brush.horizontalGradient(
            listOf(Color(0xFF101520), Color(0xFF131926))
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(
            width = if (isPlaying) 1.3.dp else 0.85.dp,
            color = if (isPlaying) AppColors.Brand else AppColors.Outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(rowBrush)
                .padding(start = 8.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Left Vertical Status Accent Bar
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (isPlaying) AppColors.Brand else AppColors.Outline
                    )
            )

            // Large Framed Broadcaster Logo Stage
            Box(
                modifier = Modifier
                    .size(width = 50.dp, height = 44.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF232C3F), Color(0xFF141A26))
                        )
                    )
                    .border(
                        width = if (isPlaying) 1.1.dp else 0.75.dp,
                        color = if (isPlaying) AppColors.Brand.copy(alpha = 0.75f) else AppColors.Outline,
                        shape = RoundedCornerShape(11.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!channel.logoUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        loading = {
                            MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.68f)
                        },
                        error = {
                            MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.68f)
                        }
                    )
                } else {
                    MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.68f)
                }
            }

            // Middle: 2-Line Broadcast Channel Title & Metadata Strip
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = cleanTitle,
                    color = if (isPlaying) AppColors.BrandStrong else AppColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = if (isPlaying) FontWeight.ExtraBold else FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Channel Number Pill
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(0.7.dp, AppColors.Outline)
                    ) {
                        Text(
                            text = "#${channel.channelNumber}",
                            color = AppColors.TextTertiary,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                        )
                    }

                    // Quality / Resolution Pill
                    if (resolutionBadge != null) {
                        val isUhd = resolutionBadge == "4K" || resolutionBadge == "UHD"
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isUhd) AppColors.Gold.copy(alpha = 0.16f) else AppColors.BrandMuted,
                            border = BorderStroke(
                                0.75.dp,
                                if (isUhd) AppColors.Gold.copy(alpha = 0.45f) else AppColors.Brand.copy(alpha = 0.40f)
                            )
                        ) {
                            Text(
                                text = resolutionBadge,
                                color = if (isUhd) AppColors.Gold else AppColors.Brand,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 1.5.dp)
                            )
                        }
                    }

                    // Active LIVE indicator pill
                    if (isPlaying) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AppColors.Live.copy(alpha = 0.16f),
                            border = BorderStroke(0.75.dp, AppColors.Live.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.5.dp, vertical = 1.5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(AppColors.Live)
                                )
                                Text(
                                    text = "LIVE",
                                    color = AppColors.Live,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.4.sp
                                )
                            }
                        }
                    }
                }
            }

            // Trailing: Favorite Pill + Play / Fullscreen Cue Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onToggleFavorite != null) {
                    Surface(
                        onClick = onToggleFavorite,
                        shape = RoundedCornerShape(10.dp),
                        color = if (channel.isFavorite) AppColors.Live.copy(alpha = 0.14f) else AppColors.Surface,
                        border = BorderStroke(
                            0.8.dp,
                            if (channel.isFavorite) AppColors.Live.copy(alpha = 0.42f) else AppColors.Outline
                        ),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (channel.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = stringResource(R.string.nav_favorites),
                                tint = if (channel.isFavorite) AppColors.Live else AppColors.TextTertiary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPlaying) AppColors.Brand else AppColors.Surface)
                        .border(
                            0.8.dp,
                            if (isPlaying) AppColors.Brand else AppColors.Outline,
                            RoundedCornerShape(10.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Fullscreen else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Fullscreen" else "Play",
                        tint = if (isPlaying) AppColors.Canvas else AppColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChannelSearchPopup(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    channels: List<ChannelItem>,
    currentlyPlayingId: String?,
    scopeCategoryName: String?,
    onSetScopeCategory: (String?) -> Unit,
    availableCategoryName: String?,
    availableCategoryId: String?,
    onChannelClick: (ChannelItem) -> Unit,
    onToggleFavorite: (ChannelItem) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.40f)),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
        ) {
            // Header: Ghost Search Pill & Close Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppColors.Surface)
                        .border(1.dp, AppColors.Outline, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = AppColors.Brand,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (scopeCategoryName != null) stringResource(R.string.live_search_in_cat_prefix, scopeCategoryName)
                                else stringResource(R.string.live_search_any_channel),
                                color = AppColors.TextTertiary,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = AppColors.TextPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(AppColors.Brand),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.action_clear),
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                Surface(
                    onClick = onClose,
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = BorderStroke(1.dp, AppColors.Outline),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.live_close_search),
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Filter Scope Pills (Category vs All Channels)
            val effectiveTargetCatName = scopeCategoryName ?: availableCategoryName

            if (effectiveTargetCatName != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val catSelected = scopeCategoryName != null
                    Surface(
                        onClick = {
                            if (scopeCategoryName == null && availableCategoryId != null) {
                                onSetScopeCategory(availableCategoryId)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (catSelected) AppColors.BrandMuted else AppColors.Surface,
                        border = BorderStroke(1.dp, if (catSelected) AppColors.Brand else AppColors.Outline)
                    ) {
                        Text(
                            text = stringResource(R.string.live_cat_prefix, effectiveTargetCatName),
                            color = if (catSelected) AppColors.Brand else AppColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    val allSelected = scopeCategoryName == null
                    Surface(
                        onClick = { onSetScopeCategory(null) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (allSelected) AppColors.BrandMuted else AppColors.Surface,
                        border = BorderStroke(1.dp, if (allSelected) AppColors.Brand else AppColors.Outline)
                    ) {
                        Text(
                            text = stringResource(R.string.live_all_channels),
                            color = if (allSelected) AppColors.Brand else AppColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Sub-header: Results counter and helper text
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.live_tap_preview_above),
                    color = AppColors.TextTertiary,
                    fontSize = 10.5.sp,
                    modifier = Modifier.weight(1f, fill = false),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.BrandMuted,
                    border = BorderStroke(0.8.dp, AppColors.Brand.copy(alpha = 0.40f))
                ) {
                    Text(
                        text = stringResource(R.string.live_channels_count, channels.size),
                        color = AppColors.Brand,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = AppColors.Divider, thickness = 1.dp)
            Spacer(Modifier.height(8.dp))

            // Results List
            if (channels.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 40.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = AppColors.TextTertiary,
                            modifier = Modifier.size(38.dp)
                        )
                        Text(
                            text = stringResource(R.string.live_no_matching_results),
                            color = AppColors.TextSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(channels, key = { "search_ch_${it.id}" }) { channel ->
                        val isPlaying = currentlyPlayingId == channel.id
                        ChannelAccordionRow(
                            channel = channel,
                            isPlaying = isPlaying,
                            onClick = { onChannelClick(channel) },
                            onToggleFavorite = { onToggleFavorite(channel) }
                        )
                    }
                }
            }
        }
    }
}
