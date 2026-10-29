package com.eliteprime.app.ui.screens.home

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.*
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.TvHomeScreen
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.util.isTelevisionDevice
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private object MobileTheme {
    val Background = Color(0xFF0B0E14)          // Deep Dark
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Teal
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan
    val TextWhite = Color(0xFFFFFFFF)           // High Contrast White
    val TextMuted = Color(0xFFA0A5B5)           // Muted Gray
    val TextSynopsis = Color(0xFFC0C4CC)        // Synopsis Light Gray
}

private data class MobileHeroDetails(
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

private fun Any.toMobileHeroDetails(): MobileHeroDetails? {
    return when (this) {
        is Movie -> {
            val cleaned = cleanStreamName(name)
            MobileHeroDetails(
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
            MobileHeroDetails(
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
            MobileHeroDetails(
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
            MobileHeroDetails(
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

@Composable
fun HomeScreen(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToContinueWatching: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val isTv = context.isTelevisionDevice()

    if (isTv) {
        TvHomeScreen(
            onNavigateToLive = onNavigateToLiveTv,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToFavorites = { onNavigateToSearch() },
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToTrending = onNavigateToTrending,
            onNavigateToContinueWatching = onNavigateToContinueWatching,
            viewModel = viewModel
        )
    } else {
        MobileHomeScreenContent(
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings,
            onNavigateToLiveTv = onNavigateToLiveTv,
            onNavigateToMovies = onNavigateToMovies,
            onNavigateToSeries = onNavigateToSeries,
            onNavigateToTrending = onNavigateToTrending,
            onNavigateToDownloads = onNavigateToDownloads,
            onNavigateToContinueWatching = onNavigateToContinueWatching,
            viewModel = viewModel
        )
    }
}

@Composable
private fun MobileHomeScreenContent(
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLiveTv: () -> Unit,
    onNavigateToMovies: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToTrending: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToContinueWatching: () -> Unit,
    viewModel: DashboardViewModel
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var showExitDialog by remember { mutableStateOf(false) }

    BackHandler {
        showExitDialog = true
    }

    if (showExitDialog) {
        TvExitDialog(
            onConfirm = { activity?.finish() },
            onDismiss = { showExitDialog = false }
        )
    }

    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberLazyListState()

    // --- MOBILE HERO POOL SELECTION & AUTO-SHUFFLE ---
    val eligibleHeroItems = remember(uiState.recentlyAdded, uiState.trendingMovies, uiState.continueWatching) {
        val candidates = (uiState.recentlyAdded + uiState.trendingMovies + uiState.continueWatching)
            .mapNotNull { it.toMobileHeroDetails() }

        val enriched = candidates.filter { item ->
            val hasBackdrop = !item.backdropUrl.isNullOrBlank() || !item.posterUrl.isNullOrBlank()
            val hasPlot = !item.overview.isNullOrBlank() && item.overview.length > 15
            hasBackdrop && hasPlot
        }.distinctBy { it.cleanTitle }

        if (enriched.isNotEmpty()) enriched.shuffled() else candidates.distinctBy { it.cleanTitle }.shuffled()
    }

    var currentHeroIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(eligibleHeroItems) {
        if (eligibleHeroItems.isNotEmpty()) {
            while (isActive) {
                delay(10000) // 10 seconds auto-shuffle on mobile
                currentHeroIndex = (currentHeroIndex + 1) % eligibleHeroItems.size
            }
        }
    }

    val currentHero = remember(eligibleHeroItems, currentHeroIndex) {
        eligibleHeroItems.getOrNull(currentHeroIndex)
    }

    val isTopScrolled = remember {
        derivedStateOf { scrollState.firstVisibleItemIndex == 0 && scrollState.firstVisibleItemScrollOffset == 0 }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileTheme.Background)
    ) {
        // --- 1. HERO SPOTLIGHT BACKDROP CONTAINER (Upper ~38% viewport height) ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.38f)
                .background(MobileTheme.Background)
        ) {
            currentHero?.let { hero ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .fillMaxHeight()
                        .align(Alignment.TopEnd)
                ) {
                    Crossfade(
                        targetState = hero.backdropUrl ?: hero.posterUrl,
                        animationSpec = tween(800),
                        label = "mobileHeroFade"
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

                    // Left-to-right vignette gradient
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MobileTheme.Background,
                                        Color(0x990B0E14),
                                        Color.Transparent
                                    ),
                                    startX = 0f
                                )
                            )
                    )

                    // Bottom vertical fade
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0x990B0E14),
                                        MobileTheme.Background
                                    ),
                                    startY = 60f
                                )
                            )
                    )
                }
            }

            // Hero Left Column Text & Action Buttons
            currentHero?.let { hero ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.58f)
                        .align(Alignment.CenterStart)
                        .padding(start = 16.dp, top = 48.dp, bottom = 8.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    // Mobile Title
                    Text(
                        text = hero.cleanTitle,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(1f, 1f),
                                blurRadius = 4f
                            )
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Badges row
                    MobileHeroBadges(hero = hero)

                    Spacer(modifier = Modifier.height(4.dp))

                    // Synopsis
                    if (!hero.overview.isNullOrBlank()) {
                        Text(
                            text = hero.overview,
                            color = Color(0xFFC0C4CC),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 15.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Touch Action Buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MobilePrimaryButton(
                            text = "تشغيل الآن",
                            icon = Icons.Default.PlayArrow,
                            onClick = {
                                when (val item = hero.originalItem) {
                                    is Movie -> { /* play */ }
                                    is Series -> { /* play */ }
                                }
                            }
                        )

                        MobileSecondaryButton(
                            text = "المزيد",
                            icon = Icons.Default.Info,
                            onClick = { onNavigateToTrending() }
                        )
                    }
                }
            }
        }

        // --- 2. MAIN SCROLLABLE CONTENT (Mobile LazyColumn) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 220.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Row 1: "أضيف حديثاً" (Recently Added)
            if (uiState.recentlyAdded.isNotEmpty()) {
                item {
                    MobileSectionHeader(title = "أضيف حديثاً") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(uiState.recentlyAdded, key = { _, m ->
                                when (m) {
                                    is Movie -> m.id
                                    is Series -> m.id
                                    else -> 0L
                                }
                            }) { _, item ->
                                MobilePosterCard(item = item)
                            }
                        }
                    }
                }
            }

            // Row 2: "متابعة المشاهدة" (Continue Watching if not empty)
            if (uiState.continueWatching.isNotEmpty()) {
                item {
                    MobileSectionHeader(title = "متابعة المشاهدة") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(uiState.continueWatching, key = { _, h -> h.id }) { _, history ->
                                MobileContinueWatchingCard(
                                    history = history,
                                    onClick = onNavigateToContinueWatching
                                )
                            }
                        }
                    }
                }
            }

            // Row 3: "التحميلات" (Downloads)
            if (uiState.downloadsCount > 0) {
                item {
                    MobileSectionHeader(title = "التحميلات") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .height(64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .clickable { onNavigateToDownloads() }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = null,
                                    tint = MobileTheme.PrimaryTeal,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text(
                                        text = "${uiState.downloadsCount} عناوين محملة",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "اضغط للفتح والتصفح",
                                        color = MobileTheme.TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Row 4+: Dynamic Xtream Category Rows
            itemsIndexed(uiState.categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    MobileSectionHeader(title = categoryRow.categoryName) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            itemsIndexed(categoryRow.items) { _, item ->
                                MobilePosterCard(item = item)
                            }
                        }
                    }
                }
            }
        }

        // --- 3. MOBILE TOP NAVIGATION BAR ---
        MobileTopBar(
            activeTab = MobileNavTab.HOME,
            isScrolled = !isTopScrolled.value,
            onTabSelected = { tab ->
                when (tab) {
                    MobileNavTab.HOME -> {}
                    MobileNavTab.LIVE -> onNavigateToLiveTv()
                    MobileNavTab.MOVIES -> onNavigateToMovies()
                    MobileNavTab.SERIES -> onNavigateToSeries()
                    MobileNavTab.FAVORITES -> onNavigateToSearch()
                    MobileNavTab.SEARCH -> onNavigateToSearch()
                }
            },
            onNavigateToSearch = onNavigateToSearch,
            onNavigateToSettings = onNavigateToSettings
        )
    }
}

