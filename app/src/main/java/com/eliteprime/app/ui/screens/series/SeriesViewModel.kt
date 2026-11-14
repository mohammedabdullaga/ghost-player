package com.eliteprime.app.ui.screens.series

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.R
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import com.eliteprime.app.player.GlobalPlayerState
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.query.QueryBuilder
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeriesCategoryRow(
    val categoryId: String,
    val categoryName: String,
    val itemCount: Int = 0,
    val items: List<Series> = emptyList()
)

@HiltViewModel
class SeriesViewModel @Inject constructor(
    application: Application,
    private val boxStore: BoxStore,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    val globalPlayerState: GlobalPlayerState,
    private val savedHandle: SavedStateHandle,
    private val xtreamRepository: XtreamRepository
) : AndroidViewModel(application) {

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun syncCatalog(onComplete: (Boolean) -> Unit = {}) {
        if (_isSyncing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams({}, {}, {})
                onComplete(true)
            } catch (e: Exception) {
                Log.e("SeriesVM", "Sync failed", e)
                onComplete(false)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    companion object {
        const val CAT_ID_RECENTLY_ADDED = -3L
        const val CAT_ID_FAVORITES = -1L
        const val CAT_ID_CONTINUE = -2L
        private const val FAST_LOAD_LIMIT = 500L
        private const val RECENTLY_ADDED_LIMIT = 100L
    }

    private val categoryBox = boxStore.boxFor(Category::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)

    private val _selectedCategoryId = MutableStateFlow<Long?>(savedHandle["selectedCat"])
    private val _searchQuery = MutableStateFlow(savedHandle["search"] ?: "")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    private val _page = MutableStateFlow(0)
    private val PAGE_SIZE = 120

    // Survive navigation: sidebar/grid state in ViewModel, not remember
    private val _isSidebarHidden = MutableStateFlow(false)
    val isSidebarHidden: StateFlow<Boolean> = _isSidebarHidden
    private val _isGridFocused = MutableStateFlow(false)
    val isGridFocused: StateFlow<Boolean> = _isGridFocused

    // Focus position state — backed by SavedStateHandle for Lite mode survival
    private val _lastFocusedCategoryId = MutableStateFlow<Long?>(savedHandle["focusCat"])
    val lastFocusedCategoryId: StateFlow<Long?> = _lastFocusedCategoryId.asStateFlow()
    private val _lastFocusedItemId = MutableStateFlow<Long?>(savedHandle["focusItem"])
    val lastFocusedItemId: StateFlow<Long?> = _lastFocusedItemId.asStateFlow()

    private val _recentlyAddedSeries = MutableStateFlow<List<Series>>(emptyList())
    val recentlyAddedSeries: StateFlow<List<Series>> = _recentlyAddedSeries.asStateFlow()

    private val _topRatedSeries = MutableStateFlow<List<Series>>(emptyList())
    val topRatedSeries: StateFlow<List<Series>> = _topRatedSeries.asStateFlow()

    private val _seriesCategories = MutableStateFlow<List<Category>>(emptyList())
    val seriesCategories: StateFlow<List<Category>> = _seriesCategories.asStateFlow()

    private val _seriesCategoryRows = MutableStateFlow<List<SeriesCategoryRow>>(emptyList())
    val seriesCategoryRows: StateFlow<List<SeriesCategoryRow>> = _seriesCategoryRows.asStateFlow()

    private val _continueWatchingSeries = MutableStateFlow<List<PlaybackHistory>>(emptyList())
    val continueWatchingSeries: StateFlow<List<PlaybackHistory>> = _continueWatchingSeries.asStateFlow()

    init {
        loadSeriesShelves()
        observeSeriesHistory()
    }

    private fun observeSeriesHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            playbackHistoryRepository.getRecentlyWatched(50)
                .map { historyList ->
                    historyList.filter { it.type == "series" || it.type == "series_episode" }
                }
                .collect { seriesHistory ->
                    _continueWatchingSeries.value = seriesHistory
                }
        }
    }

    private var browsingTrace: Trace? = null

    // True lazy: counts are loaded per-category only when item scrolls into view
    private val _categoryCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val loadedCountIds = mutableSetOf<Long>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val categoriesFlow = categoryBox.query()
        .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
        .build()
        .flow()
        .map { providerCats ->
            val virtualCats = listOf(
                Category(id = CAT_ID_RECENTLY_ADDED, categoryName = getApplication<Application>().getString(R.string.nav_recently_added), isVirtual = true, order = -100),
                Category(id = CAT_ID_CONTINUE, categoryName = getApplication<Application>().getString(R.string.home_continue_watching), isVirtual = true, order = -99),
                Category(id = CAT_ID_FAVORITES, categoryName = getApplication<Application>().getString(R.string.nav_favorites), isVirtual = true, order = -98)
            )
            val filteredProvider = providerCats.filter { 
                !it.isHidden && it.id > 0 && it.categoryName.lowercase() != "favorites" && it.categoryName.lowercase() != "recently added"
            }
            (virtualCats + filteredProvider).sortedBy { it.order }
        }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private val debouncedSearchQuery = _searchQuery
        .flatMapLatest { query ->
            if (query.isEmpty()) flowOf(query)
            else flowOf(query).debounce(300)
        }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filteredSeriesFlow = combine(
        _selectedCategoryId,
        debouncedSearchQuery,
        categoriesFlow,
        _page,
        playbackHistoryRepository.getRecentlyWatched(50)
    ) { selectedId, query, allCategories, page, history ->
        val currentId = selectedId ?: CAT_ID_RECENTLY_ADDED
        val currentSelected = allCategories.find { it.id == currentId } ?: allCategories.firstOrNull() ?: return@combine emptyList()
        val limit = (page + 1) * PAGE_SIZE

        if (query.isNotEmpty()) {
            runCatching {
                seriesBox.query()
                    .contains(Series_.name, query, StringOrder.CASE_INSENSITIVE)
                    .order(Series_.order)
                    .build()
                    .use { it.find(0, limit.toLong()) }
            }.getOrDefault(emptyList())
        } else {
            runCatching {
                when (currentId) {
                    CAT_ID_RECENTLY_ADDED -> {
                        seriesBox.query()
                            .order(Series_.lastModified, QueryBuilder.DESCENDING)
                            .order(Series_.id, QueryBuilder.DESCENDING)
                            .build()
                            .use { it.find(0, RECENTLY_ADDED_LIMIT) }
                    }
                    CAT_ID_FAVORITES -> seriesBox.query()
                        .equal(Series_.isFavorite, true)
                        .order(Series_.order)
                        .build().use { it.find(0, limit.toLong()) }
                    CAT_ID_CONTINUE -> {
                        val seriesIds = history.filter { it.type == "series" || it.type == "series_episode" }
                            .mapNotNull { it.seriesId }
                        val seriesData = seriesBox.get(seriesIds.toLongArray()).filterNotNull()
                        val seriesMap = seriesData.associateBy { it.id }
                        seriesIds.distinct().mapNotNull { seriesMap[it] }
                    }
                    else -> {
                        seriesBox.query()
                            .equal(Series_.remoteCategoryId, currentSelected.categoryId, StringOrder.CASE_INSENSITIVE)
                            .order(Series_.order)
                            .build()
                            .use { it.find(0, limit.toLong()) }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }.onStart { emit(emptyList()) }.flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<SeriesUiState> = combine(
        categoriesFlow,
        _selectedCategoryId,
        filteredSeriesFlow,
        _categoryCounts
    ) { allCategories, selectedId, filteredSeries, counts ->
        
        if (filteredSeries.isNotEmpty() && browsingTrace != null) {
            browsingTrace?.stop()
            browsingTrace = null
        }

        val currentId = selectedId ?: CAT_ID_RECENTLY_ADDED
        val currentSelected = allCategories.find { it.id == currentId } ?: allCategories.firstOrNull()

        SeriesUiState(
            categories = allCategories,
            categoryCounts = counts,
            selectedCategory = currentSelected,
            filteredSeries = filteredSeries,
            isLoading = false
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SeriesUiState(isLoading = true))

    /** Lazy: call this from the compose item — runs count() only for this category, one-shot */
    fun loadCategoryCount(category: Category) {
        if (!loadedCountIds.add(category.id)) return
        viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching {
                when (category.id) {
                    CAT_ID_RECENTLY_ADDED -> seriesBox.query()
                        .order(Series_.lastModified, QueryBuilder.DESCENDING)
                        .build().use { minOf(it.count(), RECENTLY_ADDED_LIMIT).toInt() }
                    CAT_ID_FAVORITES -> seriesBox.query()
                        .equal(Series_.isFavorite, true)
                        .build().use { it.count().toInt() }
                    CAT_ID_CONTINUE -> playbackHistoryRepository.getRecentlyWatched(50)
                        .first().count { it.type == "series" || it.type == "series_episode" }
                    else -> seriesBox.query()
                        .equal(Series_.remoteCategoryId, category.categoryId, StringOrder.CASE_INSENSITIVE)
                        .build().use { it.count().toInt() }
                }
            }.getOrElse { e ->
                Log.e("SeriesViewModel", "Error loading count for category ${category.categoryName}", e)
                loadedCountIds.remove(category.id)
                0
            }
            if (count > 0) {
                _categoryCounts.update { it + (category.id to count) }
            }
        }
    }

    fun selectCategory(category: Category) {
        if (_selectedCategoryId.value == category.id && _lastFocusedItemId.value != null) {
            return
        }
        browsingTrace = FirebasePerformance.getInstance().newTrace("series_category_load_time")
        browsingTrace?.start()
        _page.value = 0
        _selectedCategoryId.value = category.id
        savedHandle["selectedCat"] = category.id
        if (_searchQuery.value.isNotEmpty()) {
            _searchQuery.value = ""
            savedHandle["search"] = ""
        }
        _lastFocusedItemId.value = null
    }

    fun selectCategoryForRestore(category: Category) {
        browsingTrace = FirebasePerformance.getInstance().newTrace("series_category_load_time")
        browsingTrace?.start()
        _page.value = 0
        _selectedCategoryId.value = category.id
        savedHandle["selectedCat"] = category.id
        if (_searchQuery.value.isNotEmpty()) {
            _searchQuery.value = ""
            savedHandle["search"] = ""
        }
    }
    fun recordFocusedCategory(categoryId: Long) {
        _lastFocusedCategoryId.value = categoryId
        savedHandle["focusCat"] = categoryId
    }

    fun recordFocusedItem(itemId: Long) {
        _lastFocusedItemId.value = itemId
        savedHandle["focusItem"] = itemId
    }

    fun clearFocusedItem() {
        _lastFocusedItemId.value = null
    }

    fun setSearchQuery(query: String) {
        if (_searchQuery.value != query) {
            _page.value = 0
            _searchQuery.value = query
            savedHandle["search"] = query
        }
    }

    fun loadMore() {
        _page.value++
    }

    fun toggleFavorite(series: Series) {
        series.isFavorite = !series.isFavorite
        seriesBox.put(series)
    }

    fun removeFromHistory(series: Series) {
        viewModelScope.launch {
            val accountBox = boxStore.boxFor(XtreamAccount::class.java)
            val activeAccount = accountBox.query().equal(XtreamAccount_.isActive, true).build().findFirst()
            activeAccount?.let { account ->
                val history = playbackHistoryRepository.getRecentlyWatched(100).first()
                val seriesHistoryItems = history.filter { it.seriesId == series.id && it.providerId == account.id }
                
                seriesHistoryItems.forEach { item ->
                    playbackHistoryRepository.deleteHistory(
                        streamId = item.streamId,
                        type = item.type,
                        providerId = account.id
                    )
                }
            }
        }
    }

    private val _categoryCountsByRemoteId = MutableStateFlow<Map<String, Int>>(emptyMap())
    val categoryCountsByRemoteId: StateFlow<Map<String, Int>> = _categoryCountsByRemoteId.asStateFlow()

    fun loadSeriesShelves(forceRefresh: Boolean = false) {
        if (!forceRefresh && _seriesCategoryRows.value.isNotEmpty() && _seriesCategories.value.isNotEmpty()) {
            Log.d("SeriesVM", "loadSeriesShelves: Using cached shelves (${_seriesCategoryRows.value.size} categories)")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()

            // 1. Instant query for recently added series
            val recent = runCatching {
                seriesBox.query().orderDesc(Series_.id).build().use { it.find(0, 25) }
            }.getOrDefault(emptyList())

            // 2. Instant query for top rated series
            val topRated = runCatching {
                seriesBox.query().orderDesc(Series_.rating).build().use { it.find(0, 25) }
            }.getOrDefault(emptyList())

            _recentlyAddedSeries.value = recent
            _topRatedSeries.value = topRated

            // 3. Query all active series categories
            val providerCats = runCatching {
                categoryBox.query()
                    .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
                    .equal(Category_.isHidden, false)
                    .order(Category_.order)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())

            // 4. INSTANT BULK CATEGORY COUNTS VIA ObjectBox findStrings() (< 10ms total!)
            val remoteCatIds = runCatching {
                seriesBox.query().build().use { it.property(Series_.remoteCategoryId).findStrings() }
            }.getOrDefault(emptyArray())

            val countsMap = mutableMapOf<String, Int>()
            for (rawId in remoteCatIds) {
                if (rawId.isNullOrBlank()) continue
                val trimmed = rawId.trim()
                countsMap[trimmed] = (countsMap[trimmed] ?: 0) + 1
                if (rawId != trimmed) {
                    countsMap[rawId] = (countsMap[rawId] ?: 0) + 1
                }
            }

            // Immediately publish counts so TV and Mobile screens have them instantly with zero delay!
            _categoryCountsByRemoteId.value = countsMap

            val nonEmptyCats = providerCats.filter { cat ->
                val trimmed = cat.categoryId.trim()
                (countsMap[trimmed] ?: countsMap[cat.categoryId] ?: 0) > 0
            }

            // Emit ALL provider categories to باقات المسلسلات INSTANTLY (< 5ms total!)
            val targetCategories = if (nonEmptyCats.isNotEmpty()) nonEmptyCats else providerCats
            _seriesCategories.value = targetCategories
            Log.d("SeriesVM", "Emitted ${targetCategories.size} categories to باقات المسلسلات in ${System.currentTimeMillis() - startTime}ms")

            // 5. Fast query for category rows (capped at 25 shelves to keep UI and DB snappy)
            val rows = mutableListOf<SeriesCategoryRow>()
            for (cat in targetCategories) {
                val trimmed = cat.categoryId.trim()
                val count = countsMap[trimmed] ?: countsMap[cat.categoryId] ?: 0

                if (rows.size < 25 && count > 0) {
                    val seriesInCat = runCatching {
                        seriesBox.query()
                            .equal(Series_.remoteCategoryId, cat.categoryId, StringOrder.CASE_INSENSITIVE)
                            .order(Series_.order)
                            .build().use { it.find(0, 30) }
                    }.getOrDefault(emptyList())

                    val actualList = if (seriesInCat.isEmpty() && trimmed != cat.categoryId) {
                        runCatching {
                            seriesBox.query()
                                .equal(Series_.remoteCategoryId, trimmed, StringOrder.CASE_INSENSITIVE)
                                .order(Series_.order)
                                .build().use { it.find(0, 30) }
                        }.getOrDefault(emptyList())
                    } else seriesInCat

                    if (actualList.isNotEmpty()) {
                        rows.add(SeriesCategoryRow(cat.categoryId, cat.categoryName, count.coerceAtLeast(actualList.size), actualList))
                    }
                }
            }

            _seriesCategoryRows.value = rows
            Log.d("SeriesVM", "All ${rows.size} category shelves completed in ${System.currentTimeMillis() - startTime}ms")
        }
    }

    fun getSeriesForCategory(catId: String): List<Series> {
        val trimmed = catId.trim()
        val res = runCatching {
            seriesBox.query()
                .equal(Series_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                .order(Series_.order)
                .build().use { it.find() }
        }.getOrDefault(emptyList())

        if (res.isEmpty() && trimmed != catId) {
            return runCatching {
                seriesBox.query()
                    .equal(Series_.remoteCategoryId, trimmed, StringOrder.CASE_INSENSITIVE)
                    .order(Series_.order)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())
        }
        return res
    }

    suspend fun loadSeriesForCategory(catId: String): List<Series> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        getSeriesForCategory(catId)
    }

    fun getCategoryCount(catId: String): Int {
        val trimmed = catId.trim()
        _categoryCountsByRemoteId.value[trimmed]?.let { return it }
        _categoryCountsByRemoteId.value[catId]?.let { return it }
        val count = runCatching {
            seriesBox.query()
                .equal(Series_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                .build().use { it.count().toInt() }
        }.getOrDefault(0)
        _categoryCountsByRemoteId.value = _categoryCountsByRemoteId.value + (catId to count) + (trimmed to count)
        return count
    }

    fun enterFullScreen() {
        _isSidebarHidden.value = true
        _isGridFocused.value = true
    }

    fun showSidebar() {
        _isSidebarHidden.value = false
        _isGridFocused.value = false
    }
}

data class SeriesUiState(
    val categories: List<Category> = emptyList(),
    val categoryCounts: Map<Long, Int> = emptyMap(),
    val selectedCategory: Category? = null,
    val filteredSeries: List<Series> = emptyList(),
    val isLoading: Boolean = true
)