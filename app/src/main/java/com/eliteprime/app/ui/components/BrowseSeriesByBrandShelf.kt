package com.eliteprime.app.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.data.model.SeriesBrandConfig
import com.eliteprime.app.data.model.SeriesBrandRegistry
import com.eliteprime.app.ui.theme.AppColors
import java.text.NumberFormat

/**
 * Horizontal "Browse Series by Brand" shelf rendered on both Mobile and Android TV Series screens.
 * Displays 16:9 brand-themed text-only placeholder cards (ready for 1-line `drawableRes` artwork drop-in)
 * with live series counts from ObjectBox and brand-colored D-pad focus/press feedback.
 */
@Composable
fun BrowseSeriesByBrandShelf(
    brandCounts: Map<String, Int>,
    onBrandClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    brands: List<SeriesBrandConfig> = SeriesBrandRegistry.BRANDS,
    isTv: Boolean = false,
    horizontalPadding: Dp = if (isTv) 24.dp else 16.dp,
    cardWidth: Dp = if (isTv) 216.dp else 178.dp,
    listState: LazyListState = rememberLazyListState(),
    brandFocusRequesters: Map<String, FocusRequester> = emptyMap()
) {
    val visibleBrands = remember(brands, brandCounts) {
        brands.filter { !it.isOptionalBrand || brandCounts.isEmpty() || (brandCounts[it.id] ?: 0) > 0 }
    }

    MeemEditorialSectionHeader(
        title = stringResource(R.string.series_browse_by_brand_title),
        horizontalPadding = horizontalPadding
    ) {
        LazyRow(
            state = listState,
            modifier = modifier
                .fillMaxWidth()
                .then(if (isTv) Modifier.focusGroup() else Modifier),
            contentPadding = PaddingValues(
                horizontal = horizontalPadding,
                vertical = if (isTv) 10.dp else 4.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp)
        ) {
            items(
                items = visibleBrands,
                key = { "series_brand_card_${it.id}" }
            ) { brand ->
                SeriesBrandCard(
                    brand = brand,
                    seriesCount = brandCounts[brand.id] ?: 0,
                    onClick = { onBrandClick(brand.id) },
                    isTv = isTv,
                    focusRequester = brandFocusRequesters[brand.id],
                    modifier = Modifier.width(cardWidth)
                )
            }
        }
    }
}

/**
 * 16:9 Series brand card.
 * If [drawableRes] is provided, renders the designed artwork cleanly via Coil3;
 * otherwise renders a sleek brand-themed typographic card with gradient backdrop, top accent bar,
 * bold centered title, and subtle series count subtitle.
 */
@Composable
fun SeriesBrandCard(
    brand: SeriesBrandConfig,
    seriesCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    drawableRes: Int? = brand.drawableRes,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val primaryColor = remember(brand.primaryColor) { Color(brand.primaryColor) }
    val secondaryColor = remember(brand.secondaryAccentColor) { Color(brand.secondaryAccentColor) }
    val surfaceColor = remember(brand.surfaceColor) { Color(brand.surfaceColor) }

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> if (isTv) 1.04f else 1.03f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "seriesBrandCardScale"
    )

    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val shape = brandStyle.cardShape
    val borderWidth = if (isFocused) brandStyle.focusedBorderWidthDp else brandStyle.borderWidthDp
    val borderColor = when {
        isFocused -> AppColors.Brand
        isPressed -> AppColors.Brand.copy(alpha = 0.78f)
        else -> primaryColor.copy(alpha = 0.28f)
    }

    val formattedCount = remember(seriesCount) {
        if (seriesCount > 0) NumberFormat.getIntegerInstance().format(seriesCount) else null
    }
    val subtitleText = when {
        seriesCount == 1 -> stringResource(R.string.series_brand_count_single)
        formattedCount != null -> stringResource(R.string.series_brand_count_format, formattedCount)
        else -> stringResource(R.string.vod_brand_collection_subtitle)
    }

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .zIndex(if (isFocused) 2f else 0f)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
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
                elevation = if (isFocused) 18.dp else 6.dp,
                shape = shape,
                ambientColor = if (isFocused) primaryColor else AppColors.Canvas,
                spotColor = if (isFocused) primaryColor else AppColors.Canvas
            )
            .clip(shape)
            .background(surfaceColor)
            .border(width = borderWidth, color = borderColor, shape = shape)
    ) {
        if (drawableRes != null) {
            val context = LocalContext.current
            val imageRequest = remember(drawableRes) {
                ImageRequest.Builder(context)
                    .data(drawableRes)
                    .size(Size(640, 360))
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = brand.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (formattedCount != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = subtitleText,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        } else {
            // Layered brand-themed gradient backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                primaryColor.copy(alpha = if (isFocused) 0.34f else 0.24f),
                                surfaceColor,
                                secondaryColor.copy(alpha = if (isFocused) 0.22f else 0.14f)
                            )
                        )
                    )
            )
            // Subtle bottom vignette for crisp typography contrast
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.42f)
                            )
                        )
                    )
            )
            // Top signature brand accent bar
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .width(if (isFocused) 44.dp else 28.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(primaryColor, secondaryColor)
                        )
                    )
            )

            // Centered bold brand title + subtle total series count
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = brand.displayName,
                    color = Color.White,
                    fontSize = if (brand.displayName.length > 11) {
                        if (isTv) 16.sp else 14.sp
                    } else {
                        if (isTv) 20.sp else 17.sp
                    },
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = subtitleText,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = if (isTv) 12.sp else 11.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
