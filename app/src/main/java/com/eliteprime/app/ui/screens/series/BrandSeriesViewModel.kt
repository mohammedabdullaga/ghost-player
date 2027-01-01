package com.eliteprime.app.ui.screens.series

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.model.SeriesBrandConfig
import com.eliteprime.app.data.model.SeriesBrandFilterEngine
import com.eliteprime.app.data.model.SeriesBrandItem
import com.eliteprime.app.data.model.SeriesBrandRegistry
import com.eliteprime.app.data.model.SeriesBrandSortOption
import com.eliteprime.app.data.model.SeriesBrandTagFilter
import com.eliteprime.app.data.repository.SeriesBrandRepository
import com.eliteprime.app.data.repository.TmdbLogoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class BrandSeriesUiState(
    val brand: SeriesBrandConfig,
    val allSeries: List<SeriesBrandItem> = emptyList(),
    val filteredSeries: List<SeriesBrandItem> = emptyList(),
    val heroSeries: SeriesBrandItem? = null,
    val heroLogoUrl: String? = null,
    val selectedSubCategoryId: String = SeriesBrandRegistry.SUB_CATEGORY_ALL,
    val subCategoryCounts: Map<String, Int> = emptyMap(),
    val showOptionalSubCategories: Boolean = false,
    val selectedSort: SeriesBrandSortOption = SeriesBrandSortOption.NEWEST_ADDED,
    val selectedTagFilter: SeriesBrandTagFilter = SeriesBrandTagFilter.ALL,
    val availableTagFilters: List<SeriesBrandTagFilter> = listOf(SeriesBrandTagFilter.ALL),
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

/**
 * ViewModel for [BrandSeriesScreen].
 * Loads all series belonging to the selected brand's `category_id`s ONCE from ObjectBox, then
 * executes every sub-category switch, sort change, quality/language filter, and search query
 * purely in memory with zero duplicate API or database calls.
 */
@HiltViewModel
class BrandSeriesViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: SeriesBrandRepository,
    private val tmdbLogoRepository: TmdbLogoRepository
) : ViewModel() {

    private val brand: SeriesBrandConfig = run {
        val rawId = savedStateHandle.get<String>("brandId").orEmpty()
        val decodedId = runCatching { Uri.decode(rawId) }.getOrDefault(rawId)
        SeriesBrandRegistry.findById(decodedId) ?: SeriesBrandRegistry.BRANDS.first()
    }

    private val _uiState = MutableStateFlow(BrandSeriesUiState(brand = brand))
    val uiState: StateFlow<BrandSeriesUiState> = _uiState.asStateFlow()

    private var cachedAllSeries: List<SeriesBrandItem> = emptyList()
    private var recomputeJob: Job? = null

    var lastFocusedSeriesId: Long? = null
    var lastGridFirstVisibleIndex: Int = 0
    var lastGridFirstVisibleOffset: Int = 0

    fun recordFocusedSeries(seriesId: Long, firstVisibleIndex: Int, firstVisibleOffset: Int) {
        lastFocusedSeriesId = seriesId
        lastGridFirstVisibleIndex = firstVisibleIndex.coerceAtLeast(0)
        lastGridFirstVisibleOffset = firstVisibleOffset.coerceAtLeast(0)
    }

    fun recordGridScroll(firstVisibleIndex: Int, firstVisibleOffset: Int) {
        lastGridFirstVisibleIndex = firstVisibleIndex.coerceAtLeast(0)
        lastGridFirstVisibleOffset = firstVisibleOffset.coerceAtLeast(0)
    }

    fun clearSavedFocusAndScroll() {
        lastFocusedSeriesId = null
        lastGridFirstVisibleIndex = 0
        lastGridFirstVisibleOffset = 0
    }

    init {
        loadBrandSeriesOnce()
    }

    private fun loadBrandSeriesOnce() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val loaded = withContext(Dispatchers.IO) {
                repository.getSeriesForBrand(brand)
            }
            cachedAllSeries = loaded

            val computed = withContext(Dispatchers.Default) {
                val subCounts = SeriesBrandFilterEngine.computeSubCategoryCounts(brand, loaded)
                val availableTags = SeriesBrandFilterEngine.availableTagFilters(loaded)
                val sorted = SeriesBrandFilterEngine.filterAndSort(
                    brand = brand,
                    allItems = loaded,
                    selectedSubCategoryId = SeriesBrandRegistry.SUB_CATEGORY_ALL,
                    tagFilter = SeriesBrandTagFilter.ALL,
                    sortOption = SeriesBrandSortOption.NEWEST_ADDED,
                    searchQuery = ""
                )
                val hero = SeriesBrandFilterEngine.pickHeroSeries(loaded)
                InitialSeriesBrandComputation(subCounts, availableTags, sorted, hero)
            }

            _uiState.update {
                it.copy(
                    allSeries = loaded,
                    filteredSeries = computed.filteredSeries,
                    heroSeries = computed.heroSeries,
                    subCategoryCounts = computed.subCounts,
                    availableTagFilters = computed.availableTags,
                    isLoading = false
                )
            }

            computed.heroSeries?.let { hero ->
                viewModelScope.launch(Dispatchers.IO) {
                    val logoUrl = tmdbLogoRepository.resolveLogoForMedia(
                        streamId = hero.seriesId,
                        rawTitle = hero.series.name,
                        isSeries = true,
                        knownTmdbId = hero.series.tmdbId.takeIf { it > 0L }?.toInt()
                    )
                    _uiState.update { state ->
                        if (state.heroSeries?.seriesId == hero.seriesId) {
                            state.copy(heroLogoUrl = logoUrl)
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun selectSubCategory(subCategoryId: String) {
        val current = _uiState.value
        if (current.selectedSubCategoryId == subCategoryId) return
        clearSavedFocusAndScroll()
        val isOptional = brand.optionalSubCategories.any { it.id == subCategoryId }
        _uiState.update {
            it.copy(
                selectedSubCategoryId = subCategoryId,
                showOptionalSubCategories = it.showOptionalSubCategories || isOptional
            )
        }
        recomputeInMemory()
    }

    fun toggleOptionalSubCategories() {
        val current = _uiState.value
        val nextExpanded = !current.showOptionalSubCategories
        val resetToAll = !nextExpanded &&
            brand.optionalSubCategories.any { it.id == current.selectedSubCategoryId }
        if (resetToAll) {
            clearSavedFocusAndScroll()
        }
        _uiState.update {
            it.copy(
                showOptionalSubCategories = nextExpanded,
                selectedSubCategoryId = if (resetToAll) SeriesBrandRegistry.SUB_CATEGORY_ALL else it.selectedSubCategoryId
            )
        }
        if (resetToAll) {
            recomputeInMemory()
        }
    }

    fun selectSort(sortOption: SeriesBrandSortOption) {
        if (_uiState.value.selectedSort == sortOption) return
        clearSavedFocusAndScroll()
        _uiState.update { it.copy(selectedSort = sortOption) }
        recomputeInMemory()
    }

    fun selectTagFilter(tagFilter: SeriesBrandTagFilter) {
        if (_uiState.value.selectedTagFilter == tagFilter) return
        clearSavedFocusAndScroll()
        _uiState.update { it.copy(selectedTagFilter = tagFilter) }
        recomputeInMemory()
    }

    fun updateSearchQuery(query: String) {
        if (_uiState.value.searchQuery == query) return
        clearSavedFocusAndScroll()
        _uiState.update { it.copy(searchQuery = query) }
        recomputeInMemory()
    }

    fun clearFilters() {
        clearSavedFocusAndScroll()
        _uiState.update {
            it.copy(
                selectedSubCategoryId = SeriesBrandRegistry.SUB_CATEGORY_ALL,
                selectedTagFilter = SeriesBrandTagFilter.ALL,
                searchQuery = ""
            )
        }
        recomputeInMemory()
    }

    private fun recomputeInMemory() {
        recomputeJob?.cancel()
        val snapshot = _uiState.value
        val source = cachedAllSeries
        recomputeJob = viewModelScope.launch {
            val (nextFiltered, nextTags, nextTagSelection) = withContext(Dispatchers.Default) {
                val subPool = if (snapshot.selectedSubCategoryId == SeriesBrandRegistry.SUB_CATEGORY_ALL) {
                    source
                } else {
                    val ids = brand.subCategories
                        .firstOrNull { it.id == snapshot.selectedSubCategoryId }
                        ?.categoryIds
                        ?.toSet()
                        .orEmpty()
                    source.filter { it.categoryId in ids }
                }
                val tagsForTab = SeriesBrandFilterEngine.availableTagFilters(subPool)
                val effectiveTag = if (snapshot.selectedTagFilter in tagsForTab) {
                    snapshot.selectedTagFilter
                } else {
                    SeriesBrandTagFilter.ALL
                }
                val filtered = SeriesBrandFilterEngine.filterAndSort(
                    brand = brand,
                    allItems = source,
                    selectedSubCategoryId = snapshot.selectedSubCategoryId,
                    tagFilter = effectiveTag,
                    sortOption = snapshot.selectedSort,
                    searchQuery = snapshot.searchQuery
                )
                Triple(filtered, tagsForTab, effectiveTag)
            }

            _uiState.update {
                it.copy(
                    filteredSeries = nextFiltered,
                    availableTagFilters = nextTags,
                    selectedTagFilter = nextTagSelection
                )
            }
        }
    }

    private data class InitialSeriesBrandComputation(
        val subCounts: Map<String, Int>,
        val availableTags: List<SeriesBrandTagFilter>,
        val filteredSeries: List<SeriesBrandItem>,
        val heroSeries: SeriesBrandItem?
    )
}
