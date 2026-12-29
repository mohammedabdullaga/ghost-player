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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.data.model.BrandCardSpec
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.ui.theme.AppColors

/**
 * Horizontal "Explore by brand" shelf for TV and Mobile Home screens.
 * Renders fixed 16:9 artwork cards (`ContentScale.Crop`) with dark navy/teal-compatible
 * focus & press scale and zero extra text overlays on top of the card art.
 * Keeps `other` excluded from the Home shelf (`explore_all` opens the full directory).
 */
@Composable
fun ExploreByBrandShelf(
    onBrandClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    brands: List<BrandCardSpec> = BrandCatalogRegistry.HOME_SHELF_BRANDS,
    isTv: Boolean = false,
    horizontalPadding: Dp = if (isTv) 24.dp else 16.dp,
    cardWidth: Dp = if (isTv) 204.dp else 172.dp,
    listState: LazyListState = rememberLazyListState(),
    itemFocusRequesters: MutableMap<String, FocusRequester>? = null
) {
    MeemEditorialSectionHeader(
        title = stringResource(R.string.home_explore_by_brand),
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
                items = brands,
                key = { "brand_shelf_${it.key}" }
            ) { brand ->
                val requester = remember(brand.key) { FocusRequester() }
                if (itemFocusRequesters != null) {
                    DisposableEffect(brand.key) {
                        itemFocusRequesters[brand.key] = requester
                        onDispose { itemFocusRequesters.remove(brand.key) }
                    }
                }
                BrandArtworkCard(
                    brand = brand,
                    onClick = { onBrandClick(brand.key) },
                    isTv = isTv,
                    focusRequester = if (itemFocusRequesters != null) requester else null,
                    modifier = Modifier.width(cardWidth)
                )
            }
        }
    }
}

/**
 * Pure 16:9 brand artwork card with dark navy/teal focus & press scale and zero text overlays.
 */
@Composable
fun BrandArtworkCard(
    brand: BrandCardSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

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
        label = "brandCardScale"
    )

    val palette = com.eliteprime.app.ui.theme.LocalBrandPalette.current
    val brandStyle = com.eliteprime.app.ui.theme.LocalBrandStyle.current
    val shape = brandStyle.cardShape
    val borderWidth = if (isFocused) brandStyle.focusedBorderWidthDp else brandStyle.borderWidthDp
    val borderColor = when {
        isFocused -> palette.primary
        isPressed -> palette.primary.copy(alpha = 0.72f)
        else -> palette.divider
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
                elevation = if (isFocused) 16.dp else 6.dp,
                shape = shape,
                ambientColor = if (isFocused) palette.primary else palette.background,
                spotColor = if (isFocused) palette.primary else palette.background
            )
            .clip(shape)
            .background(palette.surface)
            .border(width = borderWidth, color = borderColor, shape = shape)
    ) {
        val drawableRes = brand.drawableRes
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
        } else {
            MeemAppLogoPlaceholder(
                modifier = Modifier.fillMaxSize(),
                logoScale = 0.50f
            )
        }
    }
}
