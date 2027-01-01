package com.eliteprime.app.ui.screens.movies

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.R
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.model.LocalTrendingMedia
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.TheIntroDbRepository
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.data.repository.TrendingMediaRepository
import com.eliteprime.app.data.repository.VodBrandRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.BrandKidsProfileConfig
import com.eliteprime.app.domain.model.KidsCatalogFilter
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.ui.tv.screens.cleanStreamName
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.HeroLanguagePrioritizer
import com.eliteprime.app.util.SearchTextNormalizer
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.query.QueryBuilder
import io.objectbox.query.QueryBuilder.StringOrder
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class MovieCategoryRow(
    val categoryId: String,
    val categoryName: String,
    val itemCount: Int = 0,
    val items: List<Movie> = emptyList()
)

@HiltViewModel
class MovieViewModel @Inject constructor(
    application: Application,
    private val boxStore: BoxStore,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    val globalPlayerState: GlobalPlayerState,
    private val savedHandle: SavedStateHandle,
    private val xtreamRepository: XtreamRepository,
    private val preferenceRepository: PreferenceRepository,
    private val trendingMediaRepository: TrendingMediaRepository,
    private val tmdbApiService: TmdbApiService,
    private val configRepository: ConfigRepository,
    private val vodBrandRepository: VodBrandRepository,
    private val tmdbLogoRepository: TmdbLogoRepository,
    private val profileRepository: ProfileRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository
) : AndroidViewModel(application) {

    private val _heroLogoUrls = MutableStateFlow<Map<Long, String?>>(emptyMap())
    val heroLogoUrls: StateFlow<Map<Long, String?>> = _heroLogoUrls.asStateFlow()
    private val inFlightHeroLogoIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())

    fun resolveHeroLogo(movieId: Long, rawTitle: String, knownTmdbId: Int? = null) {
        if (movieId <= 0L) return
        if (_heroLogoUrls.value.containsKey(movieId)) return
        if (!inFlightHeroLogoIds.add(movieId)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = tmdbLogoRepository.resolveLogoForMedia(
                    streamId = movieId,
                    rawTitle = rawTitle,
                    isSeries = false,
                    knownTmdbId = knownTmdbId
                )
                _heroLogoUrls.update { it + (movieId to url) }
            } finally {
                inFlightHeroLogoIds.remove(movieId)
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
                loadTrendingMovies(forceRefresh = true)
                loadVodBrandCounts()
                withContext(Dispatchers.Main) {
                    onComplete(true)
                }
            } catch (e: Exception) {
                Log.e("MovieVM", "Sync failed", e)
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
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val trendingBox = boxStore.boxFor(TrendingCache::class.java)
    private val gson = Gson()
    @Volatile
    private var cachedMovieGenres: Map<Int, String> = emptyMap()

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

    // Preserves which VOD brand card the user entered so TV focus restores cleanly on Back
    private val _pendingReturnBrandId = MutableStateFlow<String?>(savedHandle["returnBrandId"])
    val pendingReturnBrandId: StateFlow<String?> = _pendingReturnBrandId.asStateFlow()

    fun recordSelectedBrand(brandId: String) {
        _pendingReturnBrandId.value = brandId
        savedHandle["returnBrandId"] = brandId
    }

    fun clearPendingReturnBrand() {
        _pendingReturnBrandId.value = null
        savedHandle["returnBrandId"] = null
    }

    private val _recentlyAddedMovies = MutableStateFlow<List<Movie>>(emptyList())
    val recentlyAddedMovies: StateFlow<List<Movie>> = _recentlyAddedMovies.asStateFlow()

    private val _topRatedMovies = MutableStateFlow<List<Movie>>(emptyList())
    val topRatedMovies: StateFlow<List<Movie>> = _topRatedMovies.asStateFlow()

    private val _heroMovies = MutableStateFlow<List<Movie>>(emptyList())
    val heroMovies: StateFlow<List<Movie>> = _heroMovies.asStateFlow()

    private val _movieCategoryRows = MutableStateFlow<List<MovieCategoryRow>>(emptyList())
    val movieCategoryRows: StateFlow<List<MovieCategoryRow>> = _movieCategoryRows.asStateFlow()

    private val _continueWatchingMovies = MutableStateFlow<List<PlaybackHistory>>(emptyList())
    val continueWatchingMovies: StateFlow<List<PlaybackHistory>> = _continueWatchingMovies.asStateFlow()

    private val _trendingOnAppMovies = MutableStateFlow<List<LocalTrendingMedia<Movie>>>(emptyList())
    val trendingOnAppMovies: StateFlow<List<LocalTrendingMedia<Movie>>> = _trendingOnAppMovies.asStateFlow()

    private val _vodBrandCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val vodBrandCounts: StateFlow<Map<String, Int>> = _vodBrandCounts.asStateFlow()

    private var shelvesJob: Job? = null
    private var trendingMoviesJob: Job? = null
    private var vodBrandCountsJob: Job? = null
    private var heroEnrichmentJob: Job? = null
    private var recentArtworkJob: Job? = null

    init {
        loadMovieShelves()
        loadTrendingMovies()
        loadVodBrandCounts()
        observeCategoryChanges()
        observeMovieUpdates()
        observeMovieHistory()

        preferenceRepository.hideNonArContent
            .drop(1)
            .onEach {
                loadedCountIds.clear()
                _categoryCounts.value = emptyMap()
                loadMovieShelves(forceRefresh = true)
                loadTrendingMovies()
            }
            .launchIn(viewModelScope)

        profileRepository.activeProfile
            .map { "${it.id}:${it.isKids}:${it.favoriteMovieIds.size}" }
            .distinctUntilChanged()
            .drop(1)
            .onEach {
                loadedCountIds.clear()
                _categoryCounts.value = emptyMap()
                loadMovieShelves(forceRefresh = true)
                loadTrendingMovies()
            }
            .launchIn(viewModelScope)
    }

    private fun isMovieAllowedForKids(movie: Movie, kidsConfig: BrandKidsProfileConfig): Boolean {
        if (KidsCatalogFilter.isBlockedForKids(movie.name)) return false
        val catName = runCatching { movie.category.target?.categoryName }.getOrNull()
        val catId = movie.remoteCategoryId ?: runCatching { movie.category.target?.categoryId }.getOrNull()
        return KidsCatalogFilter.isAllowedVodCategory(catId, catName, kidsConfig) ||
            (kidsConfig.normalizedVodCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(movie.name))
    }

    fun loadVodBrandCounts() {
        vodBrandCountsJob?.cancel()
        vodBrandCountsJob = viewModelScope.launch(Dispatchers.IO) {
            _vodBrandCounts.value = vodBrandRepository.getBrandMovieCounts()
        }
    }

    fun loadTrendingMovies(forceRefresh: Boolean = false) {
        trendingMoviesJob?.cancel()
        trendingMoviesJob = viewModelScope.launch(Dispatchers.IO) {
            val hideNonAr = preferenceRepository.hideNonArContent.value
            val isKids = profileRepository.activeProfile.value.isKids
            val kidsConfig = cloudflareConfigRepository.currentConfig().kidsProfile
            val movies = trendingMediaRepository.getTopTrendingLocalMovies(
                limit = 20,
                forceRefresh = forceRefresh
            )
            val filtered = movies
                .let { list -> if (hideNonAr) list.filter { shouldShowByContentFilter(it.media.name, true) } else list }
                .let { list -> if (isKids) list.filter { isMovieAllowedForKids(it.media, kidsConfig) } else list }
            _trendingOnAppMovies.value = filtered
            if (_heroMovies.value.size < 10 && (_recentlyAddedMovies.value.isNotEmpty() || filtered.isNotEmpty())) {
                enrichMovieHeroPool(_recentlyAddedMovies.value, _topRatedMovies.value, hideNonAr)
            }
        }
    }

    private fun isMovieHeroEnriched(movie: Movie): Boolean {
        val hasArtwork = !movie.backdropUrl.isNullOrBlank() || !movie.streamIcon.isNullOrBlank()
        val hasPlot = !movie.plot.isNullOrBlank() && movie.plot!!.trim().length > 20
        val hasGenre = !movie.genre.isNullOrBlank()
        return hasArtwork && hasPlot && hasGenre
    }

    private fun enrichMovieHeroPool(
        recent: List<Movie>,
        topRated: List<Movie>,
        hideNonAr: Boolean
    ) {
        heroEnrichmentJob?.cancel()
        heroEnrichmentJob = viewModelScope.launch(Dispatchers.IO) {
            val categoryNameById = runCatching {
                categoryBox.query()
                    .equal(Category_.type, "movie", StringOrder.CASE_INSENSITIVE)
                    .build()
                    .use { it.find() }
            }.getOrDefault(emptyList()).let { cats ->
                buildMap {
                    for (cat in cats) {
                        put(cat.categoryId, cat.categoryName)
                        put(cat.categoryId.trim(), cat.categoryName)
                    }
                }
            }

            fun categoryNameOf(movie: Movie): String? {
                val catId = movie.remoteCategoryId
                return if (catId.isNullOrBlank()) null else categoryNameById[catId] ?: categoryNameById[catId.trim()]
            }

            fun prioritizeHeroList(movies: List<Movie>): List<Movie> =
                HeroLanguagePrioritizer.prioritize(
                    items = movies,
                    shuffleWithinTier = false,
                    categoryNameOf = ::categoryNameOf,
                    rawTitleOf = { it.name },
                    overviewOf = { it.plot }
                )

            val isKidsMode = profileRepository.activeProfile.value.isKids
            val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile
            val enrichedById = LinkedHashMap<Long, Movie>()
            val seenCleanTitles = HashSet<String>()

            fun addEnriched(movie: Movie) {
                if (isKidsMode && !isMovieAllowedForKids(movie, kidsConfig)) return
                val clean = cleanStreamName(movie.name).lowercase(Locale.ROOT)
                if (clean.isNotBlank() && seenCleanTitles.add(clean)) {
                    enrichedById[movie.id] = movie
                }
            }

            // 1. Instant phase: backfill from cached TMDB trending movies matched to local Movie catalog
            val cachedTrending = runCatching {
                trendingBox.query()
                    .equal(TrendingCache_.type, "movie", StringOrder.CASE_INSENSITIVE)
                    .build()
                    .use { it.find() }
            }.getOrDefault(emptyList())

            val stringListType = object : TypeToken<List<String>>() {}.type
            for (cache in cachedTrending) {
                if (cache.overview.isBlank()) continue
                var matched: Movie? = if (cache.tmdbId > 0) {
                    runCatching {
                        movieBox.query()
                            .equal(Movie_.tmdbId, cache.tmdbId.toLong())
                            .build()
                            .use { it.findFirst() }
                    }.getOrNull()
                } else null

                if (matched == null && cache.title.isNotBlank()) {
                    matched = runCatching {
                        movieBox.query()
                            .contains(Movie_.name, cache.title, StringOrder.CASE_INSENSITIVE)
                            .build()
                            .use { it.findFirst() }
                    }.getOrNull()
                }

                if (matched != null &&
                    (!isKidsMode || isMovieAllowedForKids(matched, kidsConfig)) &&
                    (!hideNonAr || isKidsMode || shouldShowByContentFilter(matched.name, true))
                ) {
                    val genreNames: List<String> = runCatching {
                        gson.fromJson<List<String>>(cache.genreNamesJson, stringListType)
                    }.getOrDefault(emptyList())

                    var changed = false
                    if (matched.tmdbId == 0L && cache.tmdbId > 0) {
                        matched.tmdbId = cache.tmdbId.toLong()
                        changed = true
                    }
                    if (matched.plot.isNullOrBlank() && cache.overview.isNotBlank()) {
                        matched.plot = cache.overview
                        changed = true
                    }
                    if (matched.genre.isNullOrBlank() && genreNames.isNotEmpty()) {
                        matched.genre = genreNames.joinToString(", ")
                        changed = true
                    }
                    if (matched.rating <= 0.0 && cache.voteAverage > 0.0) {
                        matched.rating = cache.voteAverage
                        changed = true
                    }
                    if (matched.releaseDate.isNullOrBlank() && !cache.releaseDate.isNullOrBlank()) {
                        matched.releaseDate = cache.releaseDate
                        changed = true
                    }
                    if (matched.backdropUrl.isNullOrBlank() && !cache.backdropUrl.isNullOrBlank()) {
                        matched.backdropUrl = cache.backdropUrl
                        changed = true
                    }
                    if (changed) {
                        runCatching { movieBox.put(matched) }
                    }
                    if (isMovieHeroEnriched(matched)) {
                        addEnriched(matched.copy())
                    }
                }
            }

            // 2. Include any local recent/topRated/trending movies that already have full metadata persisted
            val trendingLocal = _trendingOnAppMovies.value.map { it.media }
            val candidatePool = (trendingLocal + recent + topRated)
                .filter { (!isKidsMode || isMovieAllowedForKids(it, kidsConfig)) && (!hideNonAr || isKidsMode || shouldShowByContentFilter(it.name, true)) }
                .distinctBy { it.id }
                .sortedBy { HeroLanguagePrioritizer.classify(categoryNameOf(it), it.name, it.plot).rank }

            for (movie in candidatePool) {
                if (isMovieHeroEnriched(movie)) {
                    addEnriched(movie.copy())
                }
            }

            if (enrichedById.isNotEmpty()) {
                _heroMovies.value = prioritizeHeroList(enrichedById.values.toList())
            } else if (isKidsMode) {
                _heroMovies.value = candidatePool.take(10)
            }

            // 3. Targeted TMDB lookup for top hero candidates still missing plot/genre/rating
            val targetHeroCount = 10
            if (prioritizeHeroList(enrichedById.values.toList()).size >= targetHeroCount) return@launch

            val apiKey = configRepository.ensureTmdbApiKey() ?: return@launch
            val preferredLang = if (Locale.getDefault().language.equals("ar", ignoreCase = true)) "ar" else "en-US"

            val genreMap = cachedMovieGenres.ifEmpty {
                val fetched = try {
                    tmdbApiService.getMovieGenres(apiKey, preferredLang).genres.associate { it.id to it.name }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyMap()
                }.ifEmpty {
                    try {
                        tmdbApiService.getMovieGenres(apiKey, "en-US").genres.associate { it.id to it.name }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        emptyMap()
                    }
                }
                if (fetched.isNotEmpty()) cachedMovieGenres = fetched
                fetched
            }

            val candidatesToEnrich = prioritizeHeroList(
                candidatePool
                    .filter { movie ->
                        movie.id !in enrichedById &&
                            (!movie.streamIcon.isNullOrBlank() || !movie.backdropUrl.isNullOrBlank())
                    }
                    .distinctBy { cleanStreamName(it.name).lowercase(Locale.ROOT) }
            ).take(14)

            for (candidate in candidatesToEnrich) {
                if (prioritizeHeroList(enrichedById.values.toList()).size >= targetHeroCount) break

                val (rawCleaned, year) = TheIntroDbRepository.cleanTitleForTmdbSearch(candidate.name)
                val cleanedTitle = cleanStreamName(rawCleaned).ifBlank { rawCleaned }
                if (cleanedTitle.length < 2) continue

                val localizedMatch = try {
                    tmdbApiService.searchMovie(
                        apiKey = apiKey,
                        query = cleanedTitle,
                        year = year,
                        language = preferredLang
                    ).results.firstOrNull { !it.overview.isNullOrBlank() }
                        ?: tmdbApiService.searchMovie(
                            apiKey = apiKey,
                            query = cleanedTitle,
                            year = null,
                            language = preferredLang
                        ).results.firstOrNull { !it.overview.isNullOrBlank() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }

                val match = localizedMatch ?: if (preferredLang != "en-US") {
                    try {
                        tmdbApiService.searchMovie(
                            apiKey = apiKey,
                            query = cleanedTitle,
                            year = year,
                            language = "en-US"
                        ).results.firstOrNull { !it.overview.isNullOrBlank() }
                            ?: tmdbApiService.searchMovie(
                                apiKey = apiKey,
                                query = cleanedTitle,
                                year = null,
                                language = "en-US"
                            ).results.firstOrNull { !it.overview.isNullOrBlank() }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                } else null

                if (match != null && !match.overview.isNullOrBlank()) {
                    val resolvedGenre = match.genre_ids
                        .mapNotNull { genreMap[it] }
                        .take(3)
                        .joinToString(", ")
                    val resolvedBackdrop = match.backdrop_path?.let { "https://image.tmdb.org/t/p/w1280$it" }
                    val resolvedPoster = match.poster_path?.let { "https://image.tmdb.org/t/p/w500$it" }

                    val updated = candidate.copy(
                        tmdbId = if (candidate.tmdbId > 0L) candidate.tmdbId else match.id.toLong(),
                        plot = candidate.plot?.takeIf { it.isNotBlank() } ?: match.overview,
                        genre = candidate.genre?.takeIf { it.isNotBlank() } ?: resolvedGenre.ifBlank { null },
                        rating = if (candidate.rating > 0.0) candidate.rating else match.vote_average,
                        releaseDate = candidate.releaseDate?.takeIf { it.isNotBlank() } ?: match.release_date,
                        backdropUrl = candidate.backdropUrl?.takeIf { it.isNotBlank() } ?: resolvedBackdrop,
                        streamIcon = candidate.streamIcon?.takeIf { it.isNotBlank() } ?: resolvedPoster
                    )

                    runCatching { movieBox.put(updated) }
                    addEnriched(updated)
                    _heroMovies.value = prioritizeHeroList(enrichedById.values.toList())
                }
            }
        }
    }

    private fun enrichRecentMoviesArtwork(recent: List<Movie>) {
        recentArtworkJob?.cancel()
        if (recent.isEmpty()) return
        recentArtworkJob = viewModelScope.launch(Dispatchers.IO) {
            xtreamRepository.enrichRecentMoviesArtwork(recent) { updated ->
                _recentlyAddedMovies.update { currentList ->
                    currentList.map { if (it.id == updated.id) updated else it }
                }
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeMovieUpdates() {
        callbackFlow {
            val subscription = boxStore.subscribe(Movie::class.java)
                .observer { trySend(Unit) }
            awaitClose { subscription.cancel() }
        }
            .conflate()
            .debounce(500)
            .onEach {
                val currentRecent = _recentlyAddedMovies.value
                if (currentRecent.isEmpty()) return@onEach
                val freshMap = runCatching {
                    movieBox.get(currentRecent.map { it.id }.toLongArray())
                        .filterNotNull()
                        .associateBy { it.id }
                }.getOrDefault(emptyMap())
                if (freshMap.isEmpty()) return@onEach

                var changed = false
                val updatedList = currentRecent.map { old ->
                    val fresh = freshMap[old.id]
                    if (fresh != null && (fresh.streamIcon != old.streamIcon || fresh.backdropUrl != old.backdropUrl || fresh.rating != old.rating)) {
                        changed = true
                        fresh.copy()
                    } else {
                        old
                    }
                }
                if (changed) {
                    _recentlyAddedMovies.value = updatedList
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
                loadMovieShelves(forceRefresh = true)
                loadTrendingMovies()
                loadVodBrandCounts()
            }
            .launchIn(viewModelScope)
    }

    private fun observeMovieHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            playbackHistoryRepository.getRecentlyWatched(50)
                .map { historyList ->
                    historyList.filter { it.type == "movie" }
                }
                .collect { movieHistory ->
                    _continueWatchingMovies.value = movieHistory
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
            .equal(Category_.type, "movie", StringOrder.CASE_INSENSITIVE)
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
                (!isKidsMode || KidsCatalogFilter.isAllowedVodCategory(it.categoryId, it.categoryName, kidsConfig)) &&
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
    private val filteredMoviesFlow = combine(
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
            val nameCondition = SearchTextNormalizer.buildObjectBoxNameCondition(Movie_.name, preparedQuery)
            if (nameCondition == null) {
                emptyList()
            } else {
                val applyArFilter = hideNonAr && currentId != CAT_ID_FAVORITES && currentId != CAT_ID_CONTINUE
                val searchFetchLimit = maxOf(fetchLimit, 200L)
                runCatching {
                    movieBox.query(nameCondition)
                        .order(Movie_.order)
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
                        movieBox.query()
                            .order(Movie_.added, QueryBuilder.DESCENDING)
                            .order(Movie_.id, QueryBuilder.DESCENDING)
                            .build()
                            .use { it.find(0, recentFetchLimit) }
                    }
                    CAT_ID_FAVORITES -> movieBox.query()
                        .equal(Movie_.isFavorite, true)
                        .order(Movie_.order)
                        .build().use { it.find(0, fetchLimit) }
                    CAT_ID_CONTINUE -> {
                        val movieIds = history.filter { it.type == "movie" }
                            .map { it.streamId }
                        val moviesList = movieBox.get(movieIds.toLongArray()).filterNotNull()
                        val movieMap = moviesList.associateBy { it.id }
                        movieIds.distinct().mapNotNull { movieMap[it] }
                    }
                    else -> {
                        movieBox.query()
                            .equal(Movie_.remoteCategoryId, currentSelected.categoryId, StringOrder.CASE_INSENSITIVE)
                            .order(Movie_.order)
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
            afterContentFilter.filter { isMovieAllowedForKids(it, kidsConfig) }
        } else {
            afterContentFilter
        }
    }.onStart { emit(emptyList()) }.flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MovieUiState> = combine(
        categoriesFlow,
        _selectedCategoryId,
        filteredMoviesFlow,
        _categoryCounts
    ) { allCategories, selectedId, filteredMovies, counts ->
        
        if (filteredMovies.isNotEmpty() && browsingTrace != null) {
            browsingTrace?.stop()
            browsingTrace = null
        }

        val currentId = selectedId ?: CAT_ID_RECENTLY_ADDED
        val currentSelected = allCategories.find { it.id == currentId } ?: allCategories.firstOrNull()

        MovieUiState(
            categories = allCategories,
            categoryCounts = counts,
            selectedCategory = currentSelected,
            filteredMovies = filteredMovies,
            isLoading = false
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), MovieUiState(isLoading = true))

    /** Lazy: call this from the compose item — runs count() only for this category, one-shot */
    fun loadCategoryCount(category: Category) {
        if (!loadedCountIds.add(category.id)) return
        viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching {
                when (category.id) {
                    CAT_ID_RECENTLY_ADDED -> movieBox.query()
                        .order(Movie_.added, QueryBuilder.DESCENDING)
                        .build().use { minOf(it.count(), RECENTLY_ADDED_LIMIT).toInt() }
                    CAT_ID_FAVORITES -> movieBox.query()
                        .equal(Movie_.isFavorite, true)
                        .build().use { it.count().toInt() }
                    CAT_ID_CONTINUE -> playbackHistoryRepository.getRecentlyWatched(50)
                        .first().count { it.type == "movie" }
                    else -> movieBox.query()
                        .equal(Movie_.remoteCategoryId, category.categoryId, StringOrder.CASE_INSENSITIVE)
                        .build().use { it.count().toInt() }
                }
            }.getOrElse { e ->
                Log.e("MovieViewModel", "Error loading count for category ${category.categoryName}", e)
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
        browsingTrace = FirebasePerformance.getInstance().newTrace("movie_category_load_time")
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
        browsingTrace = FirebasePerformance.getInstance().newTrace("movie_category_load_time")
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

    private val _movieCategories = MutableStateFlow<List<Category>>(emptyList())
    val movieCategories: StateFlow<List<Category>> = _movieCategories.asStateFlow()

    private val _categoryCountsByRemoteId = MutableStateFlow<Map<String, Int>>(emptyMap())
    val categoryCountsByRemoteId: StateFlow<Map<String, Int>> = _categoryCountsByRemoteId.asStateFlow()

    fun loadMovieShelves(forceRefresh: Boolean = false) {
        if (!forceRefresh && _movieCategoryRows.value.isNotEmpty() && _movieCategories.value.isNotEmpty()) {
            Log.d("MovieVM", "loadMovieShelves: Using cached shelves (${_movieCategoryRows.value.size} categories)")
            return
        }

        shelvesJob?.cancel()
        shelvesJob = viewModelScope.launch(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()
            val hideNonAr = preferenceRepository.hideNonArContent.value
            val isKidsMode = profileRepository.activeProfile.value.isKids
            val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile

            // 1. Query all active movie categories (strictly Kids-filtered when Kids Profile is active)
            val providerCats = runCatching {
                categoryBox.query()
                    .equal(Category_.type, "movie", StringOrder.CASE_INSENSITIVE)
                    .equal(Category_.isHidden, false)
                    .order(Category_.order)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())
                .filter {
                    (!isKidsMode || KidsCatalogFilter.isAllowedVodCategory(it.categoryId, it.categoryName, kidsConfig)) &&
                        (isKidsMode || shouldShowByContentFilter(it.categoryName, hideNonAr))
                }
            val kidsAllowedRemoteIds = providerCats.mapNotNull { it.categoryId.takeIf { id -> id.isNotBlank() } }

            // 2. Instant query for recently added movies
            val recent = runCatching {
                if (isKidsMode) {
                    if (kidsAllowedRemoteIds.isNotEmpty()) {
                        movieBox.query()
                            .`in`(Movie_.remoteCategoryId, kidsAllowedRemoteIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                            .orderDesc(Movie_.id)
                            .build().use { it.find(0, 40) }
                            .filter { isMovieAllowedForKids(it, kidsConfig) }.take(25)
                    } else {
                        movieBox.query().orderDesc(Movie_.id).build().use { q ->
                            q.find(0, 250).filter { isMovieAllowedForKids(it, kidsConfig) }.take(25)
                        }
                    }
                } else {
                    movieBox.query().orderDesc(Movie_.id).build().use { q ->
                        if (hideNonAr) {
                            q.find(0, 120).filter { shouldShowByContentFilter(it.name, true) }.take(25)
                        } else {
                            q.find(0, 25)
                        }
                    }
                }
            }.getOrDefault(emptyList())

            // 3. Instant query for top rated movies
            val topRated = runCatching {
                if (isKidsMode) {
                    if (kidsAllowedRemoteIds.isNotEmpty()) {
                        movieBox.query()
                            .`in`(Movie_.remoteCategoryId, kidsAllowedRemoteIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                            .orderDesc(Movie_.rating)
                            .build().use { it.find(0, 40) }
                            .filter { isMovieAllowedForKids(it, kidsConfig) }.take(25)
                    } else {
                        movieBox.query().orderDesc(Movie_.rating).build().use { q ->
                            q.find(0, 250).filter { isMovieAllowedForKids(it, kidsConfig) }.take(25)
                        }
                    }
                } else {
                    movieBox.query().orderDesc(Movie_.rating).build().use { q ->
                        if (hideNonAr) {
                            q.find(0, 120).filter { shouldShowByContentFilter(it.name, true) }.take(25)
                        } else {
                            q.find(0, 25)
                        }
                    }
                }
            }.getOrDefault(emptyList())

            _recentlyAddedMovies.value = recent
            _topRatedMovies.value = topRated
            enrichRecentMoviesArtwork(recent)
            enrichMovieHeroPool(recent, topRated, hideNonAr)

            // 4. INSTANT BULK CATEGORY COUNTS VIA ObjectBox findStrings() (< 10ms total!)
            val remoteCatIds = runCatching {
                movieBox.query().build().use { it.property(Movie_.remoteCategoryId).findStrings() }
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
            val targetCategories = if (nonEmptyCats.isNotEmpty()) nonEmptyCats else providerCats
            _movieCategories.value = targetCategories

            // 5. Fast query for category rows (capped at 25 shelves to keep UI and DB snappy)
            val rows = mutableListOf<MovieCategoryRow>()
            val shelfFetchLimit = if (hideNonAr) 120L else 30L
            for (cat in targetCategories) {
                val trimmed = cat.categoryId.trim()
                val count = countsMap[trimmed] ?: countsMap[cat.categoryId] ?: 0

                if (rows.size < 25 && count > 0) {
                    val moviesInCat = runCatching {
                        movieBox.query()
                            .equal(Movie_.remoteCategoryId, cat.categoryId, StringOrder.CASE_INSENSITIVE)
                            .order(Movie_.order)
                            .build().use { it.find(0, shelfFetchLimit) }
                    }.getOrDefault(emptyList())

                    val rawList = if (moviesInCat.isEmpty() && trimmed != cat.categoryId) {
                        runCatching {
                            movieBox.query()
                                .equal(Movie_.remoteCategoryId, trimmed, StringOrder.CASE_INSENSITIVE)
                                .order(Movie_.order)
                                .build().use { it.find(0, shelfFetchLimit) }
                        }.getOrDefault(emptyList())
                    } else moviesInCat

                    val actualList = if (hideNonAr) {
                        rawList.filter { shouldShowByContentFilter(it.name, true) }.take(30)
                    } else rawList

                    if (actualList.isNotEmpty()) {
                        rows.add(MovieCategoryRow(cat.categoryId, cat.categoryName, count.coerceAtLeast(actualList.size), actualList))
                    }
                }
            }

            _movieCategoryRows.value = rows
            Log.d("MovieVM", "All ${rows.size} category shelves completed in ${System.currentTimeMillis() - startTime}ms")
        }
    }

    fun getCategoryCount(catId: String): Int {
        val trimmed = catId.trim()
        _categoryCountsByRemoteId.value[trimmed]?.let { return it }
        _categoryCountsByRemoteId.value[catId]?.let { return it }
        val count = runCatching {
            movieBox.query()
                .equal(Movie_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                .build().use { it.count().toInt() }
        }.getOrDefault(0)
        _categoryCountsByRemoteId.value = _categoryCountsByRemoteId.value + (catId to count) + (trimmed to count)
        return count
    }

    fun getMoviesForCategory(catId: String): List<Movie> {
        val trimmed = catId.trim()
        val hideNonAr = preferenceRepository.hideNonArContent.value
        val res = runCatching {
            movieBox.query()
                .equal(Movie_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                .order(Movie_.order)
                .build().use { it.find() }
        }.getOrDefault(emptyList())

        val rawList = if (res.isEmpty() && trimmed != catId) {
            runCatching {
                movieBox.query()
                    .equal(Movie_.remoteCategoryId, trimmed, StringOrder.CASE_INSENSITIVE)
                    .order(Movie_.order)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())
        } else res

        return if (hideNonAr) {
            rawList.filter { shouldShowByContentFilter(it.name, true) }
        } else rawList
    }

    suspend fun loadMoviesForCategory(catId: String): List<Movie> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        getMoviesForCategory(catId)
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
        Log.i("MovieVM", "Loading more items, current page: ${_page.value}")
        _page.value++
    }

    fun toggleFavorite(movie: Movie) {
        movie.isFavorite = !movie.isFavorite
        movieBox.put(movie)
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_MOVIE, movie.id, movie.isFavorite)
    }

    fun removeFromHistory(movie: Movie) {
        viewModelScope.launch {
            val accountBox = boxStore.boxFor(XtreamAccount::class.java)
            val activeAccount = accountBox.query().equal(XtreamAccount_.isActive, true).build().findFirst()
            activeAccount?.let { account ->
                playbackHistoryRepository.deleteHistory(
                    streamId = movie.id,
                    type = "movie",
                    providerId = account.id
                )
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
            _continueWatchingMovies.value = _continueWatchingMovies.value.filterNot {
                it.id == history.id || (it.streamId == history.streamId && it.type == history.type && it.providerId == history.providerId)
            }
        }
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

data class MovieUiState(
    val categories: List<Category> = emptyList(),
    val categoryCounts: Map<Long, Int> = emptyMap(),
    val selectedCategory: Category? = null,
    val filteredMovies: List<Movie> = emptyList(),
    val isLoading: Boolean = true
)