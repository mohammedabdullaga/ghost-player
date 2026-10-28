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
// MAIN REDESIGNED HOME SCREEN (COMPACT METRICS & LTR ORIENTED)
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

    // --- TMDB-ONLY BANNER POOL LOGIC (Zero Empty Metadata Safeguard) ---
    val eligibleBannerItems = remember(uiState.categoryRows, uiState.recentlyAdded, uiState.trendingMovies) {
        val poolFromCategories = uiState.categoryRows.take(3).flatMap { it.items }
        val candidates = (poolFromCategories + uiState.recentlyAdded + uiState.trendingMovies)
            .mapNotNull { it.toHeroDetails() }

        // Filter strictly for items with valid backdrop AND non-empty plot (> 20 chars)
        val enriched = candidates.filter { item ->
            val hasBackdrop = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
            val hasPlot = !item.overview.isNullOrBlank() && item.overview.length > 20
            hasBackdrop && hasPlot
        }.distinctBy { it.cleanTitle }

        if (enriched.isNotEmpty()) {
            enriched.shuffled()
        } else {
            candidates.filter { !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                .distinctBy { it.cleanTitle }
                .shuffled()
        }
    }

    var currentFeaturedIndex by remember { mutableIntStateOf(0) }

    // Auto-shuffle timer: switches featured item every 12 seconds
    LaunchedEffect(eligibleBannerItems) {
        if (eligibleBannerItems.isNotEmpty()) {
            while (isActive) {
                delay(12000) // 12 seconds
                currentFeaturedIndex = (currentFeaturedIndex + 1) % eligibleBannerItems.size
            }
        }
    }

    val currentFeaturedItem = remember(eligibleBannerItems, currentFeaturedIndex) {
        eligibleBannerItems.getOrNull(currentFeaturedIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    // LAYOUT STRUCTURE (LTR ORIENTED, COMPACT METRICS)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ArenaTheme.Background)
    ) {
        // --- 1. BACKDROP IMAGE LAYER (Covers upper 48% of viewport) ---
        currentFeaturedItem?.let { hero ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .fillMaxHeight(0.48f) // Compact Height (48%)
                    .align(Alignment.TopEnd) // RIGHT SIDE POSITIONING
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

                // Gradient Left: Fades smoothly from right-image into the left-text dark background
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    ArenaTheme.Background, // Solid dark under left text area
                                    Color(0x990B0E14),
                                    Color.Transparent
                                ),
                                startX = 0f
                            )
                        )
                )

                // Gradient Bottom: Fades smoothly into the content rows below
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x990B0E14),
                                    ArenaTheme.Background
                                ),
                                startY = 80f
                            )
                        )
                )

                // Gradient Top: Subtle darkening for TopBar legibility
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xCC0B0E14),
                                    Color.Transparent
                                ),
                                endY = 80f
                            )
                        )
                )
            }
        }

        // --- 2. SCROLLABLE MAIN CONTENT LAYER (TvLazyColumn) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp) // Tight vertical row arrangement
        ) {
            // ITEM 1: TOP BAR (Fixed safe padding from the top edge)
            item {
                ArenaTopBar(
                    isScrolled = !isTopScrolled.value,
                    onNavigateToLive = onNavigateToLive,
                    onNavigateToMovies = onNavigateToMovies,
                    onNavigateToSeries = onNavigateToSeries,
                    onNavigateToFavorites = onNavigateToFavorites,
                    onNavigateToSearch = onNavigateToSearch,
                    onNavigateToSettings = onNavigateToSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 44.dp, vertical = 10.dp)
                )
            }

            // ITEM 2: HERO METADATA (COMPACT FONT & SPACING BELOW TOPBAR)
            item {
                currentFeaturedItem?.let { hero ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.52f) // Takes left half of viewport
                            .padding(start = 44.dp, top = 8.dp, bottom = 8.dp), // Minimal top margin
                        horizontalAlignment = Alignment.Start // Strict LEFT alignment
                    ) {
                        // Title (headlineMedium: ~24.sp - 26.sp, Bold)
                        Text(
                            text = hero.cleanTitle,
                            style = TextStyle(
                                color = Color.White,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.85f),
                                    offset = Offset(2f, 2f),
                                    blurRadius = 6f
                                )
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        // Compact Badges row (Rating, 4K, +16, Year, Genre)
                        HeroMetadataBadges(hero = hero)

                        Spacer(modifier = Modifier.height(6.dp))

                        // Synopsis/Plot (max 2 lines, 12.sp, 16.sp line height)
                        if (!hero.overview.isNullOrBlank()) {
                            Text(
                                text = hero.overview,
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFC0C4CC)),
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Streamlined Action Buttons Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            // Primary "تشغيل الآن" Button
                            TvCompactButton(
                                text = "تشغيل الآن",
                                icon = Icons.Default.PlayArrow,
                                isPrimary = true,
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

                            // Secondary "المزيد من التفاصيل" Button
                            TvCompactButton(
                                text = "المزيد من التفاصيل",
                                icon = Icons.Default.Info,
                                isPrimary = false,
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
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            // ITEM 3: "أضيف حديثاً" (RECENTLY ADDED)
            // Dense horizontal shelf of 2:3 posters shifted up so >60% is visible on boot
            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "أضيف حديثاً"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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

            // ITEM 4: "متابعة المشاهدة" (CONTINUE WATCHING) - ONLY IF NOT EMPTY
            if (uiState.continueWatching.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "متابعة المشاهدة"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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

            // ITEM 5+: DYNAMIC XTREAM CATEGORIES
            // Render each category only if it has streams.
            itemsIndexed(uiState.categoryRows) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(horizontal = 44.dp)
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
    }
}

// ============================================================================
// COMPACT METADATA BADGES & STREAMLINED CTA BUTTONS
// ============================================================================

@Composable
private fun HeroMetadataBadges(hero: TvHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Rating Badge (Star + Value)
        hero.voteAverage?.let { rating ->
            RatingBadge(rating = String.format("%.1f", rating))
        }

        // Quality Badge ("4K" / "FHD")
        CompactTagBadge(text = hero.qualityTag)

        // Age Rating Badge ("+16")
        CompactTagBadge(text = hero.ratingTag)

        // Year
        hero.year?.let { yr ->
            Text(
                text = yr,
                color = ArenaTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Genre
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = ArenaTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CompactTagBadge(text: String) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.height(20.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun RatingBadge(rating: String) {
    Surface(
        color = ArenaTheme.PrimaryTeal.copy(alpha = 0.2f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, ArenaTheme.PrimaryTeal),
        modifier = Modifier.height(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = "Rating",
                tint = ArenaTheme.PrimaryTeal,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                color = ArenaTheme.PrimaryTeal,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun TvCompactButton(
    text: String,
    icon: ImageVector,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(36.dp), // Sleek fixed 36.dp height
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isPrimary) {
                if (isFocused) ArenaTheme.FocusBrightTeal else ArenaTheme.PrimaryTeal
            } else {
                if (isFocused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f)
            },
            focusedContainerColor = if (isPrimary) ArenaTheme.FocusBrightTeal else Color.White.copy(alpha = 0.35f)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, if (isPrimary) Color.White else ArenaTheme.PrimaryTeal)),
            border = Border(BorderStroke(1.dp, if (isPrimary) Color.Transparent else Color.White.copy(alpha = 0.2f)))
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = if (isPrimary) Color.Black else ArenaTheme.TextWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = if (isPrimary) Color.Black else ArenaTheme.TextWhite,
                fontSize = 12.sp,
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
            .height(60.dp),
        color = backgroundColor,
        shape = RoundedCornerShape(18.dp),
        tonalElevation = if (isScrolled) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Start: App Logo / Branding "ArenaLive"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ArenaLiveLogo(modifier = Modifier.height(30.dp))
            }

            // Middle: TV D-Pad Focusable Navigation Links
            Row(
                modifier = Modifier.focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArenaTopBarNavItem("البث المباشر", Icons.Default.Tv, onClick = onNavigateToLive)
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
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(34.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(17.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) ArenaTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = ArenaTheme.PrimaryTeal
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isFocused) Color.Black else ArenaTheme.TextWhite,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (isFocused) Color.Black else ArenaTheme.TextWhite,
                fontSize = 12.sp,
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
            .size(36.dp),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) ArenaTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = ArenaTheme.PrimaryTeal
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isFocused) Color.Black else ArenaTheme.TextWhite,
                modifier = Modifier.size(18.dp)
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
    Column(modifier = Modifier.padding(vertical = 8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(start = 44.dp, bottom = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(ArenaTheme.PrimaryTeal, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = ArenaTheme.TextWhite,
                fontSize = 15.sp,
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
            .width(125.dp)
            .aspectRatio(2f / 3f)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(10.dp),
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
                            shape = RoundedCornerShape(10.dp)
                        )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(10.dp))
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
            .width(200.dp)
            .aspectRatio(16f / 9f)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(10.dp),
                            ambientColor = ArenaTheme.PrimaryTeal,
                            spotColor = ArenaTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = ArenaTheme.PrimaryTeal,
                            shape = RoundedCornerShape(10.dp)
                        )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(10.dp))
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
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp)
            )
        }

        // Linear Progress Bar in Teal indicating watched percentage
        val progress = if (history.durationMs > 0) history.lastPositionMs.toFloat() / history.durationMs else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.5.dp),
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
