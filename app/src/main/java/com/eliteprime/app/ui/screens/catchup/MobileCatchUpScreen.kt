package com.eliteprime.app.ui.screens.catchup

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Brush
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
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.CatchUpProgram
import com.eliteprime.app.ui.components.MobileNavTab
import com.eliteprime.app.ui.components.MobileTopBar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object MobileCatchUpTheme {
    val BackgroundTop = Color(0xFF090514)
    val BackgroundBottom = Color(0xFF140C29)
    val PanelFill = Color(0xD9160E2C)
    val PanelBorder = Color(0x38A855F7)
    val CardFill = Color(0xCC1E1438)
    val CardSelectedFill = Color(0x38A855F7)
    val AccentAmber = Color(0xFFC084FC)
    val AccentGold = Color(0xFFD8B4FE)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB8B2C8)
    val TextMuted = Color(0xFF7C758E)
}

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
    val scope = rememberCoroutineScope()

    BackHandler { onBack() }

    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val bgBrush = remember {
        Brush.verticalGradient(
            colors = listOf(MobileCatchUpTheme.BackgroundTop, MobileCatchUpTheme.BackgroundBottom)
        )
    }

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

    val activeDayKey = selectedDayKey ?: dayTabs.firstOrNull()?.dayKey

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
    ) {
        if (isPortrait) {
            MobilePortraitCatchUpContent(
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                channels = channels,
                selectedChannel = selectedChannel,
                searchQuery = searchQuery,
                dayTabs = dayTabs,
                activeDayKey = activeDayKey,
                programs = programs,
                isLoadingPrograms = isLoadingPrograms,
                timeFormat = timeFormat,
                onSelectCategory = viewModel::selectCategory,
                onSelectChannel = viewModel::selectChannel,
                onSelectDay = viewModel::selectDay,
                onSearchChange = viewModel::setSearchQuery,
                onPlayProgram = handleProgramClick,
                onNavigateToSettings = onNavigateToSettings
            )
        } else {
            MobileLandscapeCatchUpContent(
                categories = categories,
                selectedCategoryId = selectedCategoryId,
                channels = channels,
                selectedChannel = selectedChannel,
                searchQuery = searchQuery,
                dayTabs = dayTabs,
                activeDayKey = activeDayKey,
                programs = programs,
                isLoadingPrograms = isLoadingPrograms,
                timeFormat = timeFormat,
                onSelectCategory = viewModel::selectCategory,
                onSelectChannel = viewModel::selectChannel,
                onSelectDay = viewModel::selectDay,
                onSearchChange = viewModel::setSearchQuery,
                onPlayProgram = handleProgramClick,
                onNavigateToHome = onNavigateToHome,
                onNavigateToLiveTv = onNavigateToLiveTv,
                onNavigateToRadar = onNavigateToRadar,
                onNavigateToMovies = onNavigateToMovies,
                onNavigateToSeries = onNavigateToSeries,
                onNavigateToFavorites = onNavigateToFavorites,
                onNavigateToSearch = onNavigateToSearch,
                onNavigateToSettings = onNavigateToSettings
            )
        }
    }
}

