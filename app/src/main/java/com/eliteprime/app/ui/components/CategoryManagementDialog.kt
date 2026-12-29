package com.eliteprime.app.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.repository.CategoryContentType
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object CatMgmtTheme {
    val PanelTop: Color get() = com.eliteprime.app.ui.theme.AppColors.CanvasElevated
    val PanelBottom: Color get() = com.eliteprime.app.ui.theme.AppColors.Canvas
    val ListSurface: Color get() = com.eliteprime.app.ui.theme.AppColors.Canvas
    val ControlPanel: Color get() = com.eliteprime.app.ui.theme.AppColors.Surface
    val TabBarBg: Color get() = com.eliteprime.app.ui.theme.AppColors.Canvas
    val PrimaryTeal: Color get() = com.eliteprime.app.ui.theme.AppColors.Brand
    val AccentCyan: Color get() = com.eliteprime.app.ui.theme.AppColors.BrandStrong
    val VisibleGreen: Color get() = com.eliteprime.app.ui.theme.AppColors.Success
    val HiddenRed = Color(0xFFEF5350)
    val TextWhite: Color get() = com.eliteprime.app.ui.theme.AppColors.TextPrimary
    val TextMuted: Color get() = com.eliteprime.app.ui.theme.AppColors.TextSecondary
}

