package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import com.eliteprime.app.util.SearchTextNormalizer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.screens.series.SeriesViewModel
import com.eliteprime.app.ui.tv.core.TvSurfaceCard

private object SeriesCategoryDetailTheme {
    val Background: Color get() = com.eliteprime.app.ui.theme.AppColors.Canvas
    val PrimaryTeal: Color get() = com.eliteprime.app.ui.theme.AppColors.Brand
    val TextWhite: Color get() = com.eliteprime.app.ui.theme.AppColors.TextPrimary
    val TextMuted: Color get() = com.eliteprime.app.ui.theme.AppColors.TextSecondary
}

@Composable
fun SeriesCategoryDetailScreen(
    categoryId: String,
    categoryName: String,
    onBack: () -> Unit,
    onSeriesClick: (Series) -> Unit,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    BackHandler { onBack() }

    val seriesList by produceState(initialValue = emptyList<Series>(), categoryId) {
        value = viewModel.loadSeriesForCategory(categoryId)
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchFocused by remember { mutableStateOf(false) }
    var isSearchEditing by remember { mutableStateOf(false) }
    val searchBarFocusRequester = remember { FocusRequester() }
    val searchInputFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(isSearchEditing) {
        if (isSearchEditing) {
            delay(60)
            runCatching { searchInputFocusRequester.requestFocus() }
            delay(60)
            keyboardController?.show()
        } else {
            keyboardController?.hide()
        }
    }

    val filteredSeries = remember(seriesList, searchQuery) {
        if (searchQuery.isBlank()) seriesList
        else {
            val prepared = SearchTextNormalizer.prepareQuery(searchQuery)
            if (prepared.isEmpty) seriesList
            else seriesList.filter { SearchTextNormalizer.matchesQuery(it.name, prepared) }
        }
    }

    val firstItemFocusRequester = remember { FocusRequester() }
    var hasFocusedFirst by remember { mutableStateOf(false) }

    LaunchedEffect(filteredSeries.isNotEmpty()) {
        if (filteredSeries.isNotEmpty() && !hasFocusedFirst) {
            hasFocusedFirst = true
            delay(50)
            runCatching { firstItemFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SeriesCategoryDetailTheme.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 54.dp, vertical = 24.dp)
        ) {
            // --- TOP HEADER WITH BACK BUTTON, CATEGORY METADATA & TV SEARCH ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // TV D-Pad Focusable Back Button
                    var isBackFocused by remember { mutableStateOf(false) }
                    TvSurfaceCard(
                        onClick = onBack,
                        modifier = Modifier
                            .onFocusChanged { isBackFocused = it.isFocused }
                            .size(42.dp),
                        shape = ClickableSurfaceDefaults.shape(CircleShape),
                        colors = ClickableSurfaceDefaults.colors(
                            containerColor = if (isBackFocused) SeriesCategoryDetailTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
                            focusedContainerColor = SeriesCategoryDetailTheme.PrimaryTeal
                        ),
                        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = if (isBackFocused) Color.Black else SeriesCategoryDetailTheme.TextWhite,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = categoryName.uppercase(),
                            color = SeriesCategoryDetailTheme.TextWhite,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                        Text(
                            text = "${filteredSeries.size} / ${seriesList.size} ${stringResource(R.string.generic_series)}",
                            color = SeriesCategoryDetailTheme.TextMuted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                // TV D-Pad Focusable Category Search Bar
                Box(
                    modifier = Modifier
                        .width(300.dp)
                        .height(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSearchFocused) Color(0xFF1C2536) else Color(0xFF161D2B))
                        .focusRequester(searchBarFocusRequester)
                        .onFocusChanged {
                            isSearchFocused = it.isFocused || it.hasFocus
                            if (!it.hasFocus) isSearchEditing = false
                        }
                        .onPreviewKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            if (isSearchEditing) {
                                when (event.key) {
                                    Key.Back, Key.Escape, Key.DirectionDown -> {
                                        isSearchEditing = false
                                        runCatching { firstItemFocusRequester.requestFocus() }
                                        true
                                    }
                                    else -> false
                                }
                            } else {
                                when (event.key) {
                                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                                        isSearchEditing = true
                                        true
                                    }
                                    Key.DirectionDown -> {
                                        runCatching { firstItemFocusRequester.requestFocus() }
                                        true
                                    }
                                    else -> false
                                }
                            }
                        }
                        .focusable()
                        .border(
                            if (isSearchFocused) 1.5.dp else 1.dp,
                            if (isSearchFocused) SeriesCategoryDetailTheme.PrimaryTeal else Color.White.copy(alpha = 0.12f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        textStyle = TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchInputFocusRequester)
                            .focusProperties { canFocus = isSearchEditing },
                        decorationBox = { innerTextField ->
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    null,
                                    tint = if (isSearchFocused) SeriesCategoryDetailTheme.PrimaryTeal else Color(0xFF8A94A6),
                                    modifier = Modifier.size(18.dp)
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.cat_detail_search_hint),
                                            color = Color(0xFF8A94A6),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    innerTextField()
                                }
                                if (searchQuery.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.12f))
                                            .clickable { searchQuery = "" },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = stringResource(R.string.action_clear),
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        },
                        readOnly = !isSearchEditing,
                        singleLine = true
                    )
                }
            }

            // --- RESPONSIVE 5-COLUMN TV VERTICAL GRID ---
            if (filteredSeries.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(filteredSeries, key = { _, s -> s.id }) { index, series ->
                        SeriesCategoryDetailPosterCard(
                            series = series,
                            modifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                            onClick = { onSeriesClick(series) }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tv,
                            contentDescription = null,
                            tint = SeriesCategoryDetailTheme.TextMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = if (searchQuery.isNotEmpty()) stringResource(R.string.cat_detail_no_results_query, searchQuery) else stringResource(R.string.cat_detail_empty),
                            color = SeriesCategoryDetailTheme.TextMuted,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeriesCategoryDetailPosterCard(
    series: Series,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val posterUrl = series.cover ?: series.backdropUrl
    val cleanTitle = remember(series.name) { cleanStreamName(series.name) }
    val qualityTag = remember(series.name) { extractQualityTag(series.name) }
    val languageTag = remember(series.name) { extractLanguageTag(series.name) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1.0f,
        animationSpec = tween(220),
        label = "gridSeriesPosterScale"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 18.dp,
                            shape = RoundedCornerShape(14.dp),
                            ambientColor = SeriesCategoryDetailTheme.PrimaryTeal,
                            spotColor = SeriesCategoryDetailTheme.PrimaryTeal
                        )
                        .border(
                            width = 2.5.dp,
                            color = SeriesCategoryDetailTheme.PrimaryTeal,
                            shape = RoundedCornerShape(14.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF131822))
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            SubcomposeAsyncImage(
                model = posterUrl,
                contentDescription = cleanTitle,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                loading = { ShimmerBox(Modifier.fillMaxSize()) },
                error = { ShimmerBox(Modifier.fillMaxSize()) }
            )

            // 4K Ultra HD Badge / Quality Tag on top-start
            QualityBadge(
                qualityTag = qualityTag,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 6.dp, top = 6.dp)
            )

            if (series.rating > 0) {
                Surface(
                    color = Color(0xD90B0E14),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "★ %.1f", series.rating),
                        color = SeriesCategoryDetailTheme.PrimaryTeal,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Always-visible high-contrast title bar below poster with static language tag
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(
                    if (isFocused) SeriesCategoryDetailTheme.PrimaryTeal else Color(0xFF151B26)
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = if (languageTag != null) 36.dp else 8.dp,
                        end = 8.dp,
                        top = 4.dp,
                        bottom = 4.dp
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = cleanTitle,
                    color = if (isFocused) Color(0xFF080B10) else Color.White,
                    fontSize = 12.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
            }

            // Static Language Tag anchored to bottom-start corner with inverted curvature
            if (languageTag != null) {
                Surface(
                    color = SeriesCategoryDetailTheme.PrimaryTeal,
                    shape = RoundedCornerShape(bottomStart = 14.dp, topEnd = 10.dp),
                    modifier = Modifier.align(Alignment.BottomStart)
                ) {
                    Text(
                        text = languageTag,
                        color = Color.Black,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.5.dp)
                    )
                }
            }
        }
    }
}
