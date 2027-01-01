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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import com.eliteprime.app.util.DeviceRenderProfile
import com.eliteprime.app.R
import com.eliteprime.app.ui.theme.AppColors
import com.eliteprime.app.ui.theme.LocalBrandStyle
import com.eliteprime.app.ui.theme.SectionAccentStyle
import com.eliteprime.app.ui.tv.core.suppressParentVerticalScroll
import com.eliteprime.app.ui.tv.screens.ShimmerBox
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.extractLanguageTag
import com.eliteprime.app.ui.tv.screens.extractQualityTag
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Displays the active brand logo centered on a clean dark surface whenever a VOD poster
 * or Live Channel logo is missing, blank, or fails to load.
 */
@Composable
fun MeemAppLogoPlaceholder(
    modifier: Modifier = Modifier,
    logoScale: Float = 0.50f
) {
    val brandConfig = com.eliteprime.app.ui.theme.LocalBrandConfig.current
    val palette = com.eliteprime.app.ui.theme.LocalBrandPalette.current
    val appName = brandConfig.resolvedAppName()
    val remoteLogoUrl = brandConfig.resolvedInsideLogoUrl()
    var logoFailed by remember(remoteLogoUrl) { mutableStateOf(false) }
    val clampedScale = logoScale.coerceIn(0.35f, 0.78f)

    Box(
        modifier = modifier
            .background(AppColors.Surface)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!remoteLogoUrl.isNullOrBlank() && !logoFailed) {
            coil3.compose.AsyncImage(
                model = remoteLogoUrl,
                contentDescription = appName,
                onError = { logoFailed = true },
                modifier = Modifier.fillMaxSize(clampedScale),
                alpha = 0.72f,
                contentScale = ContentScale.Fit
            )
        } else if (brandConfig.isCustomBrandName()) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(palette.primary.copy(alpha = 0.85f), palette.secondary.copy(alpha = 0.85f))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = brandConfig.resolvedBrandMonogram(),
                    color = palette.onPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        } else {
            Image(
                painter = painterResource(id = R.drawable.app_logo),
                contentDescription = appName,
                modifier = Modifier.fillMaxSize(clampedScale),
                alpha = 0.72f,
                contentScale = ContentScale.Fit
            )
        }
    }
}

/**
 * Ensures cards always render a non-empty label so missing/stripped titles never collapse height.
 */
fun resolveCardDisplayTitle(
    rawTitle: String?,
    fallbackTitle: String = com.eliteprime.app.domain.model.BrandConfig.currentAppName
): String {
    val raw = rawTitle.orEmpty()
    return cleanStreamName(raw).ifBlank { raw.trim().ifBlank { fallbackTitle } }
}

/**
 * Asymmetric split editorial hero stage for TV & Mobile Landscape.
 * Replaces full-bleed wide banners with an angled/layered framed poster card + structured metadata rail.
 */
