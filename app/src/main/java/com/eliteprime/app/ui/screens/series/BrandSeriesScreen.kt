package com.eliteprime.app.ui.screens.series

import android.content.res.Configuration
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.size.Size
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.model.SeriesBrandConfig
import com.eliteprime.app.data.model.SeriesBrandItem
import com.eliteprime.app.data.model.SeriesBrandRegistry
import com.eliteprime.app.data.model.SeriesBrandSortOption
import com.eliteprime.app.data.model.SeriesBrandTagFilter
import com.eliteprime.app.ui.components.MeemAppLogoPlaceholder
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Dedicated brand-themed Netflix-style Series collection page for both Mobile and Android TV.
 * Supports sub-category tabs, live Arabic/English search, sort & quality/language filters,
 * featured Hero header (Play / Seasons), and a responsive 2:3 poster grid with brand-colored
 * D-pad focus highlights. Reuses existing series details, season/episode fetching, and caching.
 */
@Composable
fun BrandSeriesScreen(
    isTv: Boolean,
    onBack: () -> Unit,
    onSeriesClick: (Series) -> Unit,
    viewModel: BrandSeriesViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val brand = uiState.brand

    val primaryColor = remember(brand.primaryColor) { Color(brand.primaryColor) }
    val secondaryColor = remember(brand.secondaryAccentColor) { Color(brand.secondaryAccentColor) }
    val surfaceColor = remember(brand.surfaceColor) { Color(brand.surfaceColor) }
    val onPrimaryColor = remember(primaryColor) {
        if (primaryColor.luminance() > 0.52f) Color(0xFF0A0D12) else Color.White
    }

    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isWideLayout = isTv || isLandscape
    val columnCount = when {
        isTv -> 6
        isLandscape -> 5
        else -> 3
    }
    val horizontalPad = if (isTv) 28.dp else 16.dp
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = viewModel.lastGridFirstVisibleIndex,
        initialFirstVisibleItemScrollOffset = viewModel.lastGridFirstVisibleOffset
    )
    val heroPlayFocusRequester = remember { FocusRequester() }
    val restoreItemFocusRequester = remember { FocusRequester() }
    val heroHasFocus = remember { mutableStateOf(false) }
    val restoreTargetSeriesId = viewModel.lastFocusedSeriesId
    var initialTvFocusHandled by remember(brand.id) { mutableStateOf(false) }

    // Continuously persist grid scroll position so returning from Details/Player resumes exact row
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (idx, offset) ->
            viewModel.recordGridScroll(idx, offset)
        }
    }

    LaunchedEffect(isTv, uiState.isLoading, uiState.heroSeries?.seriesId) {
        if (isTv && !uiState.isLoading && !initialTvFocusHandled) {
            val savedId = viewModel.lastFocusedSeriesId
            val seriesIdx = if (savedId != null) {
                uiState.filteredSeries.indexOfFirst { it.seriesId == savedId }
            } else {
                -1
            }
            if (seriesIdx >= 0) {
                initialTvFocusHandled = true
                val headerCount =
                    (if (uiState.heroSeries != null) 1 else 0) +
                        (if (!isWideLayout) 1 else 0) +
                        (if (brand.subCategories.size > 1) 1 else 0) +
                        1
                val targetGridIdx = headerCount + seriesIdx
                withFrameNanos { }
                val isCurrentlyVisible =
                    gridState.layoutInfo.visibleItemsInfo.any { it.index == targetGridIdx }
                if (!isCurrentlyVisible) {
                    gridState.scrollToItem(targetGridIdx)
                    withFrameNanos { }
                }
                if (runCatching { restoreItemFocusRequester.requestFocus() }.isFailure) {
                    delay(60)
                    withFrameNanos { }
                    if (runCatching { restoreItemFocusRequester.requestFocus() }.isFailure) {
                        delay(120)
                        withFrameNanos { }
                        runCatching { restoreItemFocusRequester.requestFocus() }
                    }
                }
            } else if (uiState.heroSeries != null) {
                initialTvFocusHandled = true
                gridState.scrollToItem(0, 0)
                delay(80)
                runCatching { heroPlayFocusRequester.requestFocus() }
                gridState.scrollToItem(0, 0)
            }
        }
    }

    LaunchedEffect(heroHasFocus.value) {
        if (heroHasFocus.value && (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)) {
            gridState.animateScrollToItem(0, 0)
        }
    }

    val bgBrush = remember(primaryColor, secondaryColor, surfaceColor) {
        Brush.verticalGradient(
            0.0f to primaryColor.copy(alpha = 0.24f),
            0.22f to surfaceColor,
            0.70f to Color(0xFF0A0D14),
            1.0f to Color(0xFF07090E)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceColor)
            .background(bgBrush)
            .then(if (!isTv) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
    ) {
        // 1. PINNED TOP BRAND BAR
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = horizontalPad,
                    end = horizontalPad,
                    top = if (isTv) 12.dp else 8.dp,
                    bottom = if (isTv) 8.dp else 6.dp
                )
        ) {
            SeriesBrandTopBar(
                brand = brand,
                totalCount = uiState.allSeries.size,
                filteredCount = uiState.filteredSeries.size,
                searchQuery = uiState.searchQuery,
                onSearchQueryChange = viewModel::updateSearchQuery,
                showInlineSearch = isWideLayout,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                isTv = isTv,
                onBack = onBack
            )
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columnCount),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 4.dp,
                bottom = 44.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 12.dp)
        ) {
            // 2. HERO HEADER (Featured / latest series in this brand)
            if (!uiState.isLoading && uiState.heroSeries != null) {
                item(
                    key = "brand_series_hero_${uiState.heroSeries!!.seriesId}",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    SeriesBrandHeroHeader(
                        brand = brand,
                        hero = uiState.heroSeries!!,
                        tmdbLogoUrl = uiState.heroLogoUrl,
                        primaryColor = primaryColor,
                        secondaryColor = secondaryColor,
                        onPrimaryColor = onPrimaryColor,
                        surfaceColor = surfaceColor,
                        isTv = isTv,
                        playFocusRequester = if (isTv) heroPlayFocusRequester else null,
                        onHeroFocusChanged = { focused ->
                            heroHasFocus.value = focused
                            if (focused) {
                                viewModel.lastFocusedSeriesId = null
                            }
                        },
                        onOpenSeries = {
                            viewModel.clearSavedFocusAndScroll()
                            onSeriesClick(uiState.heroSeries!!.series)
                        }
                    )
                }
            }

            // 3. LIVE CLIENT-SIDE SEARCH BAR (Mobile Portrait only; embedded in Top Bar on TV/Landscape)
            if (!isWideLayout) {
                item(
                    key = "brand_series_search",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    SeriesBrandSearchBar(
                        brandName = brand.displayName,
                        query = uiState.searchQuery,
                        onQueryChange = viewModel::updateSearchQuery,
                        primaryColor = primaryColor,
                        isTv = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // 4. SUB-CATEGORY TABS (when brand has multiple sub-categories)
            if (brand.subCategories.size > 1) {
                item(
                    key = "brand_series_sub_tabs",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    SeriesBrandSubCategoryRow(
                        brand = brand,
                        selectedSubCategoryId = uiState.selectedSubCategoryId,
                        counts = uiState.subCategoryCounts,
                        showOptional = uiState.showOptionalSubCategories,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        isTv = isTv,
                        onSelectSubCategory = viewModel::selectSubCategory,
                        onToggleOptional = viewModel::toggleOptionalSubCategories
                    )
                }
            }

            // 5. SORT & FILTER BAR
            item(
                key = "brand_series_sort_filter_bar",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                SeriesBrandSortAndFilterSection(
                    selectedSort = uiState.selectedSort,
                    selectedTagFilter = uiState.selectedTagFilter,
                    availableTagFilters = uiState.availableTagFilters,
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    isTv = isTv,
                    isWideLayout = isWideLayout,
                    onSelectSort = viewModel::selectSort,
                    onSelectTagFilter = viewModel::selectTagFilter
                )
            }

            // 6. LOADING / EMPTY / 2:3 POSTER GRID
            when {
                uiState.isLoading -> {
                    item(
                        key = "brand_series_loading",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(240.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = primaryColor,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                    }
                }

                uiState.filteredSeries.isEmpty() -> {
                    item(
                        key = "brand_series_empty",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SeriesBrandEmptyState(
                            hasActiveFilters = uiState.searchQuery.isNotBlank() ||
                                uiState.selectedSubCategoryId != SeriesBrandRegistry.SUB_CATEGORY_ALL ||
                                uiState.selectedTagFilter != SeriesBrandTagFilter.ALL,
                            primaryColor = primaryColor,
                            onPrimaryColor = onPrimaryColor,
                            onClearFilters = viewModel::clearFilters
                        )
                    }
                }

                else -> {
                    items(
                        items = uiState.filteredSeries,
                        key = { "brand_series_${it.seriesId}" }
                    ) { item ->
                        val itemModifier = Modifier
                            .then(
                                if (item.seriesId == restoreTargetSeriesId) {
                                    Modifier.focusRequester(restoreItemFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    viewModel.recordFocusedSeries(
                                        seriesId = item.seriesId,
                                        firstVisibleIndex = gridState.firstVisibleItemIndex,
                                        firstVisibleOffset = gridState.firstVisibleItemScrollOffset
                                    )
                                }
                            }
                        BrandSeriesPosterCard(
                            item = item,
                            primaryColor = primaryColor,
                            isTv = isTv,
                            modifier = itemModifier,
                            onClick = {
                                viewModel.recordFocusedSeries(
                                    seriesId = item.seriesId,
                                    firstVisibleIndex = gridState.firstVisibleItemIndex,
                                    firstVisibleOffset = gridState.firstVisibleItemScrollOffset
                                )
                                onSeriesClick(item.series)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesBrandTopBar(
    brand: SeriesBrandConfig,
    totalCount: Int,
    filteredCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    showInlineSearch: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
    isTv: Boolean,
    onBack: () -> Unit
) {
    val backInteraction = remember { MutableInteractionSource() }
    val backFocused by backInteraction.collectIsFocusedAsState()

    val countLabel = remember(filteredCount, totalCount) {
        val fmt = NumberFormat.getIntegerInstance()
        if (filteredCount == totalCount) {
            fmt.format(totalCount)
        } else {
            "${fmt.format(filteredCount)} / ${fmt.format(totalCount)}"
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(if (isTv) 40.dp else 38.dp)
                .clip(CircleShape)
                .background(
                    if (backFocused) primaryColor.copy(alpha = 0.25f)
                    else Color.White.copy(alpha = 0.08f)
                )
                .border(
                    width = if (backFocused) 2.dp else 1.dp,
                    color = if (backFocused) primaryColor else Color.White.copy(alpha = 0.14f),
                    shape = CircleShape
                )
                .clickable(
                    interactionSource = backInteraction,
                    indication = null,
                    onClick = onBack
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.generic_back),
                tint = Color.White,
                modifier = Modifier.size(if (isTv) 20.dp else 19.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(if (isTv) 24.dp else 22.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.verticalGradient(listOf(primaryColor, secondaryColor)))
            )
            Text(
                text = brand.displayName,
                color = Color.White,
                fontSize = if (isTv) 22.sp else 20.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (totalCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(primaryColor.copy(alpha = 0.14f))
                        .border(1.dp, primaryColor.copy(alpha = 0.36f), RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.vod_brand_showing_count, countLabel),
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = if (isTv) 12.sp else 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        if (showInlineSearch) {
            SeriesBrandSearchBar(
                brandName = brand.displayName,
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                primaryColor = primaryColor,
                isTv = isTv,
                modifier = Modifier.width(if (isTv) 280.dp else 220.dp)
            )
        }
    }
}

@Composable
private fun SeriesBrandHeroHeader(
    brand: SeriesBrandConfig,
    hero: SeriesBrandItem,
    tmdbLogoUrl: String?,
    primaryColor: Color,
    secondaryColor: Color,
    onPrimaryColor: Color,
    surfaceColor: Color,
    isTv: Boolean,
    playFocusRequester: FocusRequester?,
    onHeroFocusChanged: (Boolean) -> Unit,
    onOpenSeries: () -> Unit
) {
    val heroHeight = if (isTv) 196.dp else 220.dp
    val shape = RoundedCornerShape(18.dp)
    val context = LocalContext.current
    val imageUrl = hero.backdropUrl ?: hero.posterUrl
    val imageRequest = remember(imageUrl) {
        imageUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(Size(1280, 720))
                .precision(Precision.INEXACT)
                .build()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .onFocusChanged { onHeroFocusChanged(it.hasFocus) }
            .clip(shape)
            .background(surfaceColor)
            .border(1.dp, primaryColor.copy(alpha = 0.28f), shape)
    ) {
        if (imageRequest != null) {
            AsyncImage(
                model = imageRequest,
                contentDescription = hero.cleanTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            MeemAppLogoPlaceholder(modifier = Modifier.fillMaxSize(), logoScale = 0.35f)
        }

        // Bottom vertical scrim + directional gradient for crisp typography readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.14f),
                        0.42f to surfaceColor.copy(alpha = 0.56f),
                        0.82f to surfaceColor.copy(alpha = 0.92f),
                        1.0f to surfaceColor.copy(alpha = 0.98f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to surfaceColor.copy(alpha = 0.88f),
                        0.55f to surfaceColor.copy(alpha = 0.38f),
                        1.0f to Color.Transparent
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(if (isTv) 0.72f else 1f)
                .padding(horizontal = if (isTv) 22.dp else 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTv) 6.dp else 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.horizontalGradient(listOf(primaryColor, secondaryColor)))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.vod_brand_featured_badge)} • ${brand.displayName.uppercase(Locale.US)}",
                        color = onPrimaryColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                hero.year?.let { year ->
                    SeriesHeroMetaBadge(text = year.toString())
                }
                if (hero.rating > 0.0) {
                    SeriesHeroMetaBadge(
                        text = String.format(Locale.US, "★ %.1f", hero.rating),
                        tint = Color(0xFFF5C518)
                    )
                }
                if (hero.is4k) {
                    SeriesHeroMetaBadge(text = "4K", tint = secondaryColor)
                }
            }

            com.eliteprime.app.ui.components.DetailTitleOrLogo(
                title = hero.cleanTitle,
                logoUrl = tmdbLogoUrl,
                logoMaxHeight = if (isTv) 48.dp else 44.dp,
                logoMaxWidth = if (isTv) 320.dp else 230.dp,
                fontSize = if (isTv) 23.sp else 20.sp,
                lineHeight = if (isTv) 27.sp else 24.sp,
                maxLines = if (isTv) 1 else 2,
                titleColor = Color.White,
                captionColor = Color.White.copy(alpha = 0.78f)
            )

            hero.series.plot?.trim()?.takeIf { it.length > 12 }?.let { overview ->
                Text(
                    text = overview,
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = if (isTv) 12.5.sp else 12.sp,
                    maxLines = if (isTv) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SeriesBrandActionButton(
                    text = stringResource(R.string.action_play_now),
                    icon = Icons.Default.PlayArrow,
                    containerColor = primaryColor,
                    contentColor = onPrimaryColor,
                    borderColor = primaryColor,
                    focusColor = Color.White,
                    focusRequester = playFocusRequester,
                    isTv = isTv,
                    onClick = onOpenSeries
                )
                SeriesBrandActionButton(
                    text = stringResource(R.string.series_brand_action_seasons),
                    icon = Icons.AutoMirrored.Filled.List,
                    containerColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    borderColor = Color.White.copy(alpha = 0.24f),
                    focusColor = primaryColor,
                    focusRequester = null,
                    isTv = isTv,
                    onClick = onOpenSeries
                )
            }
        }
    }
}

@Composable
private fun SeriesHeroMetaBadge(
    text: String,
    tint: Color = Color.White.copy(alpha = 0.90f)
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.48f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SeriesBrandActionButton(
    text: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    focusColor: Color,
    focusRequester: FocusRequester?,
    isTv: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1.0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "seriesBrandActionScale"
    )
    val shape = RoundedCornerShape(10.dp)

    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(containerColor)
            .border(
                width = if (isFocused) 2.2.dp else 1.dp,
                color = if (isFocused) focusColor else borderColor,
                shape = shape
            )
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = if (isTv) 18.dp else 14.dp, vertical = if (isTv) 9.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(if (isTv) 18.dp else 17.dp)
        )
        Text(
            text = text,
            color = contentColor,
            fontSize = if (isTv) 13.5.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun SeriesBrandSearchBar(
    brandName: String,
    query: String,
    onQueryChange: (String) -> Unit,
    primaryColor: Color,
    isTv: Boolean,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(12.dp)

    Row(
        modifier = modifier
            .height(if (isTv) 42.dp else 44.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = if (isFocused) 0.12f else 0.08f))
            .border(
                width = if (isFocused) 1.8.dp else 1.dp,
                color = if (isFocused) primaryColor else Color.White.copy(alpha = 0.14f),
                shape = shape
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = if (isFocused) primaryColor else Color.White.copy(alpha = 0.58f),
            modifier = Modifier.size(18.dp)
        )

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.vod_brand_search_hint, brandName),
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                interactionSource = interactionSource,
                cursorBrush = SolidColor(primaryColor),
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.generic_close),
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SeriesBrandSubCategoryRow(
    brand: SeriesBrandConfig,
    selectedSubCategoryId: String,
    counts: Map<String, Int>,
    showOptional: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    isTv: Boolean,
    onSelectSubCategory: (String) -> Unit,
    onToggleOptional: () -> Unit
) {
    val numberFmt = remember { NumberFormat.getIntegerInstance() }
    val allCount = counts[SeriesBrandRegistry.SUB_CATEGORY_ALL] ?: 0
    val visibleOptional = remember(brand.optionalSubCategories, counts) {
        brand.optionalSubCategories.filter { (counts[it.id] ?: 0) > 0 }
    }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isTv) Modifier.focusGroup() else Modifier),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "series_sub_tab_all") {
            val label = if (allCount > 0) {
                "${stringResource(R.string.vod_brand_tab_all)} (${numberFmt.format(allCount)})"
            } else {
                stringResource(R.string.vod_brand_tab_all)
            }
            SeriesBrandFilterChip(
                label = label,
                selected = selectedSubCategoryId == SeriesBrandRegistry.SUB_CATEGORY_ALL,
                primaryColor = primaryColor,
                onPrimaryColor = onPrimaryColor,
                isTv = isTv,
                compact = isTv,
                onClick = { onSelectSubCategory(SeriesBrandRegistry.SUB_CATEGORY_ALL) }
            )
        }

        items(
            items = brand.primarySubCategories,
            key = { "series_sub_tab_${it.id}" }
        ) { sub ->
            val count = counts[sub.id] ?: 0
            val label = if (count > 0) "${sub.label} (${numberFmt.format(count)})" else sub.label
            SeriesBrandFilterChip(
                label = label,
                selected = selectedSubCategoryId == sub.id,
                primaryColor = primaryColor,
                onPrimaryColor = onPrimaryColor,
                isTv = isTv,
                compact = isTv,
                onClick = { onSelectSubCategory(sub.id) }
            )
        }

        if (visibleOptional.isNotEmpty()) {
            if (showOptional) {
                items(
                    items = visibleOptional,
                    key = { "series_sub_tab_opt_${it.id}" }
                ) { opt ->
                    val count = counts[opt.id] ?: 0
                    SeriesBrandFilterChip(
                        label = "${opt.label} (${numberFmt.format(count)})",
                        selected = selectedSubCategoryId == opt.id,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        isTv = isTv,
                        compact = isTv,
                        onClick = { onSelectSubCategory(opt.id) }
                    )
                }
            } else {
                items(
                    items = visibleOptional,
                    key = { "series_sub_tab_opt_collapsed_${it.id}" }
                ) { opt ->
                    SeriesBrandFilterChip(
                        label = stringResource(R.string.vod_brand_more_sub_prefix, opt.label),
                        selected = false,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        isTv = isTv,
                        compact = isTv,
                        subtle = true,
                        onClick = {
                            onToggleOptional()
                            onSelectSubCategory(opt.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesBrandSortAndFilterSection(
    selectedSort: SeriesBrandSortOption,
    selectedTagFilter: SeriesBrandTagFilter,
    availableTagFilters: List<SeriesBrandTagFilter>,
    primaryColor: Color,
    onPrimaryColor: Color,
    isTv: Boolean,
    isWideLayout: Boolean,
    onSelectSort: (SeriesBrandSortOption) -> Unit,
    onSelectTagFilter: (SeriesBrandTagFilter) -> Unit
) {
    if (isWideLayout) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isTv) Modifier.focusGroup() else Modifier),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            item(key = "series_sort_icon") {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.54f),
                    modifier = Modifier
                        .padding(end = 2.dp)
                        .size(16.dp)
                )
            }
            items(
                items = SeriesBrandSortOption.entries,
                key = { "series_sort_${it.name}" }
            ) { sortOption ->
                SeriesBrandFilterChip(
                    label = seriesSortOptionLabel(sortOption),
                    selected = selectedSort == sortOption,
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    isTv = isTv,
                    compact = true,
                    onClick = { onSelectSort(sortOption) }
                )
            }

            if (availableTagFilters.size > 1) {
                item(key = "series_sort_tag_divider") {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(18.dp)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                }
                items(
                    items = availableTagFilters,
                    key = { "series_tag_${it.name}" }
                ) { tag ->
                    SeriesBrandFilterChip(
                        label = seriesTagFilterLabel(tag),
                        selected = selectedTagFilter == tag,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        isTv = isTv,
                        compact = true,
                        onClick = { onSelectTagFilter(tag) }
                    )
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item(key = "series_sort_icon_mobile") {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.54f),
                        modifier = Modifier
                            .padding(end = 2.dp)
                            .size(16.dp)
                    )
                }
                items(
                    items = SeriesBrandSortOption.entries,
                    key = { "series_sort_mobile_${it.name}" }
                ) { sortOption ->
                    SeriesBrandFilterChip(
                        label = seriesSortOptionLabel(sortOption),
                        selected = selectedSort == sortOption,
                        primaryColor = primaryColor,
                        onPrimaryColor = onPrimaryColor,
                        isTv = false,
                        compact = true,
                        onClick = { onSelectSort(sortOption) }
                    )
                }
            }

            if (availableTagFilters.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = availableTagFilters,
                        key = { "series_tag_mobile_${it.name}" }
                    ) { tag ->
                        SeriesBrandFilterChip(
                            label = seriesTagFilterLabel(tag),
                            selected = selectedTagFilter == tag,
                            primaryColor = primaryColor,
                            onPrimaryColor = onPrimaryColor,
                            isTv = false,
                            compact = true,
                            onClick = { onSelectTagFilter(tag) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun seriesSortOptionLabel(option: SeriesBrandSortOption): String = when (option) {
    SeriesBrandSortOption.NEWEST_ADDED -> stringResource(R.string.vod_brand_sort_newest_added)
    SeriesBrandSortOption.YEAR_NEWEST -> stringResource(R.string.vod_brand_sort_year_newest)
    SeriesBrandSortOption.RATING_HIGH_TO_LOW -> stringResource(R.string.vod_brand_sort_rating)
    SeriesBrandSortOption.TITLE_AZ -> stringResource(R.string.vod_brand_sort_az)
}

@Composable
private fun seriesTagFilterLabel(filter: SeriesBrandTagFilter): String = when (filter) {
    SeriesBrandTagFilter.ALL -> stringResource(R.string.vod_brand_tag_all)
    SeriesBrandTagFilter.UHD_4K -> stringResource(R.string.vod_brand_tag_4k)
    SeriesBrandTagFilter.ARABIC -> stringResource(R.string.vod_brand_tag_arabic)
    SeriesBrandTagFilter.ENGLISH -> stringResource(R.string.vod_brand_tag_english)
    SeriesBrandTagFilter.TURKISH -> stringResource(R.string.series_brand_tag_turkish)
}

@Composable
private fun SeriesBrandFilterChip(
    label: String,
    selected: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    isTv: Boolean,
    compact: Boolean = false,
    subtle: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(50)

    val bgColor = when {
        selected -> primaryColor
        isFocused -> primaryColor.copy(alpha = 0.24f)
        subtle -> Color.White.copy(alpha = 0.04f)
        else -> Color.White.copy(alpha = 0.08f)
    }
    val textColor = when {
        selected -> onPrimaryColor
        isFocused -> Color.White
        subtle -> Color.White.copy(alpha = 0.66f)
        else -> Color.White.copy(alpha = 0.86f)
    }
    val borderColor = when {
        isFocused -> Color.White
        selected -> primaryColor
        subtle -> Color.White.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.16f)
    }

    Box(
        modifier = Modifier
            .clip(shape)
            .background(bgColor)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = borderColor,
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(
                horizontal = if (compact) 12.dp else 14.dp,
                vertical = if (compact) 6.dp else if (isTv) 8.dp else 7.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = if (compact) 12.sp else 12.5.sp,
            fontWeight = if (selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun BrandSeriesPosterCard(
    item: SeriesBrandItem,
    primaryColor: Color,
    isTv: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isFocused -> if (isTv) 1.06f else 1.02f
            else -> 1.0f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "brandSeriesPosterScale"
    )

    val shape = RoundedCornerShape(14.dp)
    val borderWidth = if (isFocused) 2.4.dp else 1.dp
    val borderColor = when {
        isFocused -> primaryColor
        isPressed -> primaryColor.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.10f)
    }

    val context = LocalContext.current
    val posterUrl = item.posterUrl
    val imageRequest = remember(posterUrl) {
        posterUrl?.let {
            ImageRequest.Builder(context)
                .data(it)
                .size(Size(360, 540))
                .precision(Precision.INEXACT)
                .build()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isFocused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .shadow(
                    elevation = if (isFocused) 18.dp else 4.dp,
                    shape = shape,
                    ambientColor = if (isFocused) primaryColor else Color.Black,
                    spotColor = if (isFocused) primaryColor else Color.Black
                )
                .clip(shape)
                .background(Color(0xFF141822))
                .border(borderWidth, borderColor, shape)
        ) {
            if (imageRequest != null) {
                var imageLoaded by remember(item.series.cover) { mutableStateOf(false) }
                if (!imageLoaded) {
                    MeemAppLogoPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        logoScale = 0.42f
                    )
                }
                AsyncImage(
                    model = imageRequest,
                    contentDescription = item.cleanTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { imageLoaded = true },
                    onError = { imageLoaded = false }
                )
            } else {
                MeemAppLogoPlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    logoScale = 0.42f
                )
            }

            // Bottom subtle vignette for year badge readability
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.76f))
                        )
                    )
            )

            if (item.is4k) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(0.8.dp, primaryColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "4K",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }

            if (item.rating > 0.0) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = Color(0xFFF5C518),
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = String.format(Locale.US, "%.1f", item.rating),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            item.year?.let { year ->
                Text(
                    text = year.toString(),
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
        }

        Text(
            text = item.cleanTitle,
            color = if (isFocused) Color.White else Color.White.copy(alpha = 0.90f),
            fontSize = if (isTv) 13.sp else 11.5.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = if (isTv) 16.sp else 14.5.sp
        )
    }
}

@Composable
private fun SeriesBrandEmptyState(
    hasActiveFilters: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    onClearFilters: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp),
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.05f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.series_brand_empty_title),
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.vod_brand_empty_subtitle),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            if (hasActiveFilters) {
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(primaryColor)
                        .clickable(onClick = onClearFilters)
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = stringResource(R.string.vod_brand_clear_filters),
                        color = onPrimaryColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
