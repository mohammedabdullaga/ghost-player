package com.eliteprime.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.domain.model.BrandConfig
import com.eliteprime.app.domain.model.BrandFeaturedEventConfig
import com.eliteprime.app.domain.model.BrandHeroBannerConfig
import com.eliteprime.app.ui.theme.LocalBrandConfig
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import com.eliteprime.app.ui.theme.LocalBrandStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SmartNavPill(val routeKey: String, @StringRes val labelRes: Int, val icon: ImageVector) {
    HOME("home", R.string.nav_home, Icons.Rounded.Home),
    TURKISH("turkish", R.string.nav_turkish, Icons.Rounded.AutoAwesome),
    KHALIJI_SHAHID("khaliji_shahid", R.string.nav_khaliji_shahid, Icons.Rounded.Star),
    SERIES("series", R.string.nav_series, Icons.Rounded.Tv),
    MOVIES("movies", R.string.nav_movies, Icons.Rounded.Movie),
    LIVE_TV("live", R.string.nav_live_tv, Icons.Rounded.LiveTv)
}

/**
 * 3-Zone Smart Navbar for both Mobile (Portrait/Landscape) and Android TV (D-pad friendly):
 * - Left: Dynamic inside brand logo from Cloudflare (`inside_logo_url`), with compact `[م] MeeM TV` fallback.
 * - Center: 6 navigation pills (`Home | Turkish | Khaliji/Shahid | Series | Movies | Live TV`), respecting `navbar_show_labels`.
 * - Right: 3 quick utility icons (`Search | My Area | Settings`).
 */
@Composable
fun MeemSmartNavbar(
    activePill: SmartNavPill,
    onSelectPill: (SmartNavPill) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMyArea: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    isCompactPortrait: Boolean = false,
    firstFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onMoveDown: (() -> Unit)? = null,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    showClockStatus: Boolean = true,
    brandConfig: BrandConfig = LocalBrandConfig.current
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val showLabels = brandConfig.ui.navbarShowLabels
    val pillBarBorder = palette.secondary.copy(alpha = 0.30f)

    if (isCompactPortrait) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.background.copy(alpha = 0.96f),
                            palette.background.copy(alpha = 0.72f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BrandLogoWordmark(brandConfig = brandConfig, compact = true)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmartNavIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.nav_search),
                        onClick = onOpenSearch,
                        isTv = false
                    )
                    SmartNavIconButton(
                        icon = Icons.Rounded.Bookmark,
                        contentDescription = stringResource(R.string.nav_my_area),
                        onClick = onOpenMyArea,
                        isTv = false
                    )
                    SmartNavIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.nav_settings),
                        onClick = onOpenSettings,
                        isTv = false
                    )
                    com.eliteprime.app.ui.screens.profiles.ProfileAvatarChip(
                        profile = com.eliteprime.app.ui.theme.LocalActiveProfile.current,
                        onClick = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current,
                        compact = true
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SmartNavPill.entries.forEach { pill ->
                    SmartNavbarPillButton(
                        pill = pill,
                        selected = pill == activePill,
                        showLabel = showLabels,
                        isTv = false,
                        focusRequester = if (pill == activePill) firstFocusRequester else null,
                        onClick = { onSelectPill(pill) }
                    )
                }
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            palette.background.copy(alpha = 0.94f),
                            palette.background.copy(alpha = 0.68f),
                            Color.Transparent
                        )
                    )
                )
                .then(if (!isTv) Modifier.statusBarsPadding() else Modifier)
                .padding(
                    horizontal = if (isTv) 28.dp else 18.dp,
                    vertical = if (isTv) 14.dp else 10.dp
                )
                .then(
                    if (onFocusChanged != null) {
                        Modifier.onFocusChanged { onFocusChanged(it.hasFocus) }
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (isTv && onMoveDown != null) {
                        Modifier.onPreviewKeyEvent { keyEvent ->
                            if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
                                onMoveDown()
                                true
                            } else {
                                false
                            }
                        }
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Zone 1 (Left): Dynamic inside_logo_url with [م] MeeM TV fallback
            BrandLogoWordmark(brandConfig = brandConfig, compact = !isTv)

            // Zone 2 (Center): Home | Turkish | Khaliji/Shahid | Series | Movies | Live TV
            // On Android TV, avoid horizontalScroll() on this Row because Compose 1.8's
            // scrollable container traps 2D D-pad vertical focus traversal between Home and the navbar.
            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = if (isTv) 12.dp else 10.dp)
                    .then(if (!isTv) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                    .clip(shapes.buttonShape)
                    .background(palette.surface.copy(alpha = 0.84f))
                    .border(1.dp, pillBarBorder, shapes.buttonShape)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isKidsNav = com.eliteprime.app.ui.theme.LocalActiveProfile.current.isKids
                val visiblePills = remember(isKidsNav) {
                    if (isKidsNav) {
                        SmartNavPill.entries.filter {
                            it == SmartNavPill.HOME ||
                                it == SmartNavPill.LIVE_TV ||
                                it == SmartNavPill.MOVIES ||
                                it == SmartNavPill.SERIES
                        }
                    } else {
                        SmartNavPill.entries
                    }
                }
                visiblePills.forEach { pill ->
                    SmartNavbarPillButton(
                        pill = pill,
                        selected = pill == activePill,
                        showLabel = showLabels,
                        isTv = isTv,
                        focusRequester = if (pill == activePill) firstFocusRequester else null,
                        downFocusRequester = if (isTv) downFocusRequester else null,
                        onClick = { onSelectPill(pill) }
                    )
                }
            }

            // Zone 3 (Right): Search | My Area | Settings (+ compact clock pill when space allows)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 8.dp else 6.dp)
            ) {
                SmartNavIconButton(
                    icon = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.nav_search),
                    onClick = onOpenSearch,
                    isTv = isTv,
                    downFocusRequester = if (isTv) downFocusRequester else null
                )
                SmartNavIconButton(
                    icon = Icons.Rounded.Bookmark,
                    contentDescription = stringResource(R.string.nav_my_area),
                    onClick = onOpenMyArea,
                    isTv = isTv,
                    downFocusRequester = if (isTv) downFocusRequester else null
                )
                SmartNavIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.nav_settings),
                    onClick = onOpenSettings,
                    isTv = isTv,
                    downFocusRequester = if (isTv) downFocusRequester else null
                )
                com.eliteprime.app.ui.screens.profiles.ProfileAvatarChip(
                    profile = com.eliteprime.app.ui.theme.LocalActiveProfile.current,
                    onClick = com.eliteprime.app.ui.theme.LocalOpenProfilePicker.current,
                    compact = !isTv
                )
                if (showClockStatus) {
                    SmartNavClockPill(isTv = isTv)
                }
            }
        }
    }
}

