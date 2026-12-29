package com.eliteprime.app.ui.screens.brands

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.model.BeinShelfCurator
import com.eliteprime.app.data.model.BeinShelfTab
import com.eliteprime.app.data.model.BrandCardSpec
import com.eliteprime.app.data.model.BrandCatalogRegistry
import com.eliteprime.app.data.model.BrandChannelFilterEngine
import com.eliteprime.app.data.model.BrandChannelGroupingEngine
import com.eliteprime.app.data.model.BrandChannelListEntry
import com.eliteprime.app.data.model.BrandChannelQualityParser
import com.eliteprime.app.data.model.BrandQualityFilter
import com.eliteprime.app.data.model.BrandQualityPriority
import com.eliteprime.app.data.model.BrandResolvedChannel
import com.eliteprime.app.data.repository.BrandCatalogRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.StreamType
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlaybackState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.player.PlayerSurfaceResizeMode
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.navigation.LastDestinationStore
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

data class BrandCatalogUiState(
    val isDirectoryMode: Boolean = true,
    val openedFromDirectory: Boolean = false,
    val activeBrand: BrandCardSpec? = null,
    val brandCounts: Map<String, Int> = emptyMap(),
    val selectedQuality: BrandQualityFilter = BrandQualityFilter.ALL,
    val selectedBeinTab: BeinShelfTab = BeinShelfTab.SPORTS,
    val qualityPriority: BrandQualityPriority = BrandQualityPriority.RAW_FIRST,
    val showSecondaryQualityFilters: Boolean = false,
    val searchQuery: String = "",
    val allChannels: List<BrandResolvedChannel> = emptyList(),
    val filteredChannels: List<BrandResolvedChannel> = emptyList(),
    val groupedEntries: List<BrandChannelListEntry> = emptyList(),
    val expandedGroupKeys: Set<String> = emptySet(),
    val previewChannel: BrandResolvedChannel? = null,
    val qualityCounts: Map<BrandQualityFilter, Int> = emptyMap(),
    val beinTabCounts: Map<BeinShelfTab, Int> = emptyMap(),
    val isLoading: Boolean = false
)

