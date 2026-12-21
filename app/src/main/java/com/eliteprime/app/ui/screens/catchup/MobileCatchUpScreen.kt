package com.eliteprime.app.ui.screens.catchup

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.CatchUpProgram
import com.eliteprime.app.ui.components.GhostAppLogoPlaceholder
import com.eliteprime.app.ui.components.GhostMobilePillChip
import com.eliteprime.app.ui.components.GhostMobileRailScaffold
import com.eliteprime.app.ui.components.MobileNavTab
import com.eliteprime.app.ui.theme.AppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mobile Catch-Up Archive — Unified Vertical Timeline / Stepper Layout (Portrait & Landscape).
 * Replaces the legacy 2-pane split archive box with:
 * 1. Collapsible Left Rail (Landscape) / Portrait Bottom-Bar pass-through
 * 2. Top Horizontal Date Selector Strip
 * 3. Searchable Channel Selector Bar (category groups + inline filter + selectable channel strip)
 * 4. Full-width Vertical Broadcast Timeline / Stepper Program Cards
 */
@Composable
fun MobileCatchUpScreen(
    onBack: () -> Unit,
    onPlayCatchUp: (channelId: Long, title: String, primaryUrl: String, fromPortrait: Boolean, startEpochSec: Long, endEpochSec: Long, rawServerStart: String?) -> Unit,
    onNavigateToHome: () -> Unit = onBack,
    onNavigateToLiveTv: () -> Unit = {},
    onNavigateToRadar: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: CatchUpViewModel = hiltViewModel()
) {
    val categories by viewModel.categories.collectAsState()
    val selectedCategoryId by viewModel.selectedCategoryId.collectAsState()
    val channels by viewModel.channels.collectAsState()
    val selectedChannel by viewModel.selectedChannel.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val dayTabs by viewModel.dayTabs.collectAsState()
    val selectedDayKey by viewModel.selectedDayKey.collectAsState()
    val programs by viewModel.programsForSelectedDay.collectAsState()
    val isLoadingPrograms by viewModel.isLoadingPrograms.collectAsState()

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val activeDayKey = selectedDayKey ?: dayTabs.firstOrNull()?.dayKey

    val handleProgramClick: (CatchUpProgram) -> Unit = { program ->
        scope.launch {
            val urls = viewModel.resolveCatchUpUrls(program)
            val primaryUrl = urls.firstOrNull()
            if (!primaryUrl.isNullOrBlank()) {
                val chName = selectedChannel?.name ?: ""
                val fullTitle = if (chName.isNotBlank()) "$chName - ${program.title}" else program.title
                onPlayCatchUp(
                    program.channelId,
                    fullTitle,
                    primaryUrl,
                    isPortrait,
                    program.startEpochSec,
                    program.endEpochSec,
                    program.rawServerStart
                )
            }
        }
    }

    GhostMobileRailScaffold(
        activeTab = MobileNavTab.CATCH_UP,
        onTabSelected = { tab ->
            when (tab) {
                MobileNavTab.HOME -> onNavigateToHome()
                MobileNavTab.LIVE -> onNavigateToLiveTv()
                MobileNavTab.RADAR -> onNavigateToRadar()
                MobileNavTab.CATCH_UP -> {}
                MobileNavTab.MOVIES -> onNavigateToMovies()
                MobileNavTab.SERIES -> onNavigateToSeries()
                MobileNavTab.MY_AREA -> onNavigateToFavorites()
                MobileNavTab.SEARCH -> onNavigateToSearch()
            }
        },
        onNavigateToSearch = onNavigateToSearch,
        onNavigateToSettings = onNavigateToSettings
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(AppColors.Canvas)
                .then(if (isPortrait) Modifier.statusBarsPadding() else Modifier.systemBarsPadding())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. HEADER & UTILITY ROW
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AppColors.BrandMuted)
                            .border(1.dp, AppColors.Brand.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.catchup_header_title),
                            color = AppColors.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.catchup_channels_count, channels.size) +
                                (selectedChannel?.let { " · ${it.name}" } ?: ""),
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isPortrait) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = {
                                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                                    .edit()
                                    .putString("preferred_orientation", "LANDSCAPE")
                                    .apply()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = AppColors.Surface,
                            border = BorderStroke(1.dp, AppColors.Outline)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ScreenRotation,
                                    contentDescription = "Rotate",
                                    tint = AppColors.Brand,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = onNavigateToSettings,
                            shape = RoundedCornerShape(14.dp),
                            color = AppColors.Surface,
                            border = BorderStroke(1.dp, AppColors.Outline)
                        ) {
                            Box(
                                modifier = Modifier.size(34.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Settings",
                                    tint = AppColors.TextPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. TOP HORIZONTAL DATE SELECTOR STRIP
            if (dayTabs.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(dayTabs, key = { it.dayKey }) { dayTab ->
                        val label = when (dayTab.relativeIndex) {
                            0 -> "${stringResource(R.string.catchup_today)} · ${dayTab.displayDate}"
                            1 -> "${stringResource(R.string.catchup_yesterday)} · ${dayTab.displayDate}"
                            else -> dayTab.displayDate
                        }
                        GhostMobilePillChip(
                            label = label,
                            selected = activeDayKey == dayTab.dayKey,
                            icon = Icons.Default.DateRange,
                            onClick = { viewModel.selectDay(dayTab.dayKey) }
                        )
                    }
                }
            }

            if (categories.isEmpty() && channels.isEmpty()) {
                MobileCatchUpEmptyState(
                    title = stringResource(R.string.catchup_empty_channels),
                    subtitle = stringResource(R.string.catchup_header_subtitle)
                )
                return@Column
            }

            // 3. SEARCHABLE CHANNEL SELECTOR BAR (Inline Search + Category Filter + Selectable Channel Strip)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Search + Category Pills Row
                    if (isPortrait) {
                        MobileCatchUpSearchField(
                            query = searchQuery,
                            onQueryChange = viewModel::setSearchQuery,
                            modifier = Modifier.fillMaxWidth()
                        )
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "ALL_CAT") {
                                GhostMobilePillChip(
                                    label = stringResource(R.string.nav_all_channels),
                                    selected = selectedCategoryId == null || selectedCategoryId == "ALL",
                                    onClick = { viewModel.selectCategory("ALL") }
                                )
                            }
                            items(categories, key = { it.id }) { category ->
                                GhostMobilePillChip(
                                    label = category.categoryName,
                                    selected = selectedCategoryId == category.categoryId,
                                    onClick = { viewModel.selectCategory(category.categoryId) }
                                )
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MobileCatchUpSearchField(
                                query = searchQuery,
                                onQueryChange = viewModel::setSearchQuery,
                                modifier = Modifier.width(200.dp)
                            )
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item(key = "ALL_CAT") {
                                    GhostMobilePillChip(
                                        label = stringResource(R.string.nav_all_channels),
                                        selected = selectedCategoryId == null || selectedCategoryId == "ALL",
                                        onClick = { viewModel.selectCategory("ALL") }
                                    )
                                }
                                items(categories, key = { it.id }) { category ->
                                    GhostMobilePillChip(
                                        label = category.categoryName,
                                        selected = selectedCategoryId == category.categoryId,
                                        onClick = { viewModel.selectCategory(category.categoryId) }
                                    )
                                }
                            }
                        }
                    }

                    // Selectable Archive Channels Horizontal Strip
                    if (channels.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(channels, key = { it.id }) { channel ->
                                MobileTimelineChannelChip(
                                    channel = channel,
                                    isSelected = selectedChannel?.id == channel.id,
                                    onClick = { viewModel.selectChannel(channel) }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.catchup_empty_channels),
                            color = AppColors.TextTertiary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }

            // 4. UNIFIED VERTICAL TIMELINE / STEPPER ARCHIVE STREAM
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = AppColors.CanvasElevated,
                border = BorderStroke(1.dp, AppColors.Outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    if (selectedChannel != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = selectedChannel!!.name,
                                    color = AppColors.TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val days = selectedChannel!!.tvArchiveDuration.takeIf { it > 0 } ?: 3
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = AppColors.BrandMuted
                                ) {
                                    Text(
                                        text = stringResource(R.string.catchup_days_badge, days),
                                        color = AppColors.Brand,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Text(
                                text = stringResource(R.string.catchup_programs_count, programs.size),
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when {
                                isLoadingPrograms -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = AppColors.Brand)
                                    }
                                }

                                programs.isEmpty() -> {
                                    MobileCatchUpEmptyState(
                                        title = stringResource(R.string.catchup_empty_programs),
                                        subtitle = stringResource(R.string.catchup_header_subtitle)
                                    )
                                }

                                else -> {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(vertical = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        itemsIndexed(
                                            items = programs,
                                            key = { _, it -> "${it.id}_${it.startTimeMs}" }
                                        ) { index, program ->
                                            MobileTimelineProgramStepperRow(
                                                program = program,
                                                timeFormat = timeFormat,
                                                isFirst = index == 0,
                                                isLast = index == programs.lastIndex,
                                                onClick = { handleProgramClick(program) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        MobileCatchUpEmptyState(
                            title = stringResource(R.string.catchup_empty_channels),
                            subtitle = stringResource(R.string.catchup_header_subtitle)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileTimelineChannelChip(
    channel: LiveStream,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val archiveDays = channel.tvArchiveDuration.takeIf { it > 0 } ?: 3
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) AppColors.BrandMuted else AppColors.Surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AppColors.Brand else AppColors.Outline
        )
    ) {
        Row(
            modifier = Modifier
                .widthIn(min = 136.dp, max = 195.dp)
                .padding(horizontal = 9.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColors.CanvasElevated),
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
                    color = if (isSelected) AppColors.Brand else AppColors.TextPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.catchup_days_badge, archiveDays),
                    color = AppColors.TextTertiary,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MobileTimelineProgramStepperRow(
    program: CatchUpProgram,
    timeFormat: SimpleDateFormat,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit
) {
    val startText = remember(program.startTimeMs) { timeFormat.format(Date(program.startTimeMs)) }
    val endText = remember(program.endTimeMs) { timeFormat.format(Date(program.endTimeMs)) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Leading Stepper Time + Vertical Connector Rail
        Row(
            modifier = Modifier
                .width(64.dp)
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(
                modifier = Modifier.width(44.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = startText,
                    color = AppColors.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = endText,
                    color = AppColors.TextTertiary,
                    fontSize = 9.5.sp
                )
            }

            Column(
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .weight(1f)
                        .background(if (isFirst) Color.Transparent else AppColors.Outline)
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(AppColors.SurfaceEmphasis)
                        .border(1.5.dp, AppColors.Brand, CircleShape)
                )
                Box(
                    modifier = Modifier
                        .width(1.5.dp)
                        .weight(1f)
                        .background(if (isLast) Color.Transparent else AppColors.Outline)
                )
            }
        }

        // Main Timeline Program Card
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(16.dp),
            color = AppColors.Surface,
            border = BorderStroke(1.dp, AppColors.Outline),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = program.title,
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (program.description.isNotBlank()) {
                        Text(
                            text = program.description,
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = AppColors.TextTertiary,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "${program.durationMinutes} min",
                            color = AppColors.TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Instant Replay Pill Button
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AppColors.Brand
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.catchup_replay_btn),
                            tint = AppColors.Canvas,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = stringResource(R.string.catchup_replay_btn),
                            color = AppColors.Canvas,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileCatchUpSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = AppColors.Brand,
            modifier = Modifier.size(16.dp)
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.catchup_search_channels),
                    color = AppColors.TextTertiary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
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
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(22.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Clear",
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun MobileCatchUpEmptyState(
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(AppColors.BrandMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = AppColors.Brand,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