// ============================================================================
// MOBILE HELPER COMPONENTS
// ============================================================================

@Composable
private fun MobileHeroBadges(hero: MobileHeroDetails) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        hero.voteAverage?.let { rating ->
            Surface(
                color = MobileTheme.PrimaryTeal.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, MobileTheme.PrimaryTeal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MobileTheme.PrimaryTeal,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format("%.1f", rating),
                        color = MobileTheme.PrimaryTeal,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Surface(
            color = Color.White.copy(alpha = 0.08f),
            shape = RoundedCornerShape(3.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        ) {
            Text(
                text = hero.qualityTag,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }

        hero.year?.let { yr ->
            Text(
                text = yr,
                color = MobileTheme.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MobileSectionHeader(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 16.dp, bottom = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .background(MobileTheme.PrimaryTeal, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        }
        content()
    }
}

@Composable
private fun MobilePosterCard(item: Any) {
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

    Box(
        modifier = Modifier
            .width(105.dp)
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .clickable { }
    ) {
        SubcomposeAsyncImage(
            model = posterUrl,
            contentDescription = cleanTitle,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            loading = { ShimmerBox(Modifier.fillMaxSize()) },
            error = { ShimmerBox(Modifier.fillMaxSize()) }
        )
    }
}

@Composable
private fun MobileContinueWatchingCard(
    history: PlaybackHistory,
    onClick: () -> Unit
) {
    val cleanTitle = remember(history.name) { cleanStreamName(history.name) }

    Box(
        modifier = Modifier
            .width(180.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(10.dp))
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
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(6.dp)
            )
        }

        val progress = if (history.durationMs > 0) history.lastPositionMs.toFloat() / history.durationMs else 0f
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(3.dp),
            color = MobileTheme.PrimaryTeal,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
    }
}