@HiltViewModel
class BrandCatalogViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: BrandCatalogRepository,
    private val xtreamRepository: XtreamRepository,
    val playerEngine: PlayerEngine,
    val globalPlayerState: GlobalPlayerState,
    private val lastDestinationStore: LastDestinationStore
) : ViewModel() {

    private val initialBrandKey: String =
        (savedStateHandle.get<String>("brandKey") ?: BrandCatalogRegistry.KEY_EXPLORE_ALL)
            .trim()
            .lowercase()

    private val _uiState = MutableStateFlow(
        BrandCatalogUiState(
            isDirectoryMode = initialBrandKey == BrandCatalogRegistry.KEY_EXPLORE_ALL,
            activeBrand = BrandCatalogRegistry.findByKey(initialBrandKey),
            isLoading = true
        )
    )
    val uiState: StateFlow<BrandCatalogUiState> = _uiState.asStateFlow()

    private var loadBrandJob: Job? = null
    private var filterJob: Job? = null
    private var previewJob: Job? = null

    // TV D-pad focus memory surviving fullscreen & directory/brand transitions
    var lastFocusedListKey: String? = null
    var lastDirectoryBrandKey: String? = null

    init {
        val suppressInitialAutoPreview = lastDestinationStore.consumeSuppressAutoPreview()
        viewModelScope.launch {
            val counts = repository.getBrandCounts()
            _uiState.update { it.copy(brandCounts = counts) }
            if (initialBrandKey == BrandCatalogRegistry.KEY_EXPLORE_ALL) {
                _uiState.update { it.copy(isDirectoryMode = true, isLoading = false) }
            } else {
                loadBrandChannels(
                    brandKey = initialBrandKey,
                    fromDirectory = false,
                    autoPreview = !suppressInitialAutoPreview
                )
            }
        }
    }

    fun openBrand(brandKey: String) {
        val normalized = brandKey.trim().lowercase()
        if (normalized == BrandCatalogRegistry.KEY_EXPLORE_ALL) {
            openAllBrandsDirectory()
            return
        }
        val fromDir = _uiState.value.isDirectoryMode
        if (fromDir) {
            lastDirectoryBrandKey = normalized
        }
        lastFocusedListKey = null
        lastDestinationStore.recordInScreenRoute(
            route = "brand_catalog/${LastDestinationStore.encodeRouteSegment(normalized)}",
            isBack = false
        )
        loadBrandChannels(brandKey = normalized, fromDirectory = fromDir, autoPreview = true)
    }

    fun openAllBrandsDirectory() {
        loadBrandJob?.cancel()
        filterJob?.cancel()
        clearPreview()
        lastDestinationStore.recordInScreenRoute(
            route = "brand_catalog/${BrandCatalogRegistry.KEY_EXPLORE_ALL}",
            isBack = true
        )
        _uiState.update {
            it.copy(
                isDirectoryMode = true,
                openedFromDirectory = false,
                activeBrand = BrandCatalogRegistry.EXPLORE_ALL_CARD,
                selectedQuality = BrandQualityFilter.ALL,
                searchQuery = "",
                expandedGroupKeys = emptySet(),
                groupedEntries = emptyList(),
                isLoading = false
            )
        }
    }

    fun handleBack(): Boolean {
        val state = _uiState.value
        if (!state.isDirectoryMode && state.openedFromDirectory) {
            openAllBrandsDirectory()
            return true
        }
        return false
    }

    fun toggleGroupExpanded(groupKey: String) {
        _uiState.update { state ->
            val updated = if (groupKey in state.expandedGroupKeys) {
                state.expandedGroupKeys - groupKey
            } else {
                state.expandedGroupKeys + groupKey
            }
            state.copy(expandedGroupKeys = updated)
        }
    }

    fun selectQualityFilter(filter: BrandQualityFilter) {
        _uiState.update { it.copy(selectedQuality = filter) }
        recomputeFilteredAndGrouped(autoPreviewIfNone = false)
    }

    fun selectBeinTab(tab: BeinShelfTab) {
        _uiState.update {
            it.copy(
                selectedBeinTab = tab,
                selectedQuality = if (tab == BeinShelfTab.ALL) it.selectedQuality else BrandQualityFilter.ALL,
                expandedGroupKeys = emptySet()
            )
        }
        recomputeFilteredAndGrouped(autoPreviewIfNone = false)
    }

    fun toggleQualityPriority() {
        _uiState.update { state ->
            val next = if (state.qualityPriority == BrandQualityPriority.RAW_FIRST) {
                BrandQualityPriority.UHD_FIRST
            } else {
                BrandQualityPriority.RAW_FIRST
            }
            state.copy(qualityPriority = next)
        }
        recomputeFilteredAndGrouped(autoPreviewIfNone = false)
    }

    fun toggleSecondaryQualityFilters() {
        _uiState.update { state ->
            val nextShow = !state.showSecondaryQualityFilters
            val nextQuality = if (!nextShow && state.selectedQuality.isSecondary) {
                BrandQualityFilter.ALL
            } else {
                state.selectedQuality
            }
            state.copy(
                showSecondaryQualityFilters = nextShow,
                selectedQuality = nextQuality
            )
        }
        recomputeFilteredAndGrouped(autoPreviewIfNone = false)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        recomputeFilteredAndGrouped(autoPreviewIfNone = false)
    }

    fun previewChannel(channel: BrandResolvedChannel, forceRestart: Boolean = false) {
        val current = _uiState.value.previewChannel
        val activeEngineStreamId = playerEngine.prepareStatus.value?.streamId
        val engineState = playerEngine.playbackState.value
        val alreadyPrepared = activeEngineStreamId == channel.streamId &&
            engineState != PlaybackState.IDLE &&
            engineState != PlaybackState.ERROR

        if (!forceRestart && current?.streamId == channel.streamId && (playerEngine.isPlaying.value || alreadyPrepared)) {
            if (!playerEngine.isPlaying.value) {
                playerEngine.play()
            }
            return
        }

        _uiState.update { it.copy(previewChannel = channel) }

        if (!forceRestart && alreadyPrepared) {
            if (!playerEngine.isPlaying.value) {
                playerEngine.play()
            }
            return
        }

        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            val plan = xtreamRepository.buildLivePlaybackPlan(channel.streamId) ?: return@launch
            playerEngine.prepare(
                StreamInfo(
                    streamId = channel.streamId,
                    name = channel.displayName,
                    url = plan.primaryUrl,
                    streamType = plan.streamType,
                    isLive = true,
                    fallbackUrls = plan.fallbackUrls,
                    liveFormatMode = plan.formatMode
                )
            )
            playerEngine.play()
        }
    }

    fun switchChannelRelative(offset: Int) {
        val channels = _uiState.value.filteredChannels
        if (channels.isEmpty()) return
        val currentId = _uiState.value.previewChannel?.streamId
        val currentIndex = channels.indexOfFirst { it.streamId == currentId }
        val nextIndex = if (currentIndex < 0) {
            0
        } else {
            (currentIndex + offset + channels.size) % channels.size
        }
        val target = channels[nextIndex]
        updateFocusKeyForChannel(target)
        previewChannel(target)
    }

    fun toggleAspectRatio() {
        val nextMode = when (globalPlayerState.resizeMode.value) {
            PlayerSurfaceResizeMode.FIT -> PlayerSurfaceResizeMode.FILL
            PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> PlayerSurfaceResizeMode.ZOOM
            PlayerSurfaceResizeMode.ZOOM -> PlayerSurfaceResizeMode.FIT
        }
        globalPlayerState.updateResizeMode(nextMode)
    }

    fun retryPlayback() {
        val current = _uiState.value.previewChannel ?: return
        previewChannel(current, forceRestart = true)
    }

    fun resumePreviewIfNeeded() {
        val state = _uiState.value
        if (state.isDirectoryMode) return
        val current = state.previewChannel ?: return
        val activeEngineStreamId = playerEngine.prepareStatus.value?.streamId
        val engineState = playerEngine.playbackState.value
        if (activeEngineStreamId == current.streamId &&
            engineState != PlaybackState.IDLE &&
            engineState != PlaybackState.ERROR
        ) {
            if (!playerEngine.isPlaying.value) {
                playerEngine.play()
            }
        } else if (!playerEngine.isPlaying.value) {
            previewChannel(current, forceRestart = true)
        }
    }

    fun stopPreviewForLifecycle() {
        previewJob?.cancel()
        playerEngine.stop()
    }

    fun clearPreview() {
        previewJob?.cancel()
        globalPlayerState.hide()
        playerEngine.stop()
        _uiState.update { it.copy(previewChannel = null) }
    }

    private fun updateFocusKeyForChannel(channel: BrandResolvedChannel) {
        val entries = _uiState.value.groupedEntries
        for (entry in entries) {
            when (entry) {
                is BrandChannelListEntry.Single -> {
                    if (entry.channel.streamId == channel.streamId) {
                        lastFocusedListKey = entry.stableKey
                        return
                    }
                }
                is BrandChannelListEntry.Group -> {
                    val match = entry.channels.firstOrNull { it.streamId == channel.streamId }
                    if (match != null) {
                        val expanded = entry.stableKey in _uiState.value.expandedGroupKeys
                        lastFocusedListKey = if (expanded) {
                            "${entry.stableKey}_ch_${match.streamId}_${match.categoryId}"
                        } else {
                            entry.stableKey
                        }
                        return
                    }
                }
            }
        }
    }

    fun toggleMute() {
        playerEngine.toggleMute()
    }

    fun toggleFavorite(streamId: Long) {
        viewModelScope.launch {
            val newFavorite = repository.toggleChannelFavorite(streamId)
            _uiState.update { state ->
                val updatedAll = state.allChannels.map { ch ->
                    if (ch.streamId == streamId) ch.copy(isFavorite = newFavorite) else ch
                }
                val updatedPreview = state.previewChannel?.let { p ->
                    if (p.streamId == streamId) p.copy(isFavorite = newFavorite) else p
                }
                state.copy(
                    allChannels = updatedAll,
                    previewChannel = updatedPreview
                )
            }
            recomputeFilteredAndGrouped(autoPreviewIfNone = false)
        }
    }

    private fun loadBrandChannels(
        brandKey: String,
        fromDirectory: Boolean,
        autoPreview: Boolean = true
    ) {
        loadBrandJob?.cancel()
        filterJob?.cancel()
        clearPreview()

        val spec = BrandCatalogRegistry.findByKey(brandKey)
            ?: BrandCardSpec(
                key = brandKey,
                displayName = brandKey.replace('_', ' ').replaceFirstChar { it.uppercase() },
                drawableRes = null,
                defaultCount = 0
            )
        _uiState.update {
            it.copy(
                isDirectoryMode = false,
                openedFromDirectory = fromDirectory,
                activeBrand = spec,
                selectedQuality = BrandQualityFilter.ALL,
                selectedBeinTab = BeinShelfTab.SPORTS,
                showSecondaryQualityFilters = false,
                searchQuery = "",
                allChannels = emptyList(),
                filteredChannels = emptyList(),
                groupedEntries = emptyList(),
                expandedGroupKeys = emptySet(),
                previewChannel = null,
                qualityCounts = emptyMap(),
                beinTabCounts = emptyMap(),
                isLoading = true
            )
        }

        loadBrandJob = viewModelScope.launch {
            val channels = repository.getResolvedChannelsForBrand(brandKey)
            val priority = _uiState.value.qualityPriority
            val (counts, beinCounts) = withContext(Dispatchers.Default) {
                val qCounts = BrandChannelFilterEngine.computeQualityCounts(channels)
                val bCounts = if (brandKey == "bein") {
                    BeinShelfCurator.computeTabCounts(channels, priority)
                } else {
                    emptyMap()
                }
                qCounts to bCounts
            }
            _uiState.update {
                it.copy(
                    allChannels = channels,
                    qualityCounts = counts,
                    beinTabCounts = beinCounts
                )
            }
            recomputeFilteredAndGrouped(autoPreviewIfNone = autoPreview)
        }
    }

    private fun recomputeFilteredAndGrouped(autoPreviewIfNone: Boolean) {
        filterJob?.cancel()
        val snapshot = _uiState.value
        val brandKey = snapshot.activeBrand?.key.orEmpty()
        val isCuratedBeinTab = brandKey == "bein" && snapshot.selectedBeinTab != BeinShelfTab.ALL

        filterJob = viewModelScope.launch {
            val (filtered, grouped) = withContext(Dispatchers.Default) {
                if (isCuratedBeinTab) {
                    val curated = BeinShelfCurator.channelsForTab(
                        allChannels = snapshot.allChannels,
                        tab = snapshot.selectedBeinTab,
                        priority = snapshot.qualityPriority
                    )
                    val trimmedQuery = snapshot.searchQuery.trim()
                    val matched = if (trimmedQuery.isEmpty()) {
                        curated
                    } else {
                        curated.filter { ch ->
                            ch.displayName.contains(trimmedQuery, ignoreCase = true) ||
                                ch.rawName.contains(trimmedQuery, ignoreCase = true) ||
                                BrandChannelQualityParser.foldUnicode(ch.rawName)
                                    .contains(trimmedQuery, ignoreCase = true)
                        }
                    }
                    matched to BrandChannelGroupingEngine.buildFlatEntries(matched, brandKey)
                } else {
                    val f = BrandChannelFilterEngine.filterChannels(
                        channels = snapshot.allChannels,
                        qualityFilter = snapshot.selectedQuality,
                        query = snapshot.searchQuery,
                        priority = snapshot.qualityPriority
                    )
                    val g = BrandChannelGroupingEngine.buildEntries(
                        channels = f,
                        brandKey = brandKey,
                        priority = snapshot.qualityPriority
                    )
                    f to g
                }
            }

            _uiState.update { state ->
                state.copy(
                    filteredChannels = filtered,
                    groupedEntries = grouped,
                    isLoading = false
                )
            }

            if (autoPreviewIfNone && _uiState.value.previewChannel == null && !_uiState.value.isDirectoryMode) {
                val firstChannel = when (val firstEntry = grouped.firstOrNull()) {
                    is BrandChannelListEntry.Group -> firstEntry.channels.firstOrNull()
                    is BrandChannelListEntry.Single -> firstEntry.channel
                    null -> filtered.firstOrNull()
                }
                if (firstChannel != null) {
                    previewChannel(firstChannel)
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        previewJob?.cancel()
        if (globalPlayerState.mode.value != PlayerViewMode.FULLSCREEN) {
            playerEngine.stop()
        }
    }
}
