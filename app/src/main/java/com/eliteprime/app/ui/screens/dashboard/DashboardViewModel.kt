package com.eliteprime.app.ui.screens.dashboard

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.config.ConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.TopEuropeanClubs
import com.eliteprime.app.data.personalization.TastePersonalizationRepository
import com.eliteprime.app.data.personalization.TasteScoringEngine
import com.eliteprime.app.data.radar.SportsChannelMatcher
import com.eliteprime.app.data.remote.TmdbApiService
import com.eliteprime.app.data.remote.TmdbGenreResponse
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.SportsRadarRepository
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.data.repository.TrendingMediaRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.BrandKidsProfileConfig
import com.eliteprime.app.domain.model.HomeShelfId
import com.eliteprime.app.domain.model.KidsCatalogFilter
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
    private val sportsChannelMatcher: SportsChannelMatcher,
    private val tmdbLogoRepository: TmdbLogoRepository,
    private val tastePersonalizationRepository: TastePersonalizationRepository,
    private val profileRepository: ProfileRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository
) : ViewModel() {

    private val liveBox = boxStore.boxFor(LiveStream::class.java)
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val categoryBox = boxStore.boxFor(Category::class.java)
    private val trendingBox = boxStore.boxFor(TrendingCache::class.java)
    
    private val gson = Gson()

    private val _uiState = MutableStateFlow(
        DashboardUiState(
            homeShelves = preferenceRepository.homeShelves.value,
            hasCustomHomeShelves = preferenceRepository.hasCustomHomeShelves.value
        )
    )
    val uiState: StateFlow<DashboardUiState> = combine(
        _uiState,
        profileRepository.activeProfile,
        cloudflareConfigRepository.brandConfig
    ) { state, activeProfile, brandConfig ->
        if (activeProfile.isKids) {
            filterDashboardStateForKids(state, brandConfig.kidsProfile)
        } else {
            state
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = _uiState.value
    )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // Preserves the last-clicked Explore-by-Brand card key across TV navigation so pressing Back
    // from BrandCatalogScreen restores focus directly onto that brand card instead of Hero Play Now.
    var lastClickedBrandKey: String? = null

    private var homeSwimlanesJob: Job? = null
    private var optionalShelvesJob: Job? = null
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
                loadHomeSwimlanes()
                loadOptionalHomeShelves()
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

        // Local ObjectBox shelves load immediately so the Dashboard is ready fast
        loadTrendingFromCache()
        loadHomeSwimlanes()
        loadOptionalHomeShelves()
        loadCuratedRegionalRows()
        observeCategoryChanges()

        // Stagger secondary network/heavy shelves so initial Dashboard paint stays fast and jank-free
        viewModelScope.launch {
            delay(350)
            loadAppTrending()
            delay(250)
            loadTopTeamMatches()
            delay(250)
            fetchTrending(forceRefresh = false)
        }

        // Re-rank local Home shelves automatically when onboarding finishes or user signals change (zero network reads)
        tastePersonalizationRepository.tasteVersion
            .drop(1)
            .onEach {
                loadHomeSwimlanes()
                loadCuratedRegionalRows()
            }
            .launchIn(viewModelScope)

        // Reload Home shelves once whenever active profile, favorites, or Kids config changes
        combine(
            profileRepository.activeProfile
                .map { "${it.id}:${it.isKids}:${it.favoriteLiveIds.size}:${it.favoriteMovieIds.size}:${it.favoriteSeriesIds.size}" }
                .distinctUntilChanged(),
            cloudflareConfigRepository.brandConfig.map { it.kidsProfile }.distinctUntilChanged()
        ) { profileSig, kidsCfg -> profileSig to kidsCfg }
            .drop(1)
            .onEach {
                loadHomeSwimlanes()
                loadOptionalHomeShelves()
            }
            .launchIn(viewModelScope)

        // Observe Home shelf layout preferences reactively (drop initial value already loaded in init)
        preferenceRepository.homeShelves
            .onEach { shelves ->
                _uiState.update { it.copy(homeShelves = shelves) }
            }
            .drop(1)
            .onEach {
                loadOptionalHomeShelves()
            }
            .launchIn(viewModelScope)

        preferenceRepository.hasCustomHomeShelves
            .onEach { hasCustom ->
                _uiState.update { it.copy(hasCustomHomeShelves = hasCustom) }
            }
            .launchIn(viewModelScope)

        // One-time lightweight prune of any stale/deleted live streams from prior builds/providers
        if (!xtreamRepository.isLiveCatalogPruned()) {
            viewModelScope.launch(Dispatchers.IO) {
                delay(2500)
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
                loadOptionalHomeShelves()
                loadAppTrending()
            }
            .launchIn(viewModelScope)
    }

    /**
     * Resolves a Featured Match / Event Strip's target Live TV channel by numeric ID or channel name.
     */
    fun resolveFeaturedEventChannel(
        channelId: Long?,
        channelName: String,
        onResolved: (LiveStream?) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val found = runCatching {
                val byId = channelId?.takeIf { it > 0L }?.let { liveBox.get(it) }
                if (byId != null) {
                    byId
                } else {
                    val needle = channelName.trim()
                    if (needle.isNotEmpty()) {
                        liveBox.query()
                            .contains(LiveStream_.name, needle, StringOrder.CASE_INSENSITIVE)
                            .build().use { it.findFirst() }
                    } else {
                        null
                    }
                }
            }.getOrNull()
            withContext(Dispatchers.Main) {
                onResolved(found)
            }
        }
    }

    private fun isMovieAllowedForKids(movie: Movie, kidsConfig: BrandKidsProfileConfig): Boolean {
        val catName = runCatching { movie.category.target?.categoryName }.getOrNull()
        val catId = movie.remoteCategoryId ?: runCatching { movie.category.target?.categoryId }.getOrNull()
        if (KidsCatalogFilter.isBlockedForKids(movie.name)) return false
        return KidsCatalogFilter.isAllowedVodCategory(catId, catName, kidsConfig) ||
            (kidsConfig.normalizedVodCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(movie.name))
    }

    private fun isSeriesAllowedForKids(series: Series, kidsConfig: BrandKidsProfileConfig): Boolean {
        val catName = runCatching { series.category.target?.categoryName }.getOrNull()
        val catId = series.remoteCategoryId ?: runCatching { series.category.target?.categoryId }.getOrNull()
        if (KidsCatalogFilter.isBlockedForKids(series.name)) return false
        return KidsCatalogFilter.isAllowedSeriesCategory(catId, catName, kidsConfig) ||
            (kidsConfig.normalizedSeriesCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(series.name))
    }

    private fun isLiveAllowedForKids(stream: LiveStream, kidsConfig: BrandKidsProfileConfig): Boolean {
        val catName = runCatching { stream.category.target?.categoryName }.getOrNull()
        val catId = stream.remoteCategoryId ?: runCatching { stream.category.target?.categoryId }.getOrNull()
        if (KidsCatalogFilter.isBlockedForKids(stream.name)) return false
        return KidsCatalogFilter.isAllowedLiveCategory(catId, catName, kidsConfig) ||
            (kidsConfig.normalizedLiveCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(stream.name))
    }

    private fun isAnyMediaAllowedForKids(item: Any, kidsConfig: BrandKidsProfileConfig): Boolean = when (item) {
        is Movie -> isMovieAllowedForKids(item, kidsConfig)
        is Series -> isSeriesAllowedForKids(item, kidsConfig)
        is LiveStream -> isLiveAllowedForKids(item, kidsConfig)
        else -> false
    }

    private fun filterDashboardStateForKids(
        state: DashboardUiState,
        kidsConfig: BrandKidsProfileConfig
    ): DashboardUiState {
        return state.copy(
            topTeamMatches = emptyList(),
            selectedMatch = null,
            trendingMovies = state.trendingMovies.filter { item ->
                item.localMatch != null && isMovieAllowedForKids(item.localMatch, kidsConfig)
            },
            trendingSeries = state.trendingSeries.filter { item ->
                item.localMatch != null && isSeriesAllowedForKids(item.localMatch, kidsConfig)
            },
            appTrendingItems = state.appTrendingItems.filter { item ->
                isAnyMediaAllowedForKids(item.media, kidsConfig)
            },
            recentlyAdded = state.recentlyAdded.filter { isAnyMediaAllowedForKids(it, kidsConfig) },
            recentlyAddedMovies = state.recentlyAddedMovies.filter { isMovieAllowedForKids(it, kidsConfig) },
            recentlyAddedSeries = state.recentlyAddedSeries.filter { isSeriesAllowedForKids(it, kidsConfig) },
            favoriteChannels = state.favoriteChannels.filter { isLiveAllowedForKids(it, kidsConfig) },
            kidsLiveChannels = run {
                val homeLivePkg = kidsConfig.normalizedHomeLiveCategoryId()
                if (homeLivePkg.isBlank()) {
                    emptyList()
                } else {
                    state.kidsLiveChannels.filter { ch ->
                        val catId = ch.remoteCategoryId ?: runCatching { ch.category.target?.categoryId }.getOrNull()
                        catId?.trim().equals(homeLivePkg, ignoreCase = true) && !KidsCatalogFilter.isBlockedForKids(ch.name)
                    }
                }
            },
            kidsHomeLivePackageName = if (kidsConfig.normalizedHomeLiveCategoryId().isBlank()) null else state.kidsHomeLivePackageName,
            favoriteVod = state.favoriteVod.filter { isAnyMediaAllowedForKids(it, kidsConfig) },
            topRatedMovies = state.topRatedMovies.filter { isMovieAllowedForKids(it, kidsConfig) },
            topRatedSeries = state.topRatedSeries.filter { isSeriesAllowedForKids(it, kidsConfig) },
            categoryRows = state.categoryRows.mapNotNull { row ->
                val allowed = when (row.type) {
                    "movie" -> KidsCatalogFilter.isAllowedVodCategory(row.categoryId, row.categoryName, kidsConfig)
                    "series" -> KidsCatalogFilter.isAllowedSeriesCategory(row.categoryId, row.categoryName, kidsConfig)
                    else -> false
                }
                if (!allowed) null else row.copy(items = row.items.filter { isAnyMediaAllowedForKids(it, kidsConfig) })
                    .takeIf { it.items.isNotEmpty() }
            },
            turkishItems = state.turkishItems.filter { isAnyMediaAllowedForKids(it, kidsConfig) },
            arabicDramaItems = state.arabicDramaItems.filter { isAnyMediaAllowedForKids(it, kidsConfig) },
            becauseYouWatched = state.becauseYouWatched.filter { isAnyMediaAllowedForKids(it, kidsConfig) }
        )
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
                loadOptionalHomeShelves()
                loadAppTrending()
            }
            .launchIn(viewModelScope)
    }

    fun loadHomeSwimlanes() {
        homeSwimlanesJob?.cancel()
        homeSwimlanesJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                // Preload categoryId -> categoryName once to avoid N+1 ObjectBox ToOne lookups during scoring
                cachedCategoryNames = runCatching {
                    categoryBox.all.associate { it.categoryId to it.categoryName }
                }.getOrDefault(cachedCategoryNames)
                val hideNonAr = preferenceRepository.hideNonArContent.value
                val isKidsProfile = profileRepository.activeProfile.value.isKids
                val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile
                val tasteSnapshot = tastePersonalizationRepository.getScoringSnapshot()
                val affinity = tasteSnapshot.affinityProfile

                // Lightweight Home: Recently Added (Movies + Series), boosted locally by TasteScoringEngine.
                // When a Kids Profile is active, query directly from Kids-approved categories so Kids Home is rich!
                val rawRecentMovies = runCatching {
                    if (isKidsProfile) {
                        val kidsVodIds = kidsConfig.normalizedVodCategoryIds()
                        if (kidsVodIds.isNotEmpty()) {
                            movieBox.query()
                                .`in`(Movie_.remoteCategoryId, kidsVodIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                                .orderDesc(Movie_.id)
                                .build().use { it.find(0, 60) }
                        } else {
                            val kidsCatIds = categoryBox.query()
                                .equal(Category_.type, "movie", StringOrder.CASE_INSENSITIVE)
                                .build().use { it.find() }
                                .filter { KidsCatalogFilter.matchesKidsKeyword(it.categoryName) }
                                .mapNotNull { it.categoryId.takeIf { id -> id.isNotBlank() } }
                            if (kidsCatIds.isNotEmpty()) {
                                movieBox.query()
                                    .`in`(Movie_.remoteCategoryId, kidsCatIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                                    .orderDesc(Movie_.id)
                                    .build().use { it.find(0, 60) }
                            } else {
                                movieBox.query().orderDesc(Movie_.id).build().use { q ->
                                    q.find(0, 250).filter { isMovieAllowedForKids(it, kidsConfig) }.take(40)
                                }
                            }
                        }
                    } else {
                        movieBox.query().orderDesc(Movie_.id).build().use { q ->
                            if (hideNonAr) {
                                q.find(0, 120).filter { shouldShowByContentFilter(it.name, true) }.take(40)
                            } else {
                                q.find(0, 40)
                            }
                        }
                    }
                }.getOrDefault(emptyList())

                val rawRecentSeries = runCatching {
                    if (isKidsProfile) {
                        val kidsSeriesIds = kidsConfig.normalizedSeriesCategoryIds()
                        if (kidsSeriesIds.isNotEmpty()) {
                            seriesBox.query()
                                .`in`(Series_.remoteCategoryId, kidsSeriesIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                                .orderDesc(Series_.id)
                                .build().use { it.find(0, 60) }
                        } else {
                            val kidsCatIds = categoryBox.query()
                                .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
                                .build().use { it.find() }
                                .filter { KidsCatalogFilter.matchesKidsKeyword(it.categoryName) }
                                .mapNotNull { it.categoryId.takeIf { id -> id.isNotBlank() } }
                            if (kidsCatIds.isNotEmpty()) {
                                seriesBox.query()
                                    .`in`(Series_.remoteCategoryId, kidsCatIds.toTypedArray(), StringOrder.CASE_INSENSITIVE)
                                    .orderDesc(Series_.id)
                                    .build().use { it.find(0, 60) }
                            } else {
                                seriesBox.query().orderDesc(Series_.id).build().use { q ->
                                    q.find(0, 250).filter { isSeriesAllowedForKids(it, kidsConfig) }.take(40)
                                }
                            }
                        }
                    } else {
                        seriesBox.query().orderDesc(Series_.id).build().use { q ->
                            if (hideNonAr) {
                                q.find(0, 120).filter { shouldShowByContentFilter(it.name, true) }.take(40)
                            } else {
                                q.find(0, 40)
                            }
                        }
                    }
                }.getOrDefault(emptyList())

                val recentMovies = TasteScoringEngine.rankItems(
                    items = rawRecentMovies,
                    profile = affinity,
                    filterSkipped = true,
                    descriptorOf = ::movieDescriptor
                ).take(20)

                val recentSeries = TasteScoringEngine.rankItems(
                    items = rawRecentSeries,
                    profile = affinity,
                    filterSkipped = true,
                    descriptorOf = ::seriesDescriptor
                ).take(20)

                val combinedRecent = TasteScoringEngine.rankItems(
                    items = (recentMovies + recentSeries).sortedByDescending { item ->
                        when (item) {
                            is Movie -> item.id
                            is Series -> item.id
                            else -> 0L
                        }
                    },
                    profile = affinity,
                    filterSkipped = true,
                    descriptorOf = ::mediaDescriptor
                ).take(20)

                // Build "Because You Watched" shelf locally from ObjectBox catalog + TMDB prewarm cache
                val continueKeys = _uiState.value.continueWatching.map { h ->
                    val targetId = if (h.type == "movie") h.streamId else (h.seriesId?.takeIf { it > 0L } ?: h.streamId)
                    TasteScoringEngine.contentKey(h.type, targetId)
                }.toSet()

                val recommendationPool: List<Any> = if (affinity.hasPersonalizationData) {
                    // Direct TMDB-ID lookup so TMDB /recommendations hits anywhere in the IPTV library surface
                    val targetTmdbIds = affinity.prewarmByTmdbId.keys
                        .asSequence()
                        .filter { it > 0 }
                        .map { it.toLong() }
                        .toList()
                        .toLongArray()
                    val tmdbMatchedMovies = if (targetTmdbIds.isNotEmpty()) {
                        runCatching {
                            movieBox.query().`in`(Movie_.tmdbId, targetTmdbIds).build().use { q ->
                                q.find(0, 120).filter { !hideNonAr || shouldShowByContentFilter(it.name, true) }
                            }
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    val tmdbMatchedSeries = if (targetTmdbIds.isNotEmpty()) {
                        runCatching {
                            seriesBox.query().`in`(Series_.tmdbId, targetTmdbIds).build().use { q ->
                                q.find(0, 120).filter { !hideNonAr || shouldShowByContentFilter(it.name, true) }
                            }
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    val extraTopMovies = runCatching {
                        movieBox.query().orderDesc(Movie_.rating).build().use { q ->
                            q.find(0, 80).filter { !hideNonAr || shouldShowByContentFilter(it.name, true) }
                        }
                    }.getOrDefault(emptyList())
                    val extraTopSeries = runCatching {
                        seriesBox.query().orderDesc(Series_.rating).build().use { q ->
                            q.find(0, 80).filter { !hideNonAr || shouldShowByContentFilter(it.name, true) }
                        }
                    }.getOrDefault(emptyList())
                    (tmdbMatchedMovies + tmdbMatchedSeries + rawRecentMovies + rawRecentSeries + extraTopMovies + extraTopSeries)
                        .distinctBy { mediaDescriptor(it).contentKey }
                } else {
                    emptyList()
                }

                val becauseYouWatched = TasteScoringEngine.selectBecauseYouWatched(
                    candidates = recommendationPool,
                    profile = affinity,
                    excludeKeys = continueKeys,
                    limit = 20,
                    descriptorOf = ::mediaDescriptor
                )

                // Direct 1-tap Kids Home Live TV channels — strictly from the package chosen in Control Panel
                val homeLivePackageId = kidsConfig.normalizedHomeLiveCategoryId()
                var kidsHomeLivePackageName: String? = null
                val kidsLiveChannels = if (isKidsProfile && homeLivePackageId.isNotBlank()) {
                    runCatching {
                        kidsHomeLivePackageName = categoryBox.query()
                            .equal(Category_.type, "live", StringOrder.CASE_INSENSITIVE)
                            .equal(Category_.categoryId, homeLivePackageId, StringOrder.CASE_INSENSITIVE)
                            .build().use { it.findFirst() }
                            ?.categoryName
                            ?.trim()
                            ?.takeIf { it.isNotBlank() }

                        liveBox.query()
                            .equal(
                                com.eliteprime.app.data.local.entity.LiveStream_.remoteCategoryId,
                                homeLivePackageId,
                                StringOrder.CASE_INSENSITIVE
                            )
                            .build().use { it.find(0, 80) }
                            .filter { !KidsCatalogFilter.isBlockedForKids(it.name) }
                            .take(40)
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                // All Kids Movie & Series categories listed directly as rows on Kids Home
                val kidsCategoryRows: List<HomeCategoryRow> = if (isKidsProfile) {
                    runCatching {
                        val explicitVodIds = kidsConfig.normalizedVodCategoryIds()
                        val vodCategories = categoryBox.query()
                            .equal(Category_.type, "movie", StringOrder.CASE_INSENSITIVE)
                            .build().use { it.find() }
                            .filter { cat ->
                                cat.categoryId.isNotBlank() &&
                                    KidsCatalogFilter.isAllowedVodCategory(cat.categoryId, cat.categoryName, kidsConfig)
                            }
                            .distinctBy { it.categoryId }
                            .let { cats ->
                                if (explicitVodIds.isNotEmpty()) {
                                    val order = kidsConfig.vodCategoryIds.map { it.trim() }
                                    cats.sortedBy { c -> order.indexOf(c.categoryId.trim()).let { if (it < 0) Int.MAX_VALUE else it } }
                                } else {
                                    cats
                                }
                            }

                        val movieRows = vodCategories.mapNotNull { cat ->
                            val moviesInCat = movieBox.query()
                                .equal(Movie_.remoteCategoryId, cat.categoryId, StringOrder.CASE_INSENSITIVE)
                                .orderDesc(Movie_.id)
                                .build().use { it.find(0, 24) }
                                .filter { !KidsCatalogFilter.isBlockedForKids(it.name) }
                            if (moviesInCat.isEmpty()) null
                            else HomeCategoryRow(
                                categoryId = cat.categoryId,
                                categoryName = cat.categoryName,
                                type = "movie",
                                items = moviesInCat
                            )
                        }

                        val explicitSeriesIds = kidsConfig.normalizedSeriesCategoryIds()
                        val seriesCategories = categoryBox.query()
                            .equal(Category_.type, "series", StringOrder.CASE_INSENSITIVE)
                            .build().use { it.find() }
                            .filter { cat ->
                                cat.categoryId.isNotBlank() &&
                                    KidsCatalogFilter.isAllowedSeriesCategory(cat.categoryId, cat.categoryName, kidsConfig)
                            }
                            .distinctBy { it.categoryId }
                            .let { cats ->
                                if (explicitSeriesIds.isNotEmpty()) {
                                    val order = kidsConfig.seriesCategoryIds.map { it.trim() }
                                    cats.sortedBy { c -> order.indexOf(c.categoryId.trim()).let { if (it < 0) Int.MAX_VALUE else it } }
                                } else {
                                    cats
                                }
                            }

                        val seriesRows = seriesCategories.mapNotNull { cat ->
                            val seriesInCat = seriesBox.query()
                                .equal(Series_.remoteCategoryId, cat.categoryId, StringOrder.CASE_INSENSITIVE)
                                .orderDesc(Series_.id)
                                .build().use { it.find(0, 24) }
                                .filter { !KidsCatalogFilter.isBlockedForKids(it.name) }
                            if (seriesInCat.isEmpty()) null
                            else HomeCategoryRow(
                                categoryId = cat.categoryId,
                                categoryName = cat.categoryName,
                                type = "series",
                                items = seriesInCat
                            )
                        }

                        movieRows + seriesRows
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                _uiState.update {
                    it.copy(
                        recentlyAdded = combinedRecent,
                        recentlyAddedMovies = recentMovies,
                        recentlyAddedSeries = recentSeries,
                        kidsLiveChannels = kidsLiveChannels,
                        kidsHomeLivePackageName = kidsHomeLivePackageName,
                        becauseYouWatched = becauseYouWatched,
                        becauseYouWatchedAnchor = affinity.anchorTitle,
                        categoryRows = kidsCategoryRows
                    )
                }

                enrichHomeRecentlyAddedArtwork(recentMovies, recentSeries)
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    @Volatile
    private var cachedCategoryNames: Map<String, String> = emptyMap()

    private fun movieDescriptor(movie: Movie): TasteScoringEngine.CandidateDescriptor =
        TasteScoringEngine.CandidateDescriptor(
            contentKey = TasteScoringEngine.contentKey("movie", movie.id),
            contentType = "movie",
            title = movie.name,
            categoryName = movie.remoteCategoryId?.let { cachedCategoryNames[it] }
                ?: movie.category.target?.categoryName.orEmpty(),
            genreText = movie.genre.orEmpty(),
            tmdbId = movie.tmdbId.toInt(),
            rating = movie.rating
        )

    private fun seriesDescriptor(series: Series): TasteScoringEngine.CandidateDescriptor =
        TasteScoringEngine.CandidateDescriptor(
            contentKey = TasteScoringEngine.contentKey("series", series.id),
            contentType = "series",
            title = series.name,
            categoryName = series.remoteCategoryId?.let { cachedCategoryNames[it] }
                ?: series.category.target?.categoryName.orEmpty(),
            genreText = series.genre.orEmpty(),
            tmdbId = series.tmdbId.toInt(),
            rating = series.rating
        )

    private fun mediaDescriptor(item: Any): TasteScoringEngine.CandidateDescriptor = when (item) {
        is Movie -> movieDescriptor(item)
        is Series -> seriesDescriptor(item)
        else -> TasteScoringEngine.CandidateDescriptor("", "movie", "")
    }

    /**
     * Loads user-enabled optional Home shelves (Favorite Channels, Favorite Movies & Series,
     * Top Rated Movies, Top Rated Series) on-demand so disabled shelves incur zero I/O cost.
     */
    fun loadOptionalHomeShelves() {
        val enabledIds = preferenceRepository.homeShelves.value
            .filter { it.enabled }
            .map { it.id }
            .toSet()

        val needFavChannels = HomeShelfId.FAVORITE_CHANNELS in enabledIds
        val needFavVod = HomeShelfId.FAVORITE_VOD in enabledIds
        val needTopMovies = HomeShelfId.TOP_RATED_MOVIES in enabledIds
        val needTopSeries = HomeShelfId.TOP_RATED_SERIES in enabledIds

        if (!needFavChannels && !needFavVod && !needTopMovies && !needTopSeries) return

        optionalShelvesJob?.cancel()
        optionalShelvesJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                val hideNonAr = preferenceRepository.hideNonArContent.value

                val favChannels = if (needFavChannels) {
                    runCatching {
                        liveBox.query()
                            .equal(LiveStream_.isFavorite, true)
                            .order(LiveStream_.order)
                            .build()
                            .use { it.find(0, 30) }
                    }.getOrDefault(emptyList())
                } else {
                    _uiState.value.favoriteChannels
                }

                val favVod: List<Any> = if (needFavVod) {
                    val favMovies = runCatching {
                        movieBox.query()
                            .equal(Movie_.isFavorite, true)
                            .orderDesc(Movie_.id)
                            .build()
                            .use { it.find(0, 20) }
                    }.getOrDefault(emptyList())
                    val favSeries = runCatching {
                        seriesBox.query()
                            .equal(Series_.isFavorite, true)
                            .orderDesc(Series_.id)
                            .build()
                            .use { it.find(0, 20) }
                    }.getOrDefault(emptyList())
                    (favMovies + favSeries).take(25)
                } else {
                    _uiState.value.favoriteVod
                }

                val topMovies = if (needTopMovies) {
                    runCatching {
                        movieBox.query()
                            .greater(Movie_.rating, 0.0)
                            .orderDesc(Movie_.rating)
                            .build()
                            .use { q ->
                                if (hideNonAr) {
                                    q.find(0, 100).filter { shouldShowByContentFilter(it.name, true) }.take(20)
                                } else {
                                    q.find(0, 20)
                                }
                            }
                    }.getOrDefault(emptyList())
                } else {
                    _uiState.value.topRatedMovies
                }

                val topSeries = if (needTopSeries) {
                    runCatching {
                        seriesBox.query()
                            .greater(Series_.rating, 0.0)
                            .orderDesc(Series_.rating)
                            .build()
                            .use { q ->
                                if (hideNonAr) {
                                    q.find(0, 100).filter { shouldShowByContentFilter(it.name, true) }.take(20)
                                } else {
                                    q.find(0, 20)
                                }
                            }
                    }.getOrDefault(emptyList())
                } else {
                    _uiState.value.topRatedSeries
                }

                _uiState.update {
                    it.copy(
                        favoriteChannels = favChannels,
                        favoriteVod = favVod,
                        topRatedMovies = topMovies,
                        topRatedSeries = topSeries
                    )
                }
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
                        val updatedRecentMovies = state.recentlyAddedMovies.map { item ->
                            if (item.id == updatedMovie.id) updatedMovie else item
                        }
                        state.copy(
                            recentlyAdded = updatedRecent,
                            recentlyAddedMovies = updatedRecentMovies
                        )
                    }
                }
            }
            launch {
                xtreamRepository.enrichRecentSeriesArtwork(recentSeries) { updatedSeries ->
                    _uiState.update { state ->
                        val updatedRecent = state.recentlyAdded.map { item ->
                            if (item is Series && item.id == updatedSeries.id) updatedSeries else item
                        }
                        val updatedRecentSeries = state.recentlyAddedSeries.map { item ->
                            if (item.id == updatedSeries.id) updatedSeries else item
                        }
                        state.copy(
                            recentlyAdded = updatedRecent,
                            recentlyAddedSeries = updatedRecentSeries
                        )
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
            
            val apiKey = configRepository.ensureTmdbApiKey()
            if (apiKey.isNullOrBlank()) {
                Log.d("DashboardVM", "No TMDB API key configured in Cloudflare panel; skipping TMDB trending call.")
                _uiState.update { it.copy(isTrendingLoading = false) }
                return@launch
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
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_MOVIE, movie.id, movie.isFavorite)
        tastePersonalizationRepository.recordFavoriteSignalAsync(
            streamId = movie.id,
            contentType = "movie",
            title = movie.name,
            categoryName = movie.category.target?.categoryName.orEmpty(),
            rawGenre = movie.genre.orEmpty(),
            isFavorite = movie.isFavorite,
            tmdbId = movie.tmdbId.toInt()
        )
        loadOptionalHomeShelves()
    }

    fun toggleFavorite(series: Series) {
        series.isFavorite = !series.isFavorite
        seriesBox.put(series)
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_SERIES, series.id, series.isFavorite)
        tastePersonalizationRepository.recordFavoriteSignalAsync(
            streamId = series.id,
            contentType = "series",
            title = series.name,
            categoryName = series.category.target?.categoryName.orEmpty(),
            rawGenre = series.genre.orEmpty(),
            isFavorite = series.isFavorite,
            tmdbId = series.tmdbId.toInt()
        )
        loadOptionalHomeShelves()
    }

    /**
     * Records an explicit skip / dismissal signal locally so the dismissed item is immediately
     * demoted/hidden from personalized Home rows without any backend request.
     */
    fun dismissRecommendedItem(item: Any) {
        when (item) {
            is Movie -> tastePersonalizationRepository.recordSkipOrDismissAsync(
                streamId = item.id,
                contentType = "movie",
                title = item.name,
                categoryName = item.category.target?.categoryName.orEmpty(),
                rawGenre = item.genre.orEmpty(),
                tmdbId = item.tmdbId.toInt()
            )
            is Series -> tastePersonalizationRepository.recordSkipOrDismissAsync(
                streamId = item.id,
                contentType = "series",
                title = item.name,
                categoryName = item.category.target?.categoryName.orEmpty(),
                rawGenre = item.genre.orEmpty(),
                tmdbId = item.tmdbId.toInt()
            )
        }
    }

    private val inFlightHeroLogoKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun resolveHeroLogo(
        heroKey: String,
        streamId: Long,
        rawTitle: String,
        isSeries: Boolean,
        knownTmdbId: Int? = null
    ) {
        if (heroKey.isBlank()) return
        if (_uiState.value.heroLogoUrls.containsKey(heroKey)) return
        if (!inFlightHeroLogoKeys.add(heroKey)) return

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val url = tmdbLogoRepository.resolveLogoForMedia(
                    streamId = streamId,
                    rawTitle = rawTitle,
                    isSeries = isSeries,
                    knownTmdbId = knownTmdbId
                )
                _uiState.update { state ->
                    state.copy(heroLogoUrls = state.heroLogoUrls + (heroKey to url))
                }
            } finally {
                inFlightHeroLogoKeys.remove(heroKey)
            }
        }
    }

    private fun loadCuratedRegionalRows() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val allCategories = boxStore.boxFor(Category::class.java).all
                val affinity = tastePersonalizationRepository.getScoringSnapshot().affinityProfile
                val turkishKeywords = listOf("turk", "turkish", "ترك", "تركي", "تركية", "تركيا")
                val arabicKeywords = listOf(
                    "shahid", "khalij", "khaleej", "ramadan", "arabic", "drama",
                    "شاهد", "خليج", "خليجي", "رمضان", "عربي", "عربية", "دراما", "مصري", "سوري"
                )

                fun fetchByKeywords(keywords: List<String>, limit: Int): List<Any> {
                    val fetchPoolSize = (limit * 2).toLong()
                    val seriesCatIds = allCategories
                        .filter { cat ->
                            cat.type.equals("series", ignoreCase = true) &&
                                keywords.any { kw -> cat.categoryName.contains(kw, ignoreCase = true) }
                        }
                        .map { it.categoryId }
                        .distinct()
                        .toTypedArray()
                    val movieCatIds = allCategories
                        .filter { cat ->
                            cat.type.equals("movie", ignoreCase = true) &&
                                keywords.any { kw -> cat.categoryName.contains(kw, ignoreCase = true) }
                        }
                        .map { it.categoryId }
                        .distinct()
                        .toTypedArray()

                    val seriesList = if (seriesCatIds.isNotEmpty()) {
                        seriesBox.query(Series_.remoteCategoryId.oneOf(seriesCatIds, StringOrder.CASE_INSENSITIVE))
                            .build().use { it.find(0, fetchPoolSize) }
                    } else emptyList()

                    val movieList = if (movieCatIds.isNotEmpty()) {
                        movieBox.query(Movie_.remoteCategoryId.oneOf(movieCatIds, StringOrder.CASE_INSENSITIVE))
                            .build().use { it.find(0, fetchPoolSize) }
                    } else emptyList()

                    val combined = (seriesList + movieList)
                    return TasteScoringEngine.rankItems(
                        items = combined,
                        profile = affinity,
                        filterSkipped = true,
                        descriptorOf = ::mediaDescriptor
                    ).take(limit)
                }

                val turkish = fetchByKeywords(turkishKeywords, 20)
                val arabic = fetchByKeywords(arabicKeywords, 20)
                _uiState.update { state ->
                    state.copy(
                        turkishItems = turkish,
                        arabicDramaItems = arabic
                    )
                }
            } catch (e: Exception) {
                Log.d("DashboardVM", "Curated regional rows load skipped: ${e.message}")
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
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
            if (match.goals.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        selectedMatch = match,
                        isLoadingMatchChannels = false,
                        matchedMatchChannels = emptyList(),
                        isLoadingMatchGoals = false,
                        matchGoals = match.goals
                    )
                }
                return
            }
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
