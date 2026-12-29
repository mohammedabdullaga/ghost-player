package com.eliteprime.app.ui.screens.brands

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.eliteprime.app.R
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.LiveStream_
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Movie_
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.local.entity.Series_
import com.eliteprime.app.domain.model.BrandCardConfig
import com.eliteprime.app.ui.components.AppBackground
import com.eliteprime.app.ui.theme.LocalBrandPalette
import com.eliteprime.app.ui.theme.LocalBrandShapes
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DynamicCatalogItem(
    val id: Long,
    val title: String,
    val imageUrl: String?,
    val contentType: String, // "live", "vod", "series"
    val ratingBadge: String? = null,
    val showTypeBadge: Boolean = false
)

data class DynamicBrandCardUiState(
    val title: String = "",
    val hubKey: String? = null,
    val isInactive: Boolean = false,
    val contentType: String = BrandCardConfig.CONTENT_TYPE_VOD,
    val items: List<DynamicCatalogItem> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
class DynamicBrandCardViewModel @Inject constructor(
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val boxStore: BoxStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(DynamicBrandCardUiState())
    val uiState: StateFlow<DynamicBrandCardUiState> = _uiState.asStateFlow()

    fun loadBrandCard(cardId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = DynamicBrandCardUiState(isLoading = true)
            try {
                val initialCard = cloudflareConfigRepository.currentConfig().brandCards
                    .firstOrNull { it.id == cardId }
                if (initialCard != null) {
                    val initialItems = queryCatalogItemsForCard(initialCard)
                    _uiState.value = DynamicBrandCardUiState(
                        title = initialCard.title,
                        contentType = initialCard.contentType.lowercase(),
                        items = initialItems,
                        isLoading = false
                    )
                }

                // Immediately fetch fresh config (bypassing CDN/local TTL) so admin channel/item
                // reordering in the Cloudflare Control Panel takes effect instantly on open.
                val freshConfig = cloudflareConfigRepository.refresh(forceRefresh = true)
                val freshCard = freshConfig.brandCards.firstOrNull { it.id == cardId }
                if (freshCard == null) {
                    if (initialCard == null) {
                        _uiState.value = DynamicBrandCardUiState(
                            isInactive = true,
                            isLoading = false
                        )
                    }
                    return@launch
                }

                val changed = initialCard == null ||
                    freshCard.itemOrder != initialCard.itemOrder ||
                    freshCard.categoryIds != initialCard.categoryIds ||
                    freshCard.title != initialCard.title ||
                    !freshCard.contentType.equals(initialCard.contentType, ignoreCase = true)

                if (changed) {
                    val freshItems = queryCatalogItemsForCard(freshCard)
                    _uiState.value = DynamicBrandCardUiState(
                        title = freshCard.title,
                        contentType = freshCard.contentType.lowercase(),
                        items = freshItems,
                        isLoading = false
                    )
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private fun queryCatalogItemsForCard(card: BrandCardConfig): List<DynamicCatalogItem> {
        val categoryIds = card.categoryIds.map { it.trim() }.filter { it.isNotBlank() }.toTypedArray()
        val pinnedLongIds = card.normalizedItemOrder().mapNotNull { it.toLongOrNull() }
        val maxItems = 2000L

        val rawItems = when (card.contentType.lowercase()) {
            BrandCardConfig.CONTENT_TYPE_LIVE -> {
                val box = boxStore.boxFor(LiveStream::class.java)
                val byId = LinkedHashMap<Long, LiveStream>()
                if (pinnedLongIds.isNotEmpty()) {
                    box.get(pinnedLongIds).forEach { stream ->
                        if (stream != null && !stream.isHidden) byId[stream.id] = stream
                    }
                }
                if (categoryIds.isNotEmpty()) {
                    box.query(LiveStream_.remoteCategoryId.oneOf(categoryIds, StringOrder.CASE_INSENSITIVE))
                        .build().use { it.find(0, maxItems) }
                        .forEach { stream ->
                            if (!stream.isHidden) byId.putIfAbsent(stream.id, stream)
                        }
                }
                byId.values.map {
                    DynamicCatalogItem(
                        id = it.id,
                        title = it.name,
                        imageUrl = it.streamIcon,
                        contentType = BrandCardConfig.CONTENT_TYPE_LIVE,
                        showTypeBadge = true
                    )
                }
            }

            BrandCardConfig.CONTENT_TYPE_SERIES -> {
                val box = boxStore.boxFor(Series::class.java)
                val byId = LinkedHashMap<Long, Series>()
                if (pinnedLongIds.isNotEmpty()) {
                    box.get(pinnedLongIds).forEach { series ->
                        if (series != null) byId[series.id] = series
                    }
                }
                if (categoryIds.isNotEmpty()) {
                    box.query(Series_.remoteCategoryId.oneOf(categoryIds, StringOrder.CASE_INSENSITIVE))
                        .build().use { it.find(0, maxItems) }
                        .forEach { series -> byId.putIfAbsent(series.id, series) }
                }
                byId.values.map {
                    DynamicCatalogItem(
                        id = it.id,
                        title = it.name,
                        imageUrl = it.cover ?: it.backdropUrl,
                        contentType = BrandCardConfig.CONTENT_TYPE_SERIES,
                        ratingBadge = it.rating.takeIf { r -> r > 0.0 }?.let { r -> "★ %.1f".format(r) }
                    )
                }
            }

            else -> {
                val box = boxStore.boxFor(Movie::class.java)
                val byId = LinkedHashMap<Long, Movie>()
                if (pinnedLongIds.isNotEmpty()) {
                    box.get(pinnedLongIds).forEach { movie ->
                        if (movie != null) byId[movie.id] = movie
                    }
                }
                if (categoryIds.isNotEmpty()) {
                    box.query(Movie_.remoteCategoryId.oneOf(categoryIds, StringOrder.CASE_INSENSITIVE))
                        .build().use { it.find(0, maxItems) }
                        .forEach { movie -> byId.putIfAbsent(movie.id, movie) }
                }
                byId.values.map {
                    DynamicCatalogItem(
                        id = it.id,
                        title = it.name,
                        imageUrl = it.streamIcon ?: it.backdropUrl,
                        contentType = BrandCardConfig.CONTENT_TYPE_VOD,
                        ratingBadge = it.rating.takeIf { r -> r > 0.0 }?.let { r -> "★ %.1f".format(r) }
                    )
                }
            }
        }

        return card.sortItemsByAdminOrder(rawItems) { it.id.toString() }
    }

    fun loadRegionalHub(hubKey: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.value = DynamicBrandCardUiState(isLoading = true)
            try {
                val normalized = hubKey.trim().lowercase()
                val keywords = when (normalized) {
                    "turkish" -> listOf("turk", "turkish", "ترك", "تركي", "تركية", "تركيا")
                    else -> listOf("shahid", "khalij", "khaleej", "gulf", "arabic", "ramadan", "شاهد", "خليج", "خليجي", "رمضان", "عربي", "عربية", "مصري", "سوري")
                }

                val allCategories = boxStore.boxFor(Category::class.java).all
                val matchingSeriesCatIds = allCategories
                    .filter { cat ->
                        cat.type.equals("series", ignoreCase = true) &&
                            keywords.any { kw -> cat.categoryName.contains(kw, ignoreCase = true) }
                    }
                    .map { it.categoryId }
                    .distinct()
                    .toTypedArray()

                val matchingMovieCatIds = allCategories
                    .filter { cat ->
                        cat.type.equals("movie", ignoreCase = true) &&
                            keywords.any { kw -> cat.categoryName.contains(kw, ignoreCase = true) }
                    }
                    .map { it.categoryId }
                    .distinct()
                    .toTypedArray()

                val seriesItems = if (matchingSeriesCatIds.isNotEmpty()) {
                    boxStore.boxFor(Series::class.java)
                        .query(Series_.remoteCategoryId.oneOf(matchingSeriesCatIds, StringOrder.CASE_INSENSITIVE))
                        .build().use { it.find(0, 200) }
                        .map {
                            DynamicCatalogItem(
                                id = it.id,
                                title = it.name,
                                imageUrl = it.cover ?: it.backdropUrl,
                                contentType = BrandCardConfig.CONTENT_TYPE_SERIES,
                                showTypeBadge = true
                            )
                        }
                } else emptyList()

                val movieItems = if (matchingMovieCatIds.isNotEmpty()) {
                    boxStore.boxFor(Movie::class.java)
                        .query(Movie_.remoteCategoryId.oneOf(matchingMovieCatIds, StringOrder.CASE_INSENSITIVE))
                        .build().use { it.find(0, 120) }
                        .map {
                            DynamicCatalogItem(
                                id = it.id,
                                title = it.name,
                                imageUrl = it.streamIcon ?: it.backdropUrl,
                                contentType = BrandCardConfig.CONTENT_TYPE_VOD,
                                showTypeBadge = true
                            )
                        }
                } else emptyList()

                val combined = (seriesItems + movieItems)
                _uiState.value = DynamicBrandCardUiState(
                    hubKey = normalized,
                    contentType = BrandCardConfig.CONTENT_TYPE_SERIES,
                    items = combined,
                    isLoading = false
                )
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }
}

@Composable
fun DynamicBrandCardScreen(
    cardId: Long? = null,
    hubKey: String? = null,
    isTv: Boolean = false,
    onBack: () -> Unit,
    onLiveClick: (Long, String) -> Unit,
    onMovieClick: (Long) -> Unit,
    onSeriesClick: (Long) -> Unit,
    viewModel: DynamicBrandCardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val backFocusRequester = remember { FocusRequester() }
    val firstTileFocusRequester = remember { FocusRequester() }
    val backInteractionSource = remember { MutableInteractionSource() }
    val isBackFocused by backInteractionSource.collectIsFocusedAsState()

    LaunchedEffect(cardId, hubKey) {
        when {
            cardId != null && cardId > 0L -> viewModel.loadBrandCard(cardId)
            !hubKey.isNullOrBlank() -> viewModel.loadRegionalHub(hubKey)
        }
    }

    LaunchedEffect(isTv, uiState.isLoading, uiState.items.isEmpty()) {
        if (isTv && !uiState.isLoading) {
            delay(80)
            runCatching {
                if (uiState.items.isNotEmpty()) {
                    firstTileFocusRequester.requestFocus()
                } else {
                    backFocusRequester.requestFocus()
                }
            }
        }
    }

    val resolvedTitle = when {
        uiState.title.isNotBlank() -> uiState.title
        uiState.hubKey == "turkish" -> stringResource(R.string.nav_turkish)
        uiState.hubKey != null -> stringResource(R.string.nav_khaliji_shahid)
        else -> stringResource(R.string.brand_card_featured)
    }

    val resolvedSubtitle = when {
        uiState.isLoading -> ""
        uiState.isInactive -> stringResource(R.string.brand_card_inactive)
        uiState.hubKey != null -> stringResource(R.string.brand_card_curated_count, uiState.items.size)
        uiState.contentType == BrandCardConfig.CONTENT_TYPE_LIVE ->
            stringResource(R.string.brand_card_channels_count, uiState.items.size)
        else -> stringResource(R.string.brand_card_titles_count, uiState.items.size)
    }

    AppBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isTv) Modifier.statusBarsPadding() else Modifier)
                .padding(horizontal = if (isTv) 28.dp else 16.dp, vertical = 14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isTv) 42.dp else 38.dp)
                        .focusRequester(backFocusRequester)
                        .clip(shapes.buttonShape)
                        .background(if (isBackFocused) palette.primary else palette.surface)
                        .border(
                            width = if (isBackFocused) 2.dp else 1.dp,
                            color = if (isBackFocused) palette.textPrimary else palette.divider,
                            shape = shapes.buttonShape
                        )
                        .clickable(
                            interactionSource = backInteractionSource,
                            indication = null,
                            onClick = onBack
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.generic_back),
                        tint = if (isBackFocused) palette.onPrimary else palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = resolvedTitle,
                        color = palette.textPrimary,
                        fontSize = if (isTv) 24.sp else 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (resolvedSubtitle.isNotBlank()) {
                        Text(
                            text = resolvedSubtitle,
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.primary)
                }
            } else if (uiState.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.brand_card_empty),
                        color = palette.textSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                val isLiveGrid = uiState.contentType == BrandCardConfig.CONTENT_TYPE_LIVE
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(
                        minSize = if (isLiveGrid) (if (isTv) 180.dp else 148.dp) else (if (isTv) 142.dp else 112.dp)
                    ),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 14.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isTv) 16.dp else 12.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    itemsIndexed(
                        items = uiState.items,
                        key = { _, item -> "${item.contentType}_${item.id}" }
                    ) { index, item ->
                        DynamicCatalogGridTile(
                            item = item,
                            isLive = item.contentType == BrandCardConfig.CONTENT_TYPE_LIVE,
                            isTv = isTv,
                            modifier = if (index == 0) Modifier.focusRequester(firstTileFocusRequester) else Modifier,
                            onClick = {
                                when (item.contentType) {
                                    BrandCardConfig.CONTENT_TYPE_LIVE -> onLiveClick(item.id, item.title)
                                    BrandCardConfig.CONTENT_TYPE_SERIES -> onSeriesClick(item.id)
                                    else -> onMovieClick(item.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicCatalogGridTile(
    item: DynamicCatalogItem,
    isLive: Boolean,
    isTv: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "catalogTileScale"
    )

    val badgeLabel = item.ratingBadge ?: if (item.showTypeBadge) {
        when (item.contentType) {
            BrandCardConfig.CONTENT_TYPE_LIVE -> stringResource(R.string.badge_live)
            BrandCardConfig.CONTENT_TYPE_SERIES -> stringResource(R.string.badge_series)
            else -> stringResource(R.string.badge_movie)
        }
    } else {
        null
    }

    Column(
        modifier = modifier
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
                .aspectRatio(if (isLive) 16f / 9f else 2f / 3f)
                .clip(shapes.cardShape)
                .background(palette.surface)
                .border(
                    width = if (isFocused) 2.2.dp else 1.dp,
                    color = if (isFocused) palette.primary else palette.divider,
                    shape = shapes.cardShape
                )
        ) {
            if (!item.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.imageUrl,
                    contentDescription = item.title,
                    contentScale = if (isLive) ContentScale.Fit else ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isLive) 10.dp else 0.dp)
                )
            } else {
                Icon(
                    imageVector = when (item.contentType) {
                        BrandCardConfig.CONTENT_TYPE_LIVE -> Icons.Rounded.LiveTv
                        BrandCardConfig.CONTENT_TYPE_SERIES -> Icons.Rounded.Tv
                        else -> Icons.Rounded.Movie
                    },
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.Center)
                )
            }

            if (!badgeLabel.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(shapes.chipShape)
                        .background(palette.background.copy(alpha = 0.82f))
                        .border(0.8.dp, palette.secondary.copy(alpha = 0.7f), shapes.chipShape)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        color = palette.secondary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (isLive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, palette.background.copy(alpha = 0.8f))
                            )
                        )
                )
            }
        }

        Text(
            text = item.title,
            color = if (isFocused) palette.primary else palette.textPrimary,
            fontSize = if (isTv) 12.5.sp else 11.5.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
