package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Brush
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
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.CatchUpProgram
import com.eliteprime.app.ui.screens.catchup.CatchUpDayTab
import com.eliteprime.app.ui.screens.catchup.CatchUpViewModel
import com.eliteprime.app.ui.tv.core.ArenaTopBar
import com.eliteprime.app.ui.tv.core.TvNavTab
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object TvArchiveTheme {
    val DeepVaultBg = Color(0xFF0A0912)
    val CardBg = Color(0xFF151324)
    val CardSelectedBg = Color(0xFF231D3A)
    val AmberGold = Color(0xFFFF9800)
    val AmberLight = Color(0xFFFFB74D)
    val VioletGlow = Color(0xFF7C4DFF)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextMuted = Color(0xFFA5A1B8)
}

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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1E1736),
                        TvArchiveTheme.DeepVaultBg
                    ),
                    radius = 1400f
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Arena Top Navbar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 36.dp, vertical = 14.dp)
            ) {
                ArenaTopBar(
                    activeTab = TvNavTab.CATCH_UP,
                    isScrolled = true,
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
                )
            }

            // 2. Distinct "TIME-MACHINE ARCHIVE" Header & Provider Category Ribbon
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 42.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = TvArchiveTheme.AmberGold.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, TvArchiveTheme.AmberGold)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = TvArchiveTheme.AmberGold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.catchup_header_badge),
                                    color = TvArchiveTheme.AmberLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.catchup_header_title),
                            color = TvArchiveTheme.TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black
                        )
                    }

                    Text(
                        text = stringResource(R.string.catchup_channels_count, channels.size),
                        color = TvArchiveTheme.AmberLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Horizontal Provider Categories Ribbon (distinct from Live TV's vertical sidebar)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusGroup(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    item(key = "ALL_ARCHIVE_CATS") {
                        TvArchiveCategoryPill(
                            title = stringResource(R.string.nav_all_channels),
                            isSelected = selectedCategoryId == null || selectedCategoryId == "ALL",
                            onClick = { viewModel.selectCategory("ALL") }
                        )
                    }
                    items(categories, key = { it.id }) { cat ->
                        TvArchiveCategoryPill(
                            title = cat.categoryName,
                            isSelected = selectedCategoryId == cat.categoryId,
                            onClick = { viewModel.selectCategory(cat.categoryId) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3. Main Split Vault Layout: Left Archive Channel Dock + Right Calendar & Program Grid
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 42.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // LEFT PANE: Archive-Enabled Channels List (with Days Archive badge)
                Surface(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight(),
                    color = TvArchiveTheme.CardBg.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                ) {
                    if (channels.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.catchup_empty_channels),
                                color = TvArchiveTheme.TextMuted,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .focusGroup(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(channels, key = { it.id }) { channel ->
                                TvArchiveChannelRow(
                                    channel = channel,
                                    isSelected = selectedChannel?.id == channel.id,
                                    onClick = { viewModel.selectChannel(channel) }
                                )
                            }
                        }
                    }
                }

                // RIGHT PANE: Selected Channel Banner + Day Tabs + 2-Column Time-Slot Cards
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    color = TvArchiveTheme.CardBg.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, TvArchiveTheme.AmberGold.copy(alpha = 0.22f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                    ) {
                        val activeChannel = selectedChannel
                        if (activeChannel != null) {
                            // Channel Header & Calendar Date Selector
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.08f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!activeChannel.streamIcon.isNullOrBlank()) {
                                            SubcomposeAsyncImage(
                                                model = activeChannel.streamIcon,
                                                contentDescription = activeChannel.name,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(4.dp),
                                                contentScale = ContentScale.Fit
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.LiveTv,
                                                contentDescription = null,
                                                tint = TvArchiveTheme.AmberGold
                                            )
                                        }
                                    }

                                    Column {
                                        Text(
                                            text = activeChannel.name,
                                            color = TvArchiveTheme.TextPrimary,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 2,
                                            lineHeight = 22.sp,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val daysCount = activeChannel.tvArchiveDuration.takeIf { it > 0 } ?: 3
                                        Text(
                                            text = stringResource(R.string.catchup_days_badge, daysCount) +
                                                "  •  " + stringResource(R.string.catchup_programs_count, programs.size),
                                            color = TvArchiveTheme.AmberLight,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Horizontal Calendar Day Tabs
                            val activeDayKey = selectedDayKey ?: dayTabs.firstOrNull()?.dayKey
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusGroup(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(dayTabs, key = { it.dayKey }) { tab ->
                                    TvArchiveDayTabChip(
                                        tab = tab,
                                        isSelected = tab.dayKey == activeDayKey,
                                        onClick = { viewModel.selectDay(tab.dayKey) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Programs Timeline Grid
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
                                                color = TvArchiveTheme.AmberGold,
                                                modifier = Modifier.size(28.dp),
                                                strokeWidth = 3.dp
                                            )
                                            Text(
                                                text = stringResource(R.string.catchup_loading_schedule),
                                                color = TvArchiveTheme.TextMuted,
                                                fontSize = 14.sp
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
                                            color = TvArchiveTheme.TextMuted,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                else -> {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(2),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .focusGroup(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(bottom = 16.dp)
                                    ) {
                                        items(programs, key = { it.id }) { program ->
                                            TvArchiveProgramCard(
                                                program = program,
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
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvArchiveCategoryPill(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(38.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(19.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = when {
                isSelected -> TvArchiveTheme.AmberGold
                else -> TvArchiveTheme.CardBg
            },
            focusedContainerColor = Color.White
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isSelected) TvArchiveTheme.AmberLight else Color.White.copy(alpha = 0.12f)
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, TvArchiveTheme.AmberGold))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = title,
                color = when {
                    isFocused -> Color.Black
                    isSelected -> Color.Black
                    else -> TvArchiveTheme.TextPrimary
                },
                fontSize = 13.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.ExtraBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TvArchiveChannelRow(
    channel: LiveStream,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val days = channel.tvArchiveDuration.takeIf { it > 0 } ?: 3

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) TvArchiveTheme.CardSelectedBg else Color.White.copy(alpha = 0.04f),
            focusedContainerColor = TvArchiveTheme.AmberGold
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isSelected) TvArchiveTheme.AmberGold else Color.Transparent
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                if (!channel.streamIcon.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = channel.streamIcon,
                        contentDescription = channel.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        tint = if (isFocused) Color.Black else TvArchiveTheme.AmberLight,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = channel.name,
                    color = if (isFocused) Color.Black else TvArchiveTheme.TextPrimary,
                    fontSize = 13.5.sp,
                    lineHeight = 17.5.sp,
                    fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isFocused) Color.Black.copy(alpha = 0.14f)
                            else TvArchiveTheme.AmberGold.copy(alpha = 0.16f)
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = stringResource(R.string.catchup_days_badge, days),
                        color = if (isFocused) Color.Black else TvArchiveTheme.AmberLight,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TvArchiveDayTabChip(
    tab: CatchUpDayTab,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val label = when (tab.relativeIndex) {
        0 -> "${stringResource(R.string.catchup_today)} (${tab.displayDate})"
        1 -> "${stringResource(R.string.catchup_yesterday)} (${tab.displayDate})"
        else -> tab.displayDate
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .height(36.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) TvArchiveTheme.VioletGlow.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.06f),
            focusedContainerColor = TvArchiveTheme.AmberGold
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(
                BorderStroke(
                    1.dp,
                    if (isSelected) TvArchiveTheme.AmberGold else Color.White.copy(alpha = 0.1f)
                )
            ),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (isFocused) Color.Black else if (isSelected) TvArchiveTheme.AmberLight else TvArchiveTheme.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = if (isSelected || isFocused) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TvArchiveProgramCard(
    program: CatchUpProgram,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val timeRange = remember(program.startTimeMs, program.endTimeMs) {
        "${timeFormatter.format(Date(program.startTimeMs))} - ${timeFormatter.format(Date(program.endTimeMs))}"
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 114.dp)
            .onFocusChanged { isFocused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = TvArchiveTheme.CardSelectedBg.copy(alpha = 0.72f),
            focusedContainerColor = TvArchiveTheme.AmberGold
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top Row: Time Range Pill + Duration Badge + Play Circle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Time Range Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isFocused) Color.Black.copy(alpha = 0.16f)
                                else TvArchiveTheme.AmberGold.copy(alpha = 0.18f)
                            )
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = if (isFocused) Color.Black else TvArchiveTheme.AmberLight,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = timeRange,
                            color = if (isFocused) Color.Black else TvArchiveTheme.AmberLight,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // Duration Pill
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (isFocused) Color.Black.copy(alpha = 0.10f)
                                else Color.White.copy(alpha = 0.07f)
                            )
                            .padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "${program.durationMinutes} min",
                            color = if (isFocused) Color.Black.copy(alpha = 0.85f) else TvArchiveTheme.TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Right Replay Button Circle
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(if (isFocused) Color.Black else TvArchiveTheme.AmberGold),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.catchup_replay_btn),
                        tint = if (isFocused) TvArchiveTheme.AmberGold else Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Full-Width Program Title (multi-line so long names show in full)
            Text(
                text = program.title,
                color = if (isFocused) Color.Black else TvArchiveTheme.TextPrimary,
                fontSize = 14.5.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            if (program.description.isNotBlank()) {
                Text(
                    text = program.description,
                    color = if (isFocused) Color.Black.copy(alpha = 0.78f) else TvArchiveTheme.TextMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
