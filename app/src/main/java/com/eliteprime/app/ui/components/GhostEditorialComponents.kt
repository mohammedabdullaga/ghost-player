package com.eliteprime.app.ui.components

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Displays the Ghost TV app logo centered on a clean dark surface whenever a VOD poster
 * or Live Channel logo is missing, blank, or fails to load.
 */
@Composable
fun GhostAppLogoPlaceholder(
    modifier: Modifier = Modifier,
    logoScale: Float = 0.50f
) {
    Box(
        modifier = modifier.background(AppColors.Surface),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = "GHOST TV",
            modifier = Modifier.fillMaxSize(logoScale),
            contentScale = ContentScale.Fit
        )
    }
}

/**
 * Ensures cards always render a non-empty label so missing/stripped titles never collapse height.
 */
fun resolveCardDisplayTitle(rawTitle: String?): String {
    val raw = rawTitle.orEmpty()
    return cleanStreamName(raw).ifBlank { raw.trim().ifBlank { "GHOST TV" } }
}

/**
 * Asymmetric split editorial hero stage for TV & Mobile Landscape.
 * Replaces full-bleed wide banners with an angled/layered framed poster card + structured metadata rail.
 */
@Composable
fun GhostEditorialHeroStage(
    title: String,
    overview: String?,
    posterUrl: String?,
    backdropUrl: String?,
    rating: Double?,
    qualityTag: String,
    year: String?,
    genre: String?,
    eyebrow: String,
    currentIndex: Int,
    totalCount: Int,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    val stageHeight = if (isCompact) 216.dp else 248.dp
    val posterWidth = if (isCompact) 118.dp else 140.dp
    val posterHeight = if (isCompact) 174.dp else 204.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        shape = RoundedCornerShape(24.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Outline),
        shadowElevation = 10.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle atmospheric wash derived from backdrop artwork
            Crossfade(
                targetState = backdropUrl ?: posterUrl,
                animationSpec = tween(700),
                label = "editorialWash"
            ) { imageUrl ->
                SubcomposeAsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.22f),
                    contentScale = ContentScale.Crop
                )
            }

            // Smooth asymmetric scrim keeping metadata rail effortless to read
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                AppColors.CanvasElevated.copy(alpha = 0.72f),
                                AppColors.CanvasElevated.copy(alpha = 0.88f),
                                AppColors.CanvasElevated.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isCompact) 18.dp else 26.dp, vertical = if (isCompact) 14.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 18.dp else 28.dp)
            ) {
                // Start: Angled layered poster showcase
                Box(
                    modifier = Modifier
                        .width(posterWidth + 16.dp)
                        .height(posterHeight + 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Offset tilted ghost frame behind primary poster for layered editorial depth
                    Box(
                        modifier = Modifier
                            .size(posterWidth, posterHeight)
                            .offset(x = (-6).dp, y = 4.dp)
                            .rotate(-4.5f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(AppColors.SurfaceEmphasis)
                            .border(1.dp, AppColors.Brand.copy(alpha = 0.30f), RoundedCornerShape(18.dp))
                    )

                    // Foreground framed poster card
                    Surface(
                        modifier = Modifier
                            .size(posterWidth, posterHeight)
                            .offset(x = 4.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(1.5.dp, AppColors.Outline),
                        shadowElevation = 12.dp
                    ) {
                        Crossfade(
                            targetState = posterUrl ?: backdropUrl,
                            animationSpec = tween(550),
                            label = "editorialPoster"
                        ) { img ->
                            SubcomposeAsyncImage(
                                model = img,
                                contentDescription = title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                loading = { ShimmerBox(Modifier.fillMaxSize()) },
                                error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize()) }
                            )
                        }
                    }
                }

                // End: Structured editorial metadata rail
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (isCompact) 6.dp else 8.dp)) {
                        // Top metadata chips row
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AppColors.BrandMuted,
                                border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.50f))
                            ) {
                                Text(
                                    text = eyebrow.uppercase(),
                                    color = AppColors.Brand,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }

                            if (rating != null && rating > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = AppColors.Surface,
                                    border = BorderStroke(1.dp, AppColors.Outline)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Star,
                                            contentDescription = null,
                                            tint = AppColors.Gold,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = String.format("%.1f", rating),
                                            color = AppColors.TextPrimary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = AppColors.Surface,
                                border = BorderStroke(1.dp, AppColors.Outline)
                            ) {
                                Text(
                                    text = qualityTag,
                                    color = AppColors.TextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }

                            if (!year.isNullOrBlank()) {
                                Text(
                                    text = year,
                                    color = AppColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (!genre.isNullOrBlank()) {
                                Text(
                                    text = "• $genre",
                                    color = AppColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Editorial Title
                        Text(
                            text = title,
                            color = AppColors.TextPrimary,
                            fontSize = if (isCompact) 19.sp else 25.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = if (isCompact) 23.sp else 30.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        // Synopsis
                        if (!overview.isNullOrBlank()) {
                            Text(
                                text = overview,
                                color = AppColors.TextSecondary,
                                fontSize = if (isCompact) 11.5.sp else 13.sp,
                                lineHeight = if (isCompact) 16.sp else 18.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Bottom row: Compact pill CTAs + subtle carousel indicator
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            content = actions
                        )

                        if (totalCount > 1) {
                            val visibleDots = minOf(totalCount, 6)
                            val activeDot = currentIndex % visibleDots
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                repeat(visibleDots) { dotIdx ->
                                    Box(
                                        modifier = Modifier
                                            .height(5.dp)
                                            .width(if (dotIdx == activeDot) 18.dp else 5.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (dotIdx == activeDot) AppColors.Brand
                                                else AppColors.Outline
                                            )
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

/**
 * Compact asymmetric split editorial hero stage tailored for Mobile Portrait.
 */
@Composable
fun GhostPortraitEditorialHeroStage(
    title: String,
    overview: String?,
    posterUrl: String?,
    backdropUrl: String?,
    rating: Double?,
    qualityTag: String,
    year: String?,
    eyebrow: String,
    currentIndex: Int = 0,
    totalCount: Int = 0,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = AppColors.CanvasElevated,
        border = BorderStroke(1.dp, AppColors.Outline),
        shadowElevation = 8.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Crossfade(
                targetState = backdropUrl ?: posterUrl,
                animationSpec = tween(650),
                label = "portraitHeroWash"
            ) { washUrl ->
                SubcomposeAsyncImage(
                    model = washUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.22f),
                    contentScale = ContentScale.Crop
                )
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                AppColors.CanvasElevated.copy(alpha = 0.68f),
                                AppColors.CanvasElevated.copy(alpha = 0.96f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Angled layered portrait poster
                    Box(
                        modifier = Modifier.size(104.dp, 148.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(94.dp, 138.dp)
                                .offset(x = (-4).dp, y = 3.dp)
                                .rotate(-4f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(AppColors.SurfaceEmphasis)
                                .border(1.dp, AppColors.Brand.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                        )
                        Surface(
                            modifier = Modifier
                                .size(94.dp, 138.dp)
                                .offset(x = 3.dp),
                            shape = RoundedCornerShape(16.dp),
                            color = AppColors.Surface,
                            border = BorderStroke(1.dp, AppColors.Outline),
                            shadowElevation = 10.dp
                        ) {
                            val heroPosterModel = posterUrl?.takeIf { it.isNotBlank() } ?: backdropUrl?.takeIf { it.isNotBlank() }
                            Crossfade(
                                targetState = heroPosterModel,
                                animationSpec = tween(500),
                                label = "portraitHeroPoster"
                            ) { img ->
                                if (img != null) {
                                    SubcomposeAsyncImage(
                                        model = img,
                                        contentDescription = title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop,
                                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                                        error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f) }
                                    )
                                } else {
                                    GhostAppLogoPlaceholder(Modifier.fillMaxSize(), logoScale = 0.56f)
                                }
                            }
                        }
                    }

                    // Metadata column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = AppColors.BrandMuted,
                                border = BorderStroke(1.dp, AppColors.Brand.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = eyebrow.uppercase(),
                                    color = AppColors.Brand,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            if (rating != null && rating > 0.0) {
                                Text(
                                    text = "★ ${String.format("%.1f", rating)}",
                                    color = AppColors.Gold,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AppColors.Surface,
                                border = BorderStroke(0.8.dp, AppColors.Outline)
                            ) {
                                Text(
                                    text = qualityTag,
                                    color = AppColors.TextSecondary,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                )
                            }
                            if (!year.isNullOrBlank()) {
                                Text(
                                    text = year,
                                    color = AppColors.TextTertiary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }

                        Text(
                            text = title,
                            color = AppColors.TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 22.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!overview.isNullOrBlank()) {
                            Text(
                                text = overview,
                                color = AppColors.TextSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Footer pill CTA bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )

                // Subtle carousel progress indicator (when used standalone outside GhostPortraitHeroCarousel)
                if (totalCount > 1) {
                    val visibleDots = minOf(totalCount, 6)
                    val activeDot = currentIndex % visibleDots
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(visibleDots) { dotIdx ->
                            Box(
                                modifier = Modifier
                                    .height(4.dp)
                                    .width(if (dotIdx == activeDot) 18.dp else 4.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (dotIdx == activeDot) AppColors.Brand
                                        else AppColors.Outline
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Horizontally swipeable Ghost Editorial hero carousel for Mobile Portrait screens.
 * Supports smooth manual swiping with subtle depth scaling, clickable pagination dots,
 * and automatic rotation that pauses while the user is interacting.
 */
@Composable
fun <T> GhostPortraitHeroCarousel(
    items: List<T>,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 14.dp,
    maxItems: Int = 10,
    autoScrollIntervalMs: Long = 9000L,
    key: ((T) -> Any)? = null,
    pageContent: @Composable (item: T) -> Unit
) {
    val carouselItems = remember(items, maxItems) { items.take(maxItems) }
    if (carouselItems.isEmpty()) return

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { carouselItems.size })
    val coroutineScope = rememberCoroutineScope()

    // Auto-advance smoothly when idle; resets whenever the user swipes manually
    LaunchedEffect(pagerState.currentPage, pagerState.isScrollInProgress, carouselItems.size) {
        if (carouselItems.size > 1 && !pagerState.isScrollInProgress) {
            delay(autoScrollIntervalMs)
            val nextPage = (pagerState.currentPage + 1) % carouselItems.size
            pagerState.animateScrollToPage(nextPage)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            pageSpacing = 10.dp,
            beyondViewportPageCount = 1,
            key = if (key != null) { page -> key(carouselItems[page]) } else null,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                            .absoluteValue
                            .coerceIn(0f, 1f)
                        val cardScale = lerp(0.96f, 1f, 1f - pageOffset)
                        scaleX = cardScale
                        scaleY = cardScale
                        alpha = lerp(0.76f, 1f, 1f - pageOffset)
                    }
            ) {
                pageContent(carouselItems[page])
            }
        }

        if (carouselItems.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                carouselItems.indices.forEach { index ->
                    val isSelected = pagerState.currentPage == index
                    val dotWidth by animateDpAsState(
                        targetValue = if (isSelected) 22.dp else 6.dp,
                        animationSpec = tween(220),
                        label = "heroDotWidth"
                    )
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) AppColors.Brand
                                else AppColors.TextTertiary.copy(alpha = 0.35f)
                            )
                            .clickable {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            }
                    )
                }
            }
        }
    }
}

/**
 * Clean editorial shelf header with zero vertical accent bars.
 */
@Composable
fun GhostEditorialSectionHeader(
    title: String,
    horizontalPadding: Dp = 20.dp,
    badge: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .then(if (onActionClick != null && actionLabel == null) Modifier.clickable { onActionClick() } else Modifier)
            ) {
                Text(
                    text = title,
                    color = AppColors.TextPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!badge.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Surface,
                        border = BorderStroke(1.dp, AppColors.Outline)
                    ) {
                        Text(
                            text = badge,
                            color = AppColors.TextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (onActionClick != null && !actionLabel.isNullOrBlank()) {
                Surface(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(14.dp),
                    color = AppColors.Surface,
                    border = BorderStroke(1.dp, AppColors.Outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = actionLabel,
                            color = AppColors.Brand,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = actionLabel,
                            tint = AppColors.Brand,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
        content()
    }
}

/**
 * Horizontal Split Editorial Card for TV Trending & Featured shelves.
 * Uses a framed 2:3 poster slot (ContentScale.Fit) on the start side + structured metadata on the end side
 * so vertical movie/series posters fit naturally without ever getting cropped or cut off.
 * Strict fixed width & height guarantees 100% uniform card geometry even when metadata or images are missing.
 */
@Composable
fun GhostTvEditorialLandscapeCard(
    rawTitle: String,
    artworkUrl: String?,
    rating: Double? = null,
    trendingViewsCount: Long? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val cleanTitle = remember(rawTitle) { resolveCardDisplayTitle(rawTitle) }
    val qualityTag = remember(rawTitle) { extractQualityTag(rawTitle) }
    val languageTag = remember(rawTitle) { extractLanguageTag(rawTitle) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.04f else 1.0f,
        animationSpec = tween(200),
        label = "tvLandscapeScale"
    )

    Box(
        modifier = modifier
            .width(276.dp)
            .height(132.dp)
            .scale(scale)
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(14.dp, RoundedCornerShape(18.dp), ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                        .border(2.dp, AppColors.Brand, RoundedCornerShape(18.dp))
                } else {
                    Modifier.border(1.dp, AppColors.Outline, RoundedCornerShape(18.dp))
                }
            )
            .clip(RoundedCornerShape(18.dp))
            .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        // Subtle atmospheric background wash when unfocused
        if (!isFocused && !artworkUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artworkUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.14f),
                contentScale = ContentScale.Crop
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Framed 2:3 Poster Slot — Fit inside clean rounded container so artwork is never sliced off
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Surface)
                    .border(
                        1.dp,
                        if (isFocused) AppColors.Canvas.copy(alpha = 0.25f) else AppColors.Outline,
                        RoundedCornerShape(12.dp)
                    )
            ) {
                if (!artworkUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = artworkUrl,
                        contentDescription = cleanTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        loading = { ShimmerBox(Modifier.fillMaxSize()) },
                        error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize()) }
                    )
                } else {
                    GhostAppLogoPlaceholder(Modifier.fillMaxSize())
                }
            }

            // Structured Editorial Metadata Column
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (trendingViewsCount != null && trendingViewsCount > 0L) {
                        InlineMetaPill(
                            text = "🔥 $trendingViewsCount",
                            inverted = isFocused,
                            accent = true
                        )
                    }

                    Text(
                        text = cleanTitle,
                        color = if (isFocused) AppColors.Canvas else AppColors.TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (rating != null && rating > 0.0) {
                        InlineMetaPill(
                            text = "★ ${String.format(java.util.Locale.US, "%.1f", rating)}",
                            inverted = isFocused
                        )
                    }
                    if (qualityTag != null) {
                        InlineMetaPill(
                            text = qualityTag,
                            inverted = isFocused
                        )
                    }
                    if (languageTag != null) {
                        InlineMetaPill(
                            text = languageTag,
                            inverted = isFocused,
                            accent = true
                        )
                    }
                }
            }
        }
    }
}

/**
 * Horizontal Split Editorial Card for Mobile Trending shelves.
 * Uses a framed 2:3 poster slot (ContentScale.Fit) on the start side so artwork is never cut off,
 * paired with a fixed-height metadata rail on the right.
 */
@Composable
fun GhostMobileEditorialLandscapeCard(
    rawTitle: String,
    artworkUrl: String?,
    rating: String? = null,
    trendingViewsCount: Long? = null,
    isFavorite: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val favAddedMsg = stringResource(R.string.fav_added)
    val favRemovedMsg = stringResource(R.string.fav_removed)
    var showMenu by remember { mutableStateOf(false) }

    val cleanTitle = remember(rawTitle) { resolveCardDisplayTitle(rawTitle) }
    val qualityTag = remember(rawTitle) { extractQualityTag(rawTitle) }
    val languageTag = remember(rawTitle) { extractLanguageTag(rawTitle) }

    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .width(244.dp)
                .height(116.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AppColors.CanvasElevated)
                .border(1.dp, AppColors.Outline, RoundedCornerShape(16.dp))
                .pointerInput(rawTitle, isFavorite, onToggleFavorite) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = {
                            if (onToggleFavorite != null) showMenu = true
                        }
                    )
                }
        ) {
            if (!artworkUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.12f),
                    contentScale = ContentScale.Crop
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Uncropped 2:3 Poster Frame
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(11.dp))
                        .background(AppColors.Surface)
                        .border(1.dp, AppColors.Outline, RoundedCornerShape(11.dp))
                ) {
                    if (!artworkUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = artworkUrl,
                            contentDescription = cleanTitle,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            loading = { ShimmerBox(Modifier.fillMaxSize()) },
                            error = { GhostAppLogoPlaceholder(Modifier.fillMaxSize()) }
                        )
                    } else {
                        GhostAppLogoPlaceholder(Modifier.fillMaxSize())
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(vertical = 3.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (trendingViewsCount != null && trendingViewsCount > 0L) {
                            InlineMetaPill(text = "🔥 $trendingViewsCount", inverted = false, accent = true)
                        }
                        Text(
                            text = cleanTitle,
                            color = AppColors.TextPrimary,
                            fontSize = 12.sp,
                            lineHeight = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (!rating.isNullOrBlank() && rating != "0.0") {
                            InlineMetaPill(text = "★ $rating", inverted = false)
                        }
                        if (qualityTag != null) {
                            InlineMetaPill(text = qualityTag, inverted = false)
                        }
                        if (languageTag != null) {
                            InlineMetaPill(text = languageTag, inverted = false, accent = true)
                        }
                        if (isFavorite) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = "Favorite",
                                tint = AppColors.Live,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
        }

        if (onToggleFavorite != null) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(AppColors.CanvasElevated)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = stringResource(if (isFavorite) R.string.fav_remove else R.string.fav_add),
                            color = AppColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.FavoriteBorder else Icons.Default.Favorite,
                            contentDescription = null,
                            tint = AppColors.Live,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onToggleFavorite()
                        Toast.makeText(context, if (isFavorite) favRemovedMsg else favAddedMsg, Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

@Composable
fun InlineMetaPill(
    text: String,
    inverted: Boolean = false,
    accent: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(
                when {
                    inverted -> AppColors.Canvas.copy(alpha = 0.16f)
                    accent -> AppColors.BrandMuted
                    else -> AppColors.Surface
                }
            )
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = when {
                inverted -> AppColors.Canvas
                accent -> AppColors.Brand
                else -> AppColors.TextSecondary
            },
            fontSize = 9.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
