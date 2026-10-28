package com.eliteprime.app.ui.tv.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.ui.components.ArenaLiveThumbnailPlaceholder
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.HomeCategoryRow
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.core.TvGlassPane
import com.eliteprime.app.ui.tv.core.TvMetadataInfo
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import com.eliteprime.app.util.DeviceRenderProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// --- COLOR PALETTE FOR ARENALIVE CINEMATIC REDESIGN ---
private object ArenaTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark
    val SurfaceDark = Color(0xFF141820)         // Dark Glass Surface
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan Focus Glow
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast white
    val TextMuted = Color(0xFFA0A5B5)           // Muted gray metadata
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Glass
}

private data class TvHeroDetails(
    val id: Long,
    val title: String,
    val overview: String?,
    val backdropUrl: String?,
    val posterUrl: String?,
    val voteAverage: Double?,
    val year: String?,
    val genre: String?,
    val type: String, // "movie", "series", "history"
    val originalItem: Any
)

private fun Any.toHeroDetails(): TvHeroDetails? {
    return when (this) {
        is Movie -> TvHeroDetails(
            id = id,
            title = name,
            overview = plot,
            backdropUrl = backdropUrl ?: streamIcon,
            posterUrl = streamIcon ?: backdropUrl,
            voteAverage = rating.takeIf { it > 0 },
            year = releaseDate?.take(4),
            genre = genre,
            type = "movie",
            originalItem = this
        )
        is Series -> TvHeroDetails(
            id = id,
            title = name,
            overview = plot,
            backdropUrl = backdropUrl ?: cover,
            posterUrl = cover ?: backdropUrl,
            voteAverage = rating.takeIf { it > 0 },
            year = releaseDate?.take(4),
            genre = genre,
            type = "series",
            originalItem = this
        )
        is PlaybackHistory -> TvHeroDetails(
            id = streamId,
            title = name,
            overview = null,
            backdropUrl = backdropUrl ?: posterUrl,
            posterUrl = posterUrl ?: backdropUrl,
            voteAverage = null,
            year = null,
            genre = null,
            type = if (type.contains("series")) "series" else "movie",
            originalItem = this
        )
        is TrendingItem<*> -> TvHeroDetails(
            id = tmdbId.toLong(),
            title = title,
            overview = overview,
            backdropUrl = backdropUrl ?: posterUrl,
            posterUrl = posterUrl ?: backdropUrl,
            voteAverage = voteAverage,
            year = releaseDate?.take(4),
            genre = genres.firstOrNull(),
            type = if (localMatch is Series) "series" else "movie",
            originalItem = localMatch ?: this
        )
        else -> null
    }
}

