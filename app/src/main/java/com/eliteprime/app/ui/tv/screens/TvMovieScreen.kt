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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.Surface as TvSurface
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.PlaybackHistory
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.components.ArenaLiveLogo
import com.eliteprime.app.ui.components.TvConfirmDialog
import com.eliteprime.app.ui.components.TvExitDialog
import com.eliteprime.app.ui.screens.dashboard.DashboardViewModel
import com.eliteprime.app.ui.screens.dashboard.HomeCategoryRow
import com.eliteprime.app.ui.screens.dashboard.TrendingItem
import com.eliteprime.app.ui.screens.movies.MovieCategoryRow
import com.eliteprime.app.ui.screens.movies.MovieViewModel
import com.eliteprime.app.ui.tv.core.TvSurfaceCard
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// ============================================================================
// CINEMATIC THEME & COLOR SPECIFICATIONS
// ============================================================================
private object MovieTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark (#0B0E14)
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Button Teal (#00D2C4)
    val FocusBrightTeal = Color(0xFF00F0E0)     // Focused Button Bright Teal (#00F0E0)
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan Focus Glow (#00E5FF)
    val TextWhite = Color(0xFFFFFFFF)           // High-contrast title white
    val TextMuted = Color(0xFFA0A5B5)           // Muted metadata gray (#A0A5B5)
    val TextSynopsis = Color(0xFFC0C4CC)        // Synopsis readable light gray (#C0C4CC)
    val TopBarFrosted = Color(0xF00B0E14)       // Scrolled Frosted Glass
    val CategoryChipBg = Color(0xFF1E2430)      // Category Chip Background
}

private data class MovieHeroDetails(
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
    val movie: Movie
)

private fun Movie.toHeroDetails(): MovieHeroDetails {
    val cleaned = cleanStreamName(name)
    return MovieHeroDetails(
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
        movie = this
    )
}

// ============================================================================
// MAIN REDESIGNED VOD MOVIES SCREEN (CINEMATIC LTR ARCHITECTURE)
// ============================================================================

@Composable
fun TvMovieScreen(
    onBack: () -> Unit,
    onMovieClick: (Movie) -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit = { _, _ -> },
    onNavigateToLive: () -> Unit = {},
    onNavigateToSeries: () -> Unit = {},
    onNavigateToFavorites: () -> Unit = {},
    onNavigateToSearch: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    viewModel: MovieViewModel = hiltViewModel()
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

    val scrollState = rememberLazyListState()

    val recentlyAdded by viewModel.recentlyAddedMovies.collectAsState()
    val topRated by viewModel.topRatedMovies.collectAsState()
    val categoryRows by viewModel.movieCategoryRows.collectAsState()
    val movieCategories by viewModel.movieCategories.collectAsState()

    // --- TMDB-ENRICHED BANNER POOL (Zero Empty Metadata Safeguard) ---
    val eligibleBannerItems = remember(recentlyAdded, topRated, categoryRows) {
        val candidates = (recentlyAdded + topRated + categoryRows.flatMap { it.items })
            .map { it.toHeroDetails() }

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

    // Auto-shuffle timer: switches featured movie every 12 seconds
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

    // LAYOUT ARCHITECTURE (CINEMATIC LTR SPOTLIGHT)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MovieTheme.Background)
    ) {
        // --- LAYER 1: BACKDROP IMAGE (Positioned on the RIGHT in LTR) ---
        currentFeaturedItem?.let { hero ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .fillMaxHeight(0.46f) // Compact Height (46%)
                    .align(Alignment.TopEnd) // RIGHT SIDE POSITIONING
            ) {
                Crossfade(
                    targetState = hero.backdropUrl ?: hero.posterUrl,
                    animationSpec = tween(1000),
                    label = "movieSpotlightFade"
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
                                    MovieTheme.Background, // Solid dark under left text area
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
                                    MovieTheme.Background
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

        // --- LAYER 2: SCROLLABLE MAIN CONTENT (TvLazyColumn) ---
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ITEM 1: TOP BAR (With "الأفلام" active tab highlighted in Teal)
            item {
                ArenaMoviesTopBar(
                    isScrolled = !isTopScrolled.value,
                    onNavigateToLive = onNavigateToLive,
                    onNavigateToSeries = onNavigateToSeries,
                    onNavigateToFavorites = onNavigateToFavorites,
                    onNavigateToSearch = onNavigateToSearch,
                    onNavigateToSettings = onNavigateToSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 54.dp, vertical = 10.dp) // Overscan fixed 54.dp
                )
            }

            // ITEM 2: HERO METADATA (LEFT ALIGNED IN LTR, COMPACT METRICS)
            item {
                currentFeaturedItem?.let { hero ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.52f) // Takes left half of viewport
                            .padding(start = 54.dp, top = 8.dp, bottom = 8.dp), // Overscan fixed 54.dp
                        horizontalAlignment = Alignment.Start // Strict LEFT alignment
                    ) {
                        // Title (headlineMedium: ~25.sp, Bold)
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
                        MovieHeroMetadataBadges(hero = hero)

                        Spacer(modifier = Modifier.height(6.dp))

                        // Synopsis/Plot (max 2 lines, 12.sp)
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

                        // Action Buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            PrimaryTvButton(
                                text = "تشغيل الآن",
                                icon = Icons.Default.PlayArrow,
                                onClick = { onMovieClick(hero.movie) }
                            )

                            SecondaryTvButton(
                                text = "المزيد من التفاصيل",
                                icon = Icons.Default.Info,
                                onClick = { onMovieClick(hero.movie) }
                            )
                        }
                    }
                } ?: Spacer(modifier = Modifier.height(160.dp))
            }

            // ITEM 3: MOVIE CATEGORIES ROW (باقات الأفلام - FIXED 7 CHIPS PAGINATED ROW)
            if (movieCategories.isNotEmpty()) {
                item {
                    PaginatedMovieCategoryChips(
                        categories = movieCategories,
                        onCategoryClick = onCategoryClick
                    )
                }
            }

            // ITEM 4: ROW 1 - "أضيف حديثاً (أفلام)"
            if (recentlyAdded.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "أضيف حديثاً (أفلام)"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(recentlyAdded, key = { _, m -> m.id }) { _, movie ->
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) }
                                )
                            }
                        }
                    }
                }
            }

            // ITEM 5: ROW 2 - "الأفلام الأكثر تقييماً"
            if (topRated.isNotEmpty()) {
                item {
                    TvContentRowSection(
                        title = "الأفلام الأكثر تقييماً"
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(topRated, key = { _, m -> m.id }) { _, movie ->
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) }
                                )
                            }
                        }
                    }
                }
            }

            // ITEM 6+: DYNAMIC XTREAM MOVIE CATEGORIES
            itemsIndexed(categoryRows, key = { _, cat -> cat.categoryId }) { _, categoryRow ->
                if (categoryRow.items.isNotEmpty()) {
                    TvContentRowSection(
                        title = categoryRow.categoryName
                    ) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                            contentPadding = PaddingValues(start = 54.dp, end = 54.dp) // TV Safe Padding
                        ) {
                            itemsIndexed(categoryRow.items, key = { _, m -> m.id }) { _, movie ->
                                MoviePosterCard(
                                    movie = movie,
                                    onClick = { onMovieClick(movie) }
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
// PAGINATED MOVIE CATEGORY CHIPS (FIXED 7 CHIPS PER PAGE)
// ============================================================================

@Composable
private fun PaginatedMovieCategoryChips(
    categories: List<Category>,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit
) {
    var currentCategoryPage by remember { mutableIntStateOf(0) }
    var targetFocusIndex by remember { mutableIntStateOf(0) } // 0 for first chip, PAGE_SIZE - 1 for last chip
    val PAGE_SIZE = 7

    val totalPages = (categories.size + PAGE_SIZE - 1) / PAGE_SIZE
    val safePage = currentCategoryPage.coerceIn(0, (totalPages - 1).coerceAtLeast(0))

    val currentPageCategories = remember(categories, safePage) {
        val startIndex = safePage * PAGE_SIZE
        val endIndex = (startIndex + PAGE_SIZE).coerceAtMost(categories.size)
        if (startIndex in categories.indices) {
            categories.subList(startIndex, endIndex)
        } else emptyList()
    }

    val chipFocusRequesters = remember(currentPageCategories) {
        List(currentPageCategories.size) { FocusRequester() }
    }

    // Explicitly request focus when safePage changes to prevent focus loss!
    LaunchedEffect(safePage, targetFocusIndex) {
        delay(120)
        try {
            val requester = chipFocusRequesters.getOrNull(targetFocusIndex) ?: chipFocusRequesters.firstOrNull()
            requester?.requestFocus()
        } catch (_: Exception) {}
    }

    val layoutDirection = LocalLayoutDirection.current
    val isRtl = layoutDirection == LayoutDirection.Rtl

    TvContentRowSection(
        title = if (totalPages > 1) "باقات الأفلام (${safePage + 1}/$totalPages)" else "باقات الأفلام"
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 54.dp, end = 54.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Previous Page Button (if page > 0)
            if (safePage > 0) {
                var isPrevFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = {
                        targetFocusIndex = 0
                        currentCategoryPage--
                    },
                    modifier = Modifier
                        .onFocusChanged { isPrevFocused = it.isFocused }
                        .height(42.dp),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (isPrevFocused) MovieTheme.PrimaryTeal else Color.White.copy(alpha = 0.12f),
                        focusedContainerColor = MovieTheme.PrimaryTeal
                    )
                ) {
                    Box(modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text("◀", color = if (isPrevFocused) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 7 Category Chips for current page
            currentPageCategories.forEachIndexed { index, category ->
                val isFirstChip = index == 0
                val isLastChip = index == currentPageCategories.size - 1
                val focusRequester = chipFocusRequesters.getOrNull(index)

                MovieCategoryChipCard(
                    categoryName = category.categoryName,
                    focusRequester = focusRequester,
                    onPreviewKeyEvent = { keyEvent ->
                        if (keyEvent.type == KeyEventType.KeyDown) {
                            val isRightKey = keyEvent.key == Key.DirectionRight
                            val isLeftKey = keyEvent.key == Key.DirectionLeft

                            val isNextTrigger = if (isRtl) isLeftKey else isRightKey
                            val isPrevTrigger = if (isRtl) isRightKey else isLeftKey

                            if (isLastChip && isNextTrigger && safePage < totalPages - 1) {
                                targetFocusIndex = 0 // Land on 1st chip of next page
                                currentCategoryPage++
                                return@MovieCategoryChipCard true
                            }

                            if (isFirstChip && isPrevTrigger && safePage > 0) {
                                targetFocusIndex = (PAGE_SIZE - 1).coerceAtMost(currentPageCategories.size - 1) // Land on last chip of prev page
                                currentCategoryPage--
                                return@MovieCategoryChipCard true
                            }
                        }
                        false
                    },
                    onClick = {
                        onCategoryClick(category.categoryId, category.categoryName)
                    }
                )
            }

            // Next Page Button (if page < totalPages - 1)
            if (safePage < totalPages - 1) {
                var isNextFocused by remember { mutableStateOf(false) }
                TvSurfaceCard(
                    onClick = {
                        targetFocusIndex = 0
                        currentCategoryPage++
                    },
                    modifier = Modifier
                        .onFocusChanged { isNextFocused = it.isFocused }
                        .height(42.dp),
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = if (isNextFocused) MovieTheme.PrimaryTeal else Color.White.copy(alpha = 0.12f),
                        focusedContainerColor = MovieTheme.PrimaryTeal
                    )
                ) {
                    Box(modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                        Text("▶", color = if (isNextFocused) Color.Black else Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// ============================================================================
// MOVIE CATEGORY CHIP CARD (باقات الأفلام)
// ============================================================================

@Composable
private fun MovieCategoryChipCard(
    categoryName: String,
    focusRequester: FocusRequester? = null,
    onPreviewKeyEvent: (KeyEvent) -> Boolean = { false },
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(250),
        label = "chipScale"
    )

    val baseModifier = Modifier
        .onFocusChanged { isFocused = it.isFocused }
        .onPreviewKeyEvent { onPreviewKeyEvent(it) }
        .height(42.dp)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }

    val finalModifier = if (focusRequester != null) {
        baseModifier.focusRequester(focusRequester)
    } else {
        baseModifier
    }

    TvSurfaceCard(
        onClick = onClick,
        modifier = finalModifier,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) MovieTheme.PrimaryTeal else MovieTheme.CategoryChipBg,
            focusedContainerColor = MovieTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, MovieTheme.AccentCyan)),
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)))
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = categoryName,
                color = if (isFocused) Color.Black else Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

// ============================================================================
// HERO METADATA BADGES & STREAMLINED BUTTONS
// ============================================================================

@Composable
private fun MovieHeroMetadataBadges(hero: MovieHeroDetails) {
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
                color = MovieTheme.TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // Genre
        hero.genre?.let { g ->
            Text(
                text = "•  $g",
                color = MovieTheme.TextMuted,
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
        color = MovieTheme.PrimaryTeal.copy(alpha = 0.2f),
        shape = RoundedCornerShape(5.dp),
        border = BorderStroke(1.dp, MovieTheme.PrimaryTeal),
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
                tint = MovieTheme.PrimaryTeal,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = rating,
                color = MovieTheme.PrimaryTeal,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PrimaryTvButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    TvSurfaceCard(
        onClick = onClick,
        modifier = Modifier
            .onFocusChanged { isFocused = it.isFocused }
            .height(36.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) MovieTheme.FocusBrightTeal else MovieTheme.PrimaryTeal,
            focusedContainerColor = MovieTheme.FocusBrightTeal
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, Color.White))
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
                tint = Color.Black,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = Color.Black,
                fontSize = 12.sp,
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
            .height(36.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(18.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isFocused) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.15f),
            focusedContainerColor = Color.White.copy(alpha = 0.35f)
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(1.5.dp, MovieTheme.PrimaryTeal)),
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)))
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
                tint = MovieTheme.TextWhite,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                color = MovieTheme.TextWhite,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ============================================================================
// TOP BAR ARCHITECTURE FOR MOVIES (WITH ACTIVE MOVIES TAB HIGHLIGHT)
// ============================================================================

@Composable
fun ArenaMoviesTopBar(
    isScrolled: Boolean,
    onNavigateToLive: () -> Unit,
    onNavigateToSeries: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isScrolled) MovieTheme.TopBarFrosted else Color.Transparent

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
                ArenaMoviesTopBarNavItem("البث المباشر", Icons.Default.Tv, isSelected = false, onClick = onNavigateToLive)
                ArenaMoviesTopBarNavItem("الأفلام", Icons.Default.Movie, isSelected = true, onClick = {}) // ACTIVE TAB
                ArenaMoviesTopBarNavItem("المسلسلات", Icons.Default.TvOff, isSelected = false, onClick = onNavigateToSeries)
                ArenaMoviesTopBarNavItem("المفضلة", Icons.Default.Star, isSelected = false, onClick = onNavigateToFavorites)
                ArenaMoviesTopBarNavItem("البحث", Icons.Default.Search, isSelected = false, onClick = onNavigateToSearch)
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
private fun ArenaMoviesTopBarNavItem(
    label: String,
    icon: ImageVector,
    isSelected: Boolean,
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
            containerColor = if (isFocused) MovieTheme.PrimaryTeal else if (isSelected) MovieTheme.PrimaryTeal.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = MovieTheme.PrimaryTeal
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, if (isSelected && !isFocused) MovieTheme.PrimaryTeal else Color.Transparent))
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
                tint = if (isFocused) Color.Black else if (isSelected) MovieTheme.PrimaryTeal else MovieTheme.TextWhite,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = if (isFocused) Color.Black else if (isSelected) MovieTheme.PrimaryTeal else MovieTheme.TextWhite,
                fontSize = 12.sp,
                fontWeight = if (isFocused || isSelected) FontWeight.Bold else FontWeight.Medium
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
            containerColor = if (isFocused) MovieTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
            focusedContainerColor = MovieTheme.PrimaryTeal
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isFocused) Color.Black else MovieTheme.TextWhite,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

// ============================================================================
// CONTENT ROW CONTAINERS & POSTER CARDS WITH GPU GRAPHICS LAYER ANIMATION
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
            modifier = Modifier.padding(start = 54.dp, bottom = 10.dp) // TV Safe Zone (54.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(MovieTheme.PrimaryTeal, RoundedCornerShape(2.dp))
            )
            Text(
                text = title.uppercase(),
                color = MovieTheme.TextWhite,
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
    movie: Movie,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = movie.streamIcon ?: movie.backdropUrl
    val cleanTitle = remember(movie.name) { cleanStreamName(movie.name) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1.0f,
        animationSpec = tween(250),
        label = "posterScale"
    )

    Box(
        modifier = Modifier
            .width(138.dp)
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(10.dp),
                            ambientColor = MovieTheme.PrimaryTeal,
                            spotColor = MovieTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = MovieTheme.PrimaryTeal,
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
