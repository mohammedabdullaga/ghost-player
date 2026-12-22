package com.eliteprime.app.ui.screens.dashboard

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.TopEuropeanClubs
import com.eliteprime.app.data.radar.SportsChannelMatcher
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.TmdbGenreResponse
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.SportsRadarRepository
import com.eliteprime.app.data.repository.TrendingMediaRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.DeviceRenderProfile
import com.google.gson.Gson
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.Box
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    private val tmdbApiService: TmdbApiService,
    private val configRepository: ConfigRepository,
    private val preferenceRepository: PreferenceRepository,
    private val xtreamRepository: XtreamRepository,
    private val trendingMediaRepository: TrendingMediaRepository,
    private val sportsRadarRepository: SportsRadarRepository,
    private val sportsChannelMatcher: SportsChannelMatcher
) : ViewModel() {

    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val trendingBox = boxStore.boxFor(TrendingCache::class.java)
    
    private val gson = Gson()

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // Preserves the last-clicked Explore-by-Brand card key across TV navigation so pressing Back
    // from BrandCatalogScreen restores focus directly onto that brand card instead of Hero Play Now.
    var lastClickedBrandKey: String? = null

    private var homeSwimlanesJob: Job? = null
    private var recentArtworkJob: Job? = null
    private var appTrendingJob: Job? = null
    private var topMatchesJob: Job? = null
    private var topMatchesBroadcasterPreWarmJob: Job? = null
    private var sportsIndexWarmupJob: Deferred<Boolean>? = null

    fun syncCatalog(onComplete: (Boolean) -> Unit = {}) {
        if (_isSyncing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams({}, {}, {})
                preferenceRepository.setLastSyncTimestamp(System.currentTimeMillis())
                sportsChannelMatcher.clearMatchResultCache()
                loadAppTrending(forceRefresh = true)
                loadTopTeamMatches(forceRefresh = true)
                withContext(Dispatchers.Main) {
                    onComplete(true)
                }
            } catch (e: Exception) {
                Log.e("DashboardVM", "Manual sync failed", e)
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    init {
        // Always observe core data (account, stats, history) regardless of mode
        observeData()

        // Always load trending — TMDB API call is lightweight
        loadTrendingFromCache()

        // Load dynamic home swimlanes (Recently Added & Xtream API Categories) + Weekly App Trending + Top European Matches
        loadHomeSwimlanes()
        loadAppTrending()
        loadTopTeamMatches()
        startTopMatchesAutoRefreshLoop()
        observeCategoryChanges()

        // One-time lightweight prune of any stale/deleted live streams from prior builds/providers
        if (!xtreamRepository.isLiveCatalogPruned()) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    xtreamRepository.ensureLiveCatalogPrunedOnce()
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w("DashboardVM", "One-time live catalog prune failed: ${e.message}")
                }
            }
        }

        // Background Silent Sync check (every 12 hours) - Delayed to prevent launch frame drops
        viewModelScope.launch(Dispatchers.IO) {
            delay(15000) // Delay by 15s to let the initial UI and animations settle
            val lastSync = preferenceRepository.getLastSyncTimestamp()
            val now = System.currentTimeMillis()
            if (now - lastSync > 12 * 60 * 60 * 1000L && lastSync > 0L) {
                Log.d("DashboardVM", "Starting background silent sync...")
                try {
                    xtreamRepository.syncCategories()
                    xtreamRepository.syncAllStreams({}, {}, {})
                    preferenceRepository.setLastSyncTimestamp(now)
                    Log.d("DashboardVM", "Silent sync completed successfully.")
                } catch (e: Exception) {
                    Log.e("DashboardVM", "Silent sync failed", e)
                }
            }
        }

        // Refresh from TMDB
        viewModelScope.launch {
            // Use TTL logic - only refresh if stale (>24h)
            fetchTrending(forceRefresh = false)
        }

        // Re-fetch on language change
        preferenceRepository.language
            .drop(1)
            .onEach { fetchTrending(forceRefresh = true) }
            .launchIn(viewModelScope)

        // Reload home swimlanes when Content Filter (hideNonArContent) changes
        preferenceRepository.hideNonArContent
            .drop(1)
            .onEach {
                loadHomeSwimlanes()
                loadAppTrending()
            }
            .launchIn(viewModelScope)
    }

    fun loadAppTrending(forceRefresh: Boolean = false) {
        appTrendingJob?.cancel()
        appTrendingJob = viewModelScope.launch(Dispatchers.IO) {
            val hideNonAr = preferenceRepository.hideNonArContent.value
            fun filterByLang(items: List<com.eliteprime.app.data.model.LocalTrendingMedia<Any>>) =
                if (hideNonAr) {
                    items.filter { entry ->
                        when (val media = entry.media) {
                            is Movie -> shouldShowByContentFilter(media.name, true)
                            is Series -> shouldShowByContentFilter(media.name, true)
                            else -> true
                        }
                    }
                } else {
                    items
                }

            // 1. Instant (<15ms) local snapshot hydration so Trending Now shows immediately on cold boot
            if (!forceRefresh && _uiState.value.appTrendingItems.isEmpty()) {
                val cachedInstant = trendingMediaRepository.getCachedLocalHomeItems(limit = 20)
                if (cachedInstant.isNotEmpty()) {
                    _uiState.update { it.copy(appTrendingItems = filterByLang(cachedInstant)) }
                }
            }

            // 2. Fresh Firestore fetch + batched ObjectBox resolution
            val resolved = trendingMediaRepository.getTopTrendingLocalHomeItems(
                limit = 20,
                forceRefresh = forceRefresh
            )
            val filtered = filterByLang(resolved)
            if (filtered.isNotEmpty() || forceRefresh || _uiState.value.appTrendingItems.isEmpty()) {
                _uiState.update { it.copy(appTrendingItems = filtered) }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeData() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                playbackHistoryRepository.getRecentlyWatched(50)
                    .map { history ->
                        history.filter { it.type != "live" && it.type != "catchup" }
                    }
                    .flowOn(Dispatchers.IO)
                    .catch { e ->
                        Log.e("DashboardVM", "Error in observeData flow", e)
                    }
                    .collect { history ->
                        _uiState.update { current ->
                            current.copy(
                                isLoading = false,
                                continueWatching = history
                            )
                        }
                    }
            } catch (e: Exception) {
                Log.e("DashboardVM", "Error in observeData coroutine", e)
            }
        }
    }

    private fun observeCategoryChanges() {
        callbackFlow {
            val subscription = boxStore.subscribe(Category::class.java)
                .observer { trySend(Unit) }
            awaitClose { subscription.cancel() }
        }
            .drop(1) // Skip initial BoxStore subscription emission (already loaded in init)
            .conflate()
            .onEach {
                loadHomeSwimlanes()
                loadAppTrending()
            }
            .launchIn(viewModelScope)
    }

    fun loadHomeSwimlanes() {
        homeSwimlanesJob?.cancel()
        homeSwimlanesJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val hideNonAr = preferenceRepository.hideNonArContent.value

                // Lightweight Home: only Recently Added (Movies + Series); dynamic category rows live in Movies/Series tabs.
                val recentMovies = runCatching {
                    movieBox.query().orderDesc(Movie_.id).build().use { q ->
                        if (hideNonAr) {
                            q.find(0, 80).filter { shouldShowByContentFilter(it.name, true) }.take(15)
                        } else {
                            q.find(0, 15)
                        }
                    }
                }.getOrDefault(emptyList())

                val recentSeries = runCatching {
                    seriesBox.query().orderDesc(Series_.id).build().use { q ->
                        if (hideNonAr) {
                            q.find(0, 80).filter { shouldShowByContentFilter(it.name, true) }.take(15)
                        } else {
                            q.find(0, 15)
                        }
                    }
                }.getOrDefault(emptyList())

                val combinedRecent = (recentMovies + recentSeries).sortedByDescending { item ->
                    when (item) {
                        is Movie -> item.id
                        is Series -> item.id
                        else -> 0L
                    }
                }.take(20)

                _uiState.update {
                    it.copy(
                        recentlyAdded = combinedRecent,
                        categoryRows = emptyList()
                    )
                }

                enrichHomeRecentlyAddedArtwork(recentMovies, recentSeries)
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private fun enrichHomeRecentlyAddedArtwork(
        recentMovies: List<Movie>,
        recentSeries: List<Series>
    ) {
        recentArtworkJob?.cancel()
        if (recentMovies.isEmpty() && recentSeries.isEmpty()) return
        recentArtworkJob = viewModelScope.launch(Dispatchers.IO) {
            launch {
                xtreamRepository.enrichRecentMoviesArtwork(recentMovies) { updatedMovie ->
                    _uiState.update { state ->
                        val updatedRecent = state.recentlyAdded.map { item ->
                            if (item is Movie && item.id == updatedMovie.id) updatedMovie else item
                        }
                        state.copy(recentlyAdded = updatedRecent)
                    }
                }
            }
            launch {
                xtreamRepository.enrichRecentSeriesArtwork(recentSeries) { updatedSeries ->
                    _uiState.update { state ->
                        val updatedRecent = state.recentlyAdded.map { item ->
                            if (item is Series && item.id == updatedSeries.id) updatedSeries else item
                        }
                        state.copy(recentlyAdded = updatedRecent)
                    }
                }
            }
        }
    }

    private fun loadTrendingFromCache() {
        viewModelScope.launch(Dispatchers.IO) {
            val allCached = trendingBox.all
            val cachedMovies = allCached.filter { it.type == "movie" }
            val cachedSeries = allCached.filter { it.type == "tv" }
            
            if (cachedMovies.isNotEmpty() || cachedSeries.isNotEmpty()) {
                Log.d("DashboardVM", "Instant load: Using Trending Cache (${cachedMovies.size} M, ${cachedSeries.size} S)")
                
                // Batch fetch local matches to avoid 40 sequential queries
                val movieTitles = cachedMovies.map { it.title }
                val seriesTitles = cachedSeries.map { it.title }
                
                val localMovies = if (movieTitles.isNotEmpty()) {
                    runCatching {
                        val qb = movieBox.query()
                        movieTitles.forEachIndexed { index, title ->
                            qb.equal(Movie_.name, title, StringOrder.CASE_INSENSITIVE)
                            if (index < movieTitles.size - 1) qb.or()
                        }
                        qb.build().use { it.find() }
                    }.getOrDefault(emptyList())
                } else emptyList<Movie>()

                val localSeries = if (seriesTitles.isNotEmpty()) {
                    runCatching {
                        val qb = seriesBox.query()
                        seriesTitles.forEachIndexed { index, title ->
                            qb.equal(Series_.name, title, StringOrder.CASE_INSENSITIVE)
                            if (index < seriesTitles.size - 1) qb.or()
                        }
                        qb.build().use { it.find() }
                    }.getOrDefault(emptyList())
                } else emptyList<Series>()
                
                val localMovieMap = localMovies.associateBy { it.name.lowercase() }
                val localSeriesMap = localSeries.associateBy { it.name.lowercase() }

                // Move CPU intensive Gson parsing to Default dispatcher
                val (tMovies, tSeries) = withContext(Dispatchers.Default) {
                    val moviesList = cachedMovies.map { cache ->
                        val gIds: List<Int> = runCatching {
                            gson.fromJson(cache.genreIdsJson, Array<Int>::class.java)?.toList()
                        }.getOrNull().orEmpty()
                        val gNames: List<String> = runCatching {
                            gson.fromJson(cache.genreNamesJson, Array<String>::class.java)?.toList()
                        }.getOrNull().orEmpty()
                        val matched: Movie? = localMovieMap[cache.title.lowercase()]
                        TrendingItem<Movie>(cache.tmdbId, cache.title, cache.overview, cache.posterUrl, cache.backdropUrl, cache.releaseDate, cache.voteAverage, gIds, gNames, matched)
                    }
                    val seriesList = cachedSeries.map { cache ->
                        val gIds: List<Int> = runCatching {
                            gson.fromJson(cache.genreIdsJson, Array<Int>::class.java)?.toList()
                        }.getOrNull().orEmpty()
                        val gNames: List<String> = runCatching {
                            gson.fromJson(cache.genreNamesJson, Array<String>::class.java)?.toList()
                        }.getOrNull().orEmpty()
                        val matched: Series? = localSeriesMap[cache.title.lowercase()]
                        TrendingItem<Series>(cache.tmdbId, cache.title, cache.overview, cache.posterUrl, cache.backdropUrl, cache.releaseDate, cache.voteAverage, gIds, gNames, matched)
                    }
                    moviesList to seriesList
                }
                
                _uiState.update { it.copy(
                    trendingMovies = tMovies,
                    trendingSeries = tSeries,
                    isTrendingLoading = false
                ) }
            } else {
                // No trending cache yet — clear loading flag so UI shows fallback,
                // then fetch from TMDB will populate it.
                _uiState.update { it.copy(isTrendingLoading = false) }
            }
        }
    }

    private fun fetchTrending(forceRefresh: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            // Staggered Dashboard Init: Allow first frame to render from cache first
            delay(1500)
            
            // Fallback hardcoded key in case config endpoint is slow or unreachable
            val HARDCODED_KEY = "77db3c693088e47469e0df1feebb4a4c"
            
            val allCached = trendingBox.all
            val lastUpdate = allCached.firstOrNull()?.lastUpdated ?: 0L
            val now = System.currentTimeMillis()
            val twentyFourHours = 24 * 60 * 60 * 1000L
            
            if (!forceRefresh && (now - lastUpdate < twentyFourHours) && lastUpdate > 0) {
                Log.d("DashboardVM", "Trending cache is fresh. Skipping TMDB call.")
                _uiState.update { it.copy(isTrendingLoading = false) }
                return@launch
            }

            _uiState.update { it.copy(isTrendingLoading = true) }
            
            var apiKey = configRepository.getTmdbApiKey()
            if (apiKey == null) {
                configRepository.fetchConfig()
                apiKey = configRepository.getTmdbApiKey()
            }
            
            // Fallback hardcoded key if config endpoint doesn't provide one.
            // This ensures trending always works even on a fresh install with no config.
            if (apiKey == null) {
                apiKey = HARDCODED_KEY
                Log.d("DashboardVM", "Using hardcoded TMDB key as fallback")
            }
            
            val langAr = "ar"
            val langEn = "en"

            try {
                // Cached Genre Mapping logic
                val movieGenres = getOrFetchGenres("movie", apiKey, langEn)
                val tvGenres = getOrFetchGenres("tv", apiKey, langEn)

                val movieRespAr = tmdbApiService.getTrendingMovies(apiKey, langAr)
                val movieRespEn = tmdbApiService.getTrendingMovies(apiKey, langEn)
                
                val movieEnMap = movieRespEn.results.associateBy { it.id }

                // Parallel Parsing Optimization: Move heavy mapping to Default dispatcher
                val trendingMovies = withContext(Dispatchers.Default) {
                    movieRespAr.results.map { resultAr ->
                        val resultEn = movieEnMap[resultAr.id]
                        val displayTitle = resultEn?.title ?: resultAr.title ?: ""
                        val originalTitle = resultAr.original_title ?: ""
                        
                        var matched = runCatching {
                            movieBox.query()
                                .equal(Movie_.name, displayTitle, StringOrder.CASE_INSENSITIVE)
                                .build()
                                .use { it.findFirst() }
                        }.getOrNull()
                        
                        if (matched == null && resultAr.title != null) {
                            matched = runCatching {
                                movieBox.query()
                                    .equal(Movie_.name, resultAr.title!!, StringOrder.CASE_INSENSITIVE)
                                    .build()
                                    .use { it.findFirst() }
                            }.getOrNull()
                        }

                        if (matched == null && originalTitle.isNotBlank()) {
                            matched = runCatching {
                                movieBox.query()
                                    .contains(Movie_.name, originalTitle.lowercase(), StringOrder.CASE_INSENSITIVE)
                                    .build()
                                    .use { it.findFirst() }
                            }.getOrNull()
                        }

                        val resolvedOverview = resultAr.overview?.takeIf { it.isNotBlank() }
                            ?: resultEn?.overview?.takeIf { it.isNotBlank() }
                            ?: matched?.plot
                            ?: ""
                        val resolvedGenres = resultAr.genre_ids.mapNotNull { movieGenres[it] }
                        val resolvedBackdrop = (resultEn?.backdrop_path ?: resultAr.backdrop_path)
                            ?.let { "https://image.tmdb.org/t/p/w1280$it" }
                        val resolvedReleaseDate = resultAr.release_date?.takeIf { it.isNotBlank() }
                            ?: resultEn?.release_date?.takeIf { it.isNotBlank() }
                        val resolvedRating = resultAr.vote_average.takeIf { it > 0.0 }
                            ?: resultEn?.vote_average?.takeIf { it > 0.0 }
                            ?: 0.0

                        matched?.apply {
                            var changed = false
                            if (tmdbId == 0L && resultAr.id > 0) {
                                tmdbId = resultAr.id.toLong()
                                changed = true
                            }
                            if (resolvedBackdrop != null && backdropUrl != resolvedBackdrop) {
                                backdropUrl = resolvedBackdrop
                                changed = true
                            }
                            if (plot.isNullOrBlank() && resolvedOverview.isNotBlank()) {
                                plot = resolvedOverview
                                changed = true
                            }
                            if (genre.isNullOrBlank() && resolvedGenres.isNotEmpty()) {
                                genre = resolvedGenres.joinToString(", ")
                                changed = true
                            }
                            if (rating <= 0.0 && resolvedRating > 0.0) {
                                rating = resolvedRating
                                changed = true
                            }
                            if (releaseDate.isNullOrBlank() && !resolvedReleaseDate.isNullOrBlank()) {
                                releaseDate = resolvedReleaseDate
                                changed = true
                            }
                            if (changed) {
                                movieBox.put(this)
                            }
                        }

                        TrendingItem<Movie>(
                            tmdbId = resultAr.id,
                            title = displayTitle,
                            overview = resolvedOverview,
                            posterUrl = (resultEn?.poster_path ?: resultAr.poster_path)?.let { "https://image.tmdb.org/t/p/w500$it" },
                            backdropUrl = resolvedBackdrop,
                            releaseDate = resolvedReleaseDate,
                            voteAverage = resolvedRating,
                            genreIds = resultAr.genre_ids,
                            genres = resolvedGenres,
                            localMatch = matched
                        )
                    }.distinctBy { it.tmdbId }.take(20)
                }

                val seriesRespAr = tmdbApiService.getTrendingTv(apiKey, langAr)
                val seriesRespEn = tmdbApiService.getTrendingTv(apiKey, langEn)
                val seriesEnMap = seriesRespEn.results.associateBy { it.id }

                val trendingSeries = withContext(Dispatchers.Default) {
                    seriesRespAr.results.map { resultAr ->
                        val resultEn = seriesEnMap[resultAr.id]
                        val displayName = resultEn?.name ?: resultAr.name ?: ""
                        val originalName = resultAr.original_name ?: ""

                        var matched = runCatching {
                            seriesBox.query()
                                .equal(Series_.name, displayName, StringOrder.CASE_INSENSITIVE)
                                .build()
                                .use { it.findFirst() }
                        }.getOrNull()

                        if (matched == null && resultAr.name != null) {
                            matched = runCatching {
                                seriesBox.query()
                                    .equal(Series_.name, resultAr.name!!, StringOrder.CASE_INSENSITIVE)
                                    .build()
                                    .use { it.findFirst() }
                            }.getOrNull()
                        }

                        if (matched == null && originalName.isNotBlank()) {
                            matched = runCatching {
                                seriesBox.query()
                                    .contains(Series_.name, originalName.lowercase(), StringOrder.CASE_INSENSITIVE)
                                    .build()
                                    .use { it.findFirst() }
                            }.getOrNull()
                        }
                        
                        matched?.apply {
                            if (resultEn?.backdrop_path != null) {
                                val newBackdrop = "https://image.tmdb.org/t/p/w1280${resultEn.backdrop_path}"
                                if (backdropUrl != newBackdrop) {
                                    backdropUrl = newBackdrop
                                    seriesBox.put(this)
                                }
                            }
                        }

                        TrendingItem<Series>(
                            tmdbId = resultAr.id,
                            title = displayName,
                            overview = resultAr.overview?.takeIf { it.isNotBlank() } ?: matched?.plot ?: "",
                            posterUrl = (resultEn?.poster_path ?: resultAr.poster_path)?.let { "https://image.tmdb.org/t/p/w500$it" },
                            backdropUrl = (resultEn?.backdrop_path ?: resultAr.backdrop_path)?.let { "https://image.tmdb.org/t/p/w1280$it" },
                            releaseDate = resultAr.first_air_date,
                            voteAverage = resultAr.vote_average,
                            genreIds = resultAr.genre_ids,
                            genres = resultAr.genre_ids.mapNotNull { tvGenres[it] },
                            localMatch = matched
                        )
                    }.distinctBy { it.tmdbId }.take(20)
                }

                boxStore.runInTx {
                    trendingBox.removeAll()
                    val toCache = mutableListOf<TrendingCache>()
                    trendingMovies.forEach { toCache.add(it.toCacheEntity("movie", now)) }
                    trendingSeries.forEach { toCache.add(it.toCacheEntity("tv", now)) }
                    trendingBox.put(toCache)
                }

                _uiState.update { it.copy(
                    trendingMovies = trendingMovies,
                    trendingSeries = trendingSeries,
                    isTrendingLoading = false
                ) }
            } catch (e: Exception) {
                Log.e("DashboardVM", "Trending fetch failed", e)
                _uiState.update { it.copy(isTrendingLoading = false) }
            }
        }
    }

    private suspend fun getOrFetchGenres(type: String, apiKey: String, lang: String): Map<Int, String> {
        val cached = preferenceRepository.getCachedGenres(type)
        if (cached != null) {
            try {
                val genreList = gson.fromJson(cached, TmdbGenreResponse::class.java)
                return genreList.genres.associate { it.id to it.name }
            } catch (e: Exception) {
                Log.e("DashboardVM", "Failed to parse cached genres", e)
            }
        }

        val remoteGenres = if (type == "movie") {
            tmdbApiService.getMovieGenres(apiKey, lang).genres
        } else {
            tmdbApiService.getTvGenres(apiKey, lang).genres
        }
        
        if (remoteGenres.isNotEmpty()) {
            val wrapper = TmdbGenreResponse(remoteGenres)
            preferenceRepository.setCachedGenres(type, gson.toJson(wrapper))
        }
        
        return remoteGenres.associate { it.id to it.name }
    }

    private fun TrendingItem<*>.toCacheEntity(type: String, timestamp: Long): TrendingCache {
        return TrendingCache(
            type = type,
            tmdbId = tmdbId,
            title = title,
            overview = overview,
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            releaseDate = releaseDate,
            voteAverage = voteAverage,
            genreIdsJson = gson.toJson(genreIds),
            genreNamesJson = gson.toJson(genres),
            lastUpdated = timestamp
        )
    }

    fun removeFromHistory(history: PlaybackHistory) {
        viewModelScope.launch {
            playbackHistoryRepository.deleteHistory(
                streamId = history.streamId,
                type = history.type,
                providerId = history.providerId
            )
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            playbackHistoryRepository.clearAll()
        }
    }

    fun toggleFavorite(movie: Movie) {
        movie.isFavorite = !movie.isFavorite
        movieBox.put(movie)
    }

    fun toggleFavorite(series: Series) {
        series.isFavorite = !series.isFavorite
        seriesBox.put(series)
    }

    fun loadTopTeamMatches(forceRefresh: Boolean = false) {
        topMatchesJob?.cancel()
        topMatchesJob = viewModelScope.launch {
            if (!forceRefresh) {
                val cached = sportsRadarRepository.getCachedMatchesIfFresh()
                if (cached != null) {
                    val topMatches = TopEuropeanClubs.filterHomeMatches(cached.matches, limit = 20)
                    _uiState.update { it.copy(topTeamMatches = topMatches) }
                    scheduleTopMatchesBroadcasterPreWarm(topMatches)
                    return@launch
                }
                // Let Home's first frame and Hero/Brand cards settle before starting Radar network I/O
                delay(600)
            }
            val result = try {
                sportsRadarRepository.getTodayMatches(forceRefresh = forceRefresh)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("DashboardVM", "Failed to load top team matches", e)
                null
            } ?: return@launch

            val topMatches = TopEuropeanClubs.filterHomeMatches(result.matches, limit = 20)
            _uiState.update { it.copy(topTeamMatches = topMatches) }
            scheduleTopMatchesBroadcasterPreWarm(topMatches)
        }
    }

    private fun startTopMatchesAutoRefreshLoop() {
        viewModelScope.launch {
            while (true) {
                val intervalMs = SportsRadarRepository.activeScoreRefreshIntervalMs()
                delay(intervalMs)
                val result = try {
                    sportsRadarRepository.getTodayMatches(forceRefresh = false)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                } ?: continue
                if (result.matches.isNotEmpty()) {
                    val topMatches = TopEuropeanClubs.filterHomeMatches(result.matches, limit = 20)
                    _uiState.update { it.copy(topTeamMatches = topMatches) }
                }
            }
        }
    }

    private fun scheduleTopMatchesBroadcasterPreWarm(matches: List<RadarMatch>) {
        if (matches.isEmpty()) return
        topMatchesBroadcasterPreWarmJob?.cancel()
        topMatchesBroadcasterPreWarmJob = viewModelScope.launch {
            sportsRadarRepository.preWarmBroadcasters(matches, maxMatches = 12)
        }
    }

    private fun ensureSportsChannelIndexWarmAsync(): Deferred<Boolean> {
        val currentJob = sportsIndexWarmupJob
        if (currentJob != null && currentJob.isActive) {
            return currentJob
        }
        val newJob = viewModelScope.async(Dispatchers.IO) {
            xtreamRepository.ensureLiveCatalogPrunedOnce()
            val liveStreams = readAllLiveStreams()
            if (liveStreams.isEmpty()) return@async false
            if (sportsChannelMatcher.isIndexWarm() && sportsChannelMatcher.indexedPlaylistSize == liveStreams.size) {
                return@async true
            }
            withContext(Dispatchers.Default) {
                sportsChannelMatcher.warmSportsIndex(liveStreams)
            }
            sportsChannelMatcher.isIndexWarm()
        }
        sportsIndexWarmupJob = newJob
        return newJob
    }

    private fun readActiveLiveCategoryIds(): Set<String> {
        return runCatching {
            boxStore.boxFor(Category::class.java).query()
                .equal(Category_.type, "live", StringOrder.CASE_INSENSITIVE)
                .build().use { q ->
                    q.find().mapNotNull { it.categoryId.trim().takeIf(String::isNotEmpty) }.toHashSet()
                }
        }.getOrDefault(emptySet())
    }

    private suspend fun readAllLiveStreams(): List<LiveStream> = withContext(Dispatchers.IO) {
        try {
            val activeCategoryIds = readActiveLiveCategoryIds()
            val all = runCatching { boxStore.boxFor(LiveStream::class.java).all }.getOrDefault(emptyList())
            if (activeCategoryIds.isEmpty()) {
                all
            } else {
                val filtered = all.filter { stream ->
                    val catId = stream.remoteCategoryId?.trim()
                    !catId.isNullOrEmpty() && catId in activeCategoryIds
                }
                filtered.ifEmpty { all }
            }
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    private suspend fun readLiveStreamsByIds(ids: Collection<Long>): Map<Long, LiveStream> = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext emptyMap()
        try {
            val activeCategoryIds = readActiveLiveCategoryIds()
            runCatching {
                boxStore.boxFor(LiveStream::class.java)
                    .get(ids)
                    .filterNotNull()
                    .filter { stream ->
                        if (activeCategoryIds.isEmpty()) true
                        else {
                            val catId = stream.remoteCategoryId?.trim()
                            !catId.isNullOrEmpty() && catId in activeCategoryIds
                        }
                    }
                    .associateBy { it.id }
            }.getOrDefault(emptyMap())
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }

    private suspend fun tryHydrateFromSharedChannelGroups(
        eventId: String,
        groups: List<com.eliteprime.app.data.model.CachedMatchedChannelGroup>?
    ): List<com.eliteprime.app.data.model.MatchedRadarChannel> {
        if (groups.isNullOrEmpty()) return emptyList()
        val allIds = LinkedHashSet<Long>(groups.size * 4)
        for (group in groups) {
            if (group.primaryStreamId > 0L) allIds.add(group.primaryStreamId)
            for (vid in group.variantStreamIds) {
                if (vid > 0L) allIds.add(vid)
            }
        }
        if (allIds.isEmpty()) return emptyList()
        val streamById = readLiveStreamsByIds(allIds)
        if (streamById.isEmpty()) return emptyList()
        val hydrated = sportsChannelMatcher.hydrateCachedChannelGroups(groups, streamById)
        if (hydrated.isNotEmpty()) {
            sportsChannelMatcher.putHydratedEventResult(eventId, hydrated)
        }
        return hydrated
    }

    fun onMatchClicked(match: RadarMatch) {
        // Finished matches show goal scorers + goal minutes instead of live TV channels
        if (match.status == RadarMatchStatus.FINISHED) {
            _uiState.update {
                it.copy(
                    selectedMatch = match,
                    isLoadingMatchChannels = false,
                    matchedMatchChannels = emptyList(),
                    isLoadingMatchGoals = true,
                    matchGoals = emptyList()
                )
            }
            viewModelScope.launch {
                val goals = sportsRadarRepository.getMatchGoalTimeline(match.idEvent)
                _uiState.update { state ->
                    if (state.selectedMatch?.idEvent == match.idEvent) {
                        state.copy(
                            isLoadingMatchGoals = false,
                            matchGoals = goals
                        )
                    } else {
                        state
                    }
                }
            }
            return
        }

        // Hydrate from 0ms broadcaster memory map if background pre-warm already populated it
        val hydratedMatch = if (match.tvChannels.isEmpty() && match.idEvent.isNotBlank()) {
            val cachedTv = sportsRadarRepository.getCachedBroadcastersOrNull(match.idEvent)
            if (!cachedTv.isNullOrEmpty()) match.copy(tvChannels = cachedTv) else match
        } else {
            match
        }

        // 0ms fast path: already matched or hydrated for this event (only once live catalog is pruned)
        if (xtreamRepository.isLiveCatalogPruned()) {
            val instantHit = sportsChannelMatcher.getCachedMatchResult(hydratedMatch)
            if (instantHit != null) {
                _uiState.update {
                    it.copy(
                        selectedMatch = hydratedMatch,
                        isLoadingMatchChannels = false,
                        matchedMatchChannels = instantHit,
                        isLoadingMatchGoals = false,
                        matchGoals = emptyList()
                    )
                }
                return
            }

            if (hydratedMatch.tvChannels.isNotEmpty() && sportsChannelMatcher.isIndexWarm()) {
                val matched = sportsChannelMatcher.matchChannelsUsingWarmIndex(hydratedMatch).orEmpty()
                if (matched.isNotEmpty() && hydratedMatch.idEvent.isNotBlank()) {
                    sportsRadarRepository.saveMatchedChannelGroupsToFirestoreAsync(
                        hydratedMatch.idEvent,
                        sportsChannelMatcher.toCachedChannelGroups(matched)
                    )
                }
                _uiState.update {
                    it.copy(
                        selectedMatch = hydratedMatch,
                        isLoadingMatchChannels = false,
                        matchedMatchChannels = matched,
                        isLoadingMatchGoals = false,
                        matchGoals = emptyList()
                    )
                }
                return
            }
        }

        _uiState.update {
            it.copy(
                selectedMatch = hydratedMatch,
                isLoadingMatchChannels = true,
                matchedMatchChannels = emptyList(),
                isLoadingMatchGoals = false,
                matchGoals = emptyList()
            )
        }

        viewModelScope.launch {
            val eventId = hydratedMatch.idEvent.trim()

            // Fast shared-cache path (~1ms RAM / ~80ms Firestore + <1ms ObjectBox PK lookup):
            // skips full-playlist scan & regex indexing completely for all users after the first!
            if (eventId.isNotEmpty()) {
                val preWarmedGroups = sportsRadarRepository.getCachedMatchedChannelGroupsOrNull(eventId)
                    ?: sportsRadarRepository.fetchMatchedChannelGroups(eventId)
                val hydratedFromCache = tryHydrateFromSharedChannelGroups(eventId, preWarmedGroups)
                if (hydratedFromCache.isNotEmpty()) {
                    _uiState.update { state ->
                        if (state.selectedMatch?.idEvent == hydratedMatch.idEvent) {
                            state.copy(
                                selectedMatch = hydratedMatch,
                                isLoadingMatchChannels = false,
                                matchedMatchChannels = hydratedFromCache
                            )
                        } else {
                            state
                        }
                    }
                    return@launch
                }
            }

            // First-user cache miss (or different playlist): resolve broadcasters + optimized local index in parallel
            val indexDeferred = ensureSportsChannelIndexWarmAsync()
            val broadcastersDeferred = async {
                sportsRadarRepository.ensureBroadcastersLoaded(hydratedMatch)
            }

            val enrichedMatch = broadcastersDeferred.await()
            val indexReady = indexDeferred.await()

            val matched = if (indexReady && enrichedMatch.tvChannels.isNotEmpty()) {
                withContext(Dispatchers.Default) {
                    sportsChannelMatcher.matchChannelsUsingWarmIndex(enrichedMatch).orEmpty()
                }
            } else {
                emptyList()
            }

            // Push matched channel IDs to shared Firestore cache so every other user opens in <100ms
            if (matched.isNotEmpty() && eventId.isNotEmpty()) {
                sportsChannelMatcher.putHydratedEventResult(eventId, matched)
                sportsRadarRepository.saveMatchedChannelGroupsToFirestoreAsync(
                    eventId,
                    sportsChannelMatcher.toCachedChannelGroups(matched)
                )
            }

            _uiState.update { state ->
                val updatedTopMatches = if (enrichedMatch.tvChannels.isNotEmpty() && match.tvChannels.isEmpty()) {
                    state.topTeamMatches.map { if (it.idEvent == enrichedMatch.idEvent) enrichedMatch else it }
                } else {
                    state.topTeamMatches
                }
                if (state.selectedMatch?.idEvent == hydratedMatch.idEvent) {
                    state.copy(
                        topTeamMatches = updatedTopMatches,
                        selectedMatch = enrichedMatch,
                        isLoadingMatchChannels = false,
                        matchedMatchChannels = matched
                    )
                } else {
                    state.copy(topTeamMatches = updatedTopMatches)
                }
            }
        }
    }

    fun dismissMatchChannelsDialog() {
        _uiState.update {
            it.copy(
                selectedMatch = null,
                isLoadingMatchChannels = false,
                matchedMatchChannels = emptyList(),
                isLoadingMatchGoals = false,
                matchGoals = emptyList()
            )
        }
    }
}
