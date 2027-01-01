package com.eliteprime.app.ui.screens.live

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.app.Application
import android.util.Log
import com.eliteprime.app.R
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.repository.CategoryOrderHelper
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.KidsCatalogFilter
import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.StreamType
import com.eliteprime.app.player.GlobalPlayerState
import com.eliteprime.app.player.PlayerEngine
import com.eliteprime.app.ui.navigation.LastDestinationStore
import com.eliteprime.app.player.PlayerSurfaceResizeMode
import com.eliteprime.app.player.PlayerViewMode
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.SearchTextNormalizer
import com.google.firebase.perf.FirebasePerformance
import com.google.firebase.perf.metrics.Trace
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.player.LiveAudioInjectorManager
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import javax.inject.Inject

enum class LiveSearchScope {
    CURRENT_CATEGORY,
    ALL_CHANNELS
}

@HiltViewModel
class LiveViewModel @Inject constructor(
    private val boxStore: BoxStore,
    val playerEngine: PlayerEngine,
    val globalPlayerState: GlobalPlayerState,
    private val xtreamRepository: XtreamRepository,
    val preferenceRepository: PreferenceRepository,
    val liveAudioInjectorManager: LiveAudioInjectorManager,
    private val lastDestinationStore: LastDestinationStore,
    private val profileRepository: ProfileRepository,
    private val cloudflareConfigRepository: CloudflareConfigRepository,
    private val application: Application,
    private val savedHandle: SavedStateHandle
) : ViewModel() {

    fun consumeSuppressAutoPreview(): Boolean = lastDestinationStore.consumeSuppressAutoPreview()

    companion object {
        const val CAT_ID_FAVORITES = -1L
        const val CAT_ID_RECENT = -2L
    }

    val commentarySources: StateFlow<List<CommentaryAudioSource>> = liveAudioInjectorManager.availableSources
    val selectedCommentarySource: StateFlow<CommentaryAudioSource> = liveAudioInjectorManager.selectedSource
    val isCommentaryInjecting: StateFlow<Boolean> = liveAudioInjectorManager.isInjecting

    val currentAudioSourceUrl: StateFlow<String> = liveAudioInjectorManager.selectedSource
        .map { it.streamUrl }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val audioDelayMs: StateFlow<Long> = liveAudioInjectorManager.audioDelayMs

    fun switchAudioSource(url: String) {
        liveAudioInjectorManager.switchAudioSource(url)
    }

    fun setAudioDelay(delay: Long) {
        liveAudioInjectorManager.setAudioDelay(delay, viewModelScope)
    }

    fun adjustAudioSync(deltaMs: Long) {
        liveAudioInjectorManager.adjustAudioSync(deltaMs, viewModelScope)
    }

    fun resetAudioSync() {
        liveAudioInjectorManager.resetSync()
    }

    fun resetAudioToOriginal() {
        liveAudioInjectorManager.resetAudioToOriginal()
    }

    fun holdPrimaryStream(holdMs: Long) {
        liveAudioInjectorManager.holdPrimaryStream(holdMs, viewModelScope)
    }

    fun toggleMute() {
        playerEngine.toggleMute()
        if (liveAudioInjectorManager.isInjecting.value) {
            playerEngine.setVolume(0.0f)
            liveAudioInjectorManager.setMuted(playerEngine.isMuted.value)
        }
    }


    private val categoryBox = boxStore.boxFor(Category::class.java)
    private val liveBox = boxStore.boxFor(LiveStream::class.java)
    private val epgBox = boxStore.boxFor(EPGProgram::class.java)
    private val customGroupBox = boxStore.boxFor(CustomGroup::class.java)
    private val groupMembershipBox = boxStore.boxFor(GroupMembership::class.java)

    private val _selectedCategoryId = MutableStateFlow<Long?>(null)
    private val _searchQuery = MutableStateFlow(savedHandle["search"] ?: "")
    private val _page = MutableStateFlow(0)

    private val _previewChannel = MutableStateFlow<LiveStream?>(null)
    val previewChannel = _previewChannel.asStateFlow()
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isReorderMode = MutableStateFlow(false)
    val isReorderMode = _isReorderMode.asStateFlow()

    private val _isChannelReorderMode = MutableStateFlow(false)
    val isChannelReorderMode = _isChannelReorderMode.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun syncCatalog(onComplete: (Boolean) -> Unit = {}) {
        if (_isSyncing.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isSyncing.value = true
            try {
                xtreamRepository.syncCategories()
                xtreamRepository.syncAllStreams({}, {}, {})
                _channelRefreshTrigger.tryEmit(Unit)
                withContext(Dispatchers.Main) {
                    onComplete(true)
                }
            } catch (e: Exception) {
                Log.e("LiveViewModel", "Sync failed", e)
                withContext(Dispatchers.Main) {
                    onComplete(false)
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private val _reorderCategories = MutableStateFlow<List<Category>>(emptyList())
    val reorderCategories: StateFlow<List<Category>> = _reorderCategories.asStateFlow()
    private val _reorderChannels = MutableStateFlow<List<LiveStream>>(emptyList())

    // True lazy: counts are loaded per-category only when item scrolls into view
    private val _categoryCounts = MutableStateFlow<Map<Long, Int>>(emptyMap())
    private val loadedCountIds = mutableSetOf<Long>()

    // Focus position state — backed by SavedStateHandle so focus survives
    // ViewModel destruction in Lite mode (hub-and-spoke popUpTo)
    private val _lastFocusedCategoryId = MutableStateFlow<Long?>(savedHandle["focusCat"])
    private val _lastFocusedItemId = MutableStateFlow<Long?>(savedHandle["focusItem"])

    private val _selectedReorderCategoryIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedReorderCategoryIds = _selectedReorderCategoryIds.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val categoriesFlow: StateFlow<List<Category>> = combine(
        run {
            val q = categoryBox.query().build()
            q.flow().onCompletion { runCatching { q.close() } }
        },
        run {
            val q = customGroupBox.query().build()
            q.flow().onCompletion { runCatching { q.close() } }
        },
        preferenceRepository.hideNonArContent,
        profileRepository.activeProfile,
        cloudflareConfigRepository.brandConfig
    ) { providerCats, customGroups, hideNonAr, activeProfile, brandConfig ->
        val isKidsMode = activeProfile.isKids
        val kidsConfig = brandConfig.kidsProfile
        val virtualCats = listOf(
            Category(id = CAT_ID_FAVORITES, categoryName = application.getString(R.string.nav_favorites), isVirtual = true),
            Category(id = CAT_ID_RECENT, categoryName = application.getString(R.string.nav_recent), isVirtual = true)
        )
        val customGroupCats = if (isKidsMode) {
            emptyList()
        } else {
            customGroups
                .filter { it.groupType == "live" }
                .map { cg ->
                    Category(id = cg.id + 1000000, categoryName = cg.name, isVirtual = true, order = cg.groupOrder)
                }
        }
        val filteredProviderCats = providerCats.filter {
            it.type == "live" && !it.isHidden &&
                (!isKidsMode || KidsCatalogFilter.isAllowedLiveCategory(it.categoryId, it.categoryName, kidsConfig)) &&
                (isKidsMode || shouldShowByContentFilter(it.categoryName, hideNonAr))
        }
        (virtualCats + customGroupCats + filteredProviderCats).sortedBy { it.order }
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Debounce only non-empty queries; empty (initial/default) emits immediately
    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    private val debouncedSearchQuery = _searchQuery
        .flatMapLatest { query ->
            if (query.isEmpty()) flowOf(query)
            else flowOf(query).debounce(300)
        }
        .distinctUntilChanged()

    private val _channelRefreshTrigger = MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }

    init {
        preferenceRepository.hideNonArContent
            .drop(1)
            .onEach { _channelRefreshTrigger.tryEmit(Unit) }
            .launchIn(viewModelScope)

        profileRepository.activeProfile
            .map { "${it.id}:${it.isKids}:${it.favoriteLiveIds.size}" }
            .distinctUntilChanged()
            .drop(1)
            .onEach { _channelRefreshTrigger.tryEmit(Unit) }
            .launchIn(viewModelScope)

        viewModelScope.launch(Dispatchers.IO) {
            categoriesFlow.collect { cats ->
                if (cats.isEmpty()) return@collect
                try {
                    val newCounts = mutableMapOf<Long, Int>()
                    for (category in cats) {
                        if (loadedCountIds.add(category.id)) {
                            val count = runCatching {
                                when (category.id) {
                                    CAT_ID_FAVORITES -> liveBox.query()
                                        .equal(LiveStream_.isFavorite, true)
                                        .build().use { it.count().toInt() }
                                    CAT_ID_RECENT -> liveBox.query()
                                        .greater(LiveStream_.lastWatchedAt, 0L)
                                        .build().use { it.count().toInt() }
                                    else -> {
                                        if (category.id >= 1000000) {
                                            val realGroupId = category.id - 1000000
                                            groupMembershipBox.query()
                                                .equal(GroupMembership_.groupId, realGroupId)
                                                .build().use { it.count().toInt() }
                                        } else {
                                            liveBox.query()
                                                .equal(LiveStream_.remoteCategoryId, category.categoryId, StringOrder.CASE_INSENSITIVE)
                                                .build().use { it.count().toInt() }
                                        }
                                    }
                                }
                            }.getOrDefault(0)
                            if (count > 0) {
                                newCounts[category.id] = count
                            }
                        }
                    }
                    if (newCounts.isNotEmpty()) {
                        _categoryCounts.update { it + newCounts }
                    }
                } finally {
                    runCatching { boxStore.closeThreadResources() }
                }
            }
        }
    }

    private val _searchScope = MutableStateFlow(LiveSearchScope.CURRENT_CATEGORY)
    val searchScope: StateFlow<LiveSearchScope> = _searchScope.asStateFlow()

    fun setSearchScope(scope: LiveSearchScope) {
        _searchScope.value = scope
    }

    fun toggleSearchScope() {
        _searchScope.value = if (_searchScope.value == LiveSearchScope.CURRENT_CATEGORY) {
            LiveSearchScope.ALL_CHANNELS
        } else {
            LiveSearchScope.CURRENT_CATEGORY
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val filteredChannelsFlow = combine(
        _selectedCategoryId,
        debouncedSearchQuery,
        _searchScope,
        categoriesFlow,
        _channelRefreshTrigger
    ) { selectedId, query, scope, allCategories, _ ->
        val hideNonAr = preferenceRepository.hideNonArContent.value
        val currentId = selectedId 
            ?: allCategories.find { it.id == CAT_ID_FAVORITES }?.id 
            ?: allCategories.firstOrNull()?.id
            ?: return@combine emptyList<LiveStream>()

        val currentSelected = allCategories.find { it.id == currentId } ?: allCategories.firstOrNull() ?: return@combine emptyList<LiveStream>()
        try {
            val rawChannels = if (query.isNotBlank()) {
                val preparedQuery = SearchTextNormalizer.prepareQuery(query)
                val nameCond = SearchTextNormalizer.buildObjectBoxNameCondition(LiveStream_.name, preparedQuery)
                if (nameCond == null) {
                    emptyList()
                } else {
                    val visibleAndName = LiveStream_.isHidden.equal(false).and(nameCond)
                    runCatching {
                        if (scope == LiveSearchScope.ALL_CHANNELS) {
                            liveBox.query(visibleAndName)
                                .order(LiveStream_.order)
                                .build()
                                .use { it.find(0, 500) }
                                .filter { SearchTextNormalizer.matchesQuery(it.name, preparedQuery) }
                        } else {
                            when (currentId) {
                                CAT_ID_FAVORITES -> {
                                    liveBox.query(visibleAndName.and(LiveStream_.isFavorite.equal(true)))
                                        .order(LiveStream_.order)
                                        .build().use { it.find() }
                                        .filter { SearchTextNormalizer.matchesQuery(it.name, preparedQuery) }
                                }
                                CAT_ID_RECENT -> {
                                    liveBox.query(visibleAndName.and(LiveStream_.lastWatchedAt.greater(0L)))
                                        .orderDesc(LiveStream_.lastWatchedAt)
                                        .build()
                                        .use { it.find(0, 100) }
                                        .filter { SearchTextNormalizer.matchesQuery(it.name, preparedQuery) }
                                }
                                else -> {
                                    if (currentId >= 1000000) {
                                        val realGroupId = currentId - 1000000
                                        val memberships = groupMembershipBox.query()
                                            .equal(GroupMembership_.groupId, realGroupId)
                                            .order(GroupMembership_.order)
                                            .build().use { it.find() }
                                        val streamIds = memberships.map { it.streamId }
                                        liveBox.get(streamIds).filterNotNull()
                                            .filter { !it.isHidden && SearchTextNormalizer.matchesQuery(it.name, preparedQuery) }
                                    } else {
                                        liveBox.query(
                                            visibleAndName.and(
                                                LiveStream_.remoteCategoryId.equal(
                                                    currentSelected.categoryId,
                                                    StringOrder.CASE_INSENSITIVE
                                                )
                                            )
                                        )
                                            .order(LiveStream_.order)
                                            .build().use { it.find() }
                                            .filter { SearchTextNormalizer.matchesQuery(it.name, preparedQuery) }
                                    }
                                }
                            }
                        }
                    }.getOrDefault(emptyList())
                }
            } else {
                runCatching {
                    when (currentId) {
                        CAT_ID_FAVORITES -> {
                            val favs = liveBox.query()
                                .equal(LiveStream_.isHidden, false)
                                .equal(LiveStream_.isFavorite, true)
                                .order(LiveStream_.order)
                                .build().use { it.find() }
                            if (favs.isEmpty() && selectedId == null) {
                                val fallback = allCategories.firstOrNull { !it.isVirtual }
                                if (fallback != null) {
                                    liveBox.query()
                                        .equal(LiveStream_.isHidden, false)
                                        .equal(LiveStream_.remoteCategoryId, fallback.categoryId, StringOrder.CASE_INSENSITIVE)
                                        .order(LiveStream_.order)
                                        .build().use { it.find() }
                                } else favs
                            } else favs
                        }
                        CAT_ID_RECENT -> {
                            liveBox.query()
                                .equal(LiveStream_.isHidden, false)
                                .greater(LiveStream_.lastWatchedAt, 0L)
                                .orderDesc(LiveStream_.lastWatchedAt)
                                .build()
                                .use { it.find(0, 100) }
                        }
                        else -> {
                            if (currentId >= 1000000) {
                                val realGroupId = currentId - 1000000
                                val memberships = groupMembershipBox.query()
                                    .equal(GroupMembership_.groupId, realGroupId)
                                    .order(GroupMembership_.order)
                                    .build().use { it.find() }
                                val streamIds = memberships.map { it.streamId }
                                liveBox.get(streamIds).filterNotNull().filter { !it.isHidden }
                            } else {
                                liveBox.query()
                                    .equal(LiveStream_.isHidden, false)
                                    .equal(LiveStream_.remoteCategoryId, currentSelected.categoryId, StringOrder.CASE_INSENSITIVE)
                                    .order(LiveStream_.order)
                                    .build().use { it.find() }
                            }
                        }
                    }
                }.getOrDefault(emptyList())
            }

            val isKidsMode = profileRepository.activeProfile.value.isKids
            val kidsConfig = cloudflareConfigRepository.brandConfig.value.kidsProfile
            val afterContentFilter = if (!isKidsMode && hideNonAr && currentId != CAT_ID_FAVORITES && currentId != CAT_ID_RECENT) {
                rawChannels.filter { shouldShowByContentFilter(it.name, true) }
            } else {
                rawChannels
            }
            if (isKidsMode) {
                afterContentFilter.filter { ch ->
                    if (KidsCatalogFilter.isBlockedForKids(ch.name)) {
                        false
                    } else {
                        val catName = runCatching { ch.category.target?.categoryName }.getOrNull()
                        val catId = ch.remoteCategoryId ?: runCatching { ch.category.target?.categoryId }.getOrNull()
                        KidsCatalogFilter.isAllowedLiveCategory(catId, catName, kidsConfig) ||
                            (kidsConfig.normalizedLiveCategoryIds().isEmpty() && KidsCatalogFilter.matchesKidsKeyword(ch.name))
                    }
                }
            } else {
                afterContentFilter
            }
        } finally {
            runCatching { boxStore.closeThreadResources() }
        }
    }.flowOn(Dispatchers.IO)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<LiveUiState> = combine(
        categoriesFlow,
        _selectedCategoryId,
        filteredChannelsFlow,
        _categoryCounts,
        combine(_isReorderMode, _reorderCategories, _isChannelReorderMode, _reorderChannels, _searchScope) { a, b, c, d, e -> Quint(a, b, c, d, e) }
    ) { allCategories, selectedId, channels, counts, quint ->
        if (channels.isNotEmpty() && browsingTrace != null) {
            browsingTrace?.stop()
            browsingTrace = null
        }
        val (reorderMode, reorderList, channelReorderMode, channelReorderList, scope) = quint
        
        val categories = if (reorderMode) reorderList else allCategories
        val currentId = selectedId 
            ?: allCategories.find { it.id == CAT_ID_FAVORITES }?.id 
            ?: allCategories.firstOrNull()?.id
            ?: 0L
            
        val currentSelected = categories.find { it.id == currentId } ?: categories.firstOrNull()

        LiveUiState(
            categories = categories,
            categoryCounts = counts,
            selectedCategory = currentSelected,
            filteredChannels = if (channelReorderMode) channelReorderList else (if (reorderMode) emptyList() else channels),
            isLoading = false,
            isCategoryReorderMode = reorderMode,
            isChannelReorderMode = channelReorderMode,
            searchScope = scope
        )
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.Lazily, LiveUiState(isLoading = true))

    // Focus position state — survives navigation because it lives in the ViewModel
    val lastFocusedCategoryId: StateFlow<Long?> = _lastFocusedCategoryId.asStateFlow()
    val lastFocusedItemId: StateFlow<Long?> = _lastFocusedItemId.asStateFlow()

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

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentEpg: StateFlow<List<EPGProgram>> = _previewChannel.flatMapLatest { channel ->
        if (channel == null) flowOf(emptyList())
        else {
            val query = epgBox.query()
                .equal(EPGProgram_.channelId, channel.id)
                .order(EPGProgram_.startTimestamp)
                .build()
            query.flow().onCompletion {
                runCatching { query.close() }
            }
        }
    }
    .flowOn(Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private var browsingTrace: Trace? = null

    fun selectCategory(category: Category) {
        if (_selectedCategoryId.value == category.id && _lastFocusedItemId.value != null) {
            return
        }
        browsingTrace = FirebasePerformance.getInstance().newTrace("live_category_load_time")
        browsingTrace?.start()
        
        _page.value = 0
        _selectedCategoryId.value = category.id
        if (_searchQuery.value.isNotEmpty()) {
            _searchQuery.value = ""
            savedHandle["search"] = ""
        }
        _lastFocusedItemId.value = null
    }

    /** Like selectCategory but preserves lastFocusedItemId for focus restoration. */
    fun selectCategoryForRestore(category: Category) {
        browsingTrace = FirebasePerformance.getInstance().newTrace("live_category_load_time")
        browsingTrace?.start()
        
        _page.value = 0
        _selectedCategoryId.value = category.id
        if (_searchQuery.value.isNotEmpty()) {
            _searchQuery.value = ""
            savedHandle["search"] = ""
        }
    }

    /** Lazy: call this from the compose item — runs count() only for this category, one-shot */
    fun loadCategoryCount(category: Category) {
        if (!loadedCountIds.add(category.id)) return
        viewModelScope.launch(Dispatchers.IO) {
            val count = runCatching {
                when (category.id) {
                    CAT_ID_FAVORITES -> liveBox.query()
                        .equal(LiveStream_.isFavorite, true)
                        .build().use { it.count().toInt() }
                    CAT_ID_RECENT -> liveBox.query()
                        .greater(LiveStream_.lastWatchedAt, 0L)
                        .build().use { it.count().toInt() }
                    else -> {
                        if (category.id >= 1000000) {
                            val realGroupId = category.id - 1000000
                            groupMembershipBox.query()
                                .equal(GroupMembership_.groupId, realGroupId)
                                .build().use { it.count().toInt() }
                        } else {
                            liveBox.query()
                                .equal(LiveStream_.remoteCategoryId, category.categoryId, StringOrder.CASE_INSENSITIVE)
                                .build().use { it.count().toInt() }
                        }
                    }
                }
            }.getOrElse { e ->
                Log.e("LiveViewModel", "Error loading category count for ${category.categoryName}", e)
                loadedCountIds.remove(category.id)
                0
            }
            if (count > 0) {
                _categoryCounts.update { it + (category.id to count) }
            }
        }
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

    suspend fun getLiveCategoriesWithChannels(): List<LiveCategory> = withContext(Dispatchers.IO) {
        val cats = categoryBox.query()
            .equal(Category_.type, "live", StringOrder.CASE_INSENSITIVE)
            .order(Category_.order)
            .build().use { it.find() }
        val allStreams = liveBox.query()
            .equal(LiveStream_.isHidden, false)
            .order(LiveStream_.order)
            .build().use { it.find() }

        val favoriteStreams = allStreams.filter { it.isFavorite }
        val favCategory = LiveCategory(
            id = "favorites",
            name = application.getString(R.string.nav_favorites),
            channelCount = favoriteStreams.size,
            channels = favoriteStreams.mapIndexed { idx, ch ->
                ChannelItem(
                    id = ch.id.toString(),
                    channelNumber = (idx + 1).toString(),
                    name = ch.name,
                    quality = if (ch.name.contains("4K", ignoreCase = true)) "4K UHD" else "FHD",
                    logoUrl = ch.streamIcon,
                    isFavorite = true
                )
            }
        )

        val regularCategories = cats.map { cat ->
            val catStreams = allStreams
                .filter { it.remoteCategoryId.equals(cat.categoryId, ignoreCase = true) }
                .sortedBy { it.order }
            LiveCategory(
                id = cat.categoryId,
                name = cat.categoryName,
                channelCount = catStreams.size,
                channels = catStreams.mapIndexed { idx, ch ->
                    ChannelItem(
                        id = ch.id.toString(),
                        channelNumber = (idx + 1).toString(),
                        name = ch.name,
                        quality = if (ch.name.contains("4K", ignoreCase = true)) "4K UHD" else "FHD",
                        logoUrl = ch.streamIcon,
                        isFavorite = ch.isFavorite
                    )
                }
            )
        }.filter { it.channels.isNotEmpty() }

        listOf(favCategory) + regularCategories
    }

    fun getLiveStream(streamId: Long): LiveStream? = liveBox.get(streamId)

    fun stopPlayback() {
        zapRevertJob?.cancel()
        liveAudioInjectorManager.release()
        playerEngine.stop()
        _previewChannel.value = null
    }

    fun syncPlayingChannel(channel: LiveStream) {
        _previewChannel.value = channel
        lastStableChannel = channel
        viewModelScope.launch {
            xtreamRepository.fetchEpgForChannel(channel)
        }
    }

    private var lastStableChannel: LiveStream? = null
    private var zapRevertJob: Job? = null

    fun previewChannel(channel: LiveStream) {
        if (_previewChannel.value?.id == channel.id && playerEngine.isPlaying.value) return
        
        // Ensure previous commentary stream is released and HTTP connections are closed on channel switch
        liveAudioInjectorManager.release()
        _previewChannel.value = channel
        
        // Update last watched timestamp so it shows in Recents immediately
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val freshChannel = liveBox.get(channel.id)
                if (freshChannel != null) {
                    freshChannel.lastWatchedAt = System.currentTimeMillis()
                    liveBox.put(freshChannel)
                    if (_selectedCategoryId.value == CAT_ID_RECENT) {
                        _channelRefreshTrigger.tryEmit(Unit)
                    }
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
        
        // Handle Zap Auto Revert
        zapRevertJob?.cancel()
        if (preferenceRepository.zapAutoRevert.value) {
            zapRevertJob = viewModelScope.launch {
                delay(5000)
                if (lastStableChannel != null && lastStableChannel!!.id != channel.id) {
                    previewChannel(lastStableChannel!!)
                }
            }
        }

        viewModelScope.launch {
            xtreamRepository.fetchEpgForChannel(channel)
            val plan = xtreamRepository.buildLivePlaybackPlan(channel.id)
            if (plan != null) {
                liveAudioInjectorManager.initSources(plan.primaryUrl)
                playerEngine.prepare(
                    StreamInfo(
                        streamId = channel.id,
                        name = channel.name,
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
    }

    fun switchChannelRelative(offset: Int) {
        val channels = uiState.value.filteredChannels
        if (channels.isEmpty()) return
        val currentId = _previewChannel.value?.id
        val currentIndex = channels.indexOfFirst { it.id == currentId }
        val nextIndex = if (currentIndex < 0) {
            0
        } else {
            (currentIndex + offset + channels.size) % channels.size
        }
        val target = channels[nextIndex]
        recordFocusedItem(target.id)
        previewChannel(target)
        confirmChannel(target)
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
        val ch = _previewChannel.value ?: return
        liveAudioInjectorManager.release()
        _previewChannel.value = null
        previewChannel(ch)
    }

    fun confirmChannel(channel: LiveStream) {
        zapRevertJob?.cancel()
        lastStableChannel = channel
        
        // Update last watched timestamp for Recents
        viewModelScope.launch(Dispatchers.IO) {
            try {
                channel.lastWatchedAt = System.currentTimeMillis()
                liveBox.put(channel)
                if (_selectedCategoryId.value == CAT_ID_RECENT) {
                    _channelRefreshTrigger.tryEmit(Unit)
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    fun toggleFavorite(channel: LiveStream) {
        channel.isFavorite = !channel.isFavorite
        profileRepository.recordFavoriteChange(ProfileRepository.TYPE_LIVE, channel.id, channel.isFavorite)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                liveBox.put(channel)
                _channelRefreshTrigger.tryEmit(Unit)
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
        
        // Ensure preview state updates if it's the same channel
        if (_previewChannel.value?.id == channel.id) {
            _previewChannel.value = channel.copy() 
        }
    }

    fun hideChannel(channel: LiveStream) {
        channel.isHidden = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                liveBox.put(channel)
                _channelRefreshTrigger.tryEmit(Unit)
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
        if (_previewChannel.value?.id == channel.id) {
            clearPreview()
        }
    }

    fun addCustomGroup(name: String) {
        customGroupBox.put(CustomGroup(name = name))
    }

    fun deleteCustomGroup(category: Category) {
        if (category.id >= 1000000) {
            val groupId = category.id - 1000000
            customGroupBox.remove(groupId)
            val memberships = runCatching {
                groupMembershipBox.query().equal(GroupMembership_.groupId, groupId).build().use { it.find() }
            }.getOrDefault(emptyList())
            groupMembershipBox.remove(memberships)
            _channelRefreshTrigger.tryEmit(Unit)
        }
    }

    fun addToGroup(channel: LiveStream, category: Category) {
        if (category.id >= 1000000) {
            val groupId = category.id - 1000000
            groupMembershipBox.put(GroupMembership(groupId = groupId, streamId = channel.id))
            _channelRefreshTrigger.tryEmit(Unit)
        }
    }

    fun removeFromGroup(channel: LiveStream, category: Category) {
        if (category.id >= 1000000) {
            val groupId = category.id - 1000000
            val memberships = runCatching {
                groupMembershipBox.query()
                    .equal(GroupMembership_.groupId, groupId)
                    .equal(GroupMembership_.streamId, channel.id)
                    .build().use { it.find() }
            }.getOrDefault(emptyList())
            groupMembershipBox.remove(memberships)
            _channelRefreshTrigger.tryEmit(Unit)
        }
    }

    fun enterCategoryReorderMode() {
        val providerCats = categoryBox.query()
            .equal(Category_.type, "live", StringOrder.CASE_INSENSITIVE)
            .order(Category_.order)
            .build().find()
        val customGroups = customGroupBox.query()
            .equal(com.eliteprime.app.data.local.entity.CustomGroup_.groupType, "live", StringOrder.CASE_INSENSITIVE)
            .order(com.eliteprime.app.data.local.entity.CustomGroup_.groupOrder)
            .build().find()
        val virtualCats = listOf(
            Category(id = CAT_ID_FAVORITES, categoryName = application.getString(R.string.nav_favorites), isVirtual = true),
            Category(id = CAT_ID_RECENT, categoryName = application.getString(R.string.nav_recent), isVirtual = true)
        )
        val customGroupCats = customGroups.map { cg ->
            Category(id = cg.id + 1000000, categoryName = cg.name, isVirtual = true, order = cg.groupOrder)
        }
        _reorderCategories.value = (virtualCats + customGroupCats + providerCats).sortedBy { it.order }
        _isReorderMode.value = true
        _selectedReorderCategoryIds.value = emptySet()
    }

    fun exitCategoryReorderMode() {
        _reorderCategories.value = emptyList()
        _isReorderMode.value = false
        _selectedReorderCategoryIds.value = emptySet()
    }

    fun toggleReorderSelection(categoryId: Long) {
        _selectedReorderCategoryIds.update { current ->
            if (current.contains(categoryId)) current - categoryId
            else current + categoryId
        }
    }

    fun selectAllReorderCategories() {
        _selectedReorderCategoryIds.value = _reorderCategories.value
            .filter { !it.isVirtual }
            .map { it.id }
            .toSet()
    }

    fun clearReorderSelection() {
        _selectedReorderCategoryIds.value = emptySet()
    }

    fun toggleHideSelectedCategories() {
        val selectedIds = _selectedReorderCategoryIds.value
        if (selectedIds.isEmpty()) return
        _reorderCategories.value = CategoryOrderHelper.toggleHideSelected(_reorderCategories.value, selectedIds)
    }

    fun toggleCategoryHidden(category: Category) {
        _reorderCategories.value = CategoryOrderHelper.toggleSingleHidden(_reorderCategories.value, category)
    }

    fun moveSelectedCategoriesUp() {
        val selectedIds = _selectedReorderCategoryIds.value
        _reorderCategories.value = CategoryOrderHelper.moveSelectedUp(_reorderCategories.value, selectedIds)
    }

    fun moveSelectedCategoriesDown() {
        val selectedIds = _selectedReorderCategoryIds.value
        _reorderCategories.value = CategoryOrderHelper.moveSelectedDown(_reorderCategories.value, selectedIds)
    }

    fun moveSelectedCategoriesToTop() {
        val selectedIds = _selectedReorderCategoryIds.value
        _reorderCategories.value = CategoryOrderHelper.moveSelectedToTop(_reorderCategories.value, selectedIds)
    }

    fun moveSelectedCategoriesToBottom() {
        val selectedIds = _selectedReorderCategoryIds.value
        _reorderCategories.value = CategoryOrderHelper.moveSelectedToBottom(_reorderCategories.value, selectedIds)
    }

    fun moveCategoryUp(category: Category) {
        _reorderCategories.value = CategoryOrderHelper.moveSelectedUp(_reorderCategories.value, setOf(category.id))
    }

    fun moveCategoryDown(category: Category) {
        _reorderCategories.value = CategoryOrderHelper.moveSelectedDown(_reorderCategories.value, setOf(category.id))
    }

    fun moveCategoryToTop(category: Category) {
        _reorderCategories.value = CategoryOrderHelper.moveSelectedToTop(_reorderCategories.value, setOf(category.id))
    }

    fun moveCategoryToBottom(category: Category) {
        _reorderCategories.value = CategoryOrderHelper.moveSelectedToBottom(_reorderCategories.value, setOf(category.id))
    }

    fun saveCategoryOrder() {
        CategoryOrderHelper.saveCategoryLists(boxStore, listOf(_reorderCategories.value))
        _reorderCategories.value = emptyList()
        _isReorderMode.value = false
        _selectedReorderCategoryIds.value = emptySet()
    }

    // --- CHANNEL REORDER LOGIC ---

    fun enterChannelReorderMode() {
        _reorderChannels.value = uiState.value.filteredChannels
        _isChannelReorderMode.value = true
    }

    fun exitChannelReorderMode() {
        _isChannelReorderMode.value = false
        _channelRefreshTrigger.tryEmit(Unit)
    }

    fun moveChannelUp(channel: LiveStream) {
        val list = _reorderChannels.value.toMutableList()
        val index = list.indexOfFirst { it.id == channel.id }
        if (index > 0) {
            Collections.swap(list, index, index - 1)
            _reorderChannels.value = list
        }
    }

    fun moveChannelDown(channel: LiveStream) {
        val list = _reorderChannels.value.toMutableList()
        val index = list.indexOfFirst { it.id == channel.id }
        if (index >= 0 && index < list.size - 1) {
            Collections.swap(list, index, index + 1)
            _reorderChannels.value = list
        }
    }

    fun saveChannelOrder() {
        val list = _reorderChannels.value
        val currentCatId = _selectedCategoryId.value ?: CAT_ID_FAVORITES
        
        boxStore.runInTx {
            list.forEachIndexed { index, channel ->
                if (currentCatId >= 1000000) {
                    val groupId = currentCatId - 1000000
                    val membership = runCatching {
                        groupMembershipBox.query()
                            .equal(GroupMembership_.groupId, groupId)
                            .equal(GroupMembership_.streamId, channel.id)
                            .build().use { it.findFirst() }
                    }.getOrNull()
                    if (membership != null) {
                        membership.order = index
                        groupMembershipBox.put(membership)
                    }
                } else {
                    val stream = liveBox.get(channel.id)
                    if (stream != null) {
                        stream.order = index
                        liveBox.put(stream)
                    }
                }
            }
        }
        _isChannelReorderMode.value = false
        _channelRefreshTrigger.tryEmit(Unit)
    }

    fun clearPreview() {
        zapRevertJob?.cancel()
        liveAudioInjectorManager.release()
        _previewChannel.value = null
        playerEngine.stop()
    }

    override fun onCleared() {
        super.onCleared()
        liveAudioInjectorManager.release()
        if (globalPlayerState.mode.value != PlayerViewMode.FULLSCREEN) {
            playerEngine.stop()
        }
    }
}

data class LiveUiState(
    val categories: List<Category> = emptyList(),
    val categoryCounts: Map<Long, Int> = emptyMap(),
    val selectedCategory: Category? = null,
    val filteredChannels: List<LiveStream> = emptyList(),
    val isLoading: Boolean = true,
    val isCategoryReorderMode: Boolean = false,
    val isChannelReorderMode: Boolean = false,
    val searchScope: LiveSearchScope = LiveSearchScope.CURRENT_CATEGORY
)

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
private data class Quint<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)
