package com.eliteprime.app.ui.screens.movies

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.model.VodBrandConfig
import com.eliteprime.app.data.model.VodBrandFilterEngine
import com.eliteprime.app.data.model.VodBrandMovieItem
import com.eliteprime.app.data.model.VodBrandRegistry
import com.eliteprime.app.data.model.VodBrandSortOption
import com.eliteprime.app.data.model.VodBrandTagFilter
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.data.repository.VodBrandRepository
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

data class BrandMoviesUiState(
    val brand: VodBrandConfig,
    val allMovies: List<VodBrandMovieItem> = emptyList(),
    val filteredMovies: List<VodBrandMovieItem> = emptyList(),
    val heroMovie: VodBrandMovieItem? = null,
    val heroLogoUrl: String? = null,
    val selectedSubCategoryId: String = VodBrandRegistry.SUB_CATEGORY_ALL,
    val subCategoryCounts: Map<String, Int> = emptyMap(),
    val showOptionalSubCategories: Boolean = false,
    val selectedSort: VodBrandSortOption = VodBrandSortOption.NEWEST_ADDED,
    val selectedTagFilter: VodBrandTagFilter = VodBrandTagFilter.ALL,
    val availableTagFilters: List<VodBrandTagFilter> = listOf(VodBrandTagFilter.ALL),
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

/**
 * ViewModel for [BrandMoviesScreen].
 * Loads all movies belonging to the selected brand's `category_id`s ONCE from ObjectBox, then
 * executes every sub-category switch, sort change, quality/language filter, and search query
 * purely in memory with zero duplicate API or database calls.
 */
@HiltViewModel
class BrandMoviesViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: VodBrandRepository,
    private val tmdbLogoRepository: TmdbLogoRepository
) : ViewModel() {

    private val brand: VodBrandConfig = run {
        val rawId = savedStateHandle.get<String>("brandId").orEmpty()
        val decodedId = runCatching { Uri.decode(rawId) }.getOrDefault(rawId)
        VodBrandRegistry.findById(decodedId) ?: VodBrandRegistry.BRANDS.first()
    }

    private val _uiState = MutableStateFlow(BrandMoviesUiState(brand = brand))
    val uiState: StateFlow<BrandMoviesUiState> = _uiState.asStateFlow()

    private var cachedAllMovies: List<VodBrandMovieItem> = emptyList()
    private var recomputeJob: Job? = null

    var lastFocusedStreamId: Long? = null
    var lastGridFirstVisibleIndex: Int = 0
    var lastGridFirstVisibleOffset: Int = 0

    fun recordFocusedMovie(streamId: Long, firstVisibleIndex: Int, firstVisibleOffset: Int) {
        lastFocusedStreamId = streamId
        lastGridFirstVisibleIndex = firstVisibleIndex.coerceAtLeast(0)
        lastGridFirstVisibleOffset = firstVisibleOffset.coerceAtLeast(0)
    }

    fun recordGridScroll(firstVisibleIndex: Int, firstVisibleOffset: Int) {
        lastGridFirstVisibleIndex = firstVisibleIndex.coerceAtLeast(0)
        lastGridFirstVisibleOffset = firstVisibleOffset.coerceAtLeast(0)
    }

    fun clearSavedFocusAndScroll() {
        lastFocusedStreamId = null
        lastGridFirstVisibleIndex = 0
        lastGridFirstVisibleOffset = 0
    }

    init {
        loadBrandMoviesOnce()
    }

    private fun loadBrandMoviesOnce() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val loaded = withContext(Dispatchers.IO) {
                repository.getMoviesForBrand(brand)
            }
            cachedAllMovies = loaded

            val computed = withContext(Dispatchers.Default) {
                val subCounts = VodBrandFilterEngine.computeSubCategoryCounts(brand, loaded)
                val availableTags = VodBrandFilterEngine.availableTagFilters(loaded)
                val sorted = VodBrandFilterEngine.filterAndSort(
                    brand = brand,
                    allItems = loaded,
                    selectedSubCategoryId = VodBrandRegistry.SUB_CATEGORY_ALL,
                    tagFilter = VodBrandTagFilter.ALL,
                    sortOption = VodBrandSortOption.NEWEST_ADDED,
                    searchQuery = ""
                )
                val hero = VodBrandFilterEngine.pickHeroMovie(loaded)
                InitialBrandComputation(subCounts, availableTags, sorted, hero)
            }

            _uiState.update {
                it.copy(
                    allMovies = loaded,
                    filteredMovies = computed.filteredMovies,
                    heroMovie = computed.heroMovie,
                    subCategoryCounts = computed.subCounts,
                    availableTagFilters = computed.availableTags,
                    isLoading = false
                )
            }

            computed.heroMovie?.let { hero ->
                viewModelScope.launch(Dispatchers.IO) {
                    val logoUrl = tmdbLogoRepository.resolveLogoForMedia(
                        streamId = hero.streamId,
                        rawTitle = hero.movie.name,
                        isSeries = false,
                        knownTmdbId = hero.movie.tmdbId.takeIf { it > 0L }?.toInt()
                    )
                    _uiState.update { state ->
                        if (state.heroMovie?.streamId == hero.streamId) {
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
                selectedSubCategoryId = if (resetToAll) VodBrandRegistry.SUB_CATEGORY_ALL else it.selectedSubCategoryId
            )
        }
        if (resetToAll) {
            recomputeInMemory()
        }
    }

    fun selectSort(sortOption: VodBrandSortOption) {
        if (_uiState.value.selectedSort == sortOption) return
        clearSavedFocusAndScroll()
        _uiState.update { it.copy(selectedSort = sortOption) }
        recomputeInMemory()
    }

    fun selectTagFilter(tagFilter: VodBrandTagFilter) {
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
                selectedSubCategoryId = VodBrandRegistry.SUB_CATEGORY_ALL,
                selectedTagFilter = VodBrandTagFilter.ALL,
                searchQuery = ""
            )
        }
        recomputeInMemory()
    }

    fun toggleFavorite(streamId: Long) {
        viewModelScope.launch {
            val newFavorite = withContext(Dispatchers.IO) {
                repository.toggleMovieFavorite(streamId)
            }
            cachedAllMovies = cachedAllMovies.map { item ->
                if (item.streamId == streamId) {
                    item.copy(movie = item.movie.copy(isFavorite = newFavorite))
                } else {
                    item
                }
            }
            _uiState.update { state ->
                state.copy(
                    allMovies = cachedAllMovies,
                    filteredMovies = state.filteredMovies.map { item ->
                        if (item.streamId == streamId) {
                            item.copy(movie = item.movie.copy(isFavorite = newFavorite))
                        } else {
                            item
                        }
                    },
                    heroMovie = state.heroMovie?.let { hero ->
                        if (hero.streamId == streamId) {
                            hero.copy(movie = hero.movie.copy(isFavorite = newFavorite))
                        } else {
                            hero
                        }
                    }
                )
            }
        }
    }

    private fun recomputeInMemory() {
        recomputeJob?.cancel()
        val snapshot = _uiState.value
        val source = cachedAllMovies
        recomputeJob = viewModelScope.launch {
            val (nextFiltered, nextTags, nextTagSelection) = withContext(Dispatchers.Default) {
                val subPool = if (snapshot.selectedSubCategoryId == VodBrandRegistry.SUB_CATEGORY_ALL) {
                    source
                } else {
                    val ids = brand.subCategories
                        .firstOrNull { it.id == snapshot.selectedSubCategoryId }
                        ?.categoryIds
                        ?.toSet()
                        .orEmpty()
                    source.filter { it.categoryId in ids }
                }
                val tagsForTab = VodBrandFilterEngine.availableTagFilters(subPool)
                val effectiveTag = if (snapshot.selectedTagFilter in tagsForTab) {
                    snapshot.selectedTagFilter
                } else {
                    VodBrandTagFilter.ALL
                }
                val filtered = VodBrandFilterEngine.filterAndSort(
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
                    filteredMovies = nextFiltered,
                    availableTagFilters = nextTags,
                    selectedTagFilter = nextTagSelection
                )
            }
        }
    }

    private data class InitialBrandComputation(
        val subCounts: Map<String, Int>,
        val availableTags: List<VodBrandTagFilter>,
        val filteredMovies: List<VodBrandMovieItem>,
        val heroMovie: VodBrandMovieItem?
    )
}
