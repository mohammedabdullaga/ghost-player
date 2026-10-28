package com.eliteprime.app.ui.tv.screens

import android.app.Activity
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.HomeCategoryRow
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ============================================================================
// CINEMATIC THEME & COLOR SPECIFICATIONS
// ============================================================================
private object ArenaTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark (#0B0E14)
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan Focus Glow (#00E5FF)
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Button Teal (#00D2C4)
    val FocusBrightTeal = Color(0xFF00F0E0)     // Focused Button Bright Teal (#00F0E0)
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast title white
    val TextMuted = Color(0xFFA0A5B5)           // Muted metadata gray (#A0A5B5)
    val TextSynopsis = Color(0xFFC0C4CC)        // Synopsis readable light gray (#C0C4CC)
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Glass
}

// Helper to strip technical IPTV stream prefixes and suffixes
fun cleanStreamName(rawName: String): String {
    if (rawName.isBlank()) return rawName
    return rawName
        .replace(Regex("(?i)^(\\s*(\\|[A-Z0-9_-]+\\||[A-Z0-9_-]+-AR\\s*-?|[A-Z0-9_-]+\\s*\\|\\s*|4K-AR|-AR-|VIP-|HEVC-|FHD-|HD-))+\\s*"), "")
        .replace(Regex("(?i)\\s*\\|\\s*(4K|FHD|HD|SD|HEVC|VIP|AR)\\s*$"), "")
        .replace(Regex("(?i)\\s*\\(\\s*(4K|FHD|HD|2024|2023|2022)\\s*\\)\\s*$"), "")
        .trim()
        .ifBlank { rawName }
}

private data class TvHeroDetails(
    val id: Long,
    val rawTitle: String,
    val cleanTitle: String,
    val overview: String?,
    val backdropUrl: String?,
    val posterUrl: String?,
    val voteAverage: Double?,
    val year: String?,
    val genre: String?,
    val qualityTag: String,
    val ratingTag: String,
    val type: String,
    val originalItem: Any
)

private fun Any.toHeroDetails(): TvHeroDetails? {
    return when (this) {
        is Movie -> {
            val cleaned = cleanStreamName(name)
            TvHeroDetails(
                id = id,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = plot,
                backdropUrl = backdropUrl ?: streamIcon,
                posterUrl = streamIcon ?: backdropUrl,
                voteAverage = rating.takeIf { it > 0 },
                year = releaseDate?.take(4),
                genre = genre,
                qualityTag = if (name.contains("4K", ignoreCase = true)) "4K" else "FHD",
                ratingTag = "+16",
                type = "movie",
                originalItem = this
            )
        }
        is Series -> {
            val cleaned = cleanStreamName(name)
            TvHeroDetails(
                id = id,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = plot,
                backdropUrl = backdropUrl ?: cover,
                posterUrl = cover ?: backdropUrl,
                voteAverage = rating.takeIf { it > 0 },
                year = releaseDate?.take(4),
                genre = genre,
                qualityTag = "FHD",
                ratingTag = "+16",
                type = "series",
                originalItem = this
            )
        }
        is PlaybackHistory -> {
            val cleaned = cleanStreamName(name)
            TvHeroDetails(
                id = streamId,
                rawTitle = name,
                cleanTitle = cleaned,
                overview = null,
                backdropUrl = backdropUrl ?: posterUrl,
                posterUrl = posterUrl ?: backdropUrl,
                voteAverage = null,
                year = null,
                genre = null,
                qualityTag = "HD",
                ratingTag = "+16",
                type = if (type.contains("series")) "series" else "movie",
                originalItem = this
            )
        }
        is TrendingItem<*> -> {
            val cleaned = cleanStreamName(title)
            TvHeroDetails(
                id = tmdbId.toLong(),
                rawTitle = title,
                cleanTitle = cleaned,
                overview = overview,
                backdropUrl = backdropUrl ?: posterUrl,
                posterUrl = posterUrl ?: backdropUrl,
                voteAverage = voteAverage,
                year = releaseDate?.take(4),
                genre = genres.firstOrNull(),
                qualityTag = "4K",
                ratingTag = "+16",
                type = if (localMatch is Series) "series" else "movie",
                originalItem = localMatch ?: this
            )
        }
        else -> null
    }
}

// ============================================================================
// MAIN REDESIGNED HOME SCREEN
// ============================================================================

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

    // --- BANNER POOL SELECTION & AUTO-SHUFFLE (DECOUPLED FROM D-PAD FOCUS) ---
    val bannerPool = remember(uiState.categoryRows, uiState.recentlyAdded) {
        val poolFromCategories = uiState.categoryRows.take(3).flatMap { it.items }
        val poolCandidate = if (poolFromCategories.isNotEmpty()) poolFromCategories else uiState.recentlyAdded
        poolCandidate
            .mapNotNull { it.toHeroDetails() }
            .filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
            .shuffled()
    }

    var currentFeaturedIndex by remember { mutableIntStateOf(0) }

    // Auto-shuffle timer: switches featured item every 12 seconds
    LaunchedEffect(bannerPool) {
        if (bannerPool.isNotEmpty()) {
            while (isActive) {
                delay(12000) // 12 seconds
                currentFeaturedIndex = (currentFeaturedIndex + 1) % bannerPool.size
            }
        }
    }

    val currentFeaturedItem = remember(bannerPool, currentFeaturedIndex) {
        bannerPool.getOrNull(currentFeaturedIndex)
            ?: uiState.recentlyAdded.firstOrNull()?.toHeroDetails()
            ?: uiState.trendingMovies.firstOrNull()?.toHeroDetails()
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    // LAYOUT ARCHITECTURE (HERO SPOTLIGHT CONTAINER)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaTheme.Background)
    ) {
        // --- A. HERO SPOTLIGHT BACKDROP CONTAINER (Top 55% Height) ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(ArenaTheme.Background)
        ) {
            // A1. HERO BACKDROP IMAGE (Positioned to the Left with ContentScale.Crop)
            currentFeaturedItem?.let { hero ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f) // Covers ~65% width on the left
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                ) {
                    Crossfade(
                        targetState = hero.backdropUrl ?: hero.posterUrl,
                        animationSpec = tween(1000),
                        label = "heroSpotlightFade"
                    ) { imageUrl ->
                        SubcomposeAsyncImage(
                            model = imageUrl,
                            contentDescription = hero.cleanTitle,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                            error = { ShimmerBox(Modifier.fillMaxSize()) }
                        )
                    }

                    // Vignette Shadow 1: Right-to-Left Dark Gradient (Blends into right content area)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0x990B0E14),
                                        ArenaTheme.Background
                                    ),
                                    startX = 0f
                                )
                            )
                    )

                    // Vignette Shadow 2: Bottom Fade into Rows
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0x880B0E14),
                                        ArenaTheme.Background
                                    ),
                                    startY = 100f
                                )
                            )
                    )

                    // Vignette Shadow 3: Top Fade for Navigation Bar Legibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xCC0B0E14),
                                        Color.Transparent
                                    ),
                                    endY = 120f
                                )
                            )
                    )
                }
            }

            // A2. HERO METADATA (Positioned strictly on the Right / RTL End)
            currentFeaturedItem?.let { hero ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.50f)
                        .align(Alignment.CenterEnd)
                        .padding(end = 48.dp, top = 60.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    // Formatted Clean Title
                    Text(
                        text = hero.cleanTitle,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(2f, 2f),
                                blurRadius = 8f
                            )
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Metadata Badges (Year • Duration/Seasons • 4K • +16 • Genre)
                    HeroMetadataTags(hero = hero)

                    Spacer(modifier = Modifier.height(12.dp))

                    // Short Synopsis
                    if (!hero.overview.isNullOrBlank()) {
                        Text(
                            text = hero.overview,
                            style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFA0A5B5)),
                            fontSize = 14.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // CTA Buttons
                    Row(
                        modifier = Modifier
                            .focusGroup()
                            .focusProperties {
                                up = topBarFocusRequester
                            },
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Secondary Details Button
                        SecondaryTvButton(
                            text = "المزيد من التفاصيل",
                            icon = Icons.Default.Info,
                            onClick = {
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

                        // Primary Play Button
                        PrimaryTvButton(
                            text = "تشغيل الآن",
                            icon = Icons.Default.PlayArrow,
                            focusRequester = heroPlayFocusRequester,
                            onClick = {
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
                    }
                }
            }
        }

        // --- B. SCROLLABLE CONTENT LAYER (SWIMLANES OVERLAYING THE LOWER HALF) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 280.dp, bottom = 48.dp)
        ) {
            // ITEM 1: "متابعة المشاهدة" (CONTINUE WATCHING)
            // Show ONLY if local playback history is NOT empty.
            if (uiState.continueWatching.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "متابعة المشاهدة"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(horizontal = 48.dp)
                        ) {
                            itemsIndexed(uiState.continueWatching) { _, history ->
                                ContinueWatchingCard(
                                    history = history,
                                    onClick = { onResumeHistoryItem(history) },
                                    onLongClick = { historyToRemove = history }
                                )
                            }
                        }
                    }
                }
            }

            // ITEM 2: "أضيف حديثاً" (RECENTLY ADDED)
            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "أضيف حديثاً"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(horizontal = 48.dp)
                        ) {
                            itemsIndexed(uiState.recentlyAdded) { _, item ->
                                MoviePosterCard(
                                    item = item,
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

            // ITEM 3+: DYNAMIC XTREAM CATEGORIES
            // Render each category only if it has streams.
            itemsIndexed(uiState.categoryRows) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            contentPadding = PaddingValues(horizontal = 48.dp)
                        ) {
                            itemsIndexed(categoryRow.items) { _, item ->
                                MoviePosterCard(
                                    item = item,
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

        // --- C. TOP NAVIGATION BAR (FIXED SAFE PADDING FROM TOP EDGE) ---
        ArenaTopBar(
            isScrolled = !isTopScrolled.value,
            topBarFocusRequester = topBarFocusRequester,
            heroPlayFocusRequester = heroPlayFocusRequester,
            onNavigateToLive = onNavigateToLive,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = onNavigateToFavorites,
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp, vertical = 20.dp)
        )
    }
}

// ============================================================================
// HERO METADATA TAGS & BUTTONS
// ============================================================================

@Composable
private fun HeroMetadataTags(hero: TvHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Star Rating
        hero.voteAverage?.let { rating ->
            Surface(
                color = ArenaTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, ArenaTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = "Rating",
                        tint = ArenaTheme.PrimaryTeal,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = ArenaTheme.PrimaryTeal,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Year
        hero.year?.let { yr ->
            Text(
                text = yr,
                color = ArenaTheme.TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Quality Badge ("4K" / "FHD")
        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
        ) {
            Text(
                text = hero.qualityTag,
                color = ArenaTheme.TextWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Age Rating Badge ("+16")
        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(4.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
        ) {
            Text(
                text = hero.ratingTag,
                color = ArenaTheme.TextWhite,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Genre Tag with Dot Separator
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = ArenaTheme.TextMuted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun PrimaryTvButton(
    text: String,
    icon: ImageVector,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val baseModifier = Modifier
        .onFocusChanged { isFocused = it.isFocused }
        .height(44.dp)

    val finalModifier = if (focusRequester != null) {
        baseModifier.focusRequester(focusRequester)
    } else {
        baseModifier
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = finalModifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) ArenaTheme.FocusBrightTeal else ArenaTheme.PrimaryTeal,
            focusedContainerColor = ArenaTheme.FocusBrightTeal
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.5.dp, Color.White))
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = Color.Black,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                color = Color.Black,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SecondaryTvButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(44.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f),
            focusedContainerColor = Color.White.copy(alpha = 0.35f)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.5.dp, ArenaTheme.PrimaryTeal)),
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)))
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = ArenaTheme.TextWhite,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = text,
                color = ArenaTheme.TextWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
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
            .height(68.dp),
        color = backgroundColor,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = if (isScrolled) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Start: App Logo / Branding "ArenaLive"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArenaLiveLogo(modifier = Modifier.height(34.dp))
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
            containerColor = if (isFocused) ArenaTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = ArenaTheme.PrimaryTeal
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
            containerColor = if (isFocused) ArenaTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = ArenaTheme.PrimaryTeal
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
// CONTENT ROW CONTAINERS & POSTER CARDS WITH BORDER FOCUS GLOW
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
            modifier = Modifier.padding(start = 48.dp, bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(18.dp)
                    .background(ArenaTheme.PrimaryTeal, RoundedCornerShape(2.dp))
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
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = when (item) {
        is Movie -> item.streamIcon ?: item.backdropUrl
        is Series -> item.cover ?: item.backdropUrl
        is TrendingItem<*> -> item.posterUrl
        else -> null
    }

    val rawTitle = when (item) {
        is Movie -> item.name
        is Series -> item.name
        is TrendingItem<*> -> item.title
        else -> ""
    }

    val cleanTitle = remember(rawTitle) { cleanStreamName(rawTitle) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(250),
        label = "posterScale"
    )

    Box(
        modifier = Modifier
            .width(138.dp)
            .aspectRatio(2f / 3f)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
                            shape = RoundedCornerShape(12.dp)
                        )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged {
                isFocused = it.isFocused
            }
            .clickable { onClick() }
    ) {
        SubcomposeAsyncImage(
            model = posterUrl,
            contentDescription = cleanTitle,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            loading = { ShimmerBox(Modifier.fillMaxSize()) },
            error = { ShimmerBox(Modifier.fillMaxSize()) }
        )

        if (isFocused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                        )
                    ),
                contentAlignment = Alignment.BottomStart
            ) {
                Text(
                    text = cleanTitle,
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

@Composable
private fun ContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var longPressJob: Job? by remember { mutableStateOf(null) }
    val scope = rememberCoroutineScope()

    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(250),
        label = "cwScale"
    )

    Box(
        modifier = Modifier
            .width(220.dp)
            .aspectRatio(16f / 9f)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(12.dp),
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
                            shape = RoundedCornerShape(12.dp)
                        )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(12.dp))
            .onFocusChanged {
                isFocused = it.isFocused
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
            }
            .clickable { onClick() }
    ) {
        SubcomposeAsyncImage(
            model = history.backdropUrl ?: history.posterUrl,
            contentDescription = cleanTitle,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.88f),
            contentScale = ContentScale.Crop,
            loading = { ShimmerBox(Modifier.fillMaxSize()) },
            error = { ShimmerBox(Modifier.fillMaxSize()) }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f))
                    )
                ),
            contentAlignment = Alignment.BottomStart
        ) {
            Text(
                text = cleanTitle,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(10.dp)
            )
        }

        // Linear Progress Bar in Teal indicating watched percentage
        val progress = if (history.durationMs > 0) history.lastPositionMs.toFloat() / history.durationMs else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(4.dp),
            color = ArenaTheme.PrimaryTeal,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
    }
}

// ============================================================================
// SHIMMER PLACEHOLDER FOR IMAGE LOADING
// ============================================================================

@Composable
fun ShimmerBox(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerTranslate"
    )

    val shimmerBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF141820),
            Color(0xFF222B38),
            Color(0xFF141820)
        ),
        start = Offset(translateAnim - 200f, translateAnim - 200f),
        end = Offset(translateAnim, translateAnim)
    )

    Box(
        modifier = modifier.background(shimmerBrush)
    )
}
