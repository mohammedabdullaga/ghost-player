package com.eliteprime.app.ui.components

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.launch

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
    onDismiss: () -> Unit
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
    val listFocusRequester = remember { FocusRequester() }

    // Intercept back button: if categories are selected or action toolbar is focused, Back deselects or returns to list!
    BackHandler {
        if (selectedIds.isNotEmpty()) {
            onClearSelect()
            listFocusRequester.requestFocus()
        } else if (isTv && isActionToolbarFocused) {
            listFocusRequester.requestFocus()
        } else {
            onSave()
        }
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
                .fillMaxWidth(if (isTv) 0.88f else if (isPortrait) 0.96f else 0.95f)
                .fillMaxHeight(if (isTv) 0.86f else if (isPortrait) 0.94f else 0.92f),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF10131A),
            border = BorderStroke(1.2.dp, AppColors.ArenaOrange.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isPortrait) 14.dp else 20.dp)
            ) {
                // Header with explicit Back & Save button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // In-Dialog Back & Save button (vital for mobile touch & TV remote)
                        IconButton(
                            onClick = onSave,
                            modifier = Modifier
                                .size(if (isPortrait) 36.dp else 40.dp)
                                .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.cat_mgmt_back_save),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(if (isPortrait) 36.dp else 40.dp)
                                .background(AppColors.ArenaOrange.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapVert,
                                contentDescription = null,
                                tint = AppColors.ArenaOrange,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column {
                            Text(
                                text = stringResource(R.string.cat_mgmt_title),
                                color = Color.White,
                                fontSize = if (isTv) 19.sp else if (isPortrait) 15.sp else 16.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = stringResource(if (isPortrait) R.string.cat_mgmt_subtitle_portrait else R.string.cat_mgmt_subtitle_landscape),
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = if (isTv) 12.sp else 10.sp
                            )
                        }
                    }

                    // Selection Counter Pill
                    Surface(
                        color = if (selectedIds.isNotEmpty()) AppColors.ArenaOrange.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, if (selectedIds.isNotEmpty()) AppColors.ArenaOrange.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.1f))
                    ) {
                        Text(
                            text = if (selectedIds.isNotEmpty()) stringResource(R.string.cat_mgmt_selected_count, selectedIds.size) else stringResource(R.string.cat_mgmt_none_selected),
                            color = if (selectedIds.isNotEmpty()) AppColors.ArenaOrange else Color.White.copy(alpha = 0.6f),
                            fontWeight = FontWeight.Bold,
                            fontSize = if (isPortrait) 10.5.sp else 11.5.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(10.dp))

                if (isPortrait) {
                    // Mobile Portrait Layout: Action bar on top as scrollable row or compact grid, full-width list in center, save bar at bottom
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        // Quick Action Buttons Row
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

                        // Full-width Categories List
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            color = Color(0xFF090B0F),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(6.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                itemsIndexed(categories, key = { _, cat -> "cat_reorder_${cat.id}" }) { index, category ->
                                    val isSelected = category.id in selectedIds
                                    val isVirtual = category.isVirtual

                                    CategoryRowItem(
                                        category = category,
                                        index = index,
                                        isSelected = isSelected,
                                        isFocused = false,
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

                        Spacer(modifier = Modifier.height(10.dp))

                        // Bottom Actions: Primary Save and Cancel
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSave,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AppColors.ArenaOrange),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.cat_mgmt_save_back), color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Black, maxLines = 1)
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
                    // Landscape / TV Layout: List on Left (RTL Start), Action Toolbar on Right (RTL End)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Left: Reorderable Categories List
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            color = Color(0xFF090B0F),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                                    .focusRequester(listFocusRequester),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                itemsIndexed(categories, key = { _, cat -> "cat_reorder_${cat.id}" }) { index, category ->
                                    val isSelected = category.id in selectedIds
                                    val isFocused = focusedCategoryId == category.id
                                    val isVirtual = category.isVirtual

                                    CategoryRowItem(
                                        category = category,
                                        index = index,
                                        isSelected = isSelected,
                                        isFocused = isFocused,
                                        isTv = isTv,
                                        isRtl = isRtl,
                                        onFocusChanged = { focused ->
                                            if (focused) focusedCategoryId = category.id
                                        },
                                        onToggleSelect = {
                                            if (!isVirtual) onToggleSelect(category.id)
                                        },
                                        onToggleHide = {
                                            if (!isVirtual) onToggleSingleHide(category)
                                        },
                                        onNavigateToActions = {
                                            actionFocusRequester.requestFocus()
                                        }
                                    )
                                }
                            }
                        }

                        // Right: Action Toolbar
                        Surface(
                            modifier = Modifier
                                .width(if (isTv) 230.dp else 190.dp)
                                .fillMaxHeight(),
                            color = Color(0xFF141720),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.cat_mgmt_controls),
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )

                                // Action: Send to Top
                                CategoryActionButton(
                                    label = stringResource(R.string.cat_mgmt_send_top),
                                    icon = Icons.Default.VerticalAlignTop,
                                    isPrimary = false,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    focusRequester = actionFocusRequester,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = onMoveToTop
                                )

                                // Action: Move Up
                                CategoryActionButton(
                                    label = stringResource(R.string.cat_mgmt_move_up),
                                    icon = Icons.Default.ArrowUpward,
                                    isPrimary = false,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = onMoveUp
                                )

                                // Action: Move Down
                                CategoryActionButton(
                                    label = stringResource(R.string.cat_mgmt_move_down),
                                    icon = Icons.Default.ArrowDownward,
                                    isPrimary = false,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = onMoveDown
                                )

                                // Action: Send to Bottom
                                CategoryActionButton(
                                    label = stringResource(R.string.cat_mgmt_send_bottom),
                                    icon = Icons.Default.VerticalAlignBottom,
                                    isPrimary = false,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = onMoveToBottom
                                )

                                // Action: Toggle Hide / Show
                                CategoryActionButton(
                                    label = stringResource(R.string.cat_mgmt_hide_show),
                                    icon = Icons.Default.VisibilityOff,
                                    isPrimary = false,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = onToggleHide
                                )

                                // Action: Select All / Clear
                                CategoryActionButton(
                                    label = stringResource(if (selectedIds.isEmpty()) R.string.cat_mgmt_select_all else R.string.cat_mgmt_deselect_all),
                                    icon = if (selectedIds.isEmpty()) Icons.Default.SelectAll else Icons.Default.Deselect,
                                    isPrimary = false,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = {
                                        if (selectedIds.isEmpty()) onSelectAll() else onClearSelect()
                                    }
                                )

                                Spacer(modifier = Modifier.weight(1f))
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                                // Save Button
                                CategoryActionButton(
                                    label = stringResource(R.string.cat_mgmt_save_order),
                                    icon = Icons.Default.Check,
                                    isPrimary = true,
                                    isTv = isTv,
                                    isRtl = isRtl,
                                    onFocused = { isActionToolbarFocused = true },
                                    onNavigateToList = { listFocusRequester.requestFocus() },
                                    onBack = {
                                        if (selectedIds.isNotEmpty()) onClearSelect()
                                        listFocusRequester.requestFocus()
                                    },
                                    onClick = onSave
                                )

                                // Cancel Button
                                OutlinedButton(
                                    onClick = onDismiss,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(38.dp)
                                        .onFocusChanged { if (it.isFocused) isActionToolbarFocused = true }
                                        .onPreviewKeyEvent { event ->
                                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                            val towardsList = if (isRtl) Key.DirectionRight else Key.DirectionLeft
                                            if (event.key == towardsList || event.key == Key.Back) {
                                                listFocusRequester.requestFocus()
                                                true
                                            } else false
                                        }
                                ) {
                                    Text(stringResource(R.string.generic_cancel), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
private fun CompactActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color(0xFF1E2430),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CategoryRowItem(
    category: Category,
    index: Int,
    isSelected: Boolean,
    isFocused: Boolean,
    isTv: Boolean,
    isRtl: Boolean,
    onFocusChanged: (Boolean) -> Unit,
    onToggleSelect: () -> Unit,
    onToggleHide: () -> Unit,
    onNavigateToActions: () -> Unit
) {
    val isVirtual = category.isVirtual
    val isHidden = category.isHidden

    Surface(
        onClick = onToggleSelect,
        enabled = !isVirtual,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .onFocusChanged { onFocusChanged(it.isFocused) }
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
            },
        shape = RoundedCornerShape(10.dp),
        color = when {
            isFocused -> Color.White.copy(alpha = 0.14f)
            isSelected -> AppColors.ArenaOrange.copy(alpha = 0.15f)
            isVirtual -> Color.White.copy(alpha = 0.02f)
            else -> Color.White.copy(alpha = 0.04f)
        },
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else if (isSelected) 1.dp else 0.dp,
            color = if (isFocused) Color.White else if (isSelected) AppColors.ArenaOrange else Color.Transparent
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Checkbox for selection (or lock icon for virtual categories)
            if (isVirtual) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.size(18.dp),
                    colors = CheckboxDefaults.colors(
                        checkedColor = AppColors.ArenaOrange,
                        checkmarkColor = Color.Black,
                        uncheckedColor = Color.White.copy(alpha = 0.4f)
                    )
                )
            }

            // Order Index
            Text(
                text = "#${index + 1}",
                color = Color.White.copy(alpha = 0.4f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(28.dp)
            )

            // Category Name
            Text(
                text = category.categoryName,
                color = if (isHidden) Color.White.copy(alpha = 0.4f) else Color.White,
                fontSize = 12.5.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Hidden / Visible Status Tag
            if (!isVirtual) {
                Surface(
                    onClick = onToggleHide,
                    color = if (isHidden) Color(0xFFEF5350).copy(alpha = 0.18f) else Color(0xFF4CAF50).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, if (isHidden) Color(0xFFEF5350).copy(alpha = 0.35f) else Color(0xFF4CAF50).copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = if (isHidden) Color(0xFFEF5350) else Color(0xFF4CAF50),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = stringResource(if (isHidden) R.string.cat_mgmt_hidden else R.string.cat_mgmt_visible),
                            color = if (isHidden) Color(0xFFEF5350) else Color(0xFF4CAF50),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.cat_mgmt_pinned),
                    color = Color.White.copy(alpha = 0.35f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun CategoryActionButton(
    label: String,
    icon: ImageVector,
    isPrimary: Boolean,
    isTv: Boolean,
    isRtl: Boolean = true,
    focusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    onNavigateToList: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val towardsList = if (isRtl) Key.DirectionRight else Key.DirectionLeft

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused && onFocused != null) onFocused()
            }
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    towardsList -> {
                        if (onNavigateToList != null) {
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
        color = when {
            isPrimary -> if (isFocused) Color.White else AppColors.ArenaOrange
            isFocused -> Color.White.copy(alpha = 0.18f)
            else -> Color.White.copy(alpha = 0.06f)
        },
        border = BorderStroke(
            width = if (isFocused) 1.5.dp else 0.dp,
            color = if (isFocused) Color.White else Color.Transparent
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isPrimary && isFocused) Color.Black else if (isPrimary) Color.Black else if (isFocused) Color.White else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (isPrimary && isFocused) Color.Black else if (isPrimary) Color.Black else if (isFocused) Color.White else Color.White,
                fontSize = 12.sp,
                fontWeight = if (isPrimary || isFocused) FontWeight.Black else FontWeight.Bold
            )
        }
    }
}
