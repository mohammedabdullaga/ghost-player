package com.eliteprime.app.ui.screens.radar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Category_
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.model.MatchGoalEvent
import com.eliteprime.app.data.model.MatchedRadarChannel
import com.eliteprime.app.data.model.RadarLeagueChip
import com.eliteprime.app.data.model.RadarMatch
import com.eliteprime.app.data.model.RadarMatchStatus
import com.eliteprime.app.data.model.ResolvedTrendingMedia
import com.eliteprime.app.data.model.SportsRadarSource
import com.eliteprime.app.data.model.WhitelistedLeague
import com.eliteprime.app.data.radar.SportsChannelMatcher
import com.eliteprime.app.data.repository.SportsRadarRepository
import com.eliteprime.app.data.repository.TrendingMediaRepository
import com.eliteprime.app.data.repository.XtreamRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class RadarSubTab {
    SPORTS_RADAR,
    TRENDING_NOW
}

data class CompetitionMatchGroup(
    val leagueId: String,
    val league: WhitelistedLeague?,
    val fallbackName: String,
    val leagueNameAr: String = "",
    val badgeUrl: String,
    val isCup: Boolean = false,
    val priority: Int = 500,
    val matches: List<RadarMatch>
) {
    fun displayTitle(isArabicLocale: Boolean): String {
        return if (isArabicLocale) {
            leagueNameAr.ifBlank { league?.displayNameAr ?: fallbackName }
        } else {
            league?.displayNameEn ?: fallbackName.ifBlank { leagueNameAr }
        }
    }
}

data class RadarUiState(
    val activeSubTab: RadarSubTab = RadarSubTab.SPORTS_RADAR,
    val isLoadingMatches: Boolean = true,
    val isRefreshing: Boolean = false,
    val matches: List<RadarMatch> = emptyList(),
    val selectedLeagueId: String? = null,
    val radarSource: SportsRadarSource? = null,
    val isLoadingTrending: Boolean = true,
    val trendingItems: List<ResolvedTrendingMedia> = emptyList(),
    val selectedMatch: RadarMatch? = null,
    val isLoadingChannels: Boolean = false,
    val matchedChannels: List<MatchedRadarChannel> = emptyList(),
    val isLoadingGoals: Boolean = false,
    val matchGoals: List<MatchGoalEvent> = emptyList()
) {
    val filteredMatches: List<RadarMatch>
        get() = if (selectedLeagueId == null) {
            matches
        } else {
            matches.filter { it.idLeague == selectedLeagueId }
        }

    val availableLeagues: List<WhitelistedLeague>
        get() {
            val presentIds = matches.map { it.idLeague }.toSet()
            return WhitelistedLeague.entries.filter { it.id in presentIds }
        }

    /**
     * Dynamically built filter chips for every competition currently present in [matches]
     * (covering all famous global leagues, cups, international tournaments, and any
     * remotely added competitions from `meem_control/sports_radar_config`).
     */
    val availableLeagueChips: List<RadarLeagueChip>
        get() {
            if (matches.isEmpty()) return emptyList()
            val coreOrder = WhitelistedLeague.entries.withIndex().associate { it.value.id to (20 + it.index) }
            return matches
                .groupBy { it.idLeague }
                .entries
                .map { (leagueId, leagueMatches) ->
                    val whitelisted = WhitelistedLeague.fromId(leagueId)
                    val first = leagueMatches.first()
                    val nameEn = first.leagueName.ifBlank { whitelisted?.displayNameEn ?: leagueId }
                    val nameAr = first.leagueNameAr.ifBlank { whitelisted?.displayNameAr ?: nameEn }
                    val badge = leagueMatches.firstNotNullOfOrNull { it.leagueBadgeSmallUrl.ifBlank { null } }.orEmpty()
                    val priority = leagueMatches.minOf { m ->
                        if (m.leaguePriority != 500) m.leaguePriority
                        else coreOrder[leagueId] ?: 90
                    }
                    RadarLeagueChip(
                        id = leagueId,
                        displayNameEn = whitelisted?.displayNameEn ?: nameEn,
                        displayNameAr = nameAr,
                        badgeUrl = badge,
                        isCup = leagueMatches.any { it.isCup } || whitelisted?.isCup == true,
                        priority = priority,
                        hasLiveMatch = leagueMatches.any { it.status.isLiveNow },
                        matchCount = leagueMatches.size
                    )
                }
                .sortedWith(
                    compareByDescending<RadarLeagueChip> { it.hasLiveMatch }
                        .thenBy { it.priority }
                        .thenBy { it.displayNameEn.lowercase() }
                )
        }

    val groupedMatches: List<CompetitionMatchGroup>
        get() {
            val list = filteredMatches
            if (list.isEmpty()) return emptyList()
            val coreOrder = WhitelistedLeague.entries.withIndex().associate { it.value.id to (20 + it.index) }
            return list
                .groupBy { it.idLeague }
                .entries
                .map { (leagueId, leagueMatches) ->
                    val whitelisted = WhitelistedLeague.fromId(leagueId)
                    val first = leagueMatches.first()
                    val badge = leagueMatches.firstNotNullOfOrNull {
                        it.leagueBadgeSmallUrl.ifBlank { null }
                    }.orEmpty()
                    val priority = leagueMatches.minOf { m ->
                        if (m.leaguePriority != 500) m.leaguePriority
                        else coreOrder[leagueId] ?: 90
                    }
                    val nameEn = first.leagueName.ifBlank { whitelisted?.displayNameEn ?: leagueId }
                    val nameAr = first.leagueNameAr.ifBlank { whitelisted?.displayNameAr ?: nameEn }
                    CompetitionMatchGroup(
                        leagueId = leagueId,
                        league = whitelisted,
                        fallbackName = nameEn,
                        leagueNameAr = nameAr,
                        badgeUrl = badge,
                        isCup = leagueMatches.any { it.isCup } || whitelisted?.isCup == true,
                        priority = priority,
                        matches = leagueMatches
                    )
                }
                .sortedWith(
                    compareByDescending<CompetitionMatchGroup> { group ->
                        group.matches.any { it.status.isLiveNow }
                    }
                        .thenBy { group -> group.priority }
                        .thenBy { group -> group.fallbackName.lowercase() }
                )
        }

    val trendingMovies: List<ResolvedTrendingMedia>
        get() = trendingItems.filter { it.item.isMovie }

    val trendingSeries: List<ResolvedTrendingMedia>
        get() = trendingItems.filter { !it.item.isMovie }
}

