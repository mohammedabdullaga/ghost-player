package com.eliteprime.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.domain.model.BrandKidsProfileConfig
import com.eliteprime.app.domain.model.KidsCatalogFilter
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.SearchTextNormalizer
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.Property
import io.objectbox.query.QueryCondition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val preferenceRepository: PreferenceRepository,
    private val profileRepository: ProfileRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private var searchJob: Job? = null
    private var hasAppliedInitialSearch: Boolean = false

    init {
        preferenceRepository.hideNonArContent
            .drop(1)
            .onEach {
                val current = _query.value
                if (current.trim().length >= 2) {
                    executeSearch(current.trim(), debounce = false)
                }
            }
            .launchIn(viewModelScope)

        profileRepository.activeProfile
            .map { "${it.id}:${it.isKids}" }
            .distinctUntilChanged()
            .drop(1)
            .onEach {
                val current = _query.value
                if (current.trim().length >= 2) {
                    executeSearch(current.trim(), debounce = false)
                }
            }
            .launchIn(viewModelScope)
    }

    fun applyInitialSearch(initialQuery: String?, initialFilter: SearchResultFilter) {
        if (hasAppliedInitialSearch) return
        val clean = initialQuery?.trim().orEmpty()
        if (clean.isEmpty() && initialFilter == SearchResultFilter.ALL) return
        hasAppliedInitialSearch = true

        _uiState.value = _uiState.value.copy(
            activeFilter = initialFilter,
            query = clean
        )
        if (clean.isNotEmpty()) {
            _query.value = clean
            if (clean.length >= 2) {
                executeSearch(clean, debounce = false)
            }
        }
    }

    fun onQueryChange(query: String) {
        // Guard: if the query hasn't changed, do nothing (prevents re-execution on recomposition)
        if (query == _query.value) return
        _query.value = query
        _uiState.value = _uiState.value.copy(query = query)
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.value = _uiState.value.copy(isLoading = false, channels = emptyList(), movies = emptyList(), series = emptyList())
            return
        }

        executeSearch(trimmed, debounce = true)
    }

    private fun executeSearch(trimmed: String, debounce: Boolean) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (debounce) delay(300) // Debounce search
            _uiState.value = _uiState.value.copy(isLoading = true)
            
            // Perform native ObjectBox C++ search on IO dispatcher (avoids loading full catalog into RAM)
            val results = withContext(Dispatchers.IO) {
                try {
                    val preparedQuery = SearchTextNormalizer.prepareQuery(trimmed)
                    ensureActive()
                    val live = performIntelligentSearch(
                        entityClass = LiveStream::class.java,
                        nameProperty = LiveStream_.name,
                        preparedQuery = preparedQuery,
                        baseCondition = LiveStream_.isHidden.equal(false)
                    )
                    ensureActive()
                    val movies = performIntelligentSearch(
                        entityClass = Movie::class.java,
                        nameProperty = Movie_.name,
                        preparedQuery = preparedQuery
                    )
                    ensureActive()
                    val series = performIntelligentSearch(
                        entityClass = Series::class.java,
                        nameProperty = Series_.name,
                        preparedQuery = preparedQuery
                    )
                    Triple(live, movies, series)
                } finally {
                    runCatching { boxStore.closeThreadResources() }
                }
            }

            _uiState.value = SearchUiState(
                isLoading = false,
                channels = results.first,
                movies = results.second,
                series = results.third,
                query = trimmed,
                activeFilter = _uiState.value.activeFilter
            )
        }
    }

    private fun <T> performIntelligentSearch(
        entityClass: Class<T>,
        nameProperty: Property<T>,
        preparedQuery: SearchTextNormalizer.PreparedQuery,
        baseCondition: QueryCondition<T>? = null
    ): List<T> {
        if (preparedQuery.isEmpty) return emptyList()
        val nameCondition = SearchTextNormalizer.buildObjectBoxNameCondition(nameProperty, preparedQuery)
            ?: return emptyList()
        val finalCondition = if (baseCondition != null) baseCondition.and(nameCondition) else nameCondition

        val box = boxStore.boxFor(entityClass)
        val hideNonAr = preferenceRepository.hideNonArContent.value
        val isKidsMode = profileRepository.activeProfile.value.isKids
        val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile

        // 1. Native C++ multi-variant query capped to 500 entities (fast & zero GC thrashing on TV)
        val candidates = runCatching {
            box.query(finalCondition)
                .build()
                .use { it.find(0, 500) }
        }.getOrDefault(emptyList())

        // 2. Refine with full Arabic/Latin normalization, Kids Profile allowlist, and relevance-rank
        return candidates.asSequence()
            .filter { entity ->
                val originalName = getEntityName(entity)
                (!isKidsMode || isEntityAllowedForKids(entity, kidsConfig)) &&
                    shouldShowByContentFilter(originalName, hideNonAr) &&
                    SearchTextNormalizer.matchesQuery(originalName, preparedQuery)
            }
            .map { entity ->
                val originalName = getEntityName(entity)
                val score = SearchTextNormalizer.scoreSearchMatch(originalName, preparedQuery)
                Triple(entity, score, SearchTextNormalizer.extractSearchableTitle(originalName).length)
            }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Triple<T, Int, Int>> { it.second }
                    .thenBy { it.third } // Prefer shorter cleaned title matches
                    .thenBy { getEntityName(it.first) }
            )
            .map { it.first }
            .toList()
    }

    private fun isEntityAllowedForKids(entity: Any?, kidsConfig: BrandKidsProfileConfig): Boolean = when (entity) {
        is LiveStream -> {
            if (KidsCatalogFilter.isBlockedForKids(entity.name)) false
            else {
                val catName = runCatching { entity.category.target?.categoryName }.getOrNull()
                val catId = entity.remoteCategoryId ?: runCatching { entity.category.target?.categoryId }.getOrNull()
                KidsCatalogFilter.isAllowedLiveCategory(catId, catName, kidsConfig) ||
                    (kidsConfig.normalizedLiveCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(entity.name))
            }
        }
        is Movie -> {
            if (KidsCatalogFilter.isBlockedForKids(entity.name)) false
            else {
                val catName = runCatching { entity.category.target?.categoryName }.getOrNull()
                val catId = entity.remoteCategoryId ?: runCatching { entity.category.target?.categoryId }.getOrNull()
                KidsCatalogFilter.isAllowedVodCategory(catId, catName, kidsConfig) ||
                    (kidsConfig.normalizedVodCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(entity.name))
            }
        }
        is Series -> {
            if (KidsCatalogFilter.isBlockedForKids(entity.name)) false
            else {
                val catName = runCatching { entity.category.target?.categoryName }.getOrNull()
                val catId = entity.remoteCategoryId ?: runCatching { entity.category.target?.categoryId }.getOrNull()
                KidsCatalogFilter.isAllowedSeriesCategory(catId, catName, kidsConfig) ||
                    (kidsConfig.normalizedSeriesCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(entity.name))
            }
        }
        else -> false
    }

    private fun getEntityName(entity: Any?): String {
        return when (entity) {
            is LiveStream -> entity.name
            is Movie -> entity.name
            is Series -> entity.name
            else -> ""
        }
    }

    fun setFilter(filter: SearchResultFilter) {
        _uiState.value = _uiState.value.copy(activeFilter = filter)
    }

    fun toggleFavorite(movie: Movie) {
        movie.isFavorite = !movie.isFavorite
        boxStore.boxFor(Movie::class.java).put(movie)
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_MOVIE, movie.id, movie.isFavorite)
        _uiState.value = _uiState.value.copy(
            movies = _uiState.value.movies.map { if (it.id == movie.id) movie else it }
        )
    }

    fun toggleFavorite(series: Series) {
        series.isFavorite = !series.isFavorite
        boxStore.boxFor(Series::class.java).put(series)
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_SERIES, series.id, series.isFavorite)
        _uiState.value = _uiState.value.copy(
            series = _uiState.value.series.map { if (it.id == series.id) series else it }
        )
    }

    fun toggleFavorite(channel: LiveStream) {
        channel.isFavorite = !channel.isFavorite
        boxStore.boxFor(LiveStream::class.java).put(channel)
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_LIVE, channel.id, channel.isFavorite)
        _uiState.value = _uiState.value.copy(
            channels = _uiState.value.channels.map { if (it.id == channel.id) channel else it }
        )
    }

    fun onSearchSubmitted() {
        // Handle search submission if needed
    }

    fun clearRecentQueries() {
        // Handle clearing recent queries
    }
}

data class SearchUiState(
    val isLoading: Boolean = false,
    val channels: List<LiveStream> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val series: List<Series> = emptyList(),
    val query: String = "",
    val activeFilter: SearchResultFilter = SearchResultFilter.ALL
)

enum class SearchResultFilter { ALL, MOVIES, SERIES, LIVE_TV }
