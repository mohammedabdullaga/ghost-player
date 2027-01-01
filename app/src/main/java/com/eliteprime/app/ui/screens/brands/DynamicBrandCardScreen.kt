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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed as lazyRowItemsIndexed
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.eliteprime.app.util.SearchTextNormalizer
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

internal const val SUB_CARD_ALL_ID: Long = -1L

data class DynamicCatalogItem(
    val id: Long,
    val title: String,
    val imageUrl: String?,
    val contentType: String, // "live", "vod", "series"
    val ratingBadge: String? = null,
    val showTypeBadge: Boolean = false
)

data class DynamicSubCardTab(
    val cardId: Long,
    val title: String,
    val imageUrl: String?,
    val contentType: String,
    val itemCount: Int,
    val isAllTab: Boolean = false
)

data class DynamicBrandCardUiState(
    val title: String = "",
    val mainImageUrl: String? = null,
    val hubKey: String? = null,
    val isInactive: Boolean = false,
    val contentType: String = BrandCardConfig.CONTENT_TYPE_VOD,
    val subCards: List<DynamicSubCardTab> = emptyList(),
    val selectedSubCardId: Long = SUB_CARD_ALL_ID,
    val searchQuery: String = "",
    val totalUnfilteredCount: Int = 0,
    val allBrandMatchCount: Int = 0,
    val items: List<DynamicCatalogItem> = emptyList(),
    val isLoading: Boolean = true
)

/**
 * Combines direct Main Card items and all ordered Sub-Card item lists into a deduplicated "All" list.
 * Enables content-type badges automatically when the combined list spans multiple content types.
 */
internal fun combineBrandCardItems(
    mainItems: List<DynamicCatalogItem>,
    subCardItemsInOrder: List<List<DynamicCatalogItem>>
): List<DynamicCatalogItem> {
    val dedup = LinkedHashMap<String, DynamicCatalogItem>()
    fun addAll(items: List<DynamicCatalogItem>) {
        for (item in items) {
            dedup.putIfAbsent("${item.contentType}_${item.id}", item)
        }
    }
    addAll(mainItems)
    subCardItemsInOrder.forEach(::addAll)

    val combined = dedup.values.toList()
    val distinctTypes = combined.asSequence().map { it.contentType }.distinct().take(2).count()
    return if (distinctTypes > 1) {
        combined.map { it.copy(showTypeBadge = true) }
    } else {
        combined
    }
}

/**
 * Scoped Arabic/English-normalized search filter for a Brand Card's local catalog items.
 * Preserves exact admin order when [rawQuery] is blank and sorts by match relevance when active.
 */
internal fun filterDynamicCatalogItems(
    items: List<DynamicCatalogItem>,
    rawQuery: String
): List<DynamicCatalogItem> {
    val prepared = SearchTextNormalizer.prepareQuery(rawQuery)
    if (prepared.isEmpty) return items
    return items
        .asSequence()
        .mapIndexedNotNull { index, item ->
            if (!SearchTextNormalizer.matchesQuery(item.title, prepared)) return@mapIndexedNotNull null
            val score = SearchTextNormalizer.scoreSearchMatch(item.title, prepared)
            Triple(item, score, index)
        }
        .sortedWith(
            compareByDescending<Triple<DynamicCatalogItem, Int, Int>> { it.second }
                .thenBy { it.third }
        )
        .map { it.first }
        .toList()
}