@Composable
fun MeemEditorialHeroStage(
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
    tmdbLogoUrl: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    val brandStyle = LocalBrandStyle.current
    val stageHeight = if (isCompact) 216.dp else 248.dp
    val posterWidth = if (isCompact) 118.dp else 140.dp
    val posterHeight = if (isCompact) 174.dp else 204.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        shape = brandStyle.heroShape,
        color = AppColors.CanvasElevated,
        border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline),
        shadowElevation = 10.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Subtle atmospheric wash derived from backdrop artwork
            Crossfade(
                targetState = backdropUrl ?: posterUrl,
                animationSpec = tween(700),
                label = "editorialWash"
            ) { imageUrl ->
                MeemFastImage(
                    url = imageUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(brandStyle.heroWashAlpha),
                    contentScale = ContentScale.Crop,
                    targetWidthPx = 640,
                    targetHeightPx = 360,
                    showLogoFallback = false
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

            // Theme-signature atmospheric tint overlay (active in Midnight Cinema & Velvet Rose)
            if (brandStyle.heroAccentTintAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    AppColors.Brand.copy(alpha = brandStyle.heroAccentTintAlpha),
                                    Color.Transparent,
                                    AppColors.BrandStrong.copy(alpha = brandStyle.heroAccentTintAlpha * 0.85f)
                                )
                            )
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isCompact) 18.dp else 26.dp, vertical = if (isCompact) 14.dp else 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 18.dp else 28.dp)
            ) {
                // Start: Theme-styled layered poster showcase (angled in Classic/Velvet, sharp stacked in Midnight)
                Box(
                    modifier = Modifier
                        .width(posterWidth + 16.dp)
                        .height(posterHeight + 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Offset ghost frame behind primary poster for layered editorial depth
                    Box(
                        modifier = Modifier
                            .size(posterWidth, posterHeight)
                            .offset(x = (-6).dp, y = 4.dp)
                            .rotate(brandStyle.posterTiltDegrees)
                            .clip(brandStyle.posterShape)
                            .background(AppColors.SurfaceEmphasis)
                            .border(
                                brandStyle.borderWidthDp,
                                AppColors.Brand.copy(alpha = 0.35f),
                                brandStyle.posterShape
                            )
                    )

                    // Foreground framed poster card
                    Surface(
                        modifier = Modifier
                            .size(posterWidth, posterHeight)
                            .offset(x = 4.dp),
                        shape = brandStyle.posterShape,
                        color = AppColors.Surface,
                        border = BorderStroke(brandStyle.borderWidthDp + 0.5.dp, AppColors.Outline),
                        shadowElevation = 12.dp
                    ) {
                        Crossfade(
                            targetState = posterUrl ?: backdropUrl,
                            animationSpec = tween(550),
                            label = "editorialPoster"
                        ) { img ->
                            MeemFastImage(
                                url = img,
                                contentDescription = title,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                targetWidthPx = 360,
                                targetHeightPx = 540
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
                                shape = brandStyle.chipShape,
                                color = AppColors.BrandMuted,
                                border = BorderStroke(brandStyle.borderWidthDp, AppColors.Brand.copy(alpha = 0.50f))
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
                                    shape = brandStyle.chipShape,
                                    color = AppColors.Surface,
                                    border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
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
                                shape = brandStyle.chipShape,
                                color = AppColors.Surface,
                                border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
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

                        // TMDB Title Logo with bold editorial title fallback across all themes
                        DetailTitleOrLogo(
                            title = title,
                            logoUrl = tmdbLogoUrl,
                            logoMaxHeight = if (isCompact) 44.dp else 56.dp,
                            logoMaxWidth = if (isCompact) 250.dp else 340.dp,
                            fontSize = if (isCompact) 19.sp else 25.sp,
                            lineHeight = if (isCompact) 23.sp else 30.sp,
                            maxLines = 2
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
                                            .clip(brandStyle.chipShape)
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
fun MeemPortraitEditorialHeroStage(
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
    tmdbLogoUrl: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit
) {
    val brandStyle = LocalBrandStyle.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = brandStyle.heroShape,
        color = AppColors.CanvasElevated,
        border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline),
        shadowElevation = 8.dp
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Crossfade(
                targetState = backdropUrl ?: posterUrl,
                animationSpec = tween(650),
                label = "portraitHeroWash"
            ) { washUrl ->
                MeemFastImage(
                    url = washUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(brandStyle.heroWashAlpha),
                    contentScale = ContentScale.Crop,
                    targetWidthPx = 640,
                    targetHeightPx = 360,
                    showLogoFallback = false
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

            if (brandStyle.heroAccentTintAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    AppColors.Brand.copy(alpha = brandStyle.heroAccentTintAlpha),
                                    Color.Transparent,
                                    AppColors.BrandStrong.copy(alpha = brandStyle.heroAccentTintAlpha * 0.85f)
                                )
                            )
                        )
                )
            }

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
                    // Layered portrait poster adapting tilt & corners to active theme style
                    Box(
                        modifier = Modifier.size(104.dp, 148.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(94.dp, 138.dp)
                                .offset(x = (-4).dp, y = 3.dp)
                                .rotate(brandStyle.posterTiltDegrees * 0.9f)
                                .clip(brandStyle.posterShape)
                                .background(AppColors.SurfaceEmphasis)
                                .border(
                                    brandStyle.borderWidthDp,
                                    AppColors.Brand.copy(alpha = 0.35f),
                                    brandStyle.posterShape
                                )
                        )
                        Surface(
                            modifier = Modifier
                                .size(94.dp, 138.dp)
                                .offset(x = 3.dp),
                            shape = brandStyle.posterShape,
                            color = AppColors.Surface,
                            border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline),
                            shadowElevation = 10.dp
                        ) {
                            val heroPosterModel = posterUrl?.takeIf { it.isNotBlank() } ?: backdropUrl?.takeIf { it.isNotBlank() }
                            Crossfade(
                                targetState = heroPosterModel,
                                animationSpec = tween(500),
                                label = "portraitHeroPoster"
                            ) { img ->
                                MeemFastImage(
                                    url = img,
                                    contentDescription = title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                    targetWidthPx = 320,
                                    targetHeightPx = 480,
                                    logoScale = 0.56f
                                )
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
                                shape = brandStyle.chipShape,
                                color = AppColors.BrandMuted,
                                border = BorderStroke(brandStyle.borderWidthDp, AppColors.Brand.copy(alpha = 0.5f))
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
                                shape = brandStyle.chipShape,
                                color = AppColors.Surface,
                                border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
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

                        DetailTitleOrLogo(
                            title = title,
                            logoUrl = tmdbLogoUrl,
                            logoMaxHeight = 40.dp,
                            logoMaxWidth = 190.dp,
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            maxLines = 2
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

                // Subtle carousel progress indicator (when used standalone outside MeemPortraitHeroCarousel)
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
                                    .clip(brandStyle.chipShape)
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
fun <T> MeemPortraitHeroCarousel(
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
fun MeemEditorialSectionHeader(
    title: String,
    horizontalPadding: Dp = 20.dp,
    badge: String? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val brandStyle = LocalBrandStyle.current
    Column(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .suppressParentVerticalScroll()
    ) {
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
                when (brandStyle.sectionAccentStyle) {
                    SectionAccentStyle.VERTICAL_BAR -> {
                        Box(
                            modifier = Modifier
                                .width(3.5.dp)
                                .height(16.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(AppColors.Brand, AppColors.BrandStrong)
                                    )
                                )
                        )
                    }
                    SectionAccentStyle.CHAMPAGNE_DOT -> {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .rotate(45f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(AppColors.BrandStrong)
                                .border(1.dp, AppColors.Brand.copy(alpha = 0.65f), RoundedCornerShape(2.dp))
                        )
                    }
                    SectionAccentStyle.NONE -> Unit
                }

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
                        shape = brandStyle.chipShape,
                        color = AppColors.Surface,
                        border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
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
                    shape = brandStyle.chipShape,
                    color = AppColors.Surface,
                    border = BorderStroke(brandStyle.borderWidthDp, AppColors.Outline)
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
fun MeemTvEditorialLandscapeCard(
    rawTitle: String,
    artworkUrl: String?,
    rating: Double? = null,
    trendingViewsCount: Long? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brandStyle = LocalBrandStyle.current
    var isFocused by remember { mutableStateOf(false) }
    val cleanTitle = remember(rawTitle) { resolveCardDisplayTitle(rawTitle) }
    val qualityTag = remember(rawTitle) { extractQualityTag(rawTitle) }
    val languageTag = remember(rawTitle) { extractLanguageTag(rawTitle) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.035f else 1.0f,
        animationSpec = tween(150),
        label = "tvLandscapeScale"
    )

    Box(
        modifier = modifier
            .width(276.dp)
            .height(132.dp)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    val base = Modifier.border(brandStyle.focusedBorderWidthDp, AppColors.Brand, brandStyle.cardShape)
                    if (DeviceRenderProfile.isReducedTier()) {
                        base
                    } else {
                        Modifier
                            .shadow(14.dp, brandStyle.cardShape, ambientColor = AppColors.Brand, spotColor = AppColors.Brand)
                            .then(base)
                    }
                } else {
                    Modifier.border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.cardShape)
                }
            )
            .clip(brandStyle.cardShape)
            .background(if (isFocused) AppColors.Brand else AppColors.CanvasElevated)
    ) {
        // Subtle atmospheric background wash when unfocused (skipped on REDUCED tier to halve image decodes)
        if (!isFocused && !artworkUrl.isNullOrBlank() && !DeviceRenderProfile.isReducedTier()) {
            MeemFastImage(
                url = artworkUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.14f),
                contentScale = ContentScale.Crop,
                targetWidthPx = 220,
                targetHeightPx = 140,
                showLogoFallback = false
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
                    .clip(brandStyle.posterShape)
                    .background(AppColors.Surface)
                    .border(
                        brandStyle.borderWidthDp,
                        if (isFocused) AppColors.Canvas.copy(alpha = 0.25f) else AppColors.Outline,
                        brandStyle.posterShape
                    )
            ) {
                MeemFastImage(
                    url = artworkUrl,
                    contentDescription = cleanTitle,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                    targetWidthPx = 240,
                    targetHeightPx = 360
                )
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
fun MeemMobileEditorialLandscapeCard(
    rawTitle: String,
    artworkUrl: String?,
    rating: String? = null,
    trendingViewsCount: Long? = null,
    isFavorite: Boolean = false,
    onClick: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val brandStyle = LocalBrandStyle.current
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
                .clip(brandStyle.cardShape)
                .background(AppColors.CanvasElevated)
                .border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.cardShape)
                .pointerInput(rawTitle, isFavorite, onToggleFavorite) {
                    detectTapGestures(
                        onTap = { onClick() },
                        onLongPress = {
                            if (onToggleFavorite != null) showMenu = true
                        }
                    )
                }
        ) {
            if (!artworkUrl.isNullOrBlank() && !DeviceRenderProfile.isReducedTier()) {
                MeemFastImage(
                    url = artworkUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.12f),
                    contentScale = ContentScale.Crop,
                    targetWidthPx = 220,
                    targetHeightPx = 140,
                    showLogoFallback = false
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
                        .clip(brandStyle.posterShape)
                        .background(AppColors.Surface)
                        .border(brandStyle.borderWidthDp, AppColors.Outline, brandStyle.posterShape)
                ) {
                    MeemFastImage(
                        url = artworkUrl,
                        contentDescription = cleanTitle,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                        targetWidthPx = 240,
                        targetHeightPx = 360
                    )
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
    val brandStyle = LocalBrandStyle.current
    Box(
        modifier = Modifier
            .clip(brandStyle.chipShape)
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

/**
 * Universal, theme-agnostic TMDB title logo renderer for movies and series across every theme and
 * surface (Home Hero, Movies/Series Heroes, Brand Heroes, Details pages, and Player overlays).
 *
 * Displays the bold text title immediately while the TMDB PNG logo loads, swaps seamlessly to the
 * logo upon load (with an optional small readable caption beneath it), and gracefully falls back
 * to the text title whenever no logo is available or loading fails.
 */
@Composable
fun DetailTitleOrLogo(
    title: String,
    logoUrl: String?,
    logoMaxHeight: Dp,
    logoMaxWidth: Dp,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    maxLines: Int = 2,
    modifier: Modifier = Modifier,
    titleColor: Color = AppColors.TextPrimary,
    captionColor: Color = AppColors.TextSecondary,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    showCaptionBelowLogo: Boolean = true
) {
    val validLogoUrl = logoUrl?.takeIf { it.isNotBlank() }
    var logoState by remember(validLogoUrl) { mutableIntStateOf(0) } // 0 = loading, 1 = loaded, 2 = failed
    val captionFontSize = (fontSize.value * 0.52f).coerceIn(11.5f, 14.5f).sp

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(contentAlignment = Alignment.CenterStart) {
            if (validLogoUrl == null || logoState != 1) {
                Text(
                    text = title,
                    color = titleColor,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    fontWeight = fontWeight,
                    letterSpacing = letterSpacing,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (validLogoUrl != null && logoState != 2) {
                AsyncImage(
                    model = validLogoUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.CenterStart,
                    onSuccess = { logoState = 1 },
                    onError = { logoState = 2 },
                    modifier = Modifier
                        .height(logoMaxHeight)
                        .widthIn(max = logoMaxWidth)
                        .alpha(if (logoState == 1) 1f else 0f)
                )
            }
        }

        if (showCaptionBelowLogo && validLogoUrl != null && logoState == 1) {
            Text(
                text = title,
                color = captionColor,
                fontSize = captionFontSize,
                lineHeight = (captionFontSize.value + 4f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
