package com.eliteprime.app.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.SearchTextNormalizer
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val preferenceRepository: PreferenceRepository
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
            
            // Perform search in background
            val results = withContext(Dispatchers.Default) {
                val preparedQuery = SearchTextNormalizer.prepareQuery(trimmed)
                val live = performIntelligentSearch(LiveStream::class.java, preparedQuery)
                val movies = performIntelligentSearch(Movie::class.java, preparedQuery)
                val series = performIntelligentSearch(Series::class.java, preparedQuery)
                Triple(live, movies, series)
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
        preparedQuery: SearchTextNormalizer.PreparedQuery
    ): List<T> {
        if (preparedQuery.isEmpty) return emptyList()
        val box = boxStore.boxFor(entityClass)
        val hideNonAr = preferenceRepository.hideNonArContent.value

        val allEntities = runCatching { box.all }.getOrDefault(emptyList())

        // Fast Arabic/Latin-normalized filter first, then relevance-score only matched entries
        return allEntities.asSequence()
            .filter { entity ->
                if (entity is LiveStream && entity.isHidden) return@filter false
                val originalName = getEntityName(entity)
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
            .take(500)
            .map { it.first }
            .toList()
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
        _uiState.value = _uiState.value.copy(
            movies = _uiState.value.movies.map { if (it.id == movie.id) movie else it }
        )
    }

    fun toggleFavorite(series: Series) {
        series.isFavorite = !series.isFavorite
        boxStore.boxFor(Series::class.java).put(series)
        _uiState.value = _uiState.value.copy(
            series = _uiState.value.series.map { if (it.id == series.id) series else it }
        )
    }

    fun toggleFavorite(channel: LiveStream) {
        channel.isFavorite = !channel.isFavorite
        boxStore.boxFor(LiveStream::class.java).put(channel)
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
