package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import coil3.compose.SubcomposeAsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.ui.screens.series.SeriesViewModel
import com.eliteprime.app.ui.tv.core.TvSurfaceCard

private object SeriesCategoryDetailTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Teal Focus
    val TextWhite = Color(0xFFFFFFFF)           // High Contrast White
    val TextMuted = Color(0xFFA0A5B5)           // Muted Gray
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
    val firstItemFocusRequester = remember { FocusRequester() }
    var hasFocusedFirst by remember { mutableStateOf(false) }

    LaunchedEffect(seriesList.isNotEmpty()) {
        if (seriesList.isNotEmpty() && !hasFocusedFirst) {
            hasFocusedFirst = true
            kotlinx.coroutines.delay(50)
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
            // --- TOP HEADER WITH BACK BUTTON & CATEGORY METADATA ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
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
                        text = "${seriesList.size} ${stringResource(R.string.generic_series)}",
                        color = SeriesCategoryDetailTheme.TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // --- RESPONSIVE 5-COLUMN TV VERTICAL GRID ---
            if (seriesList.isNotEmpty()) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    contentPadding = PaddingValues(bottom = 36.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(seriesList, key = { _, s -> s.id }) { index, series ->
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
                            text = "No TV shows in this category",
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
        targetValue = if (isFocused) 1.06f else 1.0f,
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

            if (qualityTag != null) {
                Surface(
                    color = Color(0xFFFF6D00),
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                ) {
                    Text(
                        text = qualityTag,
                        color = Color.Black,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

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

        // Always-visible high-contrast title bar below poster with language tag
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(
                    if (isFocused) SeriesCategoryDetailTheme.PrimaryTeal else Color(0xFF151B26)
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isFocused) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (languageTag != null) {
                    Surface(
                        color = if (isFocused) Color(0xFF080B10).copy(alpha = 0.20f) else Color(0x3300E5FF),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, if (isFocused) Color(0xFF080B10) else Color(0xFF00E5FF)),
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Text(
                            text = languageTag,
                            color = if (isFocused) Color(0xFF080B10) else Color(0xFF00E5FF),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                Text(
                    text = cleanTitle,
                    color = if (isFocused) Color(0xFF080B10) else Color.White,
                    fontSize = 13.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.Bold,
                    lineHeight = 16.sp,
                    maxLines = if (isFocused) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}