@Composable
private fun SmartNavClockPill(isTv: Boolean) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    var clockText by remember {
        mutableStateOf(SimpleDateFormat("HH:mm", Locale.US).format(Date()))
    }

    LaunchedEffect(Unit) {
        val formatter = SimpleDateFormat("HH:mm", Locale.US)
        while (true) {
            clockText = formatter.format(Date())
            delay(30_000L)
        }
    }

    Row(
        modifier = Modifier
            .clip(shapes.chipShape)
            .background(palette.surface.copy(alpha = 0.85f))
            .border(
                width = 1.dp,
                color = palette.secondary.copy(alpha = 0.36f),
                shape = shapes.chipShape
            )
            .padding(horizontal = if (isTv) 11.dp else 9.dp, vertical = if (isTv) 7.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(palette.secondary)
        )
        Text(
            text = clockText,
            color = palette.secondary,
            fontSize = if (isTv) 12.5.sp else 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

@Composable
fun BrandLogoWordmark(
    brandConfig: BrandConfig = LocalBrandConfig.current,
    compact: Boolean = false
) {
    MeemLogo(
        height = if (compact) 28.dp else 34.dp,
        maxWidth = if (compact) 136.dp else 168.dp,
        variant = MeemLogoVariant.WORDMARK,
        brandConfigOverride = brandConfig
    )
}

@Composable
private fun SmartNavbarPillButton(
    pill: SmartNavPill,
    selected: Boolean,
    showLabel: Boolean,
    isTv: Boolean,
    focusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "navPillScale"
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            selected -> palette.primary
            isFocused -> palette.surfaceElevated
            else -> Color.Transparent
        },
        label = "navPillBg"
    )
    val contentColor = when {
        selected -> palette.onPrimary
        isFocused -> palette.textPrimary
        else -> palette.textSecondary
    }

    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (downFocusRequester != null) {
                    Modifier.focusProperties { down = downFocusRequester }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shapes.buttonShape)
            .background(bgColor)
            .border(
                width = if (isFocused) 1.8.dp else if (selected) 1.dp else 0.dp,
                color = when {
                    isFocused -> palette.secondary
                    selected -> palette.primary
                    else -> Color.Transparent
                },
                shape = shapes.buttonShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (showLabel) (if (isTv) 12.dp else 11.dp) else 10.dp,
                vertical = if (isTv) 8.dp else 6.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val pillLabel = stringResource(pill.labelRes)
            Icon(
                imageVector = pill.icon,
                contentDescription = pillLabel,
                tint = contentColor,
                modifier = Modifier.size(if (isTv) 16.dp else 15.dp)
            )
            if (showLabel) {
                Text(
                    text = pillLabel,
                    color = contentColor,
                    fontSize = if (isTv) 13.sp else 12.sp,
                    fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SmartNavIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    isTv: Boolean,
    downFocusRequester: FocusRequester? = null
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "navIconScale"
    )

    Box(
        modifier = Modifier
            .size(if (isTv) 38.dp else 34.dp)
            .then(
                if (downFocusRequester != null) {
                    Modifier.focusProperties { down = downFocusRequester }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shapes.buttonShape)
            .background(if (isFocused) palette.primary else palette.surface.copy(alpha = 0.85f))
            .border(
                width = if (isFocused) 1.8.dp else 1.dp,
                color = when {
                    isFocused -> palette.secondary
                    else -> palette.secondary.copy(alpha = 0.28f)
                },
                shape = shapes.buttonShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isFocused) palette.onPrimary else palette.textPrimary,
            modifier = Modifier.size(if (isTv) 19.dp else 17.dp)
        )
    }
}

/**
 * Full-bleed Hero Banner driven by Cloudflare theme/shape settings and TMDB Title Logo overlays:
 * - Soft multi-stop gradient scrim matching active `BrandPalette.background`
 * - Secondary-accent status pill badge (e.g., `NEW EPISODE` in Champagne Gold `#E6C29F` for Velvet Rose)
 * - TMDB title logo (`images.logos`) when `hero_logo_enabled = true`, with styled text-title fallback
 * - 3 Action buttons using `button_shape`: Primary (`Watch Now`), Secondary (`+ My List`), Tertiary (`Details`)
 */
@Composable
fun MeemDynamicHeroSection(
    title: String,
    backdropUrl: String?,
    statusBadge: String,
    subtitle: String?,
    tmdbLogoUrl: String?,
    isInWatchlist: Boolean,
    onWatchNow: () -> Unit,
    onToggleWatchlist: () -> Unit,
    onDetails: () -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    heroHeight: Dp = if (isTv) 380.dp else 310.dp,
    totalSlides: Int = 1,
    activeSlideIndex: Int = 0,
    rating: Double? = null,
    year: String? = null,
    qualityTag: String? = null,
    genre: String? = null,
    primaryButtonLabel: String? = null,
    showWatchlistButton: Boolean = true,
    showDetailsButton: Boolean = true,
    watchFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    brandConfig: BrandConfig = LocalBrandConfig.current
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val brandStyle = LocalBrandStyle.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clip(brandStyle.heroShape)
            .background(palette.background)
            .border(
                width = 1.dp,
                color = palette.secondary.copy(alpha = 0.26f),
                shape = brandStyle.heroShape
            )
    ) {
        // Remote-controlled hero framing from Cloudflare Control Panel:
        // - hero_image_fit: FIT_16_9 (right cinematic stage) vs FULL_BLEED (edge-to-edge)
        // - hero_image_top_crop_pct (0..55%, default 30%): trims N% off the top of the image
        // - hero_image_zoom_pct (100..160%, default 100%): optional extra zoom
        val heroImageFit = brandConfig.ui.resolvedHeroImageFit()
        val topCropFraction = brandConfig.ui.resolvedHeroImageTopCropPct() / 100f
        val userZoomScale = brandConfig.ui.resolvedHeroImageZoomPct() / 100f
        val effectiveScale = maxOf(
            userZoomScale,
            1f / (1f - topCropFraction).coerceAtLeast(0.45f)
        )
        // Keep the 16:9 right-stage framing consistent across all themes whether a left rail is present or not.
        val isWideStage = maxWidth > maxHeight * 1.55f
        val useRight16By9Stage = isWideStage && heroImageFit == com.eliteprime.app.domain.model.HeroImageFit.FIT_16_9
        val artworkWidth = if (useRight16By9Stage) {
            (maxHeight * (16f / 9f)).coerceAtMost(maxWidth)
        } else {
            maxWidth
        }

        if (!backdropUrl.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .width(artworkWidth)
                    .fillMaxHeight()
                    .clipToBounds()
            ) {
                AsyncImage(
                    model = backdropUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = effectiveScale
                            scaleY = effectiveScale
                            transformOrigin = TransformOrigin(0.5f, 0f)
                            translationY = -(size.height * effectiveScale * topCropFraction)
                        }
                )
                if (useRight16By9Stage) {
                    // Seamless left-edge melt into the theme background so there is no hard seam
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    0.0f to palette.background,
                                    0.22f to palette.background.copy(alpha = 0.68f),
                                    0.50f to Color.Transparent
                                )
                            )
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(palette.surfaceElevated, palette.background)
                        )
                    )
            )
        }

        // Left-to-right readability scrim matching active theme background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to palette.background.copy(alpha = 0.96f),
                        0.38f to palette.background.copy(alpha = 0.72f),
                        0.72f to Color.Transparent
                    )
                )
        )

        // Subtle top framing vignette + smooth bottom fade into the theme background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to palette.background.copy(alpha = 0.14f),
                        0.16f to Color.Transparent,
                        0.66f to palette.background.copy(alpha = 0.64f),
                        1.0f to palette.background
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(if (isTv) 0.64f else 0.94f)
                .padding(
                    horizontal = if (isTv) 32.dp else 18.dp,
                    vertical = if (isTv) 22.dp else 16.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 9.dp)
        ) {
            // Champagne-gold accented status pill + metadata row (rating star, year, quality, genre).
            // Never wrap non-interactive metadata chips in horizontalScroll() on TV: Compose 1.8 treats
            // scrollable containers as focus-searchable nodes, creating a dead vertical D-pad trap
            // between the Hero CTA buttons and the top navbar.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = shapes.chipShape,
                    color = palette.secondary.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.76f))
                ) {
                    Text(
                        text = statusBadge.uppercase(),
                        color = palette.secondary,
                        fontSize = if (isTv) 11.5.sp else 10.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (rating != null && rating > 0.0) {
                    Surface(
                        shape = shapes.chipShape,
                        color = palette.surface.copy(alpha = 0.82f),
                        border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.42f))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = palette.secondary,
                                modifier = Modifier.size(if (isTv) 13.dp else 12.dp)
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f", rating),
                                color = palette.secondary,
                                fontSize = if (isTv) 11.5.sp else 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                val metaParts = remember(year, qualityTag, genre) {
                    listOfNotNull(
                        year?.takeIf { it.isNotBlank() },
                        qualityTag?.takeIf { it.isNotBlank() },
                        genre?.takeIf { it.isNotBlank() }
                    )
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  •  "),
                        color = palette.secondary.copy(alpha = 0.90f),
                        fontSize = if (isTv) 12.sp else 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            // Universal TMDB Title Logo centerpiece across all themes, with seamless text fallback
            DetailTitleOrLogo(
                title = title,
                logoUrl = tmdbLogoUrl,
                logoMaxHeight = if (isTv) 86.dp else 62.dp,
                logoMaxWidth = if (isTv) 400.dp else 270.dp,
                fontSize = if (isTv) 34.sp else 24.sp,
                lineHeight = if (isTv) 38.sp else 28.sp,
                maxLines = 2,
                titleColor = palette.textPrimary,
                captionColor = palette.textSecondary,
                fontWeight = FontWeight.Black,
                showCaptionBelowLogo = false
            )

            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = if (isTv) 13.5.sp else 12.sp,
                    lineHeight = if (isTv) 19.sp else 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Action buttons using Cloudflare button_shape
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 8.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                HeroActionButton(
                    label = primaryButtonLabel ?: stringResource(R.string.action_play_now),
                    icon = Icons.Rounded.PlayArrow,
                    style = HeroButtonStyle.PRIMARY,
                    isTv = isTv,
                    onClick = onWatchNow,
                    focusRequester = watchFocusRequester,
                    upFocusRequester = upFocusRequester
                )
                if (showWatchlistButton) {
                    HeroActionButton(
                        label = if (isInWatchlist) stringResource(R.string.action_in_my_list) else stringResource(R.string.action_my_list),
                        icon = if (isInWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                        style = HeroButtonStyle.SECONDARY,
                        isHighlighted = isInWatchlist,
                        isTv = isTv,
                        onClick = onToggleWatchlist,
                        upFocusRequester = upFocusRequester
                    )
                }
                if (showDetailsButton) {
                    HeroActionButton(
                        label = stringResource(R.string.action_details),
                        icon = Icons.Rounded.Info,
                        style = HeroButtonStyle.TERTIARY,
                        isTv = isTv,
                        onClick = onDetails,
                        upFocusRequester = upFocusRequester
                    )
                }
            }
        }

        // Slide indicator dots (bottom-end)
        if (totalSlides > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = if (isTv) 32.dp else 18.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(totalSlides.coerceAtMost(8)) { idx ->
                    val isActive = idx == activeSlideIndex
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (isActive) 20.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (isActive) palette.primary else palette.secondary.copy(alpha = 0.42f))
                    )
                }
            }
        }
    }
}