@HiltViewModel
class DynamicBrandCardViewModel @Inject constructor(
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val profileRepository: com.eliteprime.app.data.repository.ProfileRepository,
    private val boxStore: BoxStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(DynamicBrandCardUiState())
    val uiState: StateFlow<DynamicBrandCardUiState> = _uiState.asStateFlow()

    private var loadedCardId: Long? = null
    private var loadedHubKey: String? = null
    private var lastAppliedCardSignature: String? = null
    private var mainContentType: String = BrandCardConfig.CONTENT_TYPE_VOD
    private var allItemsSnapshot: List<DynamicCatalogItem> = emptyList()
    private var itemsBySubCardId: Map<Long, List<DynamicCatalogItem>> = emptyMap()
    private var subCardTabsSnapshot: List<DynamicSubCardTab> = emptyList()
    private var subCardContentTypes: Map<Long, String> = emptyMap()

    // Focus & scroll restoration state preserved in ViewModel across details/player back-navigation
    var lastFocusedItemKey: String? = null
    var lastGridFirstVisibleIndex: Int = 0
    var lastGridFirstVisibleOffset: Int = 0
    private var lastFilterResetKey: Pair<Long, String>? = null

    fun recordFocusedItem(itemKey: String, firstVisibleIndex: Int, firstVisibleOffset: Int) {
        lastFocusedItemKey = itemKey
        lastGridFirstVisibleIndex = firstVisibleIndex.coerceAtLeast(0)
        lastGridFirstVisibleOffset = firstVisibleOffset.coerceAtLeast(0)
    }

    fun recordGridScroll(firstVisibleIndex: Int, firstVisibleOffset: Int) {
        lastGridFirstVisibleIndex = firstVisibleIndex.coerceAtLeast(0)
        lastGridFirstVisibleOffset = firstVisibleOffset.coerceAtLeast(0)
    }

    fun consumeFilterScrollReset(selectedSubCardId: Long, searchQuery: String): Boolean {
        val current = selectedSubCardId to searchQuery
        val previous = lastFilterResetKey
        lastFilterResetKey = current
        return previous != null && previous != current
    }

    fun clearSavedScrollAndFocus() {
        lastFocusedItemKey = null
        lastGridFirstVisibleIndex = 0
        lastGridFirstVisibleOffset = 0
    }

    fun loadBrandCard(cardId: Long) {
        val isSameCard = loadedCardId == cardId && loadedHubKey == null && !_uiState.value.isLoading
        loadedCardId = cardId
        loadedHubKey = null

        viewModelScope.launch(Dispatchers.IO) {
            if (!isSameCard) {
                lastAppliedCardSignature = null
                lastFilterResetKey = null
                clearSavedScrollAndFocus()
                allItemsSnapshot = emptyList()
                itemsBySubCardId = emptyMap()
                subCardTabsSnapshot = emptyList()
                subCardContentTypes = emptyMap()
                _uiState.value = DynamicBrandCardUiState(isLoading = true)
            }
            try {
                val isKids = profileRepository.activeProfile.value.isKids
                val initialConfig = cloudflareConfigRepository.currentConfig()
                val initialCard = initialConfig.brandCards.firstOrNull { it.id == cardId }
                val initialSubs = if (initialCard != null) {
                    val raw = initialConfig.subCardsFor(cardId)
                    if (isKids) filterSubCardsForKids(initialCard, raw, initialConfig.kidsProfile) else raw
                } else emptyList()
                if (initialCard != null && !isSameCard) {
                    lastAppliedCardSignature = cardSignature(initialCard, initialSubs)
                    applyCardHierarchy(initialCard, initialSubs)
                }

                // Immediately fetch fresh config (bypassing CDN/local TTL) so admin sub-cards and
                // channel/item reordering in the Cloudflare Control Panel take effect instantly.
                val freshConfig = cloudflareConfigRepository.refresh(forceRefresh = true)
                val freshCard = freshConfig.brandCards.firstOrNull { it.id == cardId }
                if (freshCard == null) {
                    if (initialCard == null && !isSameCard) {
                        _uiState.value = DynamicBrandCardUiState(
                            isInactive = true,
                            isLoading = false
                        )
                    }
                    return@launch
                }

                val freshSubs = freshConfig.subCardsFor(cardId).let { raw ->
                    if (isKids) filterSubCardsForKids(freshCard, raw, freshConfig.kidsProfile) else raw
                }
                val freshSig = cardSignature(freshCard, freshSubs)
                val changed = lastAppliedCardSignature == null || freshSig != lastAppliedCardSignature

                if (changed) {
                    lastAppliedCardSignature = freshSig
                    applyCardHierarchy(freshCard, freshSubs)
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private fun cardSignature(main: BrandCardConfig, subs: List<BrandCardConfig>): String {
        val mainSig = "${main.id}|${main.title}|${main.imageUrl}|${main.contentType}|${main.categoryIds}|${main.itemOrder}"
        val subsSig = subs.joinToString(";") {
            "${it.id}|${it.title}|${it.imageUrl}|${it.contentType}|${it.categoryIds}|${it.itemOrder}|${it.sortOrder}"
        }
        return "$mainSig#$subsSig"
    }

    private fun applyCardHierarchy(mainCard: BrandCardConfig, subCards: List<BrandCardConfig>) {
        mainContentType = mainCard.contentType.lowercase()
        val mainItems = queryCatalogItemsForCard(mainCard)

        if (subCards.isEmpty()) {
            allItemsSnapshot = mainItems
            itemsBySubCardId = emptyMap()
            subCardTabsSnapshot = emptyList()
            subCardContentTypes = emptyMap()
        } else {
            val perSubItems = LinkedHashMap<Long, List<DynamicCatalogItem>>()
            val perSubTypes = LinkedHashMap<Long, String>()
            val orderedSubLists = ArrayList<List<DynamicCatalogItem>>(subCards.size)
            for (sub in subCards) {
                val subItems = queryCatalogItemsForCard(sub)
                perSubItems[sub.id] = subItems
                perSubTypes[sub.id] = sub.contentType.lowercase()
                orderedSubLists.add(subItems)
            }

            val combinedAll = combineBrandCardItems(mainItems, orderedSubLists)
            val tabs = ArrayList<DynamicSubCardTab>(subCards.size + 1)
            tabs.add(
                DynamicSubCardTab(
                    cardId = SUB_CARD_ALL_ID,
                    title = "",
                    imageUrl = mainCard.resolvedImageUrl(),
                    contentType = mainContentType,
                    itemCount = combinedAll.size,
                    isAllTab = true
                )
            )
            for (sub in subCards) {
                val subItems = perSubItems[sub.id].orEmpty()
                tabs.add(
                    DynamicSubCardTab(
                        cardId = sub.id,
                        title = sub.title,
                        imageUrl = sub.resolvedImageUrl(),
                        contentType = sub.contentType.lowercase(),
                        itemCount = subItems.size,
                        isAllTab = false
                    )
                )
            }

            allItemsSnapshot = combinedAll
            itemsBySubCardId = perSubItems
            subCardTabsSnapshot = tabs
            subCardContentTypes = perSubTypes
        }

        val currentState = _uiState.value
        val validSelection = if (
            currentState.selectedSubCardId != SUB_CARD_ALL_ID &&
            itemsBySubCardId.containsKey(currentState.selectedSubCardId)
        ) {
            currentState.selectedSubCardId
        } else {
            SUB_CARD_ALL_ID
        }

        publishFilteredState(
            title = mainCard.title,
            mainImageUrl = mainCard.resolvedImageUrl(),
            hubKey = null,
            selectedSubCardId = validSelection,
            searchQuery = currentState.searchQuery
        )
    }

    fun selectSubCard(subCardId: Long) {
        val current = _uiState.value
        if (current.selectedSubCardId == subCardId) return
        clearSavedScrollAndFocus()
        val resolvedId = if (subCardId == SUB_CARD_ALL_ID || itemsBySubCardId.containsKey(subCardId)) {
            subCardId
        } else {
            SUB_CARD_ALL_ID
        }
        publishFilteredState(
            title = current.title,
            mainImageUrl = current.mainImageUrl,
            hubKey = current.hubKey,
            selectedSubCardId = resolvedId,
            searchQuery = current.searchQuery
        )
    }

    fun updateSearchQuery(query: String) {
        val current = _uiState.value
        if (current.searchQuery == query) return
        clearSavedScrollAndFocus()
        publishFilteredState(
            title = current.title,
            mainImageUrl = current.mainImageUrl,
            hubKey = current.hubKey,
            selectedSubCardId = current.selectedSubCardId,
            searchQuery = query
        )
    }

    private fun publishFilteredState(
        title: String,
        mainImageUrl: String?,
        hubKey: String?,
        selectedSubCardId: Long,
        searchQuery: String
    ) {
        val activePool = if (selectedSubCardId == SUB_CARD_ALL_ID) {
            allItemsSnapshot
        } else {
            itemsBySubCardId[selectedSubCardId].orEmpty()
        }
        val activeType = if (selectedSubCardId == SUB_CARD_ALL_ID) {
            mainContentType
        } else {
            subCardContentTypes[selectedSubCardId] ?: mainContentType
        }
        val filtered = filterDynamicCatalogItems(activePool, searchQuery)
        val allBrandMatches = if (selectedSubCardId != SUB_CARD_ALL_ID && searchQuery.isNotBlank()) {
            filterDynamicCatalogItems(allItemsSnapshot, searchQuery).size
        } else {
            filtered.size
        }

        _uiState.value = DynamicBrandCardUiState(
            title = title,
            mainImageUrl = mainImageUrl,
            hubKey = hubKey,
            isInactive = false,
            contentType = activeType,
            subCards = subCardTabsSnapshot,
            selectedSubCardId = selectedSubCardId,
            searchQuery = searchQuery,
            totalUnfilteredCount = activePool.size,
            allBrandMatchCount = allBrandMatches,
            items = filtered,
            isLoading = false
        )
    }

    private fun queryCatalogItemsForCard(card: BrandCardConfig): List<DynamicCatalogItem> {
        val categoryIds = card.categoryIds.map { it.trim() }.filter { it.isNotBlank() }.toTypedArray()
        val pinnedLongIds = card.normalizedItemOrder().mapNotNull { it.toLongOrNull() }
        if (categoryIds.isEmpty() && pinnedLongIds.isEmpty()) return emptyList()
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

        val isKids = profileRepository.activeProfile.value.isKids
        val safeItems = if (isKids) {
            rawItems.filterNot { com.eliteprime.app.domain.model.KidsCatalogFilter.isBlockedForKids(it.title) }
        } else {
            rawItems
        }
        return card.sortItemsByAdminOrder(safeItems) { it.id.toString() }
    }

    private fun filterSubCardsForKids(
        parentCard: BrandCardConfig,
        subCards: List<BrandCardConfig>,
        kidsConfig: com.eliteprime.app.domain.model.BrandKidsProfileConfig
    ): List<BrandCardConfig> {
        val explicitCardIds = kidsConfig.brandCardIds.toSet()
        // If the parent itself was explicitly approved for Kids, keep all non-blocked sub-cards unless
        // specific child sub-cards were explicitly selected instead.
        val hasExplicitChild = subCards.any { it.id in explicitCardIds }
        if (hasExplicitChild) {
            return subCards.filter {
                it.id in explicitCardIds && !com.eliteprime.app.domain.model.KidsCatalogFilter.isBlockedForKids(it.title)
            }
        }
        if (parentCard.id in explicitCardIds) {
            return subCards.filterNot { com.eliteprime.app.domain.model.KidsCatalogFilter.isBlockedForKids(it.title) }
        }
        return com.eliteprime.app.domain.model.KidsCatalogFilter.filterBrandCards(subCards, kidsConfig)
    }

    fun loadRegionalHub(hubKey: String) {
        val normalized = hubKey.trim().lowercase()
        if (loadedHubKey == normalized && loadedCardId == null && !_uiState.value.isLoading) {
            return
        }
        loadedCardId = null
        loadedHubKey = normalized
        lastAppliedCardSignature = null
        lastFilterResetKey = null
        clearSavedScrollAndFocus()

        viewModelScope.launch(Dispatchers.IO) {
            allItemsSnapshot = emptyList()
            itemsBySubCardId = emptyMap()
            subCardTabsSnapshot = emptyList()
            subCardContentTypes = emptyMap()
            _uiState.value = DynamicBrandCardUiState(isLoading = true)
            try {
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

                mainContentType = BrandCardConfig.CONTENT_TYPE_SERIES
                allItemsSnapshot = seriesItems + movieItems
                publishFilteredState(
                    title = "",
                    mainImageUrl = null,
                    hubKey = normalized,
                    selectedSubCardId = SUB_CARD_ALL_ID,
                    searchQuery = ""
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
    val firstSubCardFocusRequester = remember { FocusRequester() }
    val firstTileFocusRequester = remember { FocusRequester() }
    val restoreTileFocusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = viewModel.lastGridFirstVisibleIndex,
        initialFirstVisibleItemScrollOffset = viewModel.lastGridFirstVisibleOffset
    )
    val backInteractionSource = remember { MutableInteractionSource() }
    val isBackFocused by backInteractionSource.collectIsFocusedAsState()
    var initialTvFocusApplied by remember(cardId, hubKey) { mutableStateOf(false) }
    val restoreTargetKey = viewModel.lastFocusedItemKey

    LaunchedEffect(cardId, hubKey) {
        when {
            cardId != null && cardId > 0L -> viewModel.loadBrandCard(cardId)
            !hubKey.isNullOrBlank() -> viewModel.loadRegionalHub(hubKey)
        }
    }

    // Persist grid scroll position continuously so returning from Details/Player resumes exact row
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (idx, offset) ->
            viewModel.recordGridScroll(idx, offset)
        }
    }

    // Scroll grid back to top ONLY when user actively switches Sub-Cards or changes Search query
    LaunchedEffect(uiState.selectedSubCardId, uiState.searchQuery) {
        if (viewModel.consumeFilterScrollReset(uiState.selectedSubCardId, uiState.searchQuery)) {
            if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
                gridState.scrollToItem(0, 0)
            }
        }
    }

    LaunchedEffect(isTv, uiState.isLoading) {
        if (isTv && !uiState.isLoading && !initialTvFocusApplied) {
            initialTvFocusApplied = true
            val savedKey = viewModel.lastFocusedItemKey
            val savedIndex = if (savedKey != null) {
                uiState.items.indexOfFirst { "${it.contentType}_${it.id}" == savedKey }
            } else {
                -1
            }
            if (savedIndex >= 0) {
                // Allow initial layout at the restored scroll position to finish before checking visibility
                withFrameNanos { }
                val isCurrentlyVisible = gridState.layoutInfo.visibleItemsInfo.any { it.index == savedIndex }
                if (!isCurrentlyVisible) {
                    gridState.scrollToItem(savedIndex)
                    withFrameNanos { }
                }
                if (runCatching { restoreTileFocusRequester.requestFocus() }.isFailure) {
                    delay(60)
                    withFrameNanos { }
                    if (runCatching { restoreTileFocusRequester.requestFocus() }.isFailure) {
                        delay(120)
                        withFrameNanos { }
                        runCatching { restoreTileFocusRequester.requestFocus() }
                    }
                }
            } else {
                delay(80)
                runCatching {
                    when {
                        uiState.subCards.isNotEmpty() -> firstSubCardFocusRequester.requestFocus()
                        uiState.items.isNotEmpty() -> firstTileFocusRequester.requestFocus()
                        else -> backFocusRequester.requestFocus()
                    }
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

    val activeSubCardTitle = remember(uiState.subCards, uiState.selectedSubCardId) {
        uiState.subCards
            .firstOrNull { !it.isAllTab && it.cardId == uiState.selectedSubCardId }
            ?.title
    }

    val searchScopeLabel = activeSubCardTitle ?: resolvedTitle

    val resolvedSubtitle = when {
        uiState.isLoading -> ""
        uiState.isInactive -> stringResource(R.string.brand_card_inactive)
        uiState.searchQuery.isNotBlank() -> stringResource(
            R.string.brand_card_search_results_count,
            uiState.items.size,
            uiState.totalUnfilteredCount
        )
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
            // Component 1 Header: Back + Main Card Title + (on TV) inline Scoped Search Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isTv) 12.dp else 10.dp)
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
                            text = if (activeSubCardTitle != null) {
                                "$activeSubCardTitle · $resolvedSubtitle"
                            } else {
                                resolvedSubtitle
                            },
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isTv && !uiState.isInactive) {
                    BrandScopedSearchBar(
                        query = uiState.searchQuery,
                        placeholder = stringResource(R.string.brand_card_search_placeholder, searchScopeLabel),
                        isTv = true,
                        onQueryChange = viewModel::updateSearchQuery,
                        modifier = Modifier.width(320.dp)
                    )
                }
            }

            // Mobile Scoped Search Bar (full width below title row)
            if (!isTv && !uiState.isInactive) {
                BrandScopedSearchBar(
                    query = uiState.searchQuery,
                    placeholder = stringResource(R.string.brand_card_search_placeholder, searchScopeLabel),
                    isTv = false,
                    onQueryChange = viewModel::updateSearchQuery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )
            }

            // Component 2: Horizontal Sub-Cards Strip ("All" + Netflix Kids / Netflix Action / ...)
            if (!uiState.isLoading && uiState.subCards.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 12.dp else 10.dp),
                    contentPadding = PaddingValues(vertical = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (isTv) 14.dp else 12.dp)
                ) {
                    lazyRowItemsIndexed(
                        items = uiState.subCards,
                        key = { _, tab -> "sub_${tab.cardId}" }
                    ) { index, tab ->
                        val isSelected = uiState.selectedSubCardId == tab.cardId
                        DynamicSubCardChip(
                            tab = tab,
                            displayTitle = if (tab.isAllTab) {
                                stringResource(R.string.brand_card_all_tab)
                            } else {
                                tab.title
                            },
                            isSelected = isSelected,
                            isTv = isTv,
                            modifier = if (index == 0) {
                                Modifier.focusRequester(firstSubCardFocusRequester)
                            } else {
                                Modifier
                            },
                            onClick = { viewModel.selectSubCard(tab.cardId) }
                        )
                    }
                }
            }

            // Component 3: Content Grid based on clicked Main Card / Sub-Card + Scoped Search
            if (uiState.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = palette.primary)
                }
            } else if (uiState.items.isEmpty()) {
                BrandEmptyContentState(
                    searchQuery = uiState.searchQuery,
                    brandTitle = resolvedTitle,
                    showSearchAllCta = uiState.searchQuery.isNotBlank() &&
                        uiState.selectedSubCardId != SUB_CARD_ALL_ID &&
                        uiState.allBrandMatchCount > 0,
                    allBrandMatchCount = uiState.allBrandMatchCount,
                    onSearchAllBrand = { viewModel.selectSubCard(SUB_CARD_ALL_ID) },
                    onClearSearch = { viewModel.updateSearchQuery("") }
                )
            } else {
                val isLiveGrid = uiState.items.all { it.contentType == BrandCardConfig.CONTENT_TYPE_LIVE }
                LazyVerticalGrid(
                    state = gridState,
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
                        val itemKey = "${item.contentType}_${item.id}"
                        val tileModifier = Modifier
                            .then(
                                if (itemKey == restoreTargetKey) {
                                    Modifier.focusRequester(restoreTileFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .then(
                                if (index == 0) {
                                    Modifier.focusRequester(firstTileFocusRequester)
                                } else {
                                    Modifier
                                }
                            )
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    viewModel.recordFocusedItem(
                                        itemKey = itemKey,
                                        firstVisibleIndex = gridState.firstVisibleItemIndex,
                                        firstVisibleOffset = gridState.firstVisibleItemScrollOffset
                                    )
                                }
                            }
                        DynamicCatalogGridTile(
                            item = item,
                            isLive = isLiveGrid,
                            isTv = isTv,
                            modifier = tileModifier,
                            onClick = {
                                viewModel.recordFocusedItem(
                                    itemKey = itemKey,
                                    firstVisibleIndex = gridState.firstVisibleItemIndex,
                                    firstVisibleOffset = gridState.firstVisibleItemScrollOffset
                                )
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
private fun BrandScopedSearchBar(
    query: String,
    placeholder: String,
    isTv: Boolean,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .height(if (isTv) 42.dp else 44.dp)
            .clip(shapes.buttonShape)
            .background(palette.surface.copy(alpha = if (isFocused) 0.96f else 0.78f))
            .border(
                width = if (isFocused) 1.8.dp else 1.dp,
                color = if (isFocused) palette.primary else palette.divider,
                shape = shapes.buttonShape
            )
            .padding(horizontal = 14.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = if (isFocused) palette.primary else palette.textSecondary,
            modifier = Modifier.size(18.dp)
        )

        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = palette.textSecondary.copy(alpha = 0.78f),
                    fontSize = if (isTv) 13.sp else 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.textPrimary,
                    fontSize = if (isTv) 13.5.sp else 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(palette.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        if (isTv) {
                            focusManager.moveFocus(FocusDirection.Down)
                        } else {
                            focusManager.clearFocus()
                        }
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { isFocused = it.isFocused }
                    .onPreviewKeyEvent { keyEvent ->
                        if (isTv && keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.DirectionDown) {
                            focusManager.moveFocus(FocusDirection.Down)
                            true
                        } else {
                            false
                        }
                    }
            )
        }

        if (query.isNotEmpty()) {
            val clearInteraction = remember { MutableInteractionSource() }
            val clearFocused by clearInteraction.collectIsFocusedAsState()
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(shapes.chipShape)
                    .background(
                        if (clearFocused) palette.primary else palette.background.copy(alpha = 0.55f)
                    )
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = null,
                        onClick = { onQueryChange("") }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.brand_card_clear_search),
                    tint = if (clearFocused) palette.onPrimary else palette.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun DynamicSubCardChip(
    tab: DynamicSubCardTab,
    displayTitle: String,
    isSelected: Boolean,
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
        label = "subCardScale"
    )

    val borderColor = when {
        isFocused -> palette.textPrimary
        isSelected -> palette.primary
        else -> palette.divider
    }
    val borderWidth = when {
        isFocused -> 2.2.dp
        isSelected -> 1.8.dp
        else -> 1.dp
    }

    Box(
        modifier = modifier
            .width(if (isTv) 172.dp else 142.dp)
            .height(if (isTv) 66.dp else 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shapes.cardShape)
            .background(
                if (isSelected) {
                    Brush.linearGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = 0.32f),
                            palette.surface
                        )
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            palette.surface,
                            palette.background.copy(alpha = 0.92f)
                        )
                    )
                }
            )
            .border(borderWidth, borderColor, shapes.cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        if (!tab.imageUrl.isNullOrBlank() && !tab.isAllTab) {
            AsyncImage(
                model = tab.imageUrl,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                palette.background.copy(alpha = if (isSelected) 0.72f else 0.84f),
                                palette.background.copy(alpha = if (isSelected) 0.42f else 0.62f)
                            )
                        )
                    )
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (tab.isAllTab) {
                Box(
                    modifier = Modifier
                        .size(if (isTv) 28.dp else 24.dp)
                        .clip(shapes.chipShape)
                        .background(
                            if (isSelected) palette.primary else palette.background.copy(alpha = 0.7f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        tint = if (isSelected) palette.onPrimary else palette.textSecondary,
                        modifier = Modifier.size(if (isTv) 16.dp else 14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = displayTitle,
                    color = if (isSelected || isFocused) palette.textPrimary else palette.textPrimary.copy(alpha = 0.86f),
                    fontSize = if (isTv) 13.5.sp else 12.5.sp,
                    fontWeight = if (isSelected || isFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${tab.itemCount}",
                    color = if (isSelected) palette.primary else palette.textSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun BrandEmptyContentState(
    searchQuery: String,
    brandTitle: String,
    showSearchAllCta: Boolean,
    allBrandMatchCount: Int,
    onSearchAllBrand: () -> Unit,
    onClearSearch: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val shapes = LocalBrandShapes.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (searchQuery.isNotBlank()) {
                stringResource(R.string.brand_card_search_no_results, searchQuery.trim())
            } else {
                stringResource(R.string.brand_card_empty)
            },
            color = palette.textSecondary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )

        if (searchQuery.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showSearchAllCta) {
                    val allInteraction = remember { MutableInteractionSource() }
                    val allFocused by allInteraction.collectIsFocusedAsState()
                    Box(
                        modifier = Modifier
                            .clip(shapes.buttonShape)
                            .background(palette.primary)
                            .border(
                                width = if (allFocused) 2.dp else 0.dp,
                                color = if (allFocused) palette.textPrimary else Color.Transparent,
                                shape = shapes.buttonShape
                            )
                            .clickable(
                                interactionSource = allInteraction,
                                indication = null,
                                onClick = onSearchAllBrand
                            )
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.brand_card_search_all_cta,
                                brandTitle,
                                allBrandMatchCount
                            ),
                            color = palette.onPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val clearInteraction = remember { MutableInteractionSource() }
                val clearFocused by clearInteraction.collectIsFocusedAsState()
                Box(
                    modifier = Modifier
                        .clip(shapes.buttonShape)
                        .background(if (clearFocused) palette.primary else palette.surface)
                        .border(
                            width = if (clearFocused) 2.dp else 1.dp,
                            color = if (clearFocused) palette.textPrimary else palette.divider,
                            shape = shapes.buttonShape
                        )
                        .clickable(
                            interactionSource = clearInteraction,
                            indication = null,
                            onClick = onClearSearch
                        )
                        .padding(horizontal = 16.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = stringResource(R.string.brand_card_clear_search),
                        color = if (clearFocused) palette.onPrimary else palette.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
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
