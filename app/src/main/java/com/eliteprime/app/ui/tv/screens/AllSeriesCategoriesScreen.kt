package com.eliteprime.app.ui.tv.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Folder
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import com.eliteprime.app.R
import com.eliteprime.app.ui.screens.series.SeriesViewModel
import com.eliteprime.app.ui.tv.core.TvSurfaceCard

private object AllSeriesCategoriesTheme {
    val Background = Color(0xFF0B0E14)          // Deep Cinematic Dark
    val PrimaryTeal = Color(0xFF00D2C4)         // Primary Teal Focus
    val AccentCyan = Color(0xFF00E5FF)          // Neon Cyan Glow
    val TextWhite = Color(0xFFFFFFFF)           // High Contrast White
    val TextMuted = Color(0xFFA0A5B5)           // Muted Gray
    val CardBg = Color(0xFF1E2430)              // Category Card Background
}

@Composable
fun AllSeriesCategoriesScreen(
    onBack: () -> Unit,
    onCategoryClick: (categoryId: String, categoryName: String) -> Unit,
    viewModel: SeriesViewModel = hiltViewModel()
) {
    BackHandler { onBack() }

    val categories by viewModel.seriesCategories.collectAsState()
    val categoryCounts by viewModel.categoryCountsByRemoteId.collectAsState()
    val firstItemFocusRequester = remember { FocusRequester() }
    var hasFocusedFirst by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.loadSeriesShelves()
    }

    LaunchedEffect(categories.isNotEmpty()) {
        if (categories.isNotEmpty() && !hasFocusedFirst) {
            hasFocusedFirst = true
            kotlinx.coroutines.delay(50)
            runCatching { firstItemFocusRequester.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AllSeriesCategoriesTheme.Background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 54.dp, vertical = 24.dp)
        ) {
            // --- TOP HEADER WITH BACK BUTTON & TOTAL CATEGORIES COUNT ---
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
                        containerColor = if (isBackFocused) AllSeriesCategoriesTheme.PrimaryTeal else Color.White.copy(alpha = 0.08f),
                        focusedContainerColor = AllSeriesCategoriesTheme.PrimaryTeal
                    ),
                    scale = ClickableSurfaceDefaults.scale(focusedScale = 1.1f)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (isBackFocused) Color.Black else AllSeriesCategoriesTheme.TextWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column {
                    Text(
                        text = stringResource(R.string.home_all_series_categories),
                        color = AllSeriesCategoriesTheme.TextWhite,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                    Text(
                        text = stringResource(R.string.home_categories_available, categories.size),
                        color = AllSeriesCategoriesTheme.TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // --- RESPONSIVE 5-COLUMN TV VERTICAL GRID OF CATEGORY CARDS ---
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 120.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(categories, key = { _, cat -> cat.id }) { index, category ->
                    val count = categoryCounts[category.categoryId]
                        ?: categoryCounts[category.categoryId.trim()]
                        ?: viewModel.getCategoryCount(category.categoryId)

                    AllSeriesCategoryGridCard(
                        categoryName = category.categoryName,
                        seriesCount = count,
                        modifier = if (index == 0) Modifier.focusRequester(firstItemFocusRequester) else Modifier,
                        onClick = {
                            onCategoryClick(category.categoryId, category.categoryName)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AllSeriesCategoryGridCard(
    categoryName: String,
    seriesCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.03f else 1.0f,
        animationSpec = tween(250),
        label = "gridSeriesCategoryScale"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(88.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isFocused) {
                    Modifier
                        .shadow(
                            elevation = 16.dp,
                            shape = RoundedCornerShape(14.dp),
                            ambientColor = AllSeriesCategoriesTheme.AccentCyan,
                            spotColor = AllSeriesCategoriesTheme.AccentCyan
                        )
                        .border(
                            width = 2.5.dp,
                            color = AllSeriesCategoriesTheme.AccentCyan,
                            shape = RoundedCornerShape(14.dp)
                        )
                } else {
                    Modifier.border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            )
            .clip(RoundedCornerShape(14.dp))
            .background(if (isFocused) AllSeriesCategoriesTheme.PrimaryTeal else AllSeriesCategoriesTheme.CardBg)
            .onFocusChanged { isFocused = it.isFocused }
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (isFocused) Color.Black.copy(alpha = 0.2f) else AllSeriesCategoriesTheme.PrimaryTeal.copy(alpha = 0.18f),
                shape = CircleShape,
                modifier = Modifier.size(38.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = if (isFocused) Color.Black else AllSeriesCategoriesTheme.PrimaryTeal,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = categoryName,
                    color = if (isFocused) Color.Black else AllSeriesCategoriesTheme.TextWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (seriesCount > 0) {
                    Text(
                        text = stringResource(R.string.home_series_count, seriesCount),
                        color = if (isFocused) Color.Black.copy(alpha = 0.75f) else AllSeriesCategoriesTheme.TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