private enum class HeroButtonStyle { PRIMARY, SECONDARY, TERTIARY }

@Composable
private fun HeroActionButton(
    label: String,
    icon: ImageVector,
    style: HeroButtonStyle,
    isTv: Boolean,
    onClick: () -> Unit,
    isHighlighted: Boolean = false,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "heroActionScale"
    )

    val containerColor = when (style) {
        HeroButtonStyle.PRIMARY -> if (isFocused) palette.textPrimary else palette.primary
        HeroButtonStyle.SECONDARY -> when {
            isFocused -> palette.secondary
            isHighlighted -> palette.secondary.copy(alpha = 0.22f)
            else -> palette.surfaceElevated.copy(alpha = 0.90f)
        }
        HeroButtonStyle.TERTIARY -> if (isFocused) palette.surfaceElevated else palette.surface.copy(alpha = 0.78f)
    }
    val contentColor = when (style) {
        HeroButtonStyle.PRIMARY -> if (isFocused) palette.onTextPrimary else palette.onPrimary
        HeroButtonStyle.SECONDARY -> when {
            isFocused -> palette.onSecondary
            isHighlighted -> palette.secondary
            else -> palette.textPrimary
        }
        HeroButtonStyle.TERTIARY -> palette.textPrimary
    }
    val borderColor = when {
        isFocused && style == HeroButtonStyle.PRIMARY -> palette.primary
        isFocused -> palette.textPrimary
        style == HeroButtonStyle.PRIMARY -> palette.primary
        style == HeroButtonStyle.SECONDARY -> if (isHighlighted) palette.secondary else palette.divider
        else -> palette.divider
    }

    Box(
        modifier = Modifier
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (upFocusRequester != null) {
                    Modifier.focusProperties { up = upFocusRequester }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shapes.buttonShape)
            .background(containerColor)
            .border(if (isFocused) 2.dp else 1.dp, borderColor, shapes.buttonShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (isTv) 18.dp else 13.dp,
                vertical = if (isTv) 10.dp else 8.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(if (isTv) 18.dp else 16.dp)
            )
            Text(
                text = label,
                color = contentColor,
                fontSize = if (isTv) 13.5.sp else 12.sp,
                fontWeight = if (style == HeroButtonStyle.PRIMARY || isFocused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Custom Home Hero Banner controlled directly from the Cloudflare Control Panel (`hero_banner`).
 *
 * - Always renders the uploaded image in full using [ContentScale.Fit] over a subtle blurred ambient backdrop
 *   so text or graphics designed inside the image are NEVER cropped on any aspect ratio (16:9, 4:3, 1:1, etc.).
 * - When both an image and title/message are configured:
 *   - On wide screens (Android TV / Landscape), uses a clean side-by-side layout (copy on the start side,
 *     full uncropped image on the end side — automatically mirroring in Arabic RTL) so text never obscures the image.
 *   - On narrow portrait screens ([isPortraitStacked] = true), shows the full 16:9 image cleanly on top and
 *     the announcement message directly beneath it inside the same themed card.
 * - When only an image is configured (no title/message), displays the full uncropped image across the entire banner.
 */
@Composable
fun MeemCustomHeroBannerSection(
    heroBanner: BrandHeroBannerConfig,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    isPortraitStacked: Boolean = false,
    heroHeight: Dp = if (isTv) 328.dp else 232.dp,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val brandStyle = LocalBrandStyle.current
    val imageUrl = heroBanner.resolvedImageUrl()
    val badge = heroBanner.badge.trim()
    val title = heroBanner.title.trim()
    val message = heroBanner.message.trim()
    val hasTextOverlay = title.isNotEmpty() || message.isNotEmpty()
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }
    val showImage = imageUrl != null && !imageFailed

    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focusScale by animateFloatAsState(
        targetValue = if (isTv && isFocused) 1.008f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "customHeroScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isTv && isFocused) palette.primary else palette.secondary.copy(alpha = 0.30f),
        label = "customHeroBorder"
    )

    val cardModifier = modifier
        .fillMaxWidth()
        .then(if (isPortraitStacked && showImage && hasTextOverlay) Modifier.wrapContentHeight() else Modifier.height(heroHeight))
        .graphicsLayer {
            scaleX = focusScale
            scaleY = focusScale
        }
        .clip(brandStyle.heroShape)
        .background(palette.surface)
        .border(
            width = if (isTv && isFocused) 2.5.dp else 1.dp,
            color = borderColor,
            shape = brandStyle.heroShape
        )
        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
        .then(
            if (isTv && upFocusRequester != null) {
                Modifier.focusProperties { up = upFocusRequester }
            } else {
                Modifier
            }
        )
        .then(if (isTv) Modifier.focusable(interactionSource = interactionSource) else Modifier)

    // Case 1: Portrait stacked card (Image on top in full 16:9 + message panel cleanly below)
    if (isPortraitStacked && showImage && hasTextOverlay) {
        Column(modifier = cardModifier) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(palette.background),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(24.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(palette.background.copy(alpha = 0.58f))
                )
                AsyncImage(
                    model = imageUrl,
                    contentDescription = title.ifBlank { message.ifBlank { badge.ifBlank { "Featured Banner" } } },
                    contentScale = ContentScale.Fit,
                    onError = { imageFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CustomHeroCopyContent(
                    badge = badge,
                    title = title,
                    message = message,
                    isTv = false
                )
            }
        }
        return
    }

    Box(modifier = cardModifier) {
        // Soft ambient backdrop so any aspect ratio blends cleanly into the card with zero harsh letterbox bars
        if (showImage) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(26.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to palette.background.copy(alpha = 0.88f),
                            0.46f to palette.background.copy(alpha = 0.78f),
                            1.0f to palette.background.copy(alpha = 0.62f)
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                palette.surfaceElevated,
                                palette.surface,
                                palette.background
                            )
                        )
                    )
            )
        }

        when {
            // Case 2: Wide side-by-side layout (TV & Landscape) — copy on start side, full uncropped image on end side
            showImage && hasTextOverlay -> {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            horizontal = if (isTv) 22.dp else 14.dp,
                            vertical = if (isTv) 16.dp else 12.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 20.dp else 14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(if (isTv) 0.40f else 0.44f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.Center
                    ) {
                        CustomHeroCopyContent(
                            badge = badge,
                            title = title,
                            message = message,
                            isTv = isTv
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(if (isTv) 0.60f else 0.56f)
                            .fillMaxHeight()
                            .clip(shapes.cardShape)
                            .background(palette.background.copy(alpha = 0.35f))
                            .border(
                                width = 1.dp,
                                color = palette.secondary.copy(alpha = 0.28f),
                                shape = shapes.cardShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = title.ifBlank { message.ifBlank { badge.ifBlank { "Featured Banner" } } },
                            contentScale = ContentScale.Fit,
                            onError = { imageFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Case 3: Image-only banner — show 100% of the uploaded image edge-to-edge with zero cropping
            showImage -> {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = badge.ifBlank { "Featured Banner" },
                    contentScale = ContentScale.Fit,
                    onError = { imageFailed = true },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isTv) 6.dp else 4.dp)
                )

                if (badge.isNotEmpty()) {
                    Surface(
                        shape = shapes.chipShape,
                        color = palette.surface.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.78f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = if (isTv) 22.dp else 14.dp, vertical = if (isTv) 16.dp else 12.dp)
                    ) {
                        Text(
                            text = badge.uppercase(),
                            color = palette.secondary,
                            fontSize = if (isTv) 11.5.sp else 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Case 4: Message-only announcement card (no image URL)
            else -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(if (isTv) 0.82f else 0.96f)
                        .padding(
                            horizontal = if (isTv) 32.dp else 18.dp,
                            vertical = if (isTv) 22.dp else 16.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 8.dp else 6.dp)
                ) {
                    CustomHeroCopyContent(
                        badge = badge,
                        title = title,
                        message = message,
                        isTv = isTv
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomHeroCopyContent(
    badge: String,
    title: String,
    message: String,
    isTv: Boolean
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current

    Column(
        verticalArrangement = Arrangement.spacedBy(if (isTv) 10.dp else 6.dp)
    ) {
        if (badge.isNotEmpty()) {
            Surface(
                shape = shapes.chipShape,
                color = palette.secondary.copy(alpha = 0.20f),
                border = BorderStroke(1.dp, palette.secondary.copy(alpha = 0.78f))
            ) {
                Text(
                    text = badge.uppercase(),
                    color = palette.secondary,
                    fontSize = if (isTv) 11.5.sp else 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (title.isNotEmpty()) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = if (isTv) 26.sp else 19.sp,
                fontWeight = FontWeight.Black,
                lineHeight = if (isTv) 31.sp else 23.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (message.isNotEmpty()) {
            Text(
                text = message,
                color = palette.textPrimary.copy(alpha = 0.90f),
                fontSize = if (isTv) 14.5.sp else 12.5.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = if (isTv) 21.sp else 18.sp,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dynamic Brand Cards Row driven directly by Cloudflare's `brand_cards` array (already sorted by `sort_order ASC`).
 * Uses R2 `image_url` inside `BrandShapes.cardShape` (`card_radius_dp`) and routes clicks directly to
 * the card's assigned IPTV `category_ids` and `content_type` (`live` | `vod` | `series`).
 */
@Composable
fun DynamicBrandCardsRow(
    cards: List<BrandCardConfig>,
    onCardClick: (BrandCardConfig) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Explore & Featured",
    isTv: Boolean = false,
    horizontalPadding: Dp = if (isTv) 24.dp else 16.dp,
    cardWidth: Dp = if (isTv) 216.dp else 176.dp,
    listState: LazyListState = rememberLazyListState()
) {
    if (cards.isEmpty()) return

    MeemEditorialSectionHeader(
        title = title,
        horizontalPadding = horizontalPadding
    ) {
        LazyRow(
            state = listState,
            modifier = modifier
                .fillMaxWidth()
                .then(if (isTv) Modifier.focusGroup() else Modifier),
            contentPadding = PaddingValues(
                horizontal = horizontalPadding,
                vertical = if (isTv) 8.dp else 4.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 12.dp)
        ) {
            items(
                items = cards,
                key = { "cf_brand_card_${it.id}_${it.sortOrder}" }
            ) { card ->
                DynamicCloudflareBrandCardTile(
                    card = card,
                    onClick = { onCardClick(card) },
                    isTv = isTv,
                    modifier = Modifier.width(cardWidth)
                )
            }
        }
    }
}

@Composable
private fun DynamicCloudflareBrandCardTile(
    card: BrandCardConfig,
    onClick: () -> Unit,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> if (isTv) 1.05f else 1.03f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "dynamicBrandCardScale"
    )

    val imageUrl = card.resolvedImageUrl()
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .zIndex(if (isFocused) 2f else 0f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isFocused) 16.dp else 6.dp,
                shape = brandStyle.cardShape,
                ambientColor = if (isFocused) palette.primary else palette.background,
                spotColor = if (isFocused) palette.primary else palette.background
            )
            .clip(brandStyle.cardShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.surfaceElevated, palette.surface)
                )
            )
            .border(
                width = if (isFocused) brandStyle.focusedBorderWidthDp else brandStyle.borderWidthDp,
                color = if (isFocused) palette.primary else palette.divider,
                shape = brandStyle.cardShape
            )
    ) {
        if (!imageUrl.isNullOrBlank() && !imageFailed) {
            val context = LocalContext.current
            val request = remember(imageUrl) {
                ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(Size(640, 360))
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                onError = { imageFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                palette.primary.copy(alpha = 0.25f),
                                palette.surfaceElevated,
                                palette.secondary.copy(alpha = 0.20f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = card.title,
                    color = palette.textPrimary,
                    fontSize = if (isTv) 16.sp else 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }
    }
}

private fun homeShelfIdToRowKey(shelf: com.eliteprime.app.domain.model.HomeShelfId): String =
    when (shelf) {
        com.eliteprime.app.domain.model.HomeShelfId.HERO_STAGE -> "hero_stage"
        com.eliteprime.app.domain.model.HomeShelfId.EXPLORE_BY_BRAND -> "brand_cards"
        com.eliteprime.app.domain.model.HomeShelfId.TOP_MATCHES -> "top_matches"
        com.eliteprime.app.domain.model.HomeShelfId.TRENDING_NOW -> "trending_now"
        com.eliteprime.app.domain.model.HomeShelfId.CONTINUE_WATCHING -> "continue_watching"
        com.eliteprime.app.domain.model.HomeShelfId.RECENTLY_ADDED -> "because_you_watched"
        com.eliteprime.app.domain.model.HomeShelfId.RECENTLY_ADDED_MOVIES -> "movies"
        com.eliteprime.app.domain.model.HomeShelfId.RECENTLY_ADDED_SERIES -> "recently_added_series"
        com.eliteprime.app.domain.model.HomeShelfId.FAVORITE_CHANNELS -> "favorite_channels"
        com.eliteprime.app.domain.model.HomeShelfId.FAVORITE_VOD -> "favorite_vod"
        com.eliteprime.app.domain.model.HomeShelfId.TOP_RATED_MOVIES -> "top_rated_movies"
        com.eliteprime.app.domain.model.HomeShelfId.TOP_RATED_SERIES -> "top_rated_series"
    }

private val LOCAL_CONTROLLED_HOME_ROW_KEYS: Set<String> =
    com.eliteprime.app.domain.model.HomeShelfId.entries.map(::homeShelfIdToRowKey).toSet()

private fun normalizeRemoteHomeRowKey(raw: String): String =
    when (val key = raw.trim().lowercase()) {
        "sports_radar", "radar" -> "top_matches"
        "trending_this_week" -> "trending_now"
        else -> key
    }

/**
 * Merges Cloudflare's remote `home_row_order` with local enabled [com.eliteprime.app.domain.model.HomeShelfId]s.
 *
 * - When [hasCustomLocalOrder] is `false` (default): Cloudflare's `remoteRowOrder` (`brand_cards`,
 *   `top_matches`, `trending_now`, `continue_watching`, `trending_turkish`, `arabic_drama`,
 *   `because_you_watched`, `movies`) immediately governs vertical order right below the Hero stage,
 *   followed by remaining enabled local shelves.
 * - When [hasCustomLocalOrder] is `true` (user customized shelves in Settings → Home Layout Studio):
 *   the user's explicit [enabledLocalShelves] order and visibility toggles take precedence, while
 *   remote-only curated rows (such as `trending_turkish` and `arabic_drama`) are still appended.
 */
fun resolveOrderedHomeRows(
    remoteRowOrder: List<String>,
    enabledLocalShelves: List<com.eliteprime.app.domain.model.HomeShelfId>,
    hasCustomLocalOrder: Boolean = false
): List<String> {
    val result = LinkedHashSet<String>()
    if (hasCustomLocalOrder) {
        for (shelf in enabledLocalShelves) {
            result.add(homeShelfIdToRowKey(shelf))
        }
        for (raw in remoteRowOrder) {
            val key = normalizeRemoteHomeRowKey(raw)
            if (key.isNotBlank() && key !in LOCAL_CONTROLLED_HOME_ROW_KEYS) {
                result.add(key)
            }
        }
        return result.toList()
    }

    if (com.eliteprime.app.domain.model.HomeShelfId.HERO_STAGE in enabledLocalShelves) {
        result.add("hero_stage")
    }
    for (raw in remoteRowOrder) {
        val key = normalizeRemoteHomeRowKey(raw)
        if (key.isNotBlank()) result.add(key)
    }
    for (shelf in enabledLocalShelves) {
        result.add(homeShelfIdToRowKey(shelf))
    }
    return result.toList()
}

/**
 * Theme- and shape-aware horizontal poster shelf used for remote-ordered shelves
 * (`trending_turkish`, `arabic_drama`, `movies`).
 */
@Composable
fun CuratedMediaShelfRow(
    title: String,
    items: List<Any>,
    onMovieClick: (com.eliteprime.app.data.local.entity.Movie) -> Unit,
    onSeriesClick: (com.eliteprime.app.data.local.entity.Series) -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    horizontalPadding: Dp = if (isTv) 24.dp else 16.dp,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    if (items.isEmpty()) return
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current

    MeemEditorialSectionHeader(
        title = title,
        horizontalPadding = horizontalPadding,
        actionLabel = actionLabel,
        onActionClick = onActionClick
    ) {
        LazyRow(
            modifier = modifier
                .fillMaxWidth()
                .then(if (isTv) Modifier.focusGroup() else Modifier),
            contentPadding = PaddingValues(
                horizontal = horizontalPadding,
                vertical = if (isTv) 8.dp else 4.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 10.dp)
        ) {
            items(
                items = items,
                key = { item ->
                    when (item) {
                        is com.eliteprime.app.data.local.entity.Movie -> "curated_m_${item.id}"
                        is com.eliteprime.app.data.local.entity.Series -> "curated_s_${item.id}"
                        else -> "curated_${item.hashCode()}"
                    }
                }
            ) { item ->
                val rawTitle = when (item) {
                    is com.eliteprime.app.data.local.entity.Movie -> item.name
                    is com.eliteprime.app.data.local.entity.Series -> item.name
                    else -> ""
                }
                val artworkUrl = when (item) {
                    is com.eliteprime.app.data.local.entity.Movie -> item.streamIcon?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                    is com.eliteprime.app.data.local.entity.Series -> item.cover?.takeIf { it.isNotBlank() } ?: item.backdropUrl
                    else -> null
                }
                val interactionSource = remember { MutableInteractionSource() }
                val isFocused by interactionSource.collectIsFocusedAsState()
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.05f else 1f,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
                    label = "curatedPosterScale"
                )
                Column(
                    modifier = Modifier
                        .width(if (isTv) 136.dp else 110.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = {
                                when (item) {
                                    is com.eliteprime.app.data.local.entity.Movie -> onMovieClick(item)
                                    is com.eliteprime.app.data.local.entity.Series -> onSeriesClick(item)
                                }
                            }
                        ),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f / 3f)
                            .clip(shapes.cardShape)
                            .background(palette.surface)
                            .border(
                                width = if (isFocused) 2.2.dp else 1.dp,
                                color = if (isFocused) palette.primary else palette.divider,
                                shape = shapes.cardShape
                            )
                    ) {
                        if (!artworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = artworkUrl,
                                contentDescription = rawTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(
                        text = rawTitle,
                        color = if (isFocused) palette.primary else palette.textPrimary,
                        fontSize = if (isTv) 12.sp else 11.sp,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Pinned Featured Match / Event Strip at the top of Home (controlled from Cloudflare Panel).
 * Clicking or pressing OK jumps straight into the configured Live TV channel.
 * Automatically hidden in Kids Profiles.
 */
@Composable
fun MeemFeaturedEventStrip(
    event: BrandFeaturedEventConfig,
    onWatchClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    focusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null,
    downFocusRequester: FocusRequester? = null,
    onFocused: (() -> Unit)? = null
) {
    if (!event.isActive()) return

    val palette = LocalBrandPalette.current
    val brandStyle = LocalBrandStyle.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isTv && isFocused) 1.012f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "featuredEventStripScale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) palette.primary else palette.primary.copy(alpha = 0.42f),
        label = "featuredEventStripBorder"
    )

    val imageUrl = event.resolvedImageUrl()
    val badgeText = event.resolvedBadge()
    val ctaText = event.resolvedCtaLabel()
    val subLine = buildString {
        if (event.subtitle.isNotBlank()) append(event.subtitle.trim())
        if (event.channelName.isNotBlank()) {
            if (isNotEmpty()) append(" • ")
            append(event.channelName.trim())
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        palette.primary.copy(alpha = if (isFocused) 0.24f else 0.16f),
                        palette.surfaceElevated.copy(alpha = 0.94f),
                        palette.surface.copy(alpha = 0.96f)
                    )
                )
            )
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .then(
                if (isTv && (upFocusRequester != null || downFocusRequester != null)) {
                    Modifier.focusProperties {
                        if (upFocusRequester != null) up = upFocusRequester
                        if (downFocusRequester != null) down = downFocusRequester
                    }
                } else {
                    Modifier
                }
            )
            .onFocusChanged { if (it.isFocused) onFocused?.invoke() }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onWatchClick
            )
            .padding(
                horizontal = if (isTv) 18.dp else 14.dp,
                vertical = if (isTv) 12.dp else 10.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp)
        ) {
            // Optional match/event artwork thumbnail
            if (imageUrl != null) {
                Box(
                    modifier = Modifier
                        .size(width = if (isTv) 78.dp else 62.dp, height = if (isTv) 46.dp else 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.background)
                        .border(1.dp, palette.divider, RoundedCornerShape(10.dp))
                ) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = event.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Badge + Title + Subtitle
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444).copy(alpha = 0.22f))
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.65f), CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF4D4D))
                        )
                        Text(
                            text = badgeText.uppercase(),
                            color = Color.White,
                            fontSize = if (isTv) 10.sp else 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.7.sp,
                            maxLines = 1
                        )
                    }
                    if (subLine.isNotEmpty()) {
                        Text(
                            text = subLine,
                            color = palette.textSecondary,
                            fontSize = if (isTv) 12.sp else 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = event.title.trim(),
                    color = palette.textPrimary,
                    fontSize = if (isTv) 17.sp else 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Watch Live CTA pill
            Row(
                modifier = Modifier
                    .clip(brandStyle.buttonShape)
                    .background(if (isFocused) palette.primary else palette.primary.copy(alpha = 0.90f))
                    .padding(
                        horizontal = if (isTv) 16.dp else 12.dp,
                        vertical = if (isTv) 8.dp else 7.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = palette.onPrimary,
                    modifier = Modifier.size(if (isTv) 18.dp else 15.dp)
                )
                Text(
                    text = ctaText,
                    color = palette.onPrimary,
                    fontSize = if (isTv) 13.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}


