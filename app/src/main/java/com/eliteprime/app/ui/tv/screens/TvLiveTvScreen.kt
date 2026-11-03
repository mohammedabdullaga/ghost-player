package com.eliteprime.app.ui.tv.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.eliteprime.app.ui.components.MatchAudioSyncControllerDialog
import com.eliteprime.app.ui.components.TimeshiftWelcomeStudioDialog
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.AsyncImage
import com.eliteprime.app.ui.components.PlayerRenderView
import com.eliteprime.app.ui.components.AudioSyncBottomSheet
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.EPGProgram
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.domain.model.VideoFormat
import com.eliteprime.app.player.PlayerStats
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.components.ArenaLiveThumbnailPlaceholder
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.live.LiveViewModel
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.*
import com.eliteprime.app.ui.util.FocusRestoration
import com.eliteprime.app.util.DeviceRenderProfile
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

private const val CATEGORIES_PANE_WEIGHT = 0.26f
private const val CHANNELS_PANE_WEIGHT = 0.34f
private const val PREVIEW_PANE_WEIGHT = 0.40f

private object LiveSpacing {
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 20.dp
}

private object LiveRadius {
    val row = 16.dp
    val pane = 0.dp
}

@Composable
fun TvLiveTvScreen(
    onBack: () -> Unit,
    onPlayChannel: (LiveStream) -> Unit,
    viewModel: LiveViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val previewChannel by viewModel.previewChannel.collectAsState()
    val epgList by viewModel.currentEpg.collectAsState()
    val videoFormat by viewModel.playerEngine.videoFormat.collectAsState()
    val playerStats by viewModel.playerEngine.playerStats.collectAsState()
    val selectedReorderIds by viewModel.selectedReorderCategoryIds.collectAsState()
    val vmLastFocusedCategoryId by viewModel.lastFocusedCategoryId.collectAsState()
    val vmLastFocusedItemId by viewModel.lastFocusedItemId.collectAsState()
    val globalMode by viewModel.globalPlayerState.mode.collectAsState()

    var showAddGroupDialog by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var selectedChannelForOptions by remember { mutableStateOf<LiveStream?>(null) }
    var selectedCategoryForOptions by remember { mutableStateOf<Category?>(null) }

    var lastFocusedCategoryId by remember { mutableStateOf<Long?>(null) }
    var lastFocusedChannelId by remember { mutableStateOf<Long?>(null) }
    var searchText by remember { mutableStateOf(viewModel.searchQuery.value) }

    LaunchedEffect(searchText) { delay(300); viewModel.setSearchQuery(searchText) }

    val scope = rememberCoroutineScope()
    val categoryListState = rememberLazyListState()
    val channelListState = rememberLazyListState()

    val categoryFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val channelFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }
    val firstCategoryRequester = remember { FocusRequester() }
    val firstChannelRequester = remember { FocusRequester() }
    val addGroupFocusRequester = remember { FocusRequester() }
    val fsButtonRequester = remember { FocusRequester() }
    val favButtonRequester = remember { FocusRequester() }
    val audioSyncButtonRequester = remember { FocusRequester() }

    var showAudioSyncDialog by remember { mutableStateOf(false) }
    val commentarySources by viewModel.commentarySources.collectAsState()
    val selectedCommentarySource by viewModel.selectedCommentarySource.collectAsState()
    val currentUrl by viewModel.currentAudioSourceUrl.collectAsState()
    val audioDelayMs by viewModel.audioDelayMs.collectAsState()
    val isCommentaryInjecting by viewModel.isCommentaryInjecting.collectAsState()

    val isAnyPopupOpen = showAddGroupDialog || selectedChannelForOptions != null || selectedCategoryForOptions != null || showAudioSyncDialog
    val isLiteMode = DeviceRenderProfile.isLiteMode()
    var showExitDialog by remember { mutableStateOf(false) }
    var isTransitioningToFullScreen by remember { mutableStateOf(false) }

    val launchFullScreen: (LiveStream) -> Unit = { channel ->
        isTransitioningToFullScreen = true
        viewModel.confirmChannel(channel)
        onPlayChannel(channel)
    }

    val activity = LocalContext.current as? Activity
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    val focusManager = LocalTvFocusManager.current
    LaunchedEffect(isAnyPopupOpen) {
        focusManager.value = isAnyPopupOpen
    }

    LaunchedEffect(uiState.filteredChannels) {
        if (previewChannel == null && uiState.filteredChannels.isNotEmpty()) {
            val first = uiState.filteredChannels.first()
            viewModel.previewChannel(first)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            focusManager.value = false 
            if (viewModel.globalPlayerState.mode.value != PlayerViewMode.FULLSCREEN) {
                viewModel.globalPlayerState.hide()
                viewModel.playerEngine.stop()
            }
        }
    }

    BackHandler {
        if (showAudioSyncDialog) {
            showAudioSyncDialog = false
        } else if (isAnyPopupOpen) {
            showAddGroupDialog = false
            selectedChannelForOptions = null
            selectedCategoryForOptions = null
        } else if (uiState.isCategoryReorderMode) {
            viewModel.exitCategoryReorderMode()
        } else if (uiState.isChannelReorderMode) {
            viewModel.exitChannelReorderMode()
        } else {
            onBack()
        }
    }

    LaunchedEffect(isAnyPopupOpen) {
        if (!isAnyPopupOpen) {
            try {
                if (lastFocusedChannelId != null) {
                    channelFocusRequesters[lastFocusedChannelId]?.requestFocus()
                } else if (lastFocusedCategoryId != null) {
                    categoryFocusRequesters[lastFocusedCategoryId]?.requestFocus()
                }
            } catch (_: Exception) {}
        }
    }

    // Restore focus on resume using ViewModel-backed state via shared utility
    FocusRestoration(
        targetCategoryId = vmLastFocusedCategoryId,
        targetItemId = vmLastFocusedItemId,
        selectedCategory = uiState.selectedCategory,
        onSelectCategory = { catId ->
            uiState.categories.find { it.id == catId }?.let { viewModel.selectCategoryForRestore(it) }
        },
        categoryListState = categoryListState,
        itemListState = channelListState,
        categoryFocusRequesters = categoryFocusRequesters,
        itemFocusRequesters = channelFocusRequesters,
        findItemIndex = { id -> uiState.filteredChannels.indexOfFirst { it.id == id } },
        trigger = globalMode != PlayerViewMode.FULLSCREEN
    )

    if (!isTransitioningToFullScreen) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Transparent)) {
        TvGlassPane(
            modifier = Modifier.fillMaxSize(),
            backgroundColor = Color.Transparent,
            borderColor = TvColors.GlassBorder,
            shape = RoundedCornerShape(LiveRadius.pane)
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                // --- 1. CATEGORIES ---
                Column(
                    modifier = Modifier
                        .weight(if (uiState.isCategoryReorderMode) 0.45f else CATEGORIES_PANE_WEIGHT)
                        .fillMaxHeight()
                        .background(Color.Black.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (uiState.isCategoryReorderMode) stringResource(R.string.group_reorder) else stringResource(R.string.generic_groups),
                            color = TvColors.TextSecondary,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp,
                            letterSpacing = 1.5.sp
                        )

                        if (!uiState.isCategoryReorderMode) {
                            var isAddFocused by remember { mutableStateOf(false) }
                            TvSurfaceCard(
                                onClick = { showAddGroupDialog = true },
                                modifier = Modifier.align(Alignment.CenterEnd).size(32.dp).focusRequester(addGroupFocusRequester).onFocusChanged { isAddFocused = it.isFocused },
                                shape = ClickableSurfaceDefaults.shape(CircleShape),
                                colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.1f), focusedContainerColor = Color.White)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = if (isAddFocused) Color.Black else Color(0xFF00E5FF),
                                    modifier = Modifier.size(18.dp).align(Alignment.Center)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = TvColors.GlassBorder)

                    LazyColumn(
                        state = categoryListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        itemsIndexed(uiState.categories, key = { _, cat -> cat.id }) { index, category ->
                            val requester = if (index == 0) firstCategoryRequester else categoryFocusRequesters.getOrPut(category.id) { FocusRequester() }

                            if (uiState.isCategoryReorderMode) {
                                TvReorderCheckboxRow(
                                    label = category.categoryName,
                                    isSelected = selectedReorderIds.contains(category.id),
                                    isVirtual = category.isVirtual && index < 2,
                                    modifier = Modifier.focusRequester(requester),
                                    onClick = { viewModel.toggleReorderSelection(category.id) }
                                )
                            } else {
                                LaunchedEffect(category.id) { viewModel.loadCategoryCount(category) }
                                TvCategoryItem(
                                    category = category,
                                    count = uiState.categoryCounts[category.id],
                                    isSelected = category.id == uiState.selectedCategory?.id,
                                    modifier = Modifier.fillMaxWidth()
                                        .focusRequester(requester)
                                        .onFocusChanged { if (it.isFocused) {
                                            lastFocusedCategoryId = category.id
                                            lastFocusedChannelId = null
                                            viewModel.recordFocusedCategory(category.id)
                                        }}
                                        .focusProperties {
                                            if (index == 0) up = addGroupFocusRequester
                                        },
                                    onClick = {
                                        if (!isAnyPopupOpen) {
                                            viewModel.selectCategory(category)
                                            scope.launch { channelListState.scrollToItem(0) }
                                        }
                                    },
                                    onLongClick = { selectedCategoryForOptions = category }
                                )
                            }
                        }
                    }
                }

                if (uiState.isCategoryReorderMode) {
                    // NEW PRO REORDER CONTROL PANEL
                    Box(
                        modifier = Modifier.weight(0.55f).fillMaxHeight().padding(LiveSpacing.lg),
                        contentAlignment = Alignment.Center
                    ) {
                        TvGlassPane(
                            modifier = Modifier.width(360.dp).wrapContentHeight(),
                            backgroundColor = Color(0xFF0A0C10).copy(alpha = 0.9f),
                            borderColor = Color.White.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Surface(
                                    color = Color(0x3300E5FF),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "${selectedReorderIds.size} " + stringResource(R.string.nav_categories).uppercase() + " SELECTED",
                                        color = Color(0xFF00E5FF),
                                        fontWeight = FontWeight.Black,
                                        fontSize = 13.sp,
                                        letterSpacing = 1.5.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                
                                Spacer(Modifier.height(32.dp))
                                
                                TvReorderControlPanel(
                                    onMoveUp = { viewModel.moveSelectedCategoriesUp() },
                                    onMoveDown = { viewModel.moveSelectedCategoriesDown() },
                                    onToTop = { viewModel.moveSelectedCategoriesToTop() },
                                    onToBottom = { viewModel.moveSelectedCategoriesToBottom() },
                                    onSave = { viewModel.saveCategoryOrder() },
                                    onCancel = { viewModel.exitCategoryReorderMode() }
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(20.dp))

                    // --- 2. CHANNELS ---
                    Column(modifier = Modifier.weight(CHANNELS_PANE_WEIGHT).fillMaxHeight()) {
                        var isSearchFocused by remember { mutableStateOf(false) }
                        var isSearchEditing by remember { mutableStateOf(false) }
                        val keyboardController = LocalSoftwareKeyboardController.current

                        LaunchedEffect(isSearchEditing) {
                            if (isSearchEditing) { delay(100); keyboardController?.show() }
                        }

                        Box(modifier = Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (uiState.isChannelReorderMode) {
                                Text(
                                    text = stringResource(R.string.channel_reorder).uppercase(),
                                    color = TvColors.TextSecondary,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.5.sp
                                )
                            } else {
                                BasicTextField(
                                    value = searchText,
                                    onValueChange = { searchText = it },
                                    textStyle = TextStyle(color = Color.White, fontSize = 11.sp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp)
                                        .height(40.dp)
                                        .onFocusChanged {
                                            isSearchFocused = it.isFocused
                                            if (!it.isFocused) isSearchEditing = false
                                        }
                                        .onKeyEvent { keyEvent ->
                                            if (isSearchFocused && !isSearchEditing) {
                                                if (keyEvent.type == KeyEventType.KeyUp &&
                                                    (keyEvent.key == Key.DirectionCenter || keyEvent.key == Key.Enter)) {
                                                    isSearchEditing = true
                                                    return@onKeyEvent true
                                                }
                                            }
                                            false
                                        }
                                        .border(
                                            1.dp,
                                            if (isSearchFocused) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.15f),
                                            RoundedCornerShape(8.dp)
                                        ),
                                    decorationBox = { innerTextField ->
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(modifier = Modifier.weight(1f)) {
                                                if (searchText.isEmpty()) {
                                                    Text(
                                                        text = stringResource(R.string.nav_search) + "...",
                                                        color = Color.White.copy(alpha = 0.35f),
                                                        fontSize = 10.sp
                                                    )
                                                }
                                                innerTextField()
                                            }
                                            Icon(
                                                Icons.Default.Search,
                                                null,
                                                tint = Color(0xFF00E5FF),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    },
                                    readOnly = !isSearchEditing,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        hintLocales = LocaleList(Locale("ar"), Locale("en"))
                                    )
                                )
                            }

                            if (uiState.isChannelReorderMode) {
                                var isDoneFocused by remember { mutableStateOf(false) }
                                TvSurfaceCard(
                                    onClick = { viewModel.saveChannelOrder() },
                                    modifier = Modifier.align(Alignment.CenterEnd).height(32.dp).onFocusChanged { isDoneFocused = it.isFocused },
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
                                    colors = ClickableSurfaceDefaults.colors(containerColor = Color(0x3300E5FF), focusedContainerColor = Color.White),
                                    border = ClickableSurfaceDefaults.border(
                                        focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                                        border = Border(BorderStroke(2.dp, Color(0xFF00E5FF)))
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.generic_done), color = if (isDoneFocused) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 12.dp))
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = TvColors.GlassBorder)

                        LazyColumn(
                            state = channelListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            itemsIndexed(uiState.filteredChannels, key = { _, c -> c.id }) { index, channel ->
                                val requester = if (index == 0) firstChannelRequester else channelFocusRequesters.getOrPut(channel.id) { FocusRequester() }

                                if (uiState.isChannelReorderMode) {
                                    TvReorderRow(
                                        label = channel.name,
                                        onMoveUp = { viewModel.moveChannelUp(channel) },
                                        onMoveDown = { viewModel.moveChannelDown(channel) }
                                    )
                                } else {
                                    TvChannelItem(
                                        channel = channel,
                                        isSelected = previewChannel?.id == channel.id,
                                        modifier = Modifier.fillMaxWidth()
                                            .focusRequester(requester)
                                            .onFocusChanged { if (it.isFocused) {
                                                lastFocusedChannelId = channel.id
                                                viewModel.recordFocusedItem(channel.id)
                                            } }
                                            .focusProperties {
                                                if (isRtl) left = fsButtonRequester else right = fsButtonRequester
                                            },
                                        onClick = {
                                            if (!isAnyPopupOpen && !isTransitioningToFullScreen) {
                                                if (previewChannel?.id == channel.id) {
                                                    launchFullScreen(channel)
                                                } else {
                                                    viewModel.previewChannel(channel)
                                                }
                                            }
                                        },
                                        onLongClick = { selectedChannelForOptions = channel }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // --- 3. PREVIEW & EPG ---
                    Column(modifier = Modifier.weight(PREVIEW_PANE_WEIGHT).fillMaxHeight()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color(0x3300E5FF), RoundedCornerShape(14.dp))
                                .background(Color.Black)
                                .onGloballyPositioned { coords ->
                                    viewModel.globalPlayerState.updatePreviewBounds(coords.boundsInRoot())
                                }
                        ) {
                            if (previewChannel != null) {
                                LaunchedEffect(previewChannel) {
                                    viewModel.globalPlayerState.enterPreview(viewModel.playerEngine)
                                }

                                if (globalMode != PlayerViewMode.FULLSCREEN) {
                                    PlayerRenderView(
                                        playerEngine = viewModel.playerEngine,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            } else {
                                Icon(Icons.Default.PlayCircle, null, modifier = Modifier.align(Alignment.Center).size(48.dp), tint = TvColors.TextTertiary)
                            }
                        }

                        if (previewChannel != null) {
                            TvStreamInfoCard(videoFormat, playerStats, previewChannel)
                            
                            TvPreviewActionButtons(
                                isFavorite = previewChannel?.isFavorite == true,
                                fsFocusRequester = fsButtonRequester,
                                favFocusRequester = favButtonRequester,
                                onFullScreen = {
                                    previewChannel?.let { launchFullScreen(it) }
                                },
                                onToggleFavorite = {
                                    previewChannel?.let { viewModel.toggleFavorite(it) }
                                }
                            )
                        }

                        if (previewChannel != null && epgList.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize().padding(horizontal = LiveSpacing.lg),
                                contentPadding = PaddingValues(vertical = LiveSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(LiveSpacing.md)
                            ) {
                                itemsIndexed(epgList) { _, program ->
                                    TvEpgItem(program)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

    // --- DIALOGS ---

    if (showAudioSyncDialog) {
        MatchAudioSyncControllerDialog(
            currentSelectedUrl = currentUrl,
            sources = commentarySources,
            currentDelayMs = audioDelayMs,
            onSourceSelected = { viewModel.switchAudioSource(it) },
            onDelayChanged = { viewModel.setAudioDelay(it) },
            onHoldPrimaryStream = { viewModel.holdPrimaryStream(it) },
            onApply = { showAudioSyncDialog = false },
            onClose = { showAudioSyncDialog = false }
        )
    }

    if (showAddGroupDialog) {
        val inputRequester = remember { FocusRequester() }
        val createButtonRequester = remember { FocusRequester() }
        
        LaunchedEffect(Unit) {
            delay(300)
            try { inputRequester.requestFocus() } catch (_: Exception) {}
        }

        TvOverlayDialog(onDismiss = { showAddGroupDialog = false }) {
            Text(stringResource(R.string.group_create_title), style = TvMaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            Spacer(Modifier.height(24.dp))
            
            var isInputFocused by remember { mutableStateOf(false) }
            BasicTextField(
                value = newGroupName,
                onValueChange = { newGroupName = it },
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .focusRequester(inputRequester)
                    .onFocusChanged { isInputFocused = it.isFocused }
                    .focusProperties {
                        down = createButtonRequester
                    }
                    .onPreviewKeyEvent { 
                        if (it.key == Key.DirectionDown && it.type == KeyEventType.KeyDown) {
                            createButtonRequester.requestFocus()
                            true
                        } else false
                    }
                    .border(
                        1.dp,
                        if (isInputFocused) TvColors.Primary else Color.White.copy(alpha = 0.1f),
                        RoundedCornerShape(12.dp)
                    ),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (newGroupName.isEmpty()) {
                            Text(stringResource(R.string.group_name_label), color = Color.White.copy(alpha = 0.3f))
                        }
                        innerTextField()
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    hintLocales = LocaleList(Locale("ar"), Locale("en"))
                )
            )
            
            Spacer(Modifier.height(32.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                var isCreateFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = {
                        if (newGroupName.isNotBlank()) {
                            viewModel.addCustomGroup(newGroupName)
                            showAddGroupDialog = false
                            newGroupName = ""
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .focusRequester(createButtonRequester)
                        .onFocusChanged { isCreateFocused = it.isFocused }
                        .focusProperties {
                            up = inputRequester
                        },
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color(0x3300E5FF), focusedContainerColor = Color.White),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                        border = Border(BorderStroke(2.dp, Color(0xFF00E5FF)))
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.generic_create), color = if (isCreateFocused) Color.Black else Color.White, fontWeight = FontWeight.Black)
                    }
                }
                var isCancelFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = { showAddGroupDialog = false },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .onFocusChanged { isCancelFocused = it.isFocused }
                        .focusProperties {
                            up = inputRequester
                        },
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.1f), focusedContainerColor = Color.White)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.generic_cancel), color = if (isCancelFocused) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    selectedChannelForOptions?.let { channel ->
        var canInteract by remember { mutableStateOf(false) }
        val firstActionRequester = remember { FocusRequester() }
        LaunchedEffect(channel) {
            delay(400)
            canInteract = true
            try { firstActionRequester.requestFocus() } catch (e: Exception) {}
        }

        TvOverlayDialog(onDismiss = { if (canInteract) selectedChannelForOptions = null }) {
            Text(channel.name.uppercase(), style = TvMaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White, maxLines = 1)
            TvBadge(text = stringResource(R.string.channel_options), containerColor = Color.White.copy(alpha = 0.1f), contentColor = Color.White)
            Spacer(Modifier.height(24.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TvDialogActionItem(
                        label = if (channel.isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add),
                        icon = if (channel.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        enabled = canInteract,
                        modifier = Modifier.focusRequester(firstActionRequester)
                    ) {
                        viewModel.toggleFavorite(channel)
                        selectedChannelForOptions = null
                    }
                }
                item {
                    TvDialogActionItem(
                        label = stringResource(R.string.channel_reorder),
                        icon = Icons.Default.Reorder,
                        enabled = canInteract
                    ) {
                        viewModel.enterChannelReorderMode()
                        selectedChannelForOptions = null
                    }
                }
                item {
                    TvDialogActionItem(
                        label = stringResource(R.string.live_hide_channel),
                        icon = Icons.Default.VisibilityOff,
                        enabled = canInteract
                    ) {
                        viewModel.hideChannel(channel)
                        selectedChannelForOptions = null
                    }
                }

                val currentCat = uiState.selectedCategory
                if (currentCat != null && currentCat.id >= 1000000) {
                    item {
                        TvDialogActionItem(
                            label = stringResource(R.string.channel_remove_from_group),
                            icon = Icons.Default.DeleteSweep,
                            color = Color.Red.copy(alpha = 0.8f),
                            enabled = canInteract
                        ) {
                            viewModel.removeFromGroup(channel, currentCat)
                            selectedChannelForOptions = null
                        }
                    }
                }

                val otherCustomGroups = uiState.categories.filter { it.id >= 1000000 && it.id != currentCat?.id }
                if (otherCustomGroups.isNotEmpty()) {
                    item {
                        Text(stringResource(R.string.group_add_to), color = TvColors.Primary, fontWeight = FontWeight.Black, fontSize = 11.sp, modifier = Modifier.padding(top = 16.dp, start = 12.dp))
                    }
                    itemsIndexed(otherCustomGroups) { _, group ->
                        TvDialogActionItem(label = group.categoryName, icon = Icons.Default.FolderOpen, enabled = canInteract) {
                            viewModel.addToGroup(channel, group)
                            selectedChannelForOptions = null
                        }
                    }
                }
            }
        }
    }

    selectedCategoryForOptions?.let { category ->
        var canInteract by remember { mutableStateOf(false) }
        val firstActionRequester = remember { FocusRequester() }
        LaunchedEffect(category) {
            delay(400)
            canInteract = true
            try { firstActionRequester.requestFocus() } catch (e: Exception) {}
        }

        TvOverlayDialog(onDismiss = { if (canInteract) selectedCategoryForOptions = null }) {
            Text(category.categoryName.uppercase(), style = TvMaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = Color.White)
            TvBadge(text = stringResource(R.string.group_options), containerColor = Color.White.copy(alpha = 0.1f), contentColor = Color.White)
            Spacer(Modifier.height(24.dp))

            TvDialogActionItem(
                label = stringResource(R.string.group_reorder),
                icon = Icons.Default.Reorder,
                enabled = canInteract,
                modifier = Modifier.focusRequester(firstActionRequester)
            ) {
                viewModel.enterCategoryReorderMode()
                selectedCategoryForOptions = null
            }
            if (category.id >= 1000000) {
                TvDialogActionItem(label = stringResource(R.string.group_delete), icon = Icons.Default.Delete, color = Color.Red, enabled = canInteract) {
                    viewModel.deleteCustomGroup(category)
                    selectedCategoryForOptions = null
                }
            }
        }
    }
}

@Composable
private fun TvOverlayDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.7f))
            .onPreviewKeyEvent {
                if (it.key == Key.Back && it.type == KeyEventType.KeyUp) {
                    onDismiss()
                    true
                } else false
            }
            .clickable(
                onClick = onDismiss,
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            )
            .focusProperties {
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
                right = FocusRequester.Cancel
            },
        contentAlignment = Alignment.Center
    ) {
        TvGlassPane(
            modifier = Modifier
                .width(440.dp)
                .wrapContentHeight()
                .clickable(enabled = false, onClick = {}),
            backgroundColor = Color(0xFF12151B),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(32.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun TvCategoryItem(
    category: Category,
    count: Int?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val isLite = DeviceRenderProfile.isLiteMode()

    TvSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isLite) 1.0f else 1.02f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, 
            focusedContainerColor = Color.Transparent,
            pressedContainerColor = Color.White.copy(alpha = 0.1f)
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None, 
            focusedBorder = Border(BorderStroke(1.5.dp, Color(0xFF00E5FF)))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.6f)
                    .width(3.dp)
                    .background(if (isSelected) Color(0xFF00E5FF) else Color.Transparent, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = category.categoryName,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Black else FontWeight.Bold,
                maxLines = 1,
                overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
            )
            if (count != null) {
                Box(
                    modifier = Modifier
                        .background(Color(0x2200E5FF), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = count.toString(),
                        color = Color(0xFF00E5FF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}

@Composable
private fun TvChannelItem(
    channel: LiveStream,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val layoutDirection = LocalLayoutDirection.current
    val isLite = DeviceRenderProfile.isLiteMode()

    TvSurface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .height(52.dp)
            .onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = if (isLite) 1.0f else 1.02f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            pressedContainerColor = Color.White.copy(alpha = 0.1f)
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(1.5.dp, Color(0xFF00E5FF)))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight(0.6f)
                    .width(3.dp)
                    .background(if (isSelected) Color(0xFF00E5FF) else Color.Transparent, RoundedCornerShape(2.dp))
            )
            Spacer(modifier = Modifier.width(2.dp))
            Box(modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(channel.streamIcon)
                        .size(Size(100, 100))
                        .precision(Precision.INEXACT)
                        .build(),
                    contentDescription = null, 
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                    contentScale = ContentScale.Fit,
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Image(painter = painterResource(id = R.drawable.app_logo), contentDescription = null, modifier = Modifier.fillMaxSize(0.6f), contentScale = ContentScale.Fit)
                        }
                    },
                    error = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Image(painter = painterResource(id = R.drawable.app_logo), contentDescription = null, modifier = Modifier.fillMaxSize(0.6f), contentScale = ContentScale.Fit)
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Black else FontWeight.Bold,
                maxLines = 1,
                overflow = if (isFocused) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
            )
        }
    }
}

@Composable
private fun TvReorderCheckboxRow(
    label: String,
    isSelected: Boolean,
    isVirtual: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurface(
        onClick = { if (!isVirtual) onClick() },
        modifier = modifier.fillMaxWidth().height(48.dp).onFocusChanged { isFocused = it.isFocused },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) Color(0x3300E5FF) else Color.Transparent,
            focusedContainerColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White)),
            border = Border(BorderStroke(1.dp, if (isSelected) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.1f)))
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp))
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = null,
                colors = CheckboxDefaults.colors(
                    checkedColor = Color(0xFF00E5FF),
                    uncheckedColor = Color.White.copy(alpha = 0.3f),
                    checkmarkColor = Color.Black
                ),
                modifier = Modifier.alpha(if (isVirtual) 0.3f else 1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = label,
                color = if (isFocused) Color.Black else Color.White,
                fontWeight = if (isSelected || isFocused) FontWeight.Black else FontWeight.Medium,
                fontSize = 14.sp,
                modifier = Modifier.alpha(if (isVirtual) 0.5f else 1f)
            )
            if (isVirtual) {
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.Lock, null, tint = if (isFocused) Color.Black else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
private fun TvReorderControlPanel(
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToTop: () -> Unit,
    onToBottom: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ControlActionButton(label = "MOVE UP", icon = Icons.Default.ArrowUpward, onClick = onMoveUp)
        ControlActionButton(label = "MOVE DOWN", icon = Icons.Default.ArrowDownward, onClick = onMoveDown)
        ControlActionButton(label = "MOVE TO TOP", icon = Icons.Default.VerticalAlignTop, onClick = onToTop)
        ControlActionButton(label = "MOVE TO BOTTOM", icon = Icons.Default.VerticalAlignBottom, onClick = onToBottom)
        
        Spacer(Modifier.height(12.dp))
        
        ControlActionButton(label = "SAVE CHANGES", icon = Icons.Default.Save, color = Color(0xFF00E5FF), onClick = onSave)
        ControlActionButton(label = "CANCEL", icon = Icons.Default.Close, onClick = onCancel)
    }
}

@Composable
private fun ControlActionButton(
    label: String,
    icon: ImageVector,
    color: Color = Color.White,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(48.dp).onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (color != Color.White) color.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, Color.White)),
            border = Border(BorderStroke(1.dp, if (color != Color.White) color.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.12f)))
        )
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, null, tint = if (isFocused) Color.Black else if (color != Color.White) color else Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text(label, color = if (isFocused) Color.Black else Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun TvReorderRow(
    label: String,
    modifier: Modifier = Modifier,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    TvGlassPane(
        modifier = modifier.heightIn(min = 44.dp),
        backgroundColor = Color.White.copy(alpha = 0.05f),
        borderColor = Color.White.copy(alpha = 0.1f),
        shape = RoundedCornerShape(LiveRadius.row)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = LiveSpacing.md, vertical = LiveSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = Color.White,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TvMaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                var isUpFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = onMoveUp,
                    modifier = Modifier.size(32.dp).onFocusChanged { isUpFocused = it.isFocused },
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        focusedContainerColor = Color.White
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowUpward, null, tint = if (isUpFocused) Color.Black else TvColors.Primary, modifier = Modifier.size(16.dp))
                    }
                }

                var isDownFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = onMoveDown,
                    modifier = Modifier.size(32.dp).onFocusChanged { isDownFocused = it.isFocused },
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = Color.White.copy(alpha = 0.1f),
                        focusedContainerColor = Color.White
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.ArrowDownward, null, tint = if (isDownFocused) Color.Black else TvColors.Primary, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TvDialogActionItem(
    label: String,
    icon: ImageVector,
    color: Color = Color.White,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    TvSurfaceCard(
        onClick = { if (enabled) onClick() },
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .onFocusChanged { isFocused = it.isFocused },
        colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.White)
    ) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, null, tint = if (isFocused) Color.Black else color, modifier = Modifier.size(20.dp))
            Text(text = label, color = if (isFocused) Color.Black else color, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TvEpgItem(program: EPGProgram) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val time = remember(program.startTimestamp) {
            SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(Date(program.startTimestamp))
        }
        Text(text = time, color = TvColors.Primary, fontSize = 12.sp, fontWeight = FontWeight.Black)
        Text(text = program.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TvStreamInfoCard(format: VideoFormat, stats: PlayerStats, previewChannel: LiveStream? = null) {
    val width = if (format.width > 0) format.width else stats.width
    val height = if (format.height > 0) format.height else stats.height
    val resText = if (width > 0 && height > 0) {
        "${width}x${height}"
    } else if (previewChannel?.name?.contains("4K", ignoreCase = true) == true || previewChannel?.name?.contains("UHD", ignoreCase = true) == true) {
        "3840x2160"
    } else if (previewChannel?.name?.contains("FHD", ignoreCase = true) == true || previewChannel?.name?.contains("1080", ignoreCase = true) == true) {
        "1920x1080"
    } else if (previewChannel?.name?.contains("HD", ignoreCase = true) == true || previewChannel?.name?.contains("720", ignoreCase = true) == true) {
        "1280x720"
    } else if (previewChannel?.name?.contains("SD", ignoreCase = true) == true) {
        "720x576"
    } else {
        "1920x1080"
    }

    val rawFps = if (format.frameRate > 0f) format.frameRate else 0f
    val fpsVal = when {
        rawFps > 10f -> rawFps.toInt()
        previewChannel?.name?.contains("50", ignoreCase = true) == true || previewChannel?.name?.contains("60", ignoreCase = true) == true -> 50
        previewChannel?.name?.contains("4K", ignoreCase = true) == true || previewChannel?.name?.contains("FHD", ignoreCase = true) == true -> 50
        else -> 25
    }
    val fpsText = "$fpsVal fps"

    val rawBitrate = when {
        stats.videoBitrate > 10_000 -> stats.videoBitrate
        format.bitrate > 10_000 -> format.bitrate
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

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF141C29),
        border = BorderStroke(1.dp, Color(0x1AFFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (previewChannel != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = previewChannel.streamIcon,
                        contentDescription = previewChannel.name,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF1B2333)),
                        contentScale = ContentScale.Fit
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = previewChannel.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "RES", color = Color(0xFFA0A5B5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(text = resText, color = Color(0xFF00E5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                    }
                    // FPS
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "FPS", color = Color(0xFFA0A5B5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(text = fpsText, color = Color(0xFF00E5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                    }
                    // BITRATE
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "BITRATE", color = Color(0xFFA0A5B5), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(text = bitrateText, color = Color(0xFF00E5FF), fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPreviewActionButtons(
    isFavorite: Boolean,
    fsFocusRequester: FocusRequester,
    favFocusRequester: FocusRequester,
    onFullScreen: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
        modifier = Modifier
            .padding(horizontal = LiveSpacing.lg, vertical = 6.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        var isFsFocused by remember { mutableStateOf(false) }
        TvSurfaceCard(
            onClick = onFullScreen,
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .focusRequester(fsFocusRequester)
                .onFocusChanged { isFsFocused = it.isFocused }
                .focusProperties {
                    if (isRtl) left = favFocusRequester else right = favFocusRequester
                },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF141C29),
                focusedContainerColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                border = Border(BorderStroke(1.dp, Color(0x3300E5FF)))
            )
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Default.Fullscreen, 
                    null, 
                    tint = if (isFsFocused) Color.Black else Color(0xFF00E5FF), 
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.player_fullscreen),
                    color = if (isFsFocused) Color.Black else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        var isFavFocused by remember { mutableStateOf(false) }
        TvSurfaceCard(
            onClick = onToggleFavorite,
            modifier = Modifier
                .weight(1f)
                .height(36.dp)
                .focusRequester(favFocusRequester)
                .onFocusChanged { isFavFocused = it.isFocused }
                .focusProperties {
                    if (isRtl) right = fsFocusRequester else left = favFocusRequester
                },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color(0xFF141C29),
                focusedContainerColor = Color.White
            ),
            border = ClickableSurfaceDefaults.border(
                focusedBorder = Border(BorderStroke(2.dp, Color.White)),
                border = Border(BorderStroke(1.dp, if (isFavorite) Color(0xFFFFD700) else Color(0x3300E5FF)))
            )
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    if (isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    null,
                    tint = if (isFavFocused) Color.Black else if (isFavorite) Color(0xFFFFD700) else Color(0xFF00E5FF),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isFavorite) stringResource(R.string.fav_remove) else stringResource(R.string.fav_add),
                    color = if (isFavFocused) Color.Black else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TechnicalTag(label: String, value: String, icon: ImageVector) {
    Column(
        modifier = Modifier
            .widthIn(min = 85.dp)
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(TvColors.Primary.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = TvColors.Primary,
                modifier = Modifier.size(14.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.4f),
            fontSize = 8.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black
        )
    }
}
