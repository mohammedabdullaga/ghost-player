package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.CatchUpProgram
import com.eliteprime.app.ui.components.GhostAppLogoPlaceholder
import com.eliteprime.app.ui.screens.catchup.CatchUpDayTab
import com.eliteprime.app.ui.screens.catchup.CatchUpViewModel
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.GhostTvPillChip
import com.eliteprime.app.ui.tv.core.GhostTvRailScaffold
import com.eliteprime.app.ui.tv.core.TvNavTab
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TV Catch-Up Archive — Unified Vertical Timeline / Stepper Layout.
 * Replaces the legacy 2-pane split archive box with:
 * 1. Collapsible Left Rail Navigation
 * 2. Top Date Selector Strip & Active Channel Banner
 * 3. Compact Category Group + Selectable Channel Selector Strip
 * 4. Full-width Vertical Broadcast Timeline / Stepper Archive List
 */
@Composable
fun TvCatchUpScreen(
    onBack: () -> Unit,
    onPlayCatchUp: (channelId: Long, title: String, primaryUrl: String, startEpochSec: Long, endEpochSec: Long, rawServerStart: String?) -> Unit,
    onNavigateToHome: () -> Unit = {},
    onNavigateToLive: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: CatchUpViewModel = hiltViewModel()
) {
    BackHandler { onBack() }

    val categories by viewModel.categories.collectAsState()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val selectedChannel by viewModel.selectedChannel.collectAsState()
    val dayTabs by viewModel.dayTabs.collectAsState()
    val selectedDayKey by viewModel.selectedDayKey.collectAsState()
    val programs by viewModel.programsForSelectedDay.collectAsState()
    val isLoadingPrograms by viewModel.isLoadingPrograms.collectAsState()
    val scope = rememberCoroutineScope()

    val activeDayKey = selectedDayKey ?: dayTabs.firstOrNull()?.dayKey

    GhostTvRailScaffold(
        activeTab = TvNavTab.CATCH_UP,
        onTabSelected = { tab ->
            when (tab) {
                TvNavTab.HOME -> onNavigateToHome()
                TvNavTab.LIVE -> onNavigateToLive()
                TvNavTab.RADAR -> onNavigateToRadar()
                TvNavTab.CATCH_UP -> {}
                TvNavTab.MOVIES -> onNavigateToMovies()
                TvNavTab.SERIES -> onNavigateToSeries()
                TvNavTab.FAVORITES -> onNavigateToFavorites()
                TvNavTab.SEARCH -> onNavigateToSearch()
            }
        },
        onNavigateToSettings = onNavigateToSettings
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. TOP ARCHIVE HEADER + HORIZONTAL DATE SELECTOR STRIP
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
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppColors.BrandMuted)
                            .border(1.dp, AppColors.Brand.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.catchup_header_title),
                            color = AppColors.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = stringResource(R.string.catchup_channels_count, channels.size) +
                                (selectedChannel?.let { "  •  ${it.name}" } ?: ""),
                            color = AppColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Horizontal Date Selector Strip on Top
                if (dayTabs.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(dayTabs, key = { it.dayKey }) { tab ->
                            val label = when (tab.relativeIndex) {
                                0 -> "${stringResource(R.string.catchup_today)} · ${tab.displayDate}"
                                1 -> "${stringResource(R.string.catchup_yesterday)} · ${tab.displayDate}"
                                else -> tab.displayDate
                            }
                            GhostTvPillChip(
                                label = label,
                                selected = tab.dayKey == activeDayKey,
                                icon = Icons.Default.DateRange,
                                onClick = { viewModel.selectDay(tab.dayKey) }
                            )
                        }
                    }
                }
            }

            // 2. CHANNEL GROUP & SELECTABLE CHANNEL STRIP PANEL
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Category Groups Row
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "ALL_ARCHIVE_CATS") {
                            GhostTvPillChip(
                                label = stringResource(R.string.nav_all_channels),
                                selected = selectedCategoryId == null || selectedCategoryId == "ALL",
                                onClick = { viewModel.selectCategory("ALL") }
                            )
                        }
                        items(categories, key = { it.id }) { cat ->
                            GhostTvPillChip(
                                label = cat.categoryName,
                                selected = selectedCategoryId == cat.categoryId,
                                onClick = { viewModel.selectCategory(cat.categoryId) }
                            )
                        }
                    }

                    // Horizontal Selectable Archive Channel Strip
                    if (channels.isEmpty()) {
                        Text(
                            text = stringResource(R.string.catchup_empty_channels),
                            color = AppColors.TextSecondary,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    } else {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusGroup(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(channels, key = { it.id }) { channel ->
                                TvTimelineChannelPillCard(
                                    channel = channel,
                                    isSelected = selectedChannel?.id == channel.id,
                                    onClick = { viewModel.selectChannel(channel) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. UNIFIED VERTICAL TIMELINE / STEPPER ARCHIVE STREAM
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(20.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    val activeChannel = selectedChannel
                    if (activeChannel != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = activeChannel.name,
                                    color = AppColors.TextPrimary,
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val daysCount = activeChannel.tvArchiveDuration.takeIf { it > 0 } ?: 3
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = AppColors.BrandMuted
                                ) {
                                    Text(
                                        text = stringResource(R.string.catchup_days_badge, daysCount),
                                        color = AppColors.Brand,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.catchup_programs_count, programs.size),
                                color = AppColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        when {
                            isLoadingPrograms -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = AppColors.Brand,
                                            modifier = Modifier.size(26.dp),
                                            strokeWidth = 3.dp
                                        )
                                        Text(
                                            text = stringResource(R.string.catchup_loading_schedule),
                                            color = AppColors.TextSecondary,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                }
                            }

                            programs.isEmpty() -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.catchup_empty_programs),
                                        color = AppColors.TextSecondary,
                                        fontSize = 14.sp
                                    )
                                }
                            }

                            else -> {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .focusGroup(),
                                    contentPadding = PaddingValues(bottom = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    itemsIndexed(
                                        items = programs,
                                        key = { _, p -> "${p.id}_${p.startTimeMs}" }
                                    ) { index, program ->
                                        TvTimelineProgramStepperRow(
                                            program = program,
                                            isFirst = index == 0,
                                            isLast = index == programs.lastIndex,
                                            onClick = {
                                                scope.launch {
                                                    val urls = viewModel.resolveCatchUpUrls(program)
                                                    val primaryUrl = urls.firstOrNull() ?: return@launch
                                                    val displayTitle = "${activeChannel.name} • ${program.title}"
                                                    onPlayCatchUp(
                                                        activeChannel.id,
                                                        displayTitle,
                                                        primaryUrl,
                                                        program.startEpochSec,
                                                        program.endEpochSec,
                                                        program.rawServerStart
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.catchup_empty_channels),
                                color = AppColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvTimelineChannelPillCard(
    channel: LiveStream,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val days = channel.tvArchiveDuration.takeIf { it > 0 } ?: 3

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .widthIn(min = 168.dp, max = 230.dp)
            .height(50.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) AppColors.BrandMuted else AppColors.Surface,
            focusedContainerColor = AppColors.Brand
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isSelected) AppColors.Brand else AppColors.Outline
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isFocused) AppColors.Canvas.copy(alpha = 0.14f) else AppColors.CanvasElevated),
                contentAlignment = Alignment.Center
            ) {
                if (!channel.streamIcon.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = channel.streamIcon,
                        contentDescription = channel.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        contentScale = ContentScale.Fit,
                        error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.78f) }
                    )
                } else {
                    GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.78f)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected || isFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.catchup_days_badge, days),
                    color = if (isFocused) AppColors.Canvas.copy(alpha = 0.8f) else AppColors.Brand,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TvTimelineProgramStepperRow(
    program: CatchUpProgram,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val startTime = remember(program.startTimeMs) { timeFormatter.format(Date(program.startTimeMs)) }
    val endTime = remember(program.endTimeMs) { timeFormatter.format(Date(program.endTimeMs)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Leading Stepper Time Column + Vertical Rail Node
        Row(
            modifier = Modifier
                .width(96.dp)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.width(56.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = startTime,
                    color = if (isFocused) AppColors.Brand else AppColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = endTime,
                    color = AppColors.TextTertiary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // Vertical Timeline Connector & Node
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(if (isFirst) Color.Transparent else AppColors.Outline)
                    )
                    Box(
                        modifier = Modifier
                            .size(if (isFocused) 12.dp else 9.dp)
                            .clip(CircleShape)
                            .background(if (isFocused) AppColors.Brand else AppColors.SurfaceEmphasis)
                            .border(2.dp, AppColors.Brand, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .weight(1f)
                            .background(if (isLast) Color.Transparent else AppColors.Outline)
                    )
                }
            }
        }

        // Main Focusable Timeline Episode Card
        TvSurfaceCard(
            onClick = onClick,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { isFocused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = AppColors.Surface,
                focusedContainerColor = AppColors.Brand
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, AppColors.Outline)),
                focusedBorder = Border(BorderStroke(2.dp, AppColors.Focus))
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.012f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = program.title,
                        color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (program.description.isNotBlank()) {
                        Text(
                            text = program.description,
                            color = if (isFocused) AppColors.Canvas.copy(alpha = 0.78f) else AppColors.TextSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Duration Pill
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isFocused) AppColors.Canvas.copy(alpha = 0.14f) else AppColors.CanvasElevated
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = if (isFocused) AppColors.Canvas else AppColors.TextSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${program.durationMinutes} min",
                            color = if (isFocused) AppColors.Canvas else AppColors.TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Replay Action Pill
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isFocused) AppColors.Canvas else AppColors.Brand
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.catchup_replay_btn),
                            tint = if (isFocused) AppColors.Brand else AppColors.Canvas,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = stringResource(R.string.catchup_replay_btn),
                            color = if (isFocused) AppColors.Brand else AppColors.Canvas,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}