@Composable
fun TvHomeScreen(
    onNavigateToLive: () -> Unit = {},
    onNavigateToMovies: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTrending: () -> Unit = {},
    onNavigateToContinueWatching: () -> Unit = {},
    onMovieClick: (Movie) -> Unit = {},
    onSeriesClick: (Series) -> Unit = {},
    onResumeHistoryItem: (PlaybackHistory) -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var showExitDialog by remember { mutableStateOf(false) }
    var historyToRemove by remember { mutableStateOf<PlaybackHistory?>(null) }

    BackHandler {
        showExitDialog = true
    }

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    if (historyToRemove != null) {
        val target = historyToRemove!!
        TvConfirmDialog(
            title = stringResource(R.string.history_remove_title),
            message = stringResource(R.string.history_remove_msg, target.name),
            confirmText = stringResource(R.string.generic_remove),
            confirmColor = Color(0xFFEF5350),
            icon = Icons.Default.Delete,
            onConfirm = {
                viewModel.removeFromHistory(target)
                historyToRemove = null
            },
            onDismiss = { historyToRemove = null }
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()
    
    // Explicit Focus Requesters for deterministic D-Pad transitions
    val topBarFocusRequester = remember { FocusRequester() }
    val heroPlayFocusRequester = remember { FocusRequester() }

    // Request initial focus on Play button when screen opens
    LaunchedEffect(Unit) {
        delay(350)
        try {
            heroPlayFocusRequester.requestFocus()
        } catch (_: Exception) {
            try { topBarFocusRequester.requestFocus() } catch (_: Exception) {}
        }
    }

    // Dynamic Hero Banner Focus tracking
    var focusedHero by remember { mutableStateOf<TvHeroDetails?>(null) }

    // Fallback default Hero item if no row item is focused yet
    val defaultHero = remember(uiState) {
        uiState.recentlyAdded.firstOrNull()?.toHeroDetails()
            ?: uiState.trendingMovies.firstOrNull()?.toHeroDetails()
            ?: uiState.continueWatching.firstOrNull()?.toHeroDetails()
    }

    val activeHero = focusedHero ?: defaultHero

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaTheme.Background)
    ) {
        // --- 1. FULLSCREEN HERO BACKDROP WITH GRADIENT OVERLAYS ---
        activeHero?.let { hero ->
            Crossfade(
                targetState = hero.backdropUrl ?: hero.posterUrl,
                animationSpec = tween(800),
                label = "heroBackdropFade"
            ) { imageUrl ->
                Box(modifier = Modifier.fillMaxSize()) {
                    SubcomposeAsyncImage(
                        model = imageUrl,
                        contentDescription = hero.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
                        error = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) }
                    )

                    // Vertical bottom-to-top gradient
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        ArenaTheme.Background.copy(alpha = 0.5f),
                                        ArenaTheme.Background
                                    ),
                                    startY = 100f
                                )
                            )
                    )

                    // Horizontal left-to-right gradient (for Arabic/RTL text clarity)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        ArenaTheme.Background.copy(alpha = 0.95f),
                                        ArenaTheme.Background.copy(alpha = 0.65f),
                                        Color.Transparent
                                    ),
                                    endX = 1100f
                                )
                            )
                    )
                }
            }
        }

        // --- 2. MAIN SCROLLABLE CONTENT (HERO BILLBOARD + SWIMLANES) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 80.dp, bottom = 60.dp)
        ) {
            // --- A. HERO BILLBOARD METADATA & BUTTONS ---
            item {
                activeHero?.let { hero ->
                    HeroBanner(
                        hero = hero,
                        topBarFocusRequester = topBarFocusRequester,
                        heroPlayFocusRequester = heroPlayFocusRequester,
                        onPlayClick = {
                            when (val item = hero.originalItem) {
                                is Movie -> onMovieClick(item)
                                is Series -> onSeriesClick(item)
                                is PlaybackHistory -> onResumeHistoryItem(item)
                                is TrendingItem<*> -> {
                                    if (item.localMatch is Movie) onMovieClick(item.localMatch)
                                    else if (item.localMatch is Series) onSeriesClick(item.localMatch)
                                }
                            }
                        },
                        onDetailsClick = {
                            when (val item = hero.originalItem) {
                                is Movie -> onMovieClick(item)
                                is Series -> onSeriesClick(item)
                                is PlaybackHistory -> onResumeHistoryItem(item)
                                is TrendingItem<*> -> {
                                    if (item.localMatch is Movie) onMovieClick(item.localMatch)
                                    else if (item.localMatch is Series) onSeriesClick(item.localMatch)
                                }
                            }
                        }
                    )
                } ?: Spacer(modifier = Modifier.height(260.dp))
            }

            // --- B. SWIMLANE ROW 1: "متابعة المشاهدة" (CONTINUE WATCHING) ---
            // Rendered ONLY if local playback history exists in ObjectBox
            if (uiState.continueWatching.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "متابعة المشاهدة"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(horizontal = 36.dp)
                        ) {
                            itemsIndexed(uiState.continueWatching) { _, history ->
                                ContinueWatchingCard(
                                    history = history,
                                    onFocused = { focusedHero = history.toHeroDetails() },
                                    onClick = { onResumeHistoryItem(history) },
                                    onLongClick = { historyToRemove = history }
                                )
                            }
                        }
                    }
                }
            }

            // --- C. SWIMLANE ROW 2: "أضيف حديثاً" (RECENTLY ADDED) ---
            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "أضيف حديثاً"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(horizontal = 36.dp)
                        ) {
                            itemsIndexed(uiState.recentlyAdded) { _, item ->
                                MoviePosterCard(
                                    item = item,
                                    onFocused = { item.toHeroDetails()?.let { focusedHero = it } },
                                    onClick = {
                                        when (item) {
                                            is Movie -> onMovieClick(item)
                                            is Series -> onSeriesClick(item)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // --- D. DYNAMIC CATEGORY SWIMLANES (FETCHED DIRECTLY FROM XTREAM API) ---
            // Automatically skips any category that contains 0 streams
            itemsIndexed(uiState.categoryRows) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(horizontal = 36.dp)
                        ) {
                            itemsIndexed(categoryRow.items) { _, item ->
                                MoviePosterCard(
                                    item = item,
                                    onFocused = { item.toHeroDetails()?.let { focusedHero = it } },
                                    onClick = {
                                        when (item) {
                                            is Movie -> onMovieClick(item)
                                            is Series -> onSeriesClick(item)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 3. TOP NAVIGATION BAR (SCROLL-AWARE FROSTED GLASS) ---
        ArenaTopBar(
            isScrolled = !isTopScrolled.value,
            topBarFocusRequester = topBarFocusRequester,
            heroPlayFocusRequester = heroPlayFocusRequester,
            onNavigateToLive = onNavigateToLive,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings
        )
    }
}

// ============================================================================
// TOP BAR ARCHITECTURE (ArenaTopBar)
// ============================================================================

@Composable
fun ArenaTopBar(
    isScrolled: Boolean,
    topBarFocusRequester: FocusRequester,
    heroPlayFocusRequester: FocusRequester,
    onNavigateToLive: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isScrolled) ArenaTheme.TopBarFrosted else Color.Transparent

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp),
        color = backgroundColor,
        tonalElevation = if (isScrolled) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Start: App Logo / Branding "ArenaLive"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArenaLiveLogo(modifier = Modifier.height(36.dp))
            }

            // Middle: TV D-Pad Focusable Navigation Links
            Row(
                modifier = Modifier
                    .focusGroup()
                    .focusProperties {
                        down = heroPlayFocusRequester
                    },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArenaTopBarNavItem("البث المباشر", Icons.Default.Tv, onClick = onNavigateToLive, focusRequester = topBarFocusRequester)
                ArenaTopBarNavItem("الأفلام", Icons.Default.Movie, onClick = onNavigateToMovies)
                ArenaTopBarNavItem("المسلسلات", Icons.Default.TvOff, onClick = onNavigateToSeries)
                ArenaTopBarNavItem("المفضلة", Icons.Default.Star, onClick = onNavigateToFavorites)
                ArenaTopBarNavItem("البحث", Icons.Default.Search, onClick = onNavigateToSearch)
            }

            // End: Settings / Profile Action
            ArenaTopBarIconButton(
                icon = Icons.Default.Settings,
                contentDescription = "Settings",
                onClick = onNavigateToSettings
            )
        }
    }
}

@Composable
private fun ArenaTopBarNavItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    focusRequester: FocusRequester? = null
) {
    var isFocused by remember { mutableStateOf(false) }

    val baseModifier = Modifier
        .onFocusChanged { isFocused = it.isFocused }
        .height(38.dp)

    val finalModifier = if (focusRequester != null) {
        baseModifier.focusRequester(focusRequester)
    } else {
        baseModifier
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = finalModifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(19.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) ArenaTheme.AccentCyan else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = ArenaTheme.AccentCyan
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isFocused) Color.Black else ArenaTheme.TextWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (isFocused) Color.Black else ArenaTheme.TextWhite,
                fontSize = 13.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ArenaTopBarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .size(40.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) ArenaTheme.AccentCyan else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = ArenaTheme.AccentCyan
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isFocused) Color.Black else ArenaTheme.TextWhite,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ============================================================================
// HERO BILLBOARD (HeroBanner)
// ============================================================================

@Composable
private fun HeroBanner(
    hero: TvHeroDetails,
    topBarFocusRequester: FocusRequester,
    heroPlayFocusRequester: FocusRequester,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 36.dp, end = 36.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Title
        Text(
            text = hero.title,
            color = ArenaTheme.TextWhite,
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // 2. Metadata Tags Row (Rating, Year, Genre)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            hero.voteAverage?.let { rating ->
                Surface(
                    color = ArenaTheme.AccentCyan.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, ArenaTheme.AccentCyan)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Rating",
                            tint = ArenaTheme.AccentCyan,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = String.format("%.1f", rating),
                            color = ArenaTheme.AccentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            hero.year?.let { yr ->
                Text(
                    text = yr,
                    color = ArenaTheme.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            hero.genre?.let { g ->
                Text(
                    text = "•  $g",
                    color = ArenaTheme.TextMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 3. Synopsis / Plot
        if (!hero.overview.isNullOrBlank()) {
            Text(
                text = hero.overview,
                color = ArenaTheme.TextMuted,
                fontSize = 14.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 20.sp,
                modifier = Modifier.fillMaxWidth(0.55f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. Two Prominent TV Focusable Action Buttons
        Row(
            modifier = Modifier
                .focusGroup()
                .focusProperties {
                    up = topBarFocusRequester
                },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Button 1: "تشغيل الآن" (Play Now)
            var isPlayFocused by remember { mutableStateOf(false) }
            TvSurfaceCard(
                onClick = onPlayClick,
                modifier = Modifier
                    .focusRequester(heroPlayFocusRequester)
                    .onFocusChanged { isPlayFocused = it.isFocused }
                    .height(44.dp),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = ArenaTheme.AccentCyan,
                    focusedContainerColor = ArenaTheme.AccentCyan
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, Color.White))
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "تشغيل الآن",
                        color = Color.Black,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Button 2: "المزيد من التفاصيل" (More Details)
            var isDetailsFocused by remember { mutableStateOf(false) }
            TvSurfaceCard(
                onClick = onDetailsClick,
                modifier = Modifier
                    .onFocusChanged { isDetailsFocused = it.isFocused }
                    .height(44.dp),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.12f),
                    focusedContainerColor = Color.White.copy(alpha = 0.25f)
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(BorderStroke(2.dp, ArenaTheme.AccentCyan))
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Details",
                        tint = ArenaTheme.TextWhite,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "المزيد من التفاصيل",
                        color = ArenaTheme.TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

// ============================================================================
// CONTENT ROW CONTAINER & POSTER CARDS
// ============================================================================

@Composable
private fun TvContentRowSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 12.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 36.dp, bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .background(ArenaTheme.AccentCyan, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = ArenaTheme.TextWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
        content()
    }
}

@Composable
private fun MoviePosterCard(
    item: Any,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = when (item) {
        is Movie -> item.streamIcon ?: item.backdropUrl
        is Series -> item.cover ?: item.backdropUrl
        is TrendingItem<*> -> item.posterUrl
        else -> null
    }

    val title = when (item) {
        is Movie -> item.name
        is Series -> item.name
        is TrendingItem<*> -> item.title
        else -> ""
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .width(135.dp)
            .aspectRatio(2f / 3f)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, ArenaTheme.AccentCyan))
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            SubcomposeAsyncImage(
                model = posterUrl,
                contentDescription = title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
                error = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) }
            )

            if (isFocused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            )
                        ),
                    contentAlignment = Alignment.BottomStart
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    history: PlaybackHistory,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var longPressJob: Job? by remember { mutableStateOf(null) }
    val scope = rememberCoroutineScope()

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .width(220.dp)
            .aspectRatio(16f / 9f)
            .onFocusChanged {
                isFocused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onKeyEvent { keyEvent ->
                if (keyEvent.key == Key.DirectionCenter || keyEvent.key == Key.Enter) {
                    when (keyEvent.type) {
                        KeyEventType.KeyDown -> {
                            if (longPressJob == null) {
                                longPressJob = scope.launch {
                                    delay(800)
                                    onLongClick()
                                    longPressJob = null
                                }
                            }
                        }
                        KeyEventType.KeyUp -> {
                            longPressJob?.cancel()
                            longPressJob = null
                        }
                    }
                }
                false
            },
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, ArenaTheme.AccentCyan))
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            SubcomposeAsyncImage(
                model = history.backdropUrl ?: history.posterUrl,
                contentDescription = history.name,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.85f),
                contentScale = ContentScale.Crop,
                loading = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) },
                error = { ArenaLiveThumbnailPlaceholder(Modifier.fillMaxSize()) }
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    ),
                contentAlignment = Alignment.BottomStart
            ) {
                Text(
                    text = history.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp)
                )
            }

            // Linear Progress Bar indicating watched duration
            val progress = if (history.durationMs > 0) history.lastPositionMs.toFloat() / history.durationMs else 0f
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.2f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(ArenaTheme.AccentCyan)
                )
            }
        }
    }
}