@Composable
fun CategoryManagementDialog(
    categories: List<Category>,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelect: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onMoveToTop: () -> Unit,
    onMoveToBottom: () -> Unit,
    onToggleHide: () -> Unit,
    onToggleSingleHide: (Category) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    activeContentTab: CategoryContentType? = null,
    onSelectContentTab: ((CategoryContentType) -> Unit)? = null
) {
    val isTv = LocalContext.current.isTelevisionDevice()
    val configuration = LocalConfiguration.current
    val isPortrait = !isTv && configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    var focusedCategoryId by remember { mutableStateOf<Long?>(null) }
    var isActionToolbarFocused by remember { mutableStateOf(false) }
    val actionFocusRequester = remember { FocusRequester() }
    val firstTabFocusRequester = remember { FocusRequester() }
    val rowFocusRequesters = remember { mutableMapOf<Long, FocusRequester>() }

    val hiddenCount = remember(categories) { categories.count { !it.isVirtual && it.isHidden } }
    val editableCount = remember(categories) { categories.count { !it.isVirtual } }

    fun returnFocusToList() {
        val targetId = focusedCategoryId?.takeIf { id -> categories.any { it.id == id } }
            ?: categories.firstOrNull { !it.isVirtual }?.id
            ?: categories.firstOrNull()?.id
        if (targetId == null) {
            if (activeContentTab != null && onSelectContentTab != null) {
                runCatching { firstTabFocusRequester.requestFocus() }
            }
            return
        }
        val targetIndex = categories.indexOfFirst { it.id == targetId }.coerceAtLeast(0)
        scope.launch {
            val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (targetIndex !in visibleIndices) {
                listState.scrollToItem(targetIndex)
            }
            delay(40)
            isActionToolbarFocused = false
            runCatching { rowFocusRequesters[targetId]?.requestFocus() }
        }
    }

    // Convenience on TV: if user navigates directly to Controls and hits Move/Hide with nothing checked,
    // automatically target the category row they were focused on.
    fun runWithSelectionFallback(action: () -> Unit) {
        if (selectedIds.isEmpty() && focusedCategoryId != null) {
            val focusedCat = categories.find { it.id == focusedCategoryId }
            if (focusedCat != null && !focusedCat.isVirtual) {
                onToggleSelect(focusedCat.id)
            }
        }
        action()
    }

    // Initial TV focus placement when dialog opens
    LaunchedEffect(isTv) {
        if (isTv) {
            delay(140)
            val initialId = categories.firstOrNull { !it.isVirtual }?.id ?: categories.firstOrNull()?.id
            if (initialId != null) {
                focusedCategoryId = initialId
                runCatching { rowFocusRequesters[initialId]?.requestFocus() }
            } else if (activeContentTab != null && onSelectContentTab != null) {
                runCatching { firstTabFocusRequester.requestFocus() }
            } else {
                runCatching { actionFocusRequester.requestFocus() }
            }
        }
    }

    BackHandler {
        if (selectedIds.isNotEmpty()) {
            onClearSelect()
            if (isTv) returnFocusToList()
        } else if (isTv && isActionToolbarFocused) {
            returnFocusToList()
        } else {
            onSave()
        }
    }

    val panelBrush = remember {
        Brush.verticalGradient(listOf(CatMgmtTheme.PanelTop, CatMgmtTheme.PanelBottom))
    }

    Dialog(
        onDismissRequest = { onSave() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isTv) 0.92f else if (isPortrait) 0.96f else 0.95f)
                .fillMaxHeight(if (isTv) 0.90f else if (isPortrait) 0.94f else 0.92f),
            shape = RoundedCornerShape(if (isTv) 22.dp else 20.dp),
            color = Color.Transparent,
            border = BorderStroke(1.2.dp, CatMgmtTheme.AccentCyan.copy(alpha = 0.35f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(panelBrush)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = if (isPortrait) 14.dp else 18.dp,
                            vertical = if (isPortrait) 14.dp else 14.dp
                        )
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f, fill = false),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isTv) {
                                var isBackFocused by remember { mutableStateOf(false) }
                                TvSurface(
                                    onClick = onSave,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .onFocusChanged { isBackFocused = it.isFocused },
                                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                    colors = ClickableSurfaceDefaults.colors(
                                        containerColor = Color(0x1A00E5FF),
                                        focusedContainerColor = CatMgmtTheme.PrimaryTeal
                                    ),
                                    border = ClickableSurfaceDefaults.border(
                                        border = Border(BorderStroke(1.dp, Color(0x4000E5FF))),
                                        focusedBorder = Border(BorderStroke(2.dp, Color.White))
                                    )
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = stringResource(R.string.cat_mgmt_back_save),
                                            tint = if (isBackFocused) Color(0xFF080B11) else CatMgmtTheme.AccentCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = onSave,
                                    modifier = Modifier
                                        .size(if (isPortrait) 36.dp else 38.dp)
                                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.cat_mgmt_back_save),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(if (isPortrait) 34.dp else 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CatMgmtTheme.PrimaryTeal.copy(alpha = 0.16f))
                                    .border(1.dp, CatMgmtTheme.AccentCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapVert,
                                    contentDescription = null,
                                    tint = CatMgmtTheme.PrimaryTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column {
                                Text(
                                    text = stringResource(R.string.cat_mgmt_title),
                                    color = CatMgmtTheme.TextWhite,
                                    fontSize = if (isTv) 17.sp else if (isPortrait) 15.sp else 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(
                                        when {
                                            isTv -> R.string.cat_mgmt_tv_hint
                                            isPortrait -> R.string.cat_mgmt_subtitle_portrait
                                            else -> R.string.cat_mgmt_subtitle_landscape
                                        }
                                    ),
                                    color = CatMgmtTheme.TextMuted,
                                    fontSize = if (isTv) 11.5.sp else 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (hiddenCount > 0) {
                                Surface(
                                    color = CatMgmtTheme.HiddenRed.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, CatMgmtTheme.HiddenRed.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = stringResource(R.string.cat_mgmt_hidden_count, hiddenCount),
                                        color = CatMgmtTheme.HiddenRed,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Surface(
                                color = if (selectedIds.isNotEmpty()) CatMgmtTheme.PrimaryTeal.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedIds.isNotEmpty()) CatMgmtTheme.PrimaryTeal.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f)
                                )
                            ) {
                                Text(
                                    text = if (selectedIds.isNotEmpty()) {
                                        stringResource(R.string.cat_mgmt_selected_count, selectedIds.size)
                                    } else {
                                        stringResource(R.string.cat_mgmt_none_selected)
                                    },
                                    color = if (selectedIds.isNotEmpty()) CatMgmtTheme.AccentCyan else CatMgmtTheme.TextMuted,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (isPortrait) 10.5.sp else 11.5.sp,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                    // Content Type Tabs (Live TV / Movies / Series) when opened from Settings
                    if (activeContentTab != null && onSelectContentTab != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = CatMgmtTheme.TabBarBg,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val tabs = listOf(
                                    Triple(CategoryContentType.LIVE, R.string.nav_live_tv, Icons.Default.LiveTv),
                                    Triple(CategoryContentType.MOVIE, R.string.nav_movies, Icons.Default.Movie),
                                    Triple(CategoryContentType.SERIES, R.string.nav_series, Icons.Default.Tv)
                                )
                                tabs.forEachIndexed { index, (tabType, labelRes, icon) ->
                                    val isActive = activeContentTab == tabType
                                    val tabModifier = if (index == 0) {
                                        Modifier
                                            .weight(1f)
                                            .focusRequester(firstTabFocusRequester)
                                    } else {
                                        Modifier.weight(1f)
                                    }
                                    ContentTypeTabItem(
                                        label = stringResource(labelRes),
                                        icon = icon,
                                        isActive = isActive,
                                        isTv = isTv,
                                        isPortrait = isPortrait,
                                        modifier = tabModifier,
                                        onClick = {
                                            onSelectContentTab(tabType)
                                            focusedCategoryId = null
                                            scope.launch { listState.scrollToItem(0) }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (isPortrait) {
                        // Mobile Portrait Layout
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactActionButton(label = stringResource(R.string.cat_mgmt_up), icon = Icons.Default.ArrowUpward, onClick = onMoveUp)
                                CompactActionButton(label = stringResource(R.string.cat_mgmt_down), icon = Icons.Default.ArrowDownward, onClick = onMoveDown)
                                CompactActionButton(label = stringResource(R.string.cat_mgmt_top), icon = Icons.Default.VerticalAlignTop, onClick = onMoveToTop)
                                CompactActionButton(label = stringResource(R.string.cat_mgmt_bottom), icon = Icons.Default.VerticalAlignBottom, onClick = onMoveToBottom)
                                CompactActionButton(label = stringResource(R.string.cat_mgmt_hide_show), icon = Icons.Default.VisibilityOff, onClick = onToggleHide)
                                CompactActionButton(
                                    label = stringResource(if (selectedIds.isEmpty()) R.string.cat_mgmt_select_all else R.string.cat_mgmt_deselect_all),
                                    icon = if (selectedIds.isEmpty()) Icons.Default.SelectAll else Icons.Default.Deselect,
                                    onClick = { if (selectedIds.isEmpty()) onSelectAll() else onClearSelect() }
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                color = CatMgmtTheme.ListSurface,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                            ) {
                                if (categories.isEmpty()) {
                                    EmptyCategoriesState()
                                } else {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        itemsIndexed(categories, key = { _, cat -> "cat_reorder_${cat.type}_${cat.id}" }) { index, category ->
                                            val isSelected = category.id in selectedIds
                                            val isVirtual = category.isVirtual

                                            CategoryRowItem(
                                                category = category,
                                                index = index,
                                                isSelected = isSelected,
                                                isTv = false,
                                                isRtl = isRtl,
                                                onFocusChanged = {},
                                                onToggleSelect = {
                                                    if (!isVirtual) onToggleSelect(category.id)
                                                },
                                                onToggleHide = {
                                                    if (!isVirtual) onToggleSingleHide(category)
                                                },
                                                onNavigateToActions = {}
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onSave,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CatMgmtTheme.PrimaryTeal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, tint = Color(0xFF080B11), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.cat_mgmt_save_back), color = Color(0xFF080B11), fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = onDismiss,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier.height(42.dp)
                                ) {
                                    Text(stringResource(R.string.generic_cancel), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    } else {
                        // Landscape / TV Two-Pane Layout
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Left: Reorderable Categories List
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                color = CatMgmtTheme.ListSurface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                            ) {
                                if (categories.isEmpty()) {
                                    EmptyCategoriesState()
                                } else {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        itemsIndexed(categories, key = { _, cat -> "cat_reorder_${cat.type}_${cat.id}" }) { index, category ->
                                            val isSelected = category.id in selectedIds
                                            val isVirtual = category.isVirtual
                                            val rowRequester = rowFocusRequesters.getOrPut(category.id) { FocusRequester() }

                                            CategoryRowItem(
                                                category = category,
                                                index = index,
                                                isSelected = isSelected,
                                                isTv = isTv,
                                                isRtl = isRtl,
                                                modifier = Modifier.focusRequester(rowRequester),
                                                onFocusChanged = { focused ->
                                                    if (focused) {
                                                        focusedCategoryId = category.id
                                                        isActionToolbarFocused = false
                                                    }
                                                },
                                                onToggleSelect = {
                                                    if (!isVirtual) onToggleSelect(category.id)
                                                },
                                                onToggleHide = {
                                                    if (!isVirtual) onToggleSingleHide(category)
                                                },
                                                onNavigateToActions = {
                                                    runCatching { actionFocusRequester.requestFocus() }
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            // Right: Compact Modern Controls Panel (all options visible, scroll-safe)
                            Surface(
                                modifier = Modifier
                                    .width(if (isTv) 276.dp else 224.dp)
                                    .fillMaxHeight(),
                                color = CatMgmtTheme.ControlPanel,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = stringResource(R.string.cat_mgmt_controls).uppercase(),
                                            color = CatMgmtTheme.AccentCyan,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.8.sp
                                        )
                                        Text(
                                            text = "$editableCount",
                                            color = CatMgmtTheme.TextMuted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    // 2-Column Directional Grid: Up / Down
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CategoryActionButton(
                                            label = stringResource(R.string.cat_mgmt_up),
                                            icon = Icons.Default.ArrowUpward,
                                            variant = ActionButtonVariant.DEFAULT,
                                            isRtl = isRtl,
                                            allowReturnOnHorizontalEdge = true,
                                            modifier = Modifier
                                                .weight(1f)
                                                .focusRequester(actionFocusRequester),
                                            onFocused = { isActionToolbarFocused = true },
                                            onNavigateToList = { returnFocusToList() },
                                            onBack = {
                                                if (selectedIds.isNotEmpty()) onClearSelect()
                                                returnFocusToList()
                                            },
                                            onClick = { runWithSelectionFallback(onMoveUp) }
                                        )

                                        CategoryActionButton(
                                            label = stringResource(R.string.cat_mgmt_down),
                                            icon = Icons.Default.ArrowDownward,
                                            variant = ActionButtonVariant.DEFAULT,
                                            isRtl = isRtl,
                                            allowReturnOnHorizontalEdge = false,
                                            modifier = Modifier.weight(1f),
                                            onFocused = { isActionToolbarFocused = true },
                                            onNavigateToList = { returnFocusToList() },
                                            onBack = {
                                                if (selectedIds.isNotEmpty()) onClearSelect()
                                                returnFocusToList()
                                            },
                                            onClick = { runWithSelectionFallback(onMoveDown) }
                                        )
                                    }

                                    // 2-Column Directional Grid: Top / Bottom
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CategoryActionButton(
                                            label = stringResource(R.string.cat_mgmt_top),
                                            icon = Icons.Default.VerticalAlignTop,
                                            variant = ActionButtonVariant.DEFAULT,
                                            isRtl = isRtl,
                                            allowReturnOnHorizontalEdge = true,
                                            modifier = Modifier.weight(1f),
                                            onFocused = { isActionToolbarFocused = true },
                                            onNavigateToList = { returnFocusToList() },
                                            onBack = {
                                                if (selectedIds.isNotEmpty()) onClearSelect()
                                                returnFocusToList()
                                            },
                                            onClick = { runWithSelectionFallback(onMoveToTop) }
                                        )

                                        CategoryActionButton(
                                            label = stringResource(R.string.cat_mgmt_bottom),
                                            icon = Icons.Default.VerticalAlignBottom,
                                            variant = ActionButtonVariant.DEFAULT,
                                            isRtl = isRtl,
                                            allowReturnOnHorizontalEdge = false,
                                            modifier = Modifier.weight(1f),
                                            onFocused = { isActionToolbarFocused = true },
                                            onNavigateToList = { returnFocusToList() },
                                            onBack = {
                                                if (selectedIds.isNotEmpty()) onClearSelect()
                                                returnFocusToList()
                                            },
                                            onClick = { runWithSelectionFallback(onMoveToBottom) }
                                        )
                                    }

                                    // Full-Width: Hide / Show
                                    CategoryActionButton(
                                        label = stringResource(R.string.cat_mgmt_hide_show),
                                        icon = Icons.Default.VisibilityOff,
                                        variant = ActionButtonVariant.DEFAULT,
                                        isRtl = isRtl,
                                        allowReturnOnHorizontalEdge = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        onFocused = { isActionToolbarFocused = true },
                                        onNavigateToList = { returnFocusToList() },
                                        onBack = {
                                            if (selectedIds.isNotEmpty()) onClearSelect()
                                            returnFocusToList()
                                        },
                                        onClick = { runWithSelectionFallback(onToggleHide) }
                                    )

                                    // Full-Width: Select All / Deselect
                                    CategoryActionButton(
                                        label = stringResource(if (selectedIds.isEmpty()) R.string.cat_mgmt_select_all else R.string.cat_mgmt_deselect_all),
                                        icon = if (selectedIds.isEmpty()) Icons.Default.SelectAll else Icons.Default.Deselect,
                                        variant = ActionButtonVariant.DEFAULT,
                                        isRtl = isRtl,
                                        allowReturnOnHorizontalEdge = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        onFocused = { isActionToolbarFocused = true },
                                        onNavigateToList = { returnFocusToList() },
                                        onBack = {
                                            if (selectedIds.isNotEmpty()) onClearSelect()
                                            returnFocusToList()
                                        },
                                        onClick = {
                                            if (selectedIds.isEmpty()) onSelectAll() else onClearSelect()
                                        }
                                    )

                                    Spacer(modifier = Modifier.weight(1f, fill = true))
                                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                    // Primary: Save Order
                                    CategoryActionButton(
                                        label = stringResource(R.string.cat_mgmt_save_order),
                                        icon = Icons.Default.Check,
                                        variant = ActionButtonVariant.PRIMARY,
                                        isRtl = isRtl,
                                        allowReturnOnHorizontalEdge = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        onFocused = { isActionToolbarFocused = true },
                                        onNavigateToList = { returnFocusToList() },
                                        onBack = {
                                            if (selectedIds.isNotEmpty()) onClearSelect()
                                            returnFocusToList()
                                        },
                                        onClick = onSave
                                    )

                                    // Secondary: Cancel
                                    CategoryActionButton(
                                        label = stringResource(R.string.generic_cancel),
                                        icon = Icons.Default.Close,
                                        variant = ActionButtonVariant.SECONDARY,
                                        isRtl = isRtl,
                                        allowReturnOnHorizontalEdge = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        onFocused = { isActionToolbarFocused = true },
                                        onNavigateToList = { returnFocusToList() },
                                        onBack = { returnFocusToList() },
                                        onClick = onDismiss
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCategoriesState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.FolderOff,
                contentDescription = null,
                tint = CatMgmtTheme.TextMuted.copy(alpha = 0.6f),
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = stringResource(R.string.cat_mgmt_empty),
                color = CatMgmtTheme.TextMuted,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ContentTypeTabItem(
    label: String,
    icon: ImageVector,
    isActive: Boolean,
    isTv: Boolean,
    isPortrait: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    if (isTv) {
        TvSurface(
            onClick = onClick,
            modifier = modifier
                .height(36.dp)
                .onFocusChanged { isFocused = it.isFocused },
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(9.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = if (isActive) CatMgmtTheme.PrimaryTeal.copy(alpha = 0.22f) else Color.Transparent,
                focusedContainerColor = CatMgmtTheme.PrimaryTeal
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(
                    BorderStroke(
                        width = if (isActive) 1.2.dp else 0.dp,
                        color = if (isActive) CatMgmtTheme.PrimaryTeal else Color.Transparent
                    )
                ),
                focusedBorder = Border(BorderStroke(2.dp, Color.White))
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = when {
                        isFocused -> Color(0xFF080B11)
                        isActive -> CatMgmtTheme.AccentCyan
                        else -> CatMgmtTheme.TextMuted
                    },
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    color = when {
                        isFocused -> Color(0xFF080B11)
                        isActive -> CatMgmtTheme.TextWhite
                        else -> CatMgmtTheme.TextMuted
                    },
                    fontSize = 12.5.sp,
                    fontWeight = if (isActive || isFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    } else {
        Surface(
            onClick = onClick,
            modifier = modifier.height(if (isPortrait) 36.dp else 38.dp),
            shape = RoundedCornerShape(9.dp),
            color = if (isActive) CatMgmtTheme.PrimaryTeal.copy(alpha = 0.22f) else Color.Transparent,
            border = BorderStroke(
                width = if (isActive) 1.dp else 0.dp,
                color = if (isActive) CatMgmtTheme.PrimaryTeal else Color.Transparent
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isActive) CatMgmtTheme.AccentCyan else CatMgmtTheme.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    color = if (isActive) CatMgmtTheme.TextWhite else CatMgmtTheme.TextMuted,
                    fontSize = if (isPortrait) 11.5.sp else 12.5.sp,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = CatMgmtTheme.ControlPanel,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = CatMgmtTheme.AccentCyan, modifier = Modifier.size(15.dp))
            Text(text = label, color = CatMgmtTheme.TextWhite, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CategoryRowItem(
    category: Category,
    index: Int,
    isSelected: Boolean,
    isTv: Boolean,
    isRtl: Boolean,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit,
    onToggleSelect: () -> Unit,
    onToggleHide: () -> Unit,
    onNavigateToActions: () -> Unit
) {
    val isVirtual = category.isVirtual
    val isHidden = category.isHidden
    var isFocused by remember { mutableStateOf(false) }

    val rowContainerColor = when {
        isTv && isFocused -> Color(0xFF1D2C3F)
        isSelected -> CatMgmtTheme.PrimaryTeal.copy(alpha = 0.16f)
        isVirtual -> Color.White.copy(alpha = 0.025f)
        else -> Color.White.copy(alpha = 0.045f)
    }
    val rowBorderColor = when {
        isTv && isFocused -> CatMgmtTheme.AccentCyan
        isSelected -> CatMgmtTheme.PrimaryTeal.copy(alpha = 0.7f)
        else -> Color.White.copy(alpha = 0.05f)
    }

    val keyModifier = modifier
        .fillMaxWidth()
        .height(if (isTv) 44.dp else 42.dp)
        .onFocusChanged {
            isFocused = it.isFocused
            onFocusChanged(it.isFocused)
        }
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val towardsActions = if (isRtl) Key.DirectionLeft else Key.DirectionRight
            when (event.key) {
                Key.Back -> {
                    if (isSelected) {
                        onToggleSelect()
                        true
                    } else false
                }
                towardsActions -> {
                    onNavigateToActions()
                    true
                }
                Key.DirectionCenter, Key.Enter -> {
                    if (!isVirtual) {
                        onToggleSelect()
                        true
                    } else false
                }
                else -> false
            }
        }

    Surface(
        onClick = onToggleSelect,
        enabled = !isVirtual || isTv,
        modifier = keyModifier,
        shape = RoundedCornerShape(10.dp),
        color = rowContainerColor,
        border = BorderStroke(
            width = if (isTv && isFocused) 2.dp else if (isSelected) 1.2.dp else 0.8.dp,
            color = rowBorderColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Non-focusable visual selection box (prevents nested D-Pad focus traps on TV!)
            if (isVirtual) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = CatMgmtTheme.TextMuted.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) CatMgmtTheme.PrimaryTeal else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (isSelected) CatMgmtTheme.PrimaryTeal else Color.White.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(6.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color(0xFF080B11),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Order Index Badge
            Text(
                text = "#${index + 1}",
                color = if (isTv && isFocused) CatMgmtTheme.AccentCyan else CatMgmtTheme.TextMuted,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(34.dp)
            )

            // Category Name
            Text(
                text = category.categoryName,
                color = when {
                    isHidden -> CatMgmtTheme.TextMuted.copy(alpha = 0.65f)
                    isTv && isFocused -> Color.White
                    else -> CatMgmtTheme.TextWhite
                },
                fontSize = if (isTv) 13.5.sp else 12.5.sp,
                fontWeight = if (isSelected || (isTv && isFocused)) FontWeight.Bold else FontWeight.Medium,
                textDecoration = if (isHidden) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Hidden / Visible Status Pill (directly tappable on touch devices; indicator-only on TV)
            if (!isVirtual) {
                val badgeBg = if (isHidden) CatMgmtTheme.HiddenRed.copy(alpha = 0.16f) else CatMgmtTheme.VisibleGreen.copy(alpha = 0.14f)
                val badgeBorder = if (isHidden) CatMgmtTheme.HiddenRed.copy(alpha = 0.42f) else CatMgmtTheme.VisibleGreen.copy(alpha = 0.35f)
                val badgeTint = if (isHidden) CatMgmtTheme.HiddenRed else CatMgmtTheme.VisibleGreen

                val badgeContent: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = badgeTint,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(if (isHidden) R.string.cat_mgmt_hidden else R.string.cat_mgmt_visible),
                            color = badgeTint,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isTv) {
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, badgeBorder)
                    ) {
                        badgeContent()
                    }
                } else {
                    Surface(
                        onClick = onToggleHide,
                        color = badgeBg,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, badgeBorder)
                    ) {
                        badgeContent()
                    }
                }
            } else {
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.cat_mgmt_pinned),
                        color = CatMgmtTheme.TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

private enum class ActionButtonVariant {
    DEFAULT,
    PRIMARY,
    SECONDARY
}

@Composable
private fun CategoryActionButton(
    label: String,
    icon: ImageVector,
    variant: ActionButtonVariant,
    isRtl: Boolean,
    allowReturnOnHorizontalEdge: Boolean,
    modifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null,
    onNavigateToList: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val towardsList = if (isRtl) Key.DirectionRight else Key.DirectionLeft

    val containerColor = when (variant) {
        ActionButtonVariant.PRIMARY -> if (isFocused) Color.White else CatMgmtTheme.PrimaryTeal
        ActionButtonVariant.SECONDARY -> if (isFocused) Color.White else Color.White.copy(alpha = 0.05f)
        ActionButtonVariant.DEFAULT -> if (isFocused) Color.White else Color.White.copy(alpha = 0.08f)
    }

    val contentColor = when (variant) {
        ActionButtonVariant.PRIMARY -> Color(0xFF080B11)
        ActionButtonVariant.SECONDARY -> if (isFocused) Color(0xFF080B11) else CatMgmtTheme.TextWhite
        ActionButtonVariant.DEFAULT -> if (isFocused) Color(0xFF080B11) else CatMgmtTheme.TextWhite
    }

    val iconColor = when (variant) {
        ActionButtonVariant.PRIMARY -> Color(0xFF080B11)
        ActionButtonVariant.SECONDARY -> if (isFocused) Color(0xFF080B11) else CatMgmtTheme.TextMuted
        ActionButtonVariant.DEFAULT -> if (isFocused) Color(0xFF080B11) else CatMgmtTheme.AccentCyan
    }

    val borderStroke = when {
        isFocused -> BorderStroke(2.dp, CatMgmtTheme.AccentCyan)
        variant == ActionButtonVariant.SECONDARY -> BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
        variant == ActionButtonVariant.DEFAULT -> BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        else -> null
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(if (variant == ActionButtonVariant.PRIMARY) 40.dp else 38.dp)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused && onFocused != null) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    towardsList -> {
                        if (allowReturnOnHorizontalEdge && onNavigateToList != null) {
                            onNavigateToList()
                            true
                        } else false
                    }
                    Key.Back -> {
                        if (onBack != null) {
                            onBack()
                            true
                        } else if (onNavigateToList != null) {
                            onNavigateToList()
                            true
                        } else false
                    }
                    else -> false
                }
            },
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = borderStroke
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = contentColor,
                fontSize = 12.sp,
                fontWeight = if (variant == ActionButtonVariant.PRIMARY || isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