// ============================================================================
// 1. MOBILE PORTRAIT LAYOUT
// ============================================================================
@Composable
private fun MobilePortraitCatchUpContent(
    categories: List<Category>,
    selectedCategoryId: String?,
    channels: List<LiveStream>,
    selectedChannel: LiveStream?,
    searchQuery: String,
    dayTabs: List<CatchUpDayTab>,
    activeDayKey: String?,
    programs: List<CatchUpProgram>,
    isLoadingPrograms: Boolean,
    timeFormat: SimpleDateFormat,
    onSelectCategory: (String?) -> Unit,
    onSelectChannel: (LiveStream) -> Unit,
    onSelectDay: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayProgram: (CatchUpProgram) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var showSearchBar by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(bottom = 70.dp) // Leave space for ArenaBottomNavigationBar
    ) {
        // 1. Portrait Header Banner (Distinct Warm Amber/Violet Time-Machine Identity)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0x38FFB300),
                            Color(0x289C27B0),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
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
                            .size(38.dp)
                            .background(Color(0x33FFB300), RoundedCornerShape(12.dp))
                            .border(1.dp, MobileCatchUpTheme.AccentAmber, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = MobileCatchUpTheme.AccentAmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.catchup_header_badge),
                            color = MobileCatchUpTheme.AccentAmber,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = stringResource(R.string.catchup_header_title),
                            color = MobileCatchUpTheme.TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Portrait Quick Action Icons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar && searchQuery.isNotEmpty()) {
                                onSearchChange("")
                            }
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .background(
                                if (showSearchBar) MobileCatchUpTheme.CardSelectedFill else Color(0x18FFFFFF),
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Filter Channels",
                            tint = if (showSearchBar) MobileCatchUpTheme.AccentAmber else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
                                .edit()
                                .putString("preferred_orientation", "LANDSCAPE")
                                .apply()
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .background(Color(0x18FFFFFF), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScreenRotation,
                            contentDescription = "Rotate",
                            tint = MobileCatchUpTheme.AccentAmber,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier
                            .size(34.dp)
                            .background(Color(0x18FFFFFF), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            if (showSearchBar) {
                Spacer(modifier = Modifier.height(10.dp))
                MobileCatchUpSearchField(
                    query = searchQuery,
                    onQueryChange = onSearchChange,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (categories.isEmpty() && channels.isEmpty()) {
            MobileCatchUpEmptyState(
                title = stringResource(R.string.catchup_empty_channels),
                subtitle = stringResource(R.string.catchup_header_subtitle)
            )
            return@Column
        }

        // 2. Provider Categories Horizontal Pill Strip
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "ALL_CAT") {
                MobileCatchUpCategoryChip(
                    name = stringResource(R.string.nav_all_channels),
                    isSelected = selectedCategoryId == null || selectedCategoryId == "ALL",
                    onClick = { onSelectCategory("ALL") }
                )
            }
            items(categories, key = { it.id }) { category ->
                val isSelected = selectedCategoryId == category.categoryId
                MobileCatchUpCategoryChip(
                    name = category.categoryName,
                    isSelected = isSelected,
                    onClick = { onSelectCategory(category.categoryId) }
                )
            }
        }

        // 3. Horizontal Catch-Up Channels Carousel (Cards with Logo, Name & Archive Days Badge)
        if (channels.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(channels, key = { it.id }) { channel ->
                    val isSelected = selectedChannel?.id == channel.id
                    MobilePortraitChannelCard(
                        channel = channel,
                        isSelected = isSelected,
                        onClick = { onSelectChannel(channel) }
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.catchup_empty_channels),
                    color = MobileCatchUpTheme.TextMuted,
                    fontSize = 13.sp
                )
            }
        }

        // 4. Selected Channel Bar + Day Tabs + Program Timeline List
        if (selectedChannel != null) {
            // Selected Channel Summary
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = selectedChannel.name,
                        color = MobileCatchUpTheme.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val days = (selectedChannel.tvArchiveDuration.takeIf { it > 0 } ?: 3)
                    Box(
                        modifier = Modifier
                            .background(Color(0x28FFB300), RoundedCornerShape(6.dp))
                            .border(0.8.dp, Color(0x66FFB300), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.catchup_days_badge, days),
                            color = MobileCatchUpTheme.AccentGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.catchup_programs_count, programs.size),
                    color = MobileCatchUpTheme.TextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Calendar Day Selector Tabs
            if (dayTabs.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(dayTabs, key = { it.dayKey }) { dayTab ->
                        val isSelected = activeDayKey == dayTab.dayKey
                        MobileCatchUpDayTabPill(
                            dayTab = dayTab,
                            isSelected = isSelected,
                            onClick = { onSelectDay(dayTab.dayKey) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Program Vertical Timeline List
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    isLoadingPrograms -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MobileCatchUpTheme.AccentAmber)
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
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(
                                items = programs,
                                key = { "${it.id}_${it.startTimeMs}" }
                            ) { program ->
                                MobileCatchUpProgramCard(
                                    program = program,
                                    timeFormat = timeFormat,
                                    onClick = { onPlayProgram(program) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. MOBILE LANDSCAPE LAYOUT
// ============================================================================
@Composable
private fun MobileLandscapeCatchUpContent(
    categories: List<Category>,
    selectedCategoryId: String?,
    channels: List<LiveStream>,
    selectedChannel: LiveStream?,
    searchQuery: String,
    dayTabs: List<CatchUpDayTab>,
    activeDayKey: String?,
    programs: List<CatchUpProgram>,
    isLoadingPrograms: Boolean,
    timeFormat: SimpleDateFormat,
    onSelectCategory: (String?) -> Unit,
    onSelectChannel: (LiveStream) -> Unit,
    onSelectDay: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onPlayProgram: (CatchUpProgram) -> Unit,
    onNavigateToHome: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToRadar: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        // 1. Mobile Top Bar in Landscape with CATCH_UP selected
        MobileTopBar(
            activeTab = MobileNavTab.CATCH_UP,
            isScrolled = true,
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
        )

        // 2. Time-Machine Header Ribbon + Provider Categories Pills + Search Input
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Badge
            Row(
                modifier = Modifier
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0x38FFB300), Color(0x289C27B0))
                        ),
                        RoundedCornerShape(10.dp)
                    )
                    .border(1.dp, MobileCatchUpTheme.PanelBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = MobileCatchUpTheme.AccentAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.catchup_header_title),
                    color = MobileCatchUpTheme.AccentGold,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            // Provider Categories Horizontal Ribbon
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "ALL_CAT") {
                    MobileCatchUpCategoryChip(
                        name = stringResource(R.string.nav_all_channels),
                        isSelected = selectedCategoryId == null || selectedCategoryId == "ALL",
                        onClick = { onSelectCategory("ALL") }
                    )
                }
                items(categories, key = { it.id }) { category ->
                    val isSelected = selectedCategoryId == category.categoryId
                    MobileCatchUpCategoryChip(
                        name = category.categoryName,
                        isSelected = isSelected,
                        onClick = { onSelectCategory(category.categoryId) }
                    )
                }
            }

            // Compact Search Field
            MobileCatchUpSearchField(
                query = searchQuery,
                onQueryChange = onSearchChange,
                modifier = Modifier.width(190.dp)
            )
        }

        // 3. Main 2-Pane Split (Left: Catch-Up Channels List, Right: Day Tabs + 2-Column Program Grid)
        if (categories.isEmpty() && channels.isEmpty()) {
            MobileCatchUpEmptyState(
                title = stringResource(R.string.catchup_empty_channels),
                subtitle = stringResource(R.string.catchup_header_subtitle)
            )
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left Pane: Catch-Up Channels List (33% width)
            Column(
                modifier = Modifier
                    .weight(0.33f)
                    .fillMaxHeight()
                    .background(MobileCatchUpTheme.PanelFill, RoundedCornerShape(14.dp))
                    .border(1.dp, MobileCatchUpTheme.PanelBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp)
            ) {
                val activeCatName = categories.find { it.categoryId == selectedCategoryId }?.categoryName
                    ?: stringResource(R.string.nav_all_channels)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeCatName,
                        color = MobileCatchUpTheme.AccentGold,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = stringResource(R.string.catchup_channels_count, channels.size),
                        color = MobileCatchUpTheme.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(channels, key = { it.id }) { channel ->
                        val isSelected = selectedChannel?.id == channel.id
                        MobileLandscapeChannelRow(
                            channel = channel,
                            isSelected = isSelected,
                            onClick = { onSelectChannel(channel) }
                        )
                    }
                }
            }

            // Right Pane: Day Selector Tabs + 2-Column Time-Slot Cards (67% width)
            Column(
                modifier = Modifier
                    .weight(0.67f)
                    .fillMaxHeight()
                    .background(MobileCatchUpTheme.PanelFill, RoundedCornerShape(14.dp))
                    .border(1.dp, MobileCatchUpTheme.PanelBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                if (selectedChannel == null) {
                    MobileCatchUpEmptyState(
                        title = stringResource(R.string.catchup_empty_channels),
                        subtitle = stringResource(R.string.catchup_header_subtitle)
                    )
                } else {
                    // Header + Day Selector Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(0.42f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x22FFFFFF)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!selectedChannel.streamIcon.isNullOrBlank()) {
                                    SubcomposeAsyncImage(
                                        model = selectedChannel.streamIcon,
                                        contentDescription = selectedChannel.name,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(3.dp),
                                        contentScale = ContentScale.Fit
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.LiveTv,
                                        contentDescription = null,
                                        tint = MobileCatchUpTheme.AccentAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = selectedChannel.name,
                                    color = MobileCatchUpTheme.TextPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val days = (selectedChannel.tvArchiveDuration.takeIf { it > 0 } ?: 3)
                                Text(
                                    text = stringResource(R.string.catchup_days_badge, days),
                                    color = MobileCatchUpTheme.AccentGold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Horizontal Day Tabs
                        LazyRow(
                            modifier = Modifier.weight(0.58f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(dayTabs, key = { it.dayKey }) { dayTab ->
                                val isSelected = activeDayKey == dayTab.dayKey
                                MobileCatchUpDayTabPill(
                                    dayTab = dayTab,
                                    isSelected = isSelected,
                                    onClick = { onSelectDay(dayTab.dayKey) }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Program Grid
                    Box(modifier = Modifier.fillMaxSize()) {
                        when {
                            isLoadingPrograms -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = MobileCatchUpTheme.AccentAmber)
                                }
                            }

                            programs.isEmpty() -> {
                                MobileCatchUpEmptyState(
                                    title = stringResource(R.string.catchup_empty_programs),
                                    subtitle = stringResource(R.string.catchup_header_subtitle)
                                )
                            }

                            else -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(
                                        items = programs,
                                        key = { "${it.id}_${it.startTimeMs}" }
                                    ) { program ->
                                        MobileCatchUpProgramCard(
                                            program = program,
                                            timeFormat = timeFormat,
                                            onClick = { onPlayProgram(program) }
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

// ============================================================================
// SHARED MOBILE CATCH-UP COMPONENTS
// ============================================================================

@Composable
private fun MobileCatchUpCategoryChip(
    name: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isSelected) MobileCatchUpTheme.AccentAmber else MobileCatchUpTheme.CardFill,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) MobileCatchUpTheme.AccentGold else Color(0x24FFFFFF)
        )
    ) {
        Text(
            text = name,
            color = if (isSelected) Color.Black else MobileCatchUpTheme.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun MobilePortraitChannelCard(
    channel: LiveStream,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val archiveDays = (channel.tvArchiveDuration.takeIf { it > 0 } ?: 3)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MobileCatchUpTheme.CardSelectedFill else MobileCatchUpTheme.CardFill,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MobileCatchUpTheme.AccentAmber else Color(0x1FFFFFFF)
        ),
        modifier = Modifier
            .width(160.dp)
            .defaultMinSize(minHeight = 112.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0x22FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                if (!channel.streamIcon.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = channel.streamIcon,
                        contentDescription = channel.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(4.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = MobileCatchUpTheme.AccentAmber,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = channel.name,
                color = if (isSelected) MobileCatchUpTheme.AccentGold else MobileCatchUpTheme.TextPrimary,
                fontSize = 11.5.sp,
                lineHeight = 14.5.sp,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(5.dp))
            Box(
                modifier = Modifier
                    .background(Color(0x24FFB300), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = stringResource(R.string.catchup_days_badge, archiveDays),
                    color = MobileCatchUpTheme.AccentAmber,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MobileLandscapeChannelRow(
    channel: LiveStream,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val archiveDays = (channel.tvArchiveDuration.takeIf { it > 0 } ?: 3)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) MobileCatchUpTheme.CardSelectedFill else MobileCatchUpTheme.CardFill,
        border = BorderStroke(
            width = if (isSelected) 1.2.dp else 0.8.dp,
            color = if (isSelected) MobileCatchUpTheme.AccentAmber else Color(0x16FFFFFF)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0x18FFFFFF)),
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
                        imageVector = Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = MobileCatchUpTheme.AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = channel.name,
                    color = if (isSelected) MobileCatchUpTheme.AccentGold else MobileCatchUpTheme.TextPrimary,
                    fontSize = 12.sp,
                    lineHeight = 15.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.catchup_days_badge, archiveDays),
                    color = MobileCatchUpTheme.AccentAmber.copy(alpha = 0.85f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MobileCatchUpDayTabPill(
    dayTab: CatchUpDayTab,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val label = when (dayTab.relativeIndex) {
        0 -> "${stringResource(R.string.catchup_today)} (${dayTab.displayDate})"
        1 -> "${stringResource(R.string.catchup_yesterday)} (${dayTab.displayDate})"
        else -> dayTab.displayDate
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) MobileCatchUpTheme.AccentAmber else MobileCatchUpTheme.CardFill,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) MobileCatchUpTheme.AccentGold else Color(0x22FFFFFF)
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = if (isSelected) Color.Black else MobileCatchUpTheme.AccentAmber,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                color = if (isSelected) Color.Black else MobileCatchUpTheme.TextPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MobileCatchUpProgramCard(
    program: CatchUpProgram,
    timeFormat: SimpleDateFormat,
    onClick: () -> Unit
) {
    val startText = remember(program.startTimeMs) {
        timeFormat.format(Date(program.startTimeMs))
    }
    val endText = remember(program.endTimeMs) {
        timeFormat.format(Date(program.endTimeMs))
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(13.dp),
        color = MobileCatchUpTheme.CardFill,
        border = BorderStroke(1.dp, Color(0x28FFB300)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Top Row: Time Range Pill + Duration + Replay Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Time Range Badge
                    Row(
                        modifier = Modifier
                            .background(Color(0x22FFB300), RoundedCornerShape(7.dp))
                            .border(0.8.dp, Color(0x55FFB300), RoundedCornerShape(7.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = null,
                            tint = MobileCatchUpTheme.AccentGold,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "$startText - $endText",
                            color = MobileCatchUpTheme.AccentGold,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    // Duration Badge
                    Text(
                        text = "${program.durationMinutes} min",
                        color = MobileCatchUpTheme.TextMuted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Right: Replay Button Pill
                Row(
                    modifier = Modifier
                        .background(MobileCatchUpTheme.AccentAmber, RoundedCornerShape(20.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.catchup_replay_btn),
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.catchup_replay_btn),
                        color = Color.Black,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Full-Width Program Title (multi-line so full title is readable)
            Text(
                text = program.title,
                color = MobileCatchUpTheme.TextPrimary,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )

            if (program.description.isNotBlank()) {
                Text(
                    text = program.description,
                    color = MobileCatchUpTheme.TextSecondary,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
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
            .height(36.dp)
            .background(MobileCatchUpTheme.CardFill, RoundedCornerShape(10.dp))
            .border(1.dp, Color(0x33FFB300), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = MobileCatchUpTheme.AccentAmber,
            modifier = Modifier.size(16.dp)
        )
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.catchup_search_channels),
                    color = MobileCatchUpTheme.TextMuted,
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
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(MobileCatchUpTheme.AccentAmber),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Clear",
                tint = MobileCatchUpTheme.TextSecondary,
                modifier = Modifier
                    .size(16.dp)
                    .clickable { onQueryChange("") }
            )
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
                    .background(Color(0x22FFB300), CircleShape)
                    .border(1.dp, Color(0x55FFB300), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.HistoryToggleOff,
                    contentDescription = null,
                    tint = MobileCatchUpTheme.AccentAmber,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                color = MobileCatchUpTheme.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                color = MobileCatchUpTheme.TextSecondary,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