@HiltViewModel
class RadarViewModel @Inject constructor(
    private val sportsRadarRepository: SportsRadarRepository,
    private val sportsChannelMatcher: SportsChannelMatcher,
    private val trendingMediaRepository: TrendingMediaRepository,
    private val xtreamRepository: XtreamRepository,
    private val boxStore: BoxStore
) : ViewModel() {

    private val initialCachedMatches = sportsRadarRepository.getCachedMatchesIfFresh()
    private val initialCachedTrending = sportsRadarRepository.getCachedTrendingIfFresh()

    private val _uiState = MutableStateFlow(
        RadarUiState(
            isLoadingMatches = initialCachedMatches == null,
            matches = initialCachedMatches?.matches.orEmpty(),
            radarSource = initialCachedMatches?.source,
            isLoadingTrending = initialCachedTrending == null,
            trendingItems = initialCachedTrending.orEmpty()
        )
    )
    val uiState: StateFlow<RadarUiState> = _uiState.asStateFlow()

    private var indexWarmupJob: Deferred<Boolean>? = null
    private var broadcasterPreWarmJob: Job? = null

    init {
        // Cache-first on tab entry: serve fresh RAM/ObjectBox cache with zero re-fetch loops;
        // updates happen via explicit user pull-to-refresh or Refresh button.
        if (initialCachedMatches == null) {
            loadMatches(forceRefresh = false)
        } else {
            scheduleBroadcasterPreWarm(initialCachedMatches.matches)
        }
        if (initialCachedTrending == null) {
            loadTrending(forceRefresh = false)
        }
        indexWarmupJob = ensureSportsChannelIndexWarmAsync()
    }

    fun selectSubTab(tab: RadarSubTab) {
        _uiState.update { it.copy(activeSubTab = tab) }
    }

    fun selectLeagueFilter(leagueId: String?) {
        _uiState.update { it.copy(selectedLeagueId = leagueId) }
    }

    fun refreshCurrentTab() {
        when (_uiState.value.activeSubTab) {
            RadarSubTab.SPORTS_RADAR -> {
                sportsChannelMatcher.clearMatchResultCache()
                loadMatches(forceRefresh = true)
            }
            RadarSubTab.TRENDING_NOW -> loadTrending(forceRefresh = true)
        }
    }

    fun loadMatches(forceRefresh: Boolean = false) {
        if (!forceRefresh) {
            val cached = sportsRadarRepository.getCachedMatchesIfFresh()
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        isLoadingMatches = false,
                        isRefreshing = false,
                        matches = cached.matches,
                        radarSource = cached.source
                    )
                }
                scheduleBroadcasterPreWarm(cached.matches)
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { state ->
                if (forceRefresh && state.matches.isNotEmpty()) {
                    state.copy(isRefreshing = true)
                } else {
                    state.copy(isLoadingMatches = true, isRefreshing = forceRefresh)
                }
            }
            val result = sportsRadarRepository.getTodayMatches(forceRefresh = forceRefresh)
            _uiState.update { state ->
                val activeLeagueIds = result.matches.map { it.idLeague }.toSet()
                val keptSelection = state.selectedLeagueId?.takeIf { it in activeLeagueIds }
                state.copy(
                    isLoadingMatches = false,
                    isRefreshing = false,
                    matches = result.matches,
                    selectedLeagueId = keptSelection,
                    radarSource = result.source
                )
            }
            scheduleBroadcasterPreWarm(result.matches)
        }
    }

    private fun scheduleBroadcasterPreWarm(matches: List<RadarMatch>) {
        if (matches.isEmpty()) return
        broadcasterPreWarmJob?.cancel()
        broadcasterPreWarmJob = viewModelScope.launch {
            sportsRadarRepository.preWarmBroadcasters(matches, maxMatches = 12)
        }
    }

    fun loadTrending(forceRefresh: Boolean = false) {
        if (!forceRefresh) {
            val cached = sportsRadarRepository.getCachedTrendingIfFresh()
            if (cached != null) {
                _uiState.update {
                    it.copy(
                        isLoadingTrending = false,
                        trendingItems = cached
                    )
                }
                return
            }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingTrending = true) }
            val items = trendingMediaRepository.getTopTrending(limit = 40, forceRefresh = forceRefresh)
            sportsRadarRepository.saveTrendingInMemory(items)
            _uiState.update {
                it.copy(
                    isLoadingTrending = false,
                    trendingItems = items
                )
            }
        }
    }

    /**
     * Shares a single in-flight ObjectBox -> inverted-index warm-up job so clicking a match
     * NEVER triggers a redundant second full-playlist read from disk.
     */
    private fun ensureSportsChannelIndexWarmAsync(): Deferred<Boolean> {
        val currentJob = indexWarmupJob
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
        indexWarmupJob = newJob
        return newJob
    }

    fun onMatchClicked(match: RadarMatch) {
        // Finished matches show goal scorers + goal minutes instead of live TV channels
        if (match.status == RadarMatchStatus.FINISHED) {
            if (match.goals.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        selectedMatch = match,
                        isLoadingChannels = false,
                        matchedChannels = emptyList(),
                        isLoadingGoals = false,
                        matchGoals = match.goals
                    )
                }
                return
            }
            _uiState.update {
                it.copy(
                    selectedMatch = match,
                    isLoadingChannels = false,
                    matchedChannels = emptyList(),
                    isLoadingGoals = true,
                    matchGoals = emptyList()
                )
            }
            viewModelScope.launch {
                val goals = sportsRadarRepository.getMatchGoalTimeline(match.idEvent)
                _uiState.update { state ->
                    if (state.selectedMatch?.idEvent == match.idEvent) {
                        state.copy(
                            isLoadingGoals = false,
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
                        isLoadingChannels = false,
                        matchedChannels = instantHit,
                        isLoadingGoals = false,
                        matchGoals = emptyList()
                    )
                }
                return
            }

            // <5ms synchronous-index path when broadcasters & warm index are both ready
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
                        isLoadingChannels = false,
                        matchedChannels = matched,
                        isLoadingGoals = false,
                        matchGoals = emptyList()
                    )
                }
                return
            }
        }

        _uiState.update {
            it.copy(
                selectedMatch = hydratedMatch,
                isLoadingChannels = true,
                matchedChannels = emptyList(),
                isLoadingGoals = false,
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
                                isLoadingChannels = false,
                                matchedChannels = hydratedFromCache
                            )
                        } else {
                            state
                        }
                    }
                    return@launch
                }
            }

            // First-user cache miss: resolve broadcasters (Firestore -> API v2) & playlist index IN PARALLEL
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
                val updatedList = if (enrichedMatch.tvChannels.isNotEmpty() && match.tvChannels.isEmpty()) {
                    state.matches.map { if (it.idEvent == enrichedMatch.idEvent) enrichedMatch else it }
                } else {
                    state.matches
                }
                if (state.selectedMatch?.idEvent == hydratedMatch.idEvent) {
                    state.copy(
                        matches = updatedList,
                        selectedMatch = enrichedMatch,
                        isLoadingChannels = false,
                        matchedChannels = matched
                    )
                } else {
                    state.copy(matches = updatedList)
                }
            }
        }
    }

    private suspend fun tryHydrateFromSharedChannelGroups(
        eventId: String,
        groups: List<com.eliteprime.app.data.model.CachedMatchedChannelGroup>?
    ): List<MatchedRadarChannel> {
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

    fun dismissMatchChannelsDialog() {
        _uiState.update {
            it.copy(
                selectedMatch = null,
                isLoadingChannels = false,
                matchedChannels = emptyList(),
                isLoadingGoals = false,
                matchGoals = emptyList()
            )
        }
    }
}
