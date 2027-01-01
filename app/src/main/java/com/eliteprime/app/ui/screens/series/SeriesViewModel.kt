package com.eliteprime.app.ui.screens.series

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.R
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.model.LocalTrendingMedia
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.SeriesBrandRepository
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.data.repository.TrendingMediaRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.BrandKidsProfileConfig
import com.eliteprime.app.domain.model.KidsCatalogFilter
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.SearchTextNormalizer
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    private val xtreamRepository: XtreamRepository,
    private val preferenceRepository: PreferenceRepository,
    private val trendingMediaRepository: TrendingMediaRepository,
    private val seriesBrandRepository: SeriesBrandRepository,
    private val tmdbLogoRepository: TmdbLogoRepository,
    private val profileRepository: ProfileRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository
) : AndroidViewModel(application) {

    private val _heroLogoUrls = MutableStateFlow<Map<Long, String?>>(emptyMap())
    val heroLogoUrls: StateFlow<Map<Long, String?>> = _heroLogoUrls.asStateFlow()
    private val inFlightHeroLogoIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    fun resolveHeroLogo(seriesId: Long, rawTitle: String, knownTmdbId: Int? = null) {
        if (seriesId <= 0L) return
        if (_heroLogoUrls.value.containsKey(seriesId)) return
        if (!inFlightHeroLogoIds.add(seriesId)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = tmdbLogoRepository.resolveLogoForMedia(
                    streamId = seriesId,
                    rawTitle = rawTitle,
                    isSeries = true,
                    knownTmdbId = knownTmdbId
                )
                _heroLogoUrls.update { it + (seriesId to url) }
            } finally {
                inFlightHeroLogoIds.remove(seriesId)
            }
        }
    }

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun syncCatalog(onComplete: (Boolean) -> Unit = {}) {
        if (_isSyncing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams({}, {}, {})
                loadTrendingSeries(forceRefresh = true)
                loadSeriesBrandCounts()
                withContext(Dispatchers.Main) {
                    onComplete(true)
                }
            } catch (e: Exception) {
                Log.e("SeriesVM", "Sync failed", e)
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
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

    // Pending Series Brand ID to restore TV D-pad focus onto when returning from BrandSeriesScreen
    private val _pendingReturnBrandId = MutableStateFlow<String?>(savedHandle["returnSeriesBrandId"])
    val pendingReturnBrandId: StateFlow<String?> = _pendingReturnBrandId.asStateFlow()

    fun recordSelectedBrand(brandId: String) {
        _pendingReturnBrandId.value = brandId
        savedHandle["returnSeriesBrandId"] = brandId
    }

    fun clearPendingReturnBrand() {
        _pendingReturnBrandId.value = null
        savedHandle["returnSeriesBrandId"] = null
    }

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

    private val _trendingOnAppSeries = MutableStateFlow<List<LocalTrendingMedia<Series>>>(emptyList())
    val trendingOnAppSeries: StateFlow<List<LocalTrendingMedia<Series>>> = _trendingOnAppSeries.asStateFlow()

    private val _seriesBrandCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val seriesBrandCounts: StateFlow<Map<String, Int>> = _seriesBrandCounts.asStateFlow()

    private var shelvesJob: Job? = null
    private var trendingSeriesJob: Job? = null
    private var recentArtworkJob: Job? = null
    private var seriesBrandCountsJob: Job? = null

    init {
        loadSeriesShelves()
        loadTrendingSeries()
        loadSeriesBrandCounts()
        observeCategoryChanges()
        observeSeriesUpdates()
        observeSeriesHistory()

        preferenceRepository.hideNonArContent
            .drop(1)
            .onEach {
                loadedCountIds.clear()
                _categoryCounts.value = emptyMap()
                loadSeriesShelves(forceRefresh = true)
                loadTrendingSeries()
            }
            .launchIn(viewModelScope)

        profileRepository.activeProfile
            .map { "${it.id}:${it.isKids}:${it.favoriteSeriesIds.size}" }
            .distinctUntilChanged()
            .drop(1)
            .onEach {
                loadedCountIds.clear()
                _categoryCounts.value = emptyMap()
                loadSeriesShelves(forceRefresh = true)
                loadTrendingSeries()
            }
            .launchIn(viewModelScope)
    }

    private fun isSeriesAllowedForKids(series: Series, kidsConfig: BrandKidsProfileConfig): Boolean {
        if (KidsCatalogFilter.isBlockedForKids(series.name)) return false
        val catName = runCatching { series.category.target?.categoryName }.getOrNull()
        val catId = series.remoteCategoryId ?: runCatching { series.category.target?.categoryId }.getOrNull()
        return KidsCatalogFilter.isAllowedSeriesCategory(catId, catName, kidsConfig) ||
            (kidsConfig.normalizedSeriesCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(series.name))
    }

    fun loadTrendingSeries(forceRefresh: Boolean = false) {
        trendingSeriesJob?.cancel()
        trendingSeriesJob = viewModelScope.launch(Dispatchers.IO) {
            val hideNonAr = preferenceRepository.hideNonArContent.value
            val isKids = profileRepository.activeProfile.value.isKids
            val kidsConfig = cloudflareConfigRepository.currentConfig().kidsProfile
            val seriesList = trendingMediaRepository.getTopTrendingLocalSeries(
                limit = 20,
                forceRefresh = forceRefresh
            )
            _trendingOnAppSeries.value = seriesList
                .let { list -> if (hideNonAr) list.filter { shouldShowByContentFilter(it.media.name, true) } else list }
                .let { list -> if (isKids) list.filter { isSeriesAllowedForKids(it.media, kidsConfig) } else list }
        }
    }

    fun loadSeriesBrandCounts() {
        seriesBrandCountsJob?.cancel()
        seriesBrandCountsJob = viewModelScope.launch(Dispatchers.IO) {
            _seriesBrandCounts.value = seriesBrandRepository.getBrandSeriesCounts()
        }
    }

    private fun enrichRecentSeriesArtwork(recent: List<Series>) {
        recentArtworkJob?.cancel()
        if (recent.isEmpty()) return
        recentArtworkJob = viewModelScope.launch(Dispatchers.IO) {
            xtreamRepository.enrichRecentSeriesArtwork(recent) { updated ->
                _recentlyAddedSeries.update { currentList ->
                    currentList.map { if (it.id == updated.id) updated else it }
                }
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeSeriesUpdates() {
        callbackFlow {
            val subscription = boxStore.subscribe(Series::class.java)
                .observer { trySend(Unit) }
            awaitClose { subscription.cancel() }
        }
            .conflate()
            .debounce(500)
            .onEach {
                val currentRecent = _recentlyAddedSeries.value
                if (currentRecent.isEmpty()) return@onEach
                val freshMap = runCatching {
                    seriesBox.get(currentRecent.map { it.id }.toLongArray())
                        .filterNotNull()
                        .associateBy { it.id }
                }.getOrDefault(emptyMap())
                if (freshMap.isEmpty()) return@onEach

                var changed = false
                val updatedList = currentRecent.map { old ->
                    val fresh = freshMap[old.id]
                    if (fresh != null && (fresh.cover != old.cover || fresh.backdropUrl != old.backdropUrl || fresh.rating != old.rating)) {
                        changed = true
                        fresh.copy()
                    } else {
                        old
                    }
                }
                if (changed) {
                    _recentlyAddedSeries.value = updatedList
                }
            }
            .flowOn(Dispatchers.IO)
            .launchIn(viewModelScope)
    }

    private fun observeCategoryChanges() {
        callbackFlow {
            val subscription = boxStore.subscribe(Category::class.java)
                .observer { trySend(Unit) }
            awaitClose { subscription.cancel() }
        }
            .conflate()
            .onEach {
                loadSeriesShelves(forceRefresh = true)
                loadTrendingSeries()
                loadSeriesBrandCounts()
            }
            .launchIn(viewModelScope)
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
    private val categoriesFlow = combine(
        categoryBox.query()
            .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
            .build()
            .flow(),
        preferenceRepository.hideNonArContent,
        profileRepository.activeProfile,
        cloudflareConfigRepository.brandConfig
    ) { providerCats, hideNonAr, activeProfile, brandConfig ->
        val isKidsMode = activeProfile.isKids
        val kidsConfig = brandConfig.kidsProfile
        val virtualCats = listOf(
            Category(id = CAT_ID_RECENTLY_ADDED, categoryName = getApplication<Application>().getString(R.string.nav_recently_added), isVirtual = true, order = -100),
            Category(id = CAT_ID_CONTINUE, categoryName = getApplication<Application>().getString(R.string.home_continue_watching), isVirtual = true, order = -99),
            Category(id = CAT_ID_FAVORITES, categoryName = getApplication<Application>().getString(R.string.nav_favorites), isVirtual = true, order = -98)
        )
        val filteredProvider = providerCats.filter {
            !it.isHidden && it.id > 0 &&
                it.categoryName.lowercase() != "favorites" &&
                it.categoryName.lowercase() != "recently added" &&
                (!isKidsMode || KidsCatalogFilter.isAllowedSeriesCategory(it.categoryId, it.categoryName, kidsConfig)) &&
                (isKidsMode || shouldShowByContentFilter(it.categoryName, hideNonAr))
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
        combine(playbackHistoryRepository.getRecentlyWatched(50), preferenceRepository.hideNonArContent) { h, f -> h to f }
    ) { selectedId, query, allCategories, page, (history, hideNonAr) ->
        val currentId = selectedId ?: CAT_ID_RECENTLY_ADDED
        val currentSelected = allCategories.find { it.id == currentId } ?: allCategories.firstOrNull() ?: return@combine emptyList()
        val limit = (page + 1) * PAGE_SIZE
        val fetchLimit = if (hideNonAr) (limit * 3).toLong() else limit.toLong()

        val rawList = if (query.isNotBlank()) {
            val preparedQuery = SearchTextNormalizer.prepareQuery(query)
            val nameCondition = SearchTextNormalizer.buildObjectBoxNameCondition(Series_.name, preparedQuery)
            if (nameCondition == null) {
                emptyList()
            } else {
                val applyArFilter = hideNonAr && currentId != CAT_ID_FAVORITES && currentId != CAT_ID_CONTINUE
                val searchFetchLimit = maxOf(fetchLimit, 200L)
                runCatching {
                    seriesBox.query(nameCondition)
                        .order(Series_.order)
                        .build()
                        .use { it.find(0, searchFetchLimit) }
                        .asSequence()
                        .filter {
                            (!applyArFilter || shouldShowByContentFilter(it.name, true)) &&
                                SearchTextNormalizer.matchesQuery(it.name, preparedQuery)
                        }
                        .take(limit)
                        .toList()
                }.getOrDefault(emptyList())
            }
        } else {
            runCatching {
                when (currentId) {
                    CAT_ID_RECENTLY_ADDED -> {
                        val recentFetchLimit = if (hideNonAr) RECENTLY_ADDED_LIMIT * 3 else RECENTLY_ADDED_LIMIT
                        seriesBox.query()
                            .order(Series_.lastModified, QueryBuilder.DESCENDING)
                            .order(Series_.id, QueryBuilder.DESCENDING)
                            .build()
                            .use { it.find(0, recentFetchLimit) }
                    }
                    CAT_ID_FAVORITES -> seriesBox.query()
                        .equal(Series_.isFavorite, true)
                        .order(Series_.order)
                        .build().use { it.find(0, fetchLimit) }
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
                            .use { it.find(0, fetchLimit) }
                    }
                }
            }.getOrDefault(emptyList())
        }

        val isKidsMode = profileRepository.activeProfile.value.isKids
        val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile
        val afterContentFilter = if (!isKidsMode && hideNonAr && currentId != CAT_ID_FAVORITES && currentId != CAT_ID_CONTINUE) {
            val targetMax = if (query.isEmpty() && currentId == CAT_ID_RECENTLY_ADDED) RECENTLY_ADDED_LIMIT.toInt() else limit
            rawList.filter { shouldShowByContentFilter(it.name, true) }.take(targetMax)
        } else {
            rawList
        }
        if (isKidsMode) {
            afterContentFilter.filter { isSeriesAllowedForKids(it, kidsConfig) }
        } else {
            afterContentFilter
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
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_SERIES, series.id, series.isFavorite)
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

    fun removeFromHistory(history: PlaybackHistory) {
        viewModelScope.launch {
            playbackHistoryRepository.deleteHistory(
                streamId = history.streamId,
                type = history.type,
                providerId = history.providerId
            )
            _continueWatchingSeries.value = _continueWatchingSeries.value.filterNot {
                it.id == history.id || (it.streamId == history.streamId && it.type == history.type && it.providerId == history.providerId)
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

        shelvesJob?.cancel()
        shelvesJob = viewModelScope.launch(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()
            val hideNonAr = preferenceRepository.hideNonArContent.value
            val isKidsMode = profileRepository.activeProfile.value.isKids
            val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile

            // 1. Query all active series categories (strictly Kids-filtered when Kids Profile is active)
            val providerCats = runCatching {
                categoryBox.query()
                    .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
                    .equal(Category_.isHidden, false)
                    .order(Category_.order)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())
                .filter {
                    (!isKidsMode || KidsCatalogFilter.isAllowedSeriesCategory(it.categoryId, it.categoryName, kidsConfig)) &&
                        (isKidsMode || shouldShowByContentFilter(it.categoryName, hideNonAr))
                }
            val kidsAllowedRemoteIds = providerCats.mapNotNull { it.categoryId.takeIf { id -> id.isNotBlank() } }

            // 2. Instant query for recently added series
            val recent = runCatching {
                if (isKidsMode) {
                    if (kidsAllowedRemoteIds.isNotEmpty()) {
                        seriesBox.query()
                            .`in`(Series_.remoteCategoryId, kidsAllowedRemoteIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                            .orderDesc(Series_.id)
                            .build().use { it.find(0, 40) }
                            .filter { isSeriesAllowedForKids(it, kidsConfig) }.take(25)
                    } else {
                        seriesBox.query().orderDesc(Series_.id).build().use { q ->
                            q.find(0, 250).filter { isSeriesAllowedForKids(it, kidsConfig) }.take(25)
                        }
                    }
                } else {
                    seriesBox.query().orderDesc(Series_.id).build().use { q ->
                        if (hideNonAr) {
                            q.find(0, 120).filter { shouldShowByContentFilter(it.name, true) }.take(25)
                        } else {
                            q.find(0, 25)
                        }
                    }
                }
            }.getOrDefault(emptyList())

            // 3. Instant query for top rated series
            val topRated = runCatching {
                if (isKidsMode) {
                    if (kidsAllowedRemoteIds.isNotEmpty()) {
                        seriesBox.query()
                            .`in`(Series_.remoteCategoryId, kidsAllowedRemoteIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                            .orderDesc(Series_.rating)
                            .build().use { it.find(0, 40) }
                            .filter { isSeriesAllowedForKids(it, kidsConfig) }.take(25)
                    } else {
                        seriesBox.query().orderDesc(Series_.rating).build().use { q ->
                            q.find(0, 250).filter { isSeriesAllowedForKids(it, kidsConfig) }.take(25)
                        }
                    }
                } else {
                    seriesBox.query().orderDesc(Series_.rating).build().use { q ->
                        if (hideNonAr) {
                            q.find(0, 120).filter { shouldShowByContentFilter(it.name, true) }.take(25)
                        } else {
                            q.find(0, 25)
                        }
                    }
                }
            }.getOrDefault(emptyList())

            _recentlyAddedSeries.value = recent
            _topRatedSeries.value = topRated
            enrichRecentSeriesArtwork(recent)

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
            val shelfFetchLimit = if (hideNonAr) 120L else 30L
            for (cat in targetCategories) {
                val trimmed = cat.categoryId.trim()
                val count = countsMap[trimmed] ?: countsMap[cat.categoryId] ?: 0

                if (rows.size < 25 && count > 0) {
                    val seriesInCat = runCatching {
                        seriesBox.query()
                            .equal(Series_.remoteCategoryId, cat.categoryId, StringOrder.CASE_INSENSITIVE)
                            .order(Series_.order)
                            .build().use { it.find(0, shelfFetchLimit) }
                    }.getOrDefault(emptyList())

                    val rawList = if (seriesInCat.isEmpty() && trimmed != cat.categoryId) {
                        runCatching {
                            seriesBox.query()
                                .equal(Series_.remoteCategoryId, trimmed, StringOrder.CASE_INSENSITIVE)
                                .order(Series_.order)
                                .build().use { it.find(0, shelfFetchLimit) }
                        }.getOrDefault(emptyList())
                    } else seriesInCat

                    val actualList = if (hideNonAr) {
                        rawList.filter { shouldShowByContentFilter(it.name, true) }.take(30)
                    } else rawList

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
        val hideNonAr = preferenceRepository.hideNonArContent.value
        val res = runCatching {
            seriesBox.query()
                .equal(Series_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                .order(Series_.order)
                .build().use { it.find() }
        }.getOrDefault(emptyList())

        val rawList = if (res.isEmpty() && trimmed != catId) {
            runCatching {
                seriesBox.query()
                    .equal(Series_.remoteCategoryId, trimmed, StringOrder.CASE_INSENSITIVE)
                    .order(Series_.order)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())
        } else res

        return if (hideNonAr) {
            rawList.filter { shouldShowByContentFilter(it.name, true) }
        } else rawList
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