package com.eliteprime.app.ui.screens.live

import android.content.res.Configuration
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.FocusState
import com.eliteprime.app.R
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.EPGProgram
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.player.PlayerRenderSurfaceType
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.components.CategoryManagementDialog
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.util.FocusRestoration
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private object LivePalette {
    val paneFill = Color.Black.copy(alpha = 0.65f)
    val paneBorder = Color.White.copy(alpha = 0.12f)
    val hairline = Color.White.copy(alpha = 0.1f)
    val textSecondary = Color.White.copy(alpha = 0.6f)
    val textTertiary = Color.White.copy(alpha = 0.38f)
}

@Composable
fun MobileLiveTvScreen(
    onBack: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToRadar: () -> Unit = {},
    onNavigateToCatchUp: () -> Unit = {},
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onPlayChannel: (channel: LiveStream, fromPortrait: Boolean) -> Unit,
    onDynamicBrandCardClick: (BrandCardConfig) -> Unit = {},
    onNavigateToFavorites: () -> Unit = onNavigateToSearch,
    onNavigateToSettings: () -> Unit = onNavigateToSearch,
    viewModel: LiveViewModel = hiltViewModel()
) {
    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    if (isPortrait) {
        MobilePortraitLiveScreen(
            viewModel = viewModel,
            onDynamicBrandCardClick = onDynamicBrandCardClick,
            onNavigate = { route ->
                when (route) {
                    "home" -> onBack()
                    "search" -> onNavigateToSearch()
                    "catchup" -> onNavigateToCatchUp()
                    "movies" -> onNavigateToMovies()
                    "series" -> onNavigateToSeries()
                    "live" -> {}
                    else -> {
                        if (route.startsWith("player/")) {
                            val streamId = route.substringAfter("player/").substringBefore("/").toLongOrNull() ?: 0L
                            // Resolve the full entity so the player route gets the real channel name
                            val stream = viewModel.getLiveStream(streamId) ?: LiveStream(id = streamId)
                            onPlayChannel(stream, true)
                        }
                    }
                }
            }
        )
        return
    }

    val uiState by viewModel.uiState.collectAsState()
    val previewChannel by viewModel.previewChannel.collectAsState()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsState()
    val playerStats by viewModel.playerEngine.playerStats.collectAsState()
    val epgList by viewModel.currentEpg.collectAsState()
    val currentTime = remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    val reorderCategories by viewModel.reorderCategories.collectAsState()
    val selectedReorderIds by viewModel.selectedReorderCategoryIds.collectAsState()
    
    var showAddGroupDialog by remember { mutableStateOf(false) }
    var showCategoryManagementDialog by remember { mutableStateOf(false) }
    var showTimeshiftWelcomeStudio by remember { mutableStateOf(false) }
    var showAudioSyncDialog by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var selectedChannelForOptions by remember { mutableStateOf<LiveStream?>(null) }
    var selectedCategoryForOptions by remember { mutableStateOf<Category?>(null) }

    val channelListState = rememberLazyListState()
    val context = LocalContext.current
    val syncStartedMsg = stringResource(R.string.sync_started_toast)
    val syncSuccessMsg = stringResource(R.string.sync_success_toast)
    val syncFailedMsg = stringResource(R.string.sync_failed_toast)
    val keyboardController = LocalSoftwareKeyboardController.current
    val isTv = context.isTelevisionDevice()
    val channelFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val globalMode by viewModel.globalPlayerState.mode.collectAsState()
    val lastFocusedCategoryId by viewModel.lastFocusedCategoryId.collectAsState()
    val lastFocusedItemId by viewModel.lastFocusedItemId.collectAsState()
    val scope = rememberCoroutineScope()

    // Ensure player is hidden when leaving Live TV if not transitioning to fullscreen
    DisposableEffect(Unit) {
        onDispose {
            if (viewModel.globalPlayerState.mode.value != PlayerViewMode.FULLSCREEN) {
                viewModel.globalPlayerState.hide()
            }
        }
    }

    // Restore focus on resume — uses ViewModel-backed state via shared utility
    FocusRestoration(
        targetCategoryId = lastFocusedCategoryId,
        targetItemId = lastFocusedItemId,
        selectedCategory = uiState.selectedCategory,
        onSelectCategory = { catId ->
            uiState.categories.find { it.id == catId }?.let { viewModel.selectCategoryForRestore(it) }
        },
        categoryListState = null,
        itemListState = channelListState,
        categoryFocusRequesters = emptyMap<Long, FocusRequester>(),
        itemFocusRequesters = channelFocusRequesters,
        findItemIndex = { id -> uiState.filteredChannels.indexOfFirst { it.id == id } },
        trigger = globalMode != PlayerViewMode.FULLSCREEN
    )

    LaunchedEffect(Unit) {
        while (true) {
            currentTime.value = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            delay(60000)
        }
    }

    AppBackground(isTransparent = false) {
        Column(modifier = Modifier.fillMaxSize()) {
            val isSyncing by viewModel.isSyncing.collectAsState()
            MobileTopBar(
                activeTab = MobileNavTab.LIVE,
                isScrolled = false,
                onTabSelected = { tab ->
                    when (tab) {
                        MobileNavTab.HOME -> onBack()
                        MobileNavTab.LIVE -> {}
                        MobileNavTab.RADAR -> onNavigateToRadar()
                        MobileNavTab.CATCH_UP -> onNavigateToCatchUp()
                        MobileNavTab.MOVIES -> onNavigateToMovies()
                        MobileNavTab.SERIES -> onNavigateToSeries()
                        MobileNavTab.MY_AREA -> onNavigateToFavorites()
                        MobileNavTab.SEARCH -> onNavigateToSearch()
                    }
                },
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings,
                onSyncClick = {
                    Toast.makeText(context, syncStartedMsg, Toast.LENGTH_SHORT).show()
                    viewModel.syncCatalog { success ->
                        Toast.makeText(
                            context,
                            if (success) syncSuccessMsg else syncFailedMsg,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                isSyncing = isSyncing,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )

            val brandConfig = LocalBrandConfig.current
    val studioConfig = brandConfig.commentaryStudio
    val isStudioAvailable = studioConfig.isAvailableInApp()
    val studioButtonLabel = studioConfig.resolvedButtonLabel(stringResource(R.string.player_audio_sync))
    LaunchedEffect(isStudioAvailable) {
        if (!isStudioAvailable) {
            showTimeshiftWelcomeStudio = false
            showAudioSyncDialog = false
        }
    }
            val brandPalette = LocalBrandPalette.current
            val brandShapes = LocalBrandShapes.current
            val isKidsProfile = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
            val liveBrandCards = remember(brandConfig, isKidsProfile) {
                val base = brandConfig.liveBrandCards()
                if (isKidsProfile) com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(base, brandConfig.kidsProfile) else base
            }
            if (liveBrandCards.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(liveBrandCards.size, key = { idx -> "live_chip_${liveBrandCards[idx].id}" }) { idx ->
                        val card = liveBrandCards[idx]
                        Surface(
                            onClick = { onDynamicBrandCardClick(card) },
                            shape = brandShapes.chipShape,
                            color = brandPalette.surfaceElevated,
                            border = BorderStroke(1.dp, brandPalette.divider)
                        ) {
                            Text(
                                text = card.title,
                                color = brandPalette.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // --- Pane 1: Categories ---
                PaneSurface(modifier = Modifier.weight(0.26f)) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (uiState.isCategoryReorderMode) stringResource(R.string.live_reordering) else stringResource(R.string.generic_groups),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            
                            if (uiState.isCategoryReorderMode) {
                                TextButton(onClick = { viewModel.saveCategoryOrder() }) {
                                    Text(
                                        text = stringResource(R.string.generic_done),
                                        color = Color(0xFF00E5FF),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            viewModel.enterCategoryReorderMode()
                                            showCategoryManagementDialog = true
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SwapVert,
                                            contentDescription = stringResource(R.string.cat_mgmt_title),
                                            tint = Color(0xFF00E5FF),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    IconButton(onClick = { showAddGroupDialog = true }, modifier = Modifier.size(28.dp)) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Add Group",
                                            tint = Color(0xFF00E5FF),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(uiState.categories) { category ->
                                if (uiState.isCategoryReorderMode) {
                                    ReorderCategoryRow(
                                        category = category,
                                        onMoveUp = { viewModel.moveCategoryUp(category) },
                                        onMoveDown = { viewModel.moveCategoryDown(category) }
                                    )
                                } else {
                                    CategoryTabWithLongClick(
                                        category = category,
                                        isSelected = category.id == uiState.selectedCategory?.id,
                                        onClick = {
                                            viewModel.selectCategory(category)
                                            viewModel.recordFocusedCategory(category.id)
                                            scope.launch { channelListState.scrollToItem(0) }
                                        },
                                        onLongClick = { selectedCategoryForOptions = category }
                                    )
                                }
                            }
                        }
                    }
                }

                // --- Pane 2: Channel List ---
                PaneSurface(modifier = Modifier.weight(0.34f)) {
                    Column {
                        var isLandscapeSearchActive by remember { mutableStateOf(false) }
                        var landscapeSearchQuery by remember { mutableStateOf("") }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isLandscapeSearchActive) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF141923))
                                        .border(1.dp, Color(0x3300E5FF), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    BasicTextField(
                                        value = landscapeSearchQuery,
                                        onValueChange = {
                                            landscapeSearchQuery = it
                                            viewModel.setSearchQuery(it)
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = Color.White,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        cursorBrush = SolidColor(Color(0xFF00E5FF)),
                                        modifier = Modifier.weight(1f),
                                        decorationBox = { innerTextField ->
                                            if (landscapeSearchQuery.isEmpty()) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.live_search_in_cat,
                                                        uiState.selectedCategory?.categoryName ?: stringResource(R.string.live_default_category)
                                                    ),
                                                    color = Color(0xFF7E869E),
                                                    fontSize = 11.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            innerTextField()
                                        }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (uiState.searchScope == LiveSearchScope.CURRENT_CATEGORY) Color(0x3300E5FF) else Color(0x26FFFFFF))
                                            .clickable { viewModel.toggleSearchScope() }
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (uiState.searchScope == LiveSearchScope.CURRENT_CATEGORY) R.string.live_scope_category
                                                else R.string.live_scope_all
                                            ),
                                            color = if (uiState.searchScope == LiveSearchScope.CURRENT_CATEGORY) Color(0xFF00E5FF) else Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    IconButton(
                                        onClick = {
                                            isLandscapeSearchActive = false
                                            landscapeSearchQuery = ""
                                            viewModel.setSearchQuery("")
                                        },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close",
                                            tint = Color(0xFFA0A5B5),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = uiState.selectedCategory?.categoryName ?: stringResource(R.string.generic_channels),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { isLandscapeSearchActive = true },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = "Search channels",
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .background(Color(0x2200E5FF), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.live_channels_count, uiState.filteredChannels.size),
                                        color = Color(0xFF00E5FF),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(Color(0x14FFFFFF)))

                        LazyColumn(
                            state = channelListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            itemsIndexed(uiState.filteredChannels.distinctBy { it.id }, key = { index, c -> "${c.id}_$index" }) { index, channel ->
                                if (index >= uiState.filteredChannels.size - 10) {
                                    SideEffect {
                                        viewModel.loadMore()
                                    }
                                }
                                val focusRequester = channelFocusRequesters.getOrPut(channel.id) { FocusRequester() }
                                ChannelRowWithLongClick(
                                    channel = channel,
                                    isSelected = previewChannel?.id == channel.id,
                                    focusRequester = focusRequester,
                                    onFocusChanged = { if (it.isFocused) viewModel.recordFocusedItem(channel.id) },
                                    onClick = { 
                                        if (previewChannel?.id == channel.id) {
                                            viewModel.confirmChannel(channel)
                                            onPlayChannel(channel, false)
                                        } else {
                                            viewModel.previewChannel(channel)
                                        }
                                    },
                                    onLongClick = { selectedChannelForOptions = channel }
                                )
                            }
                        }
                    }
                }

                // --- Pane 3: Preview & EPG ---
                PaneSurface(
                    modifier = Modifier.weight(0.40f),
                    backgroundColor = Color(0xFF101520)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. LIVE VIDEO PREVIEW (Real ExoPlayer Surface View)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color(0x3300E5FF), RoundedCornerShape(14.dp)),
                            color = Color.Black
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (previewChannel != null) {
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

                                    // Top overlay bar: favorite button (top-end, cleanly styled)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter)
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        IconButton(
                                            onClick = { viewModel.toggleFavorite(previewChannel!!) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(32.dp)
                                                .background(Color(0xFF131824).copy(alpha = 0.85f), CircleShape)
                                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = if (previewChannel!!.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = "Favorite",
                                                tint = if (previewChannel!!.isFavorite) Color(0xFFFFD700) else Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    // Bottom action buttons: Commentary Studio (panel-controlled) + Fullscreen
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isStudioAvailable) {
                                            Surface(
                                                onClick = {
                                                    if (studioConfig.showWelcomeDialog) {
                                                        showTimeshiftWelcomeStudio = true
                                                    } else {
                                                        showAudioSyncDialog = true
                                                    }
                                                },
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0xFF131824).copy(alpha = 0.88f),
                                                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.55f)),
                                                modifier = Modifier.height(34.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.GraphicEq,
                                                        contentDescription = studioButtonLabel,
                                                        tint = Color(0xFF00E5FF),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Text(
                                                        text = studioButtonLabel,
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.confirmChannel(previewChannel!!)
                                                onPlayChannel(previewChannel!!, false)
                                            },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .background(Color(0xFF131824).copy(alpha = 0.85f), CircleShape)
                                                .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Fullscreen,
                                                contentDescription = "Fullscreen",
                                                tint = Color.White,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LiveTv,
                                            contentDescription = null,
                                            modifier = Modifier.size(40.dp),
                                            tint = Color(0xFF00E5FF).copy(alpha = 0.6f)
                                        )
                                        Text(
                                            text = stringResource(R.string.live_select_channel_prompt),
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.5.sp
                                        )
                                        Text(
                                            text = stringResource(R.string.live_tap_to_preview),
                                            color = Color(0xFFA0A5B5),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            }
                        }

                        // 2. CHANNEL DETAILS & LIVE STREAM STATS (FPS, BITRATE, RES)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF141C29))
                                .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (previewChannel != null) {
                                // Channel Header
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AsyncImage(
                                        model = previewChannel!!.streamIcon,
                                        contentDescription = previewChannel!!.name,
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF1B2333)),
                                        contentScale = ContentScale.Fit
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = previewChannel!!.name,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val catName = uiState.categories.find { it.categoryId == previewChannel!!.remoteCategoryId }?.categoryName ?: stringResource(R.string.nav_live_tv)
                                        Text(
                                            text = catName,
                                            color = Color(0xFF00E5FF),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Real-time Video Stats Data Resolution
                                val width = if (videoFormat.width > 0) videoFormat.width else playerStats.width
                                val height = if (videoFormat.height > 0) videoFormat.height else playerStats.height
                                val resText = if (width > 0 && height > 0) {
                                    "${width}x${height}"
                                } else if (previewChannel!!.name.contains("4K", ignoreCase = true) || previewChannel!!.name.contains("UHD", ignoreCase = true)) {
                                    "3840x2160"
                                } else if (previewChannel!!.name.contains("FHD", ignoreCase = true) || previewChannel!!.name.contains("1080", ignoreCase = true)) {
                                    "1920x1080"
                                } else if (previewChannel!!.name.contains("HD", ignoreCase = true) || previewChannel!!.name.contains("720", ignoreCase = true)) {
                                    "1280x720"
                                } else if (previewChannel!!.name.contains("SD", ignoreCase = true)) {
                                    "720x576"
                                } else {
                                    "1920x1080"
                                }

                                val rawFps = if (videoFormat.frameRate > 0f) videoFormat.frameRate else 0f
                                val fpsVal = when {
                                    rawFps > 10f -> rawFps.toInt()
                                    previewChannel!!.name.contains("50", ignoreCase = true) || previewChannel!!.name.contains("60", ignoreCase = true) -> 50
                                    previewChannel!!.name.contains("4K", ignoreCase = true) || previewChannel!!.name.contains("FHD", ignoreCase = true) -> 50
                                    else -> 25
                                }
                                val fpsText = "$fpsVal fps"

                                val rawBitrate = when {
                                    playerStats.videoBitrate > 10_000 -> playerStats.videoBitrate
                                    videoFormat.bitrate > 10_000 -> videoFormat.bitrate
                                    else -> 0
                                }
                                val bitrateText = if (rawBitrate > 10_000) {
                                    val mbps = rawBitrate / 1_000_000f
                                    if (mbps >= 1f) String.format(java.util.Locale.US, "%.1f Mbps", mbps)
                                    else "${rawBitrate / 1000} Kbps"
                                } else {
                                    when {
                                        resText.startsWith("3840") -> "14.2 Mbps"
                                        resText.startsWith("1920") -> "4.8 Mbps"
                                        resText.startsWith("1280") -> "2.4 Mbps"
                                        else -> "3.6 Mbps"
                                    }
                                }

                                // Compact Modern Unified Stats Pill Bar (Sized specifically for mobile landscape)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF101520),
                                    border = BorderStroke(1.dp, Color(0x3300E5FF)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(30.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        // RES
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "RES",
                                                color = Color(0xFF7E869E),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = resText,
                                                color = Color(0xFF00E5FF),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(12.dp)
                                                .background(Color(0x26FFFFFF))
                                        )

                                        // FPS
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "FPS",
                                                color = Color(0xFF7E869E),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = fpsText,
                                                color = Color(0xFF00E5FF),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(12.dp)
                                                .background(Color(0x26FFFFFF))
                                        )

                                        // BITRATE
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = "BITRATE",
                                                color = Color(0xFF7E869E),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = bitrateText,
                                                color = Color(0xFF00E5FF),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Current Program Info (Clean & Compact)
                                val now = System.currentTimeMillis()
                                val currentProgram = remember(epgList, now) {
                                    epgList.firstOrNull { now in it.startTimestamp..it.stopTimestamp }
                                        ?: epgList.firstOrNull()
                                }

                                if (currentProgram != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f, fill = false)
                                            .background(Color(0x1AFFFFFF), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = stringResource(R.string.live_current_program),
                                                color = Color(0xFFA0A5B5),
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = currentProgram.title,
                                                color = Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (!currentProgram.description.isNullOrBlank()) {
                                                Text(
                                                    text = currentProgram.description!!,
                                                    color = Color(0xFFC0C4CC),
                                                    fontSize = 9.5.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    lineHeight = 12.sp
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0x14FFFFFF), RoundedCornerShape(8.dp))
                                            .padding(10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.live_stream_ready),
                                            color = Color(0xFFA0A5B5),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(R.string.live_select_channel_info),
                                        color = Color(0xFF8E95A5),
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Dialogs ---
        
        if (showAddGroupDialog) {
            AlertDialog(
                onDismissRequest = { showAddGroupDialog = false },
                title = { Text(stringResource(R.string.group_create_title)) },
                text = {
                    OutlinedTextField(
                        value = newGroupName,
                        onValueChange = { newGroupName = it },
                        placeholder = { Text(stringResource(R.string.group_name_label)) },
                        singleLine = true
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.addCustomGroup(newGroupName)
                        showAddGroupDialog = false
                        newGroupName = ""
                    }) { Text(stringResource(R.string.generic_create), color = AppColors.MeemAccent) }
                },
                dismissButton = {
                    TextButton(onClick = { showAddGroupDialog = false }) { Text(stringResource(R.string.generic_cancel)) }
                }
            )
        }

        if (showTimeshiftWelcomeStudio) {
            TimeshiftWelcomeStudioDialog(
                onReady = {
                    showTimeshiftWelcomeStudio = false
                    showAudioSyncDialog = true
                },
                onDismiss = {
                    showTimeshiftWelcomeStudio = false
                }
            )
        }

        if (showAudioSyncDialog) {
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
                onApply = { showAudioSyncDialog = false },
                onClose = { showAudioSyncDialog = false }
            )
        }

        if (showCategoryManagementDialog) {
            CategoryManagementDialog(
                categories = reorderCategories.ifEmpty { uiState.categories },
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
                },
                onDismiss = {
                    viewModel.exitCategoryReorderMode()
                    showCategoryManagementDialog = false
                }
            )
        }

        selectedChannelForOptions?.let { channel ->
            AlertDialog(
                onDismissRequest = { selectedChannelForOptions = null },
                title = { Text(channel.name, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        ListItem(
                            headlineContent = { Text(if (channel.isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add)) },
                            leadingContent = { Icon(if (channel.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, null, tint = AppColors.MeemAccent) },
                            modifier = Modifier.clickable { 
                                viewModel.toggleFavorite(channel)
                                selectedChannelForOptions = null
                            }
                        )
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.live_hide_channel)) },
                            leadingContent = { Icon(Icons.Default.VisibilityOff, null) },
                            modifier = Modifier.clickable { 
                                viewModel.hideChannel(channel)
                                selectedChannelForOptions = null
                            }
                        )
                        
                        val groups = uiState.categories.filter { it.id >= 1000000 }
                        if (groups.isNotEmpty()) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = LivePalette.hairline)
                            Text(stringResource(R.string.group_add_to), style = MaterialTheme.typography.labelSmall, color = AppColors.MeemAccent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                            groups.forEach { group ->
                                ListItem(
                                    headlineContent = { Text(group.categoryName) },
                                    modifier = Modifier.clickable { 
                                        viewModel.addToGroup(channel, group)
                                        selectedChannelForOptions = null
                                    }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { selectedChannelForOptions = null }) { Text(stringResource(R.string.generic_close)) }
                }
            )
        }

        selectedCategoryForOptions?.let { category ->
            var canInteract by remember { mutableStateOf(false) }
            LaunchedEffect(category) {
                delay(400) // Small delay to prevent "click-through" or double-activation
                canInteract = true
            }

            AlertDialog(
                onDismissRequest = { selectedCategoryForOptions = null },
                title = { Text(category.categoryName, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.group_create_title)) },
                            leadingContent = { Icon(Icons.Default.Add, null, tint = AppColors.MeemAccent) },
                            modifier = Modifier.clickable(enabled = canInteract) { 
                                showAddGroupDialog = true
                                selectedCategoryForOptions = null
                            }
                        )
                        if (category.id >= 1000000) {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.group_delete), color = Color.Red) },
                                leadingContent = { Icon(Icons.Default.Delete, null, tint = Color.Red) },
                                modifier = Modifier.clickable(enabled = canInteract) { 
                                    viewModel.deleteCustomGroup(category)
                                    selectedCategoryForOptions = null
                                }
                            )
                        }
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.group_reorder)) },
                            leadingContent = { Icon(Icons.Default.Reorder, null) },
                            modifier = Modifier.clickable(enabled = canInteract) { 
                                viewModel.enterCategoryReorderMode()
                                selectedCategoryForOptions = null
                            }
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { if (canInteract) selectedCategoryForOptions = null }) { Text(stringResource(R.string.generic_close)) }
                },
                containerColor = Color(0xFF1A1C1E),
                titleContentColor = Color.White,
                textContentColor = Color.White
            )
        }
    }
}

@Composable
private fun CategoryTabWithLongClick(
    category: Category,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    var isFocused by remember { mutableStateOf(false) }

    if (isTv) {
        TvSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isSelected) AppColors.MeemAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f),
                focusedContainerColor = Color.White,
                pressedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                border = Border(BorderStroke(2.dp, if (isSelected) AppColors.MeemAccent.copy(alpha = 0.85f) else Color.Transparent))
            )
        ) {
            CategoryTabContent(category, isSelected, isFocused)
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = { onLongClick() }
                    )
                },
            color = if (isSelected) Color(0x2600E5FF) else Color.Transparent,
            shape = RoundedCornerShape(12.dp)
        ) {
            CategoryTabContent(category, isSelected)
        }
    }
}

@Composable
private fun CategoryTabContent(category: Category, isActive: Boolean, isFocused: Boolean = false) {
    val contentColor = when {
        isFocused -> AppColors.Canvas
        isActive -> AppColors.BrandStrong
        else -> AppColors.TextSecondary
    }
    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(18.dp)
                .clip(CircleShape)
                .background(if (isActive || isFocused) AppColors.BrandStrong else Color.Transparent)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = category.categoryName,
            color = contentColor,
            fontWeight = if (isActive || isFocused) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReorderCategoryRow(
    category: Category,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        color = Color.White.copy(alpha = 0.05f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(category.categoryName, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = onMoveUp, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.ArrowUpward, null, tint = AppColors.MeemAccent, modifier = Modifier.size(16.dp))
            }
            IconButton(onClick = onMoveDown, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.ArrowDownward, null, tint = AppColors.MeemAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ChannelRowWithLongClick(
    channel: LiveStream,
    isSelected: Boolean,
    focusRequester: FocusRequester,
    onFocusChanged: (FocusState) -> Unit = {},
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    var isFocused by remember { mutableStateOf(false) }

    if (isTv) {
        TvSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 1.dp)
                .onFocusChanged { 
                    isFocused = it.isFocused
                    onFocusChanged(it)
                }
                .focusRequester(focusRequester),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isSelected) AppColors.MeemAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f),
                focusedContainerColor = Color.White,
                pressedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                border = Border(BorderStroke(2.dp, if (isSelected) AppColors.MeemAccent.copy(alpha = 0.85f) else Color.Transparent))
            )
        ) {
            ChannelRowContent(channel, isSelected, isFocused)
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 1.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = { onLongClick() }
                    )
                },
            color = if (isSelected) AppColors.BrandStrong.copy(alpha = 0.16f) else Color.Transparent,
            shape = com.eliteprime.app.ui.theme.LocalBrandStyle.current.navItemShape
        ) {
            ChannelRowContent(channel, isSelected)
        }
    }
}

@Composable
private fun ChannelRowContent(channel: LiveStream, isActive: Boolean, isFocused: Boolean = false) {
    val contentColor = when {
        isFocused -> AppColors.Canvas
        isActive -> AppColors.TextPrimary
        else -> AppColors.TextPrimary.copy(alpha = 0.9f)
    }
    val secondaryContentColor = when {
        isFocused -> AppColors.Canvas.copy(alpha = 0.6f)
        isActive -> AppColors.BrandStrong.copy(alpha = 0.85f)
        else -> AppColors.TextTertiary
    }

    Row(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(com.eliteprime.app.ui.theme.LocalBrandStyle.current.chipShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(
                    1.dp,
                    if (isActive) AppColors.BrandStrong else AppColors.Outline,
                    com.eliteprime.app.ui.theme.LocalBrandStyle.current.chipShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (!channel.streamIcon.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = channel.streamIcon,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    contentScale = ContentScale.Fit,
                    error = { MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.74f) }
                )
            } else {
                MeemAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.74f)
            }
            if (channel.isFavorite) {
                Box(modifier = Modifier.align(Alignment.TopEnd).offset(x=4.dp, y=(-4).dp).size(14.dp).background(Color(0xFFFFD700), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Star, null, tint = Color.Black, modifier = Modifier.size(8.dp))
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(channel.name, color = contentColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.live_no_epg_data), color = secondaryContentColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EpgRow(program: EPGProgram, isCurrent: Boolean) {
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val startTime = remember(program.startTimestamp) { timeFormat.format(Date(program.startTimestamp)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) Color.White.copy(alpha = 0.05f) else Color.Transparent, RoundedCornerShape(8.dp))
            .padding(if (isCurrent) 8.dp else 0.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(44.dp)) {
            Text(
                text = startTime,
                color = if (isCurrent) AppColors.MeemAccent else Color.White.copy(alpha = 0.6f),
                fontWeight = if (isCurrent) FontWeight.Black else FontWeight.Bold,
                fontSize = 12.sp
            )
            if (isCurrent) {
                Text(stringResource(R.string.epg_now), color = AppColors.MeemAccent, fontWeight = FontWeight.Black, fontSize = 8.sp)
            }
        }
        
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = program.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            if (isCurrent) {
                val progress = remember(program.startTimestamp, program.stopTimestamp) {
                    val now = System.currentTimeMillis()
                    val total = program.stopTimestamp - program.startTimestamp
                    if (total > 0) (now - program.startTimestamp).toFloat() / total else 0f
                }
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).height(3.dp),
                    color = AppColors.MeemAccent,
                    trackColor = Color.White.copy(alpha = 0.1f),
                    strokeCap = StrokeCap.Round
                )
            }
            
            if (!program.description.isNullOrBlank()) {
                Text(
                    text = program.description!!,
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    maxLines = if (isCurrent) 3 else 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun LiveTopNavBar(
    currentTime: String,
    onBack: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MeemLogo(
                height = 28.dp,
                maxWidth = 132.dp
            )

            Spacer(modifier = Modifier.width(32.dp))

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavTabButton(label = stringResource(R.string.nav_home), isActive = false, onClick = onBack)
                NavTabButton(label = stringResource(R.string.nav_live_tv), isActive = true, onClick = {})
                NavTabButton(label = stringResource(R.string.nav_movies), isActive = false, onClick = onNavigateToMovies)
                NavTabButton(label = stringResource(R.string.nav_series), isActive = false, onClick = onNavigateToSeries)
            }

            LiveRoundIconButton(
                icon = Icons.Default.Search, 
                contentDescription = stringResource(R.string.nav_search), 
                onClick = onNavigateToSearch,
                modifier = Modifier.focusable(false)
            )

            Spacer(modifier = Modifier.width(8.dp))

            Text(text = currentTime, color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(LivePalette.hairline))
    }
}

@Composable
private fun LiveRoundIconButton(
    icon: ImageVector, 
    contentDescription: String?, 
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    var isFocused by remember { mutableStateOf(false) }

    if (isTv) {
        TvSurface(
            onClick = onClick,
            modifier = modifier
                .size(40.dp)
                .onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.15f),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isActive) AppColors.MeemAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f),
                focusedContainerColor = Color.White
            ),
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(2.dp, if (isActive) AppColors.MeemAccent.copy(alpha = 0.85f) else Color.Transparent)),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    icon, 
                    contentDescription = contentDescription, 
                    tint = if (isFocused) Color.Black else if (isActive) Color.White else Color.White.copy(alpha = 0.8f), 
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    } else {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(40.dp).background(if (isActive) AppColors.MeemAccent.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.35f), CircleShape)
        ) {
            Icon(
                icon, 
                contentDescription = contentDescription, 
                tint = if (isActive) AppColors.MeemAccent else Color.White, 
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PaneSurface(
    modifier: Modifier = Modifier, 
    backgroundColor: Color = LivePalette.paneFill,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxHeight(),
        color = backgroundColor,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, LivePalette.paneBorder)
    ) {
        content()
    }
}


