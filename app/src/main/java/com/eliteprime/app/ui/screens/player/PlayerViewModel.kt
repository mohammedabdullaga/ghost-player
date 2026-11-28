package com.eliteprime.app.ui.screens.player

import android.app.Activity
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.MainActivity
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.remote.XtreamUrlFactory
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.data.repository.TvContinuationRepository
import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.StreamType
import com.eliteprime.app.domain.repository.DownloadManager
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import com.eliteprime.app.player.*
import com.eliteprime.app.player.playback.PlayerErrorClassifier
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLDecoder
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.player.LiveAudioInjectorManager
import java.util.Date
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    val playerEngine: PlayerEngine,
    val globalPlayerState: GlobalPlayerState,
    private val boxStore: BoxStore,
    private val tvContinuationRepository: TvContinuationRepository,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    private val downloadManager: DownloadManager,
    private val xtreamRepository: XtreamRepository,
    val preferenceRepository: PreferenceRepository,
    val liveAudioInjectorManager: LiveAudioInjectorManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    val commentarySources: StateFlow<List<CommentaryAudioSource>> = liveAudioInjectorManager.availableSources
    val selectedCommentarySource: StateFlow<CommentaryAudioSource> = liveAudioInjectorManager.selectedSource
    val isCommentaryInjecting: StateFlow<Boolean> = liveAudioInjectorManager.isInjecting

    val currentAudioSourceUrl: StateFlow<String> = liveAudioInjectorManager.selectedSource
        .map { it.streamUrl }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val commentaryAudioDelayMs: StateFlow<Long> = liveAudioInjectorManager.audioDelayMs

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

    fun setCommentaryDelay(delayMs: Long) {
        liveAudioInjectorManager.setAudioDelay(delayMs)
    }


    private val streamId: Long = savedStateHandle.get<Long>("id") ?: 0
    val type: String = savedStateHandle.get<String>("type") ?: "live"
    val from: String? = savedStateHandle.get<String>("from")
    private var initialTitle: String = savedStateHandle.get<String>("title") ?: ""
    private val overrideUrl: String? = savedStateHandle.get<String>("url")
    private val startEpochSec: Long = savedStateHandle.get<Long>("start") ?: 0L
    private val endEpochSec: Long = savedStateHandle.get<Long>("end") ?: 0L
    private val rawServerStart: String? = savedStateHandle.get<String>("rawStart")?.takeIf { it.isNotBlank() }

    private val _displayTitle = MutableStateFlow(initialTitle)
    val title: StateFlow<String> = _displayTitle.asStateFlow()

    private val _channelLogoUrl = MutableStateFlow<String?>(null)
    val channelLogoUrl: StateFlow<String?> = _channelLogoUrl.asStateFlow()

    val playbackState = playerEngine.playbackState
    val isPlaying = playerEngine.isPlaying
    val currentPosition = playerEngine.currentPosition
    val duration = playerEngine.duration
    val videoFormat = playerEngine.videoFormat
    val isMuted = playerEngine.isMuted
    val availableAudioTracks = playerEngine.availableAudioTracks
    val availableSubtitleTracks = playerEngine.availableSubtitleTracks
    val availableVideoTracks = playerEngine.availableVideoTracks
    val playerStats = playerEngine.playerStats
    val retryStatus = playerEngine.retryStatus
    val preferredOrientation: StateFlow<String> = preferenceRepository.preferredOrientation

    private val _showControls = MutableStateFlow(true)
    val showControls = _showControls.asStateFlow()

    val aspectRatio = globalPlayerState.resizeMode.map { mode ->
        when (mode) {
            PlayerSurfaceResizeMode.FIT -> AspectRatio.FIT.modeName
            PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> AspectRatio.FILL.modeName
            PlayerSurfaceResizeMode.ZOOM -> AspectRatio.ZOOM.modeName
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        when (globalPlayerState.resizeMode.value) {
            PlayerSurfaceResizeMode.FIT -> AspectRatio.FIT.modeName
            PlayerSurfaceResizeMode.ZOOM -> AspectRatio.ZOOM.modeName
            else -> AspectRatio.FILL.modeName
        }
    )

    private val _showDiagnostics = MutableStateFlow(false)
    val showDiagnostics = _showDiagnostics.asStateFlow()

    private val _audioDelayMs = MutableStateFlow(0L)
    val audioDelayMs = _audioDelayMs.asStateFlow()

    private val _subtitleDelayMs = MutableStateFlow(0L)
    val subtitleDelayMs = _subtitleDelayMs.asStateFlow()

    private val _seekAccumulator = MutableStateFlow(0)
    val seekAccumulator = _seekAccumulator.asStateFlow()

    private val _resumePrompt = MutableStateFlow(ResumePromptState())
    val resumePrompt = _resumePrompt.asStateFlow()

    private val _hasNextEpisode = MutableStateFlow(false)
    val hasNextEpisode = _hasNextEpisode.asStateFlow()

    private val _hasPreviousEpisode = MutableStateFlow(false)
    val hasPreviousEpisode = _hasPreviousEpisode.asStateFlow()

    private val _nextEpisode = MutableStateFlow<Episode?>(null)
    val nextEpisode: StateFlow<Episode?> = _nextEpisode.asStateFlow()

    private val _autoNextCountdownSec = MutableStateFlow<Int?>(null)
    val autoNextCountdownSec: StateFlow<Int?> = _autoNextCountdownSec.asStateFlow()

    private var autoNextCancelledForStreamId: Long = -1L
    private var lastAutoAdvancedFromStreamId: Long = -1L

    val preventStandby = preferenceRepository.preventStandby
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private var currentEpisodes: List<Episode> = emptyList()
    private var currentChannels: List<LiveStream> = emptyList()
    private var activeStreamId: Long = streamId
    private var activeProviderId: Long = 0
    private var autoResumeJob: Job? = null
    private val _userActionTrigger = MutableSharedFlow<Unit>(replay = 1)
    private var seekJob: Job? = null

    init {
        viewModelScope.launch {
            loadActiveProvider()
            
            val resumePoint = getResumePoint()
            if (resumePoint != null && resumePoint > 10000L) {
                _resumePrompt.value = ResumePromptState(
                    show = true,
                    positionMs = resumePoint,
                    title = _displayTitle.value
                )
                startAutoResumeTimer()
            } else {
                resolveAndPlay(activeStreamId, initialTitle)
            }

            observePlayback()
            startAutoHideTimer()
            observeSubtitleStyle()
            if (type == "series") {
                loadSeriesContext()
            } else if (type == "live") {
                loadLiveContext()
            }
            observeVideoFormat()
        }
    }

    private suspend fun loadActiveProvider() = withContext(Dispatchers.IO) {
        val account = runCatching {
            boxStore.boxFor(XtreamAccount::class.java).query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
        }.getOrNull()
        if (account != null) {
            activeProviderId = account.id
        }
    }

    private suspend fun getResumePoint(): Long? = withContext(Dispatchers.IO) {
        if (type == "live") return@withContext null
        var count = 0
        while (activeProviderId == 0L && count < 20) {
            delay(50)
            count++
        }
        val history = playbackHistoryRepository.getPlaybackHistory(activeStreamId, type, activeProviderId)
        var pos = history?.lastPositionMs ?: 0L
        var dur = history?.durationMs ?: 0L

        if (pos <= 0L) {
            when (type) {
                "movie" -> {
                    val movie = runCatching { boxStore.boxFor(Movie::class.java).get(activeStreamId) }.getOrNull()
                    if (movie != null) {
                        pos = movie.watchProgress
                        dur = movie.totalDuration
                    }
                }
                "series" -> {
                    val ep = runCatching { boxStore.boxFor(Episode::class.java).get(activeStreamId) }.getOrNull()
                    if (ep != null) {
                        pos = ep.watchProgress
                        dur = ep.totalDuration
                    }
                }
            }
        }

        // If playback previously reached within 15 seconds (or >= 97%) of the end, start fresh from 0
        if (dur > 30_000L && (pos >= dur - 15_000L || pos >= (dur * 97L) / 100L)) {
            return@withContext null
        }

        pos.takeIf { it > 10_000L }
    }

    private fun startAutoResumeTimer() {
        autoResumeJob?.cancel()
        autoResumeJob = viewModelScope.launch {
            delay(10000)
            if (_resumePrompt.value.show) {
                Log.d("PlayerVM", "Auto-resuming after 10s timeout")
                dismissResumePrompt(true)
            }
        }
    }

    fun dismissResumePrompt(resume: Boolean) {
        autoResumeJob?.cancel()
        val position = _resumePrompt.value.positionMs
        _resumePrompt.value = ResumePromptState(show = false)
        if (resume && position > 1000L) {
            resolveAndPlay(activeStreamId, _displayTitle.value, resumeAt = position)
        } else {
            if (!resume && activeProviderId != 0L) {
                viewModelScope.launch(Dispatchers.IO) {
                    playbackHistoryRepository.updateResumePosition(
                        streamId = activeStreamId,
                        type = type,
                        providerId = activeProviderId,
                        positionMs = 0L,
                        durationMs = duration.value
                    )
                }
            }
            resolveAndPlay(activeStreamId, _displayTitle.value, resumeAt = null)
        }
    }

    private fun startAutoHideTimer() {
        viewModelScope.launch {
            _userActionTrigger.emit(Unit)
            _userActionTrigger.collectLatest {
                if (_showControls.value && !liveAudioInjectorManager.isInjecting.value) {
                    delay(5000)
                    if (!liveAudioInjectorManager.isInjecting.value) {
                        _showControls.value = false
                    }
                }
            }
        }
    }

    fun keepControlsOpen() {
        _showControls.value = true
        onUserAction()
    }

    fun onUserAction() {
        viewModelScope.launch {
            _userActionTrigger.emit(Unit)
        }
    }

    fun handleOkClick() {
        onUserAction()
        if (!_showControls.value) {
            _showControls.value = true
        } else {
            togglePlayPause()
        }
    }

    fun accumulateSeek(deltaSeconds: Int) {
        if (type == "live") return 
        onUserAction()
        
        _seekAccumulator.value += deltaSeconds
        
        seekJob?.cancel()
        seekJob = viewModelScope.launch {
            delay(800)
            val finalSeekAmountMs = _seekAccumulator.value * 1000L
            seekTo(currentPosition.value + finalSeekAmountMs)
            _seekAccumulator.value = 0
        }
    }

    private fun observeSubtitleStyle() {
        preferenceRepository.subtitleStyle
            .onEach { style ->
                playerEngine.setSubtitleStyle(style)
            }
            .launchIn(viewModelScope)
    }

    private fun observeVideoFormat() {
        viewModelScope.launch {
            videoFormat.collectLatest { format ->
                if (format.width > 0 && format.height > 0) {}
            }
        }
    }

    private fun loadSeriesContext() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val epBox = boxStore.boxFor(Episode::class.java)
                var currentEp: Episode? = null
                var attempts = 0
                while (currentEp == null && attempts < 5) {
                    currentEp = runCatching { epBox.get(activeStreamId) }.getOrNull()
                    if (currentEp == null) {
                        attempts++
                        delay(200)
                    }
                }
                if (currentEp != null) {
                    val resolvedSeriesId = if (currentEp.seriesId != 0L) {
                        currentEp.seriesId
                    } else {
                        runCatching { currentEp.season.target?.seriesId ?: 0L }.getOrDefault(0L)
                    }

                    val directEpisodes = if (resolvedSeriesId != 0L) {
                        runCatching {
                            epBox.query()
                                .equal(Episode_.seriesId, resolvedSeriesId)
                                .build()
                                .use { it.find() }
                        }.getOrDefault(emptyList())
                    } else emptyList()

                    val seasonEpisodes = if (resolvedSeriesId != 0L) {
                        runCatching {
                            boxStore.boxFor(Season::class.java)
                                .query()
                                .equal(Season_.seriesId, resolvedSeriesId)
                                .build()
                                .use { it.find() }
                                .flatMap { season ->
                                    season.episodes.map { ep ->
                                        if (ep.seasonNumber == 0 && season.seasonNumber > 0) {
                                            ep.seasonNumber = season.seasonNumber
                                        }
                                        if (ep.seriesId == 0L) {
                                            ep.seriesId = resolvedSeriesId
                                        }
                                        ep
                                    }
                                }
                        }.getOrDefault(emptyList())
                    } else emptyList()

                    val combined = (directEpisodes + seasonEpisodes + listOf(currentEp))
                        .distinctBy { it.id }
                        .sortedWith(compareBy<Episode> { it.seasonNumber }.thenBy { it.episodeNumber }.thenBy { it.id })

                    currentEpisodes = combined
                    updateEpisodeNavigation(currentEp)
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private fun loadLiveContext() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val liveBox = boxStore.boxFor(LiveStream::class.java)
                val currentChannel = runCatching { liveBox.get(activeStreamId) }.getOrNull()
                if (currentChannel != null) {
                    _channelLogoUrl.value = currentChannel.streamIcon
                    
                    // If the channel is marked as favorite, channel switching (D-pad up/down / CH+/CH-)
                    // cycles through all favorite channels.
                    val allChannels = runCatching {
                        if (currentChannel.isFavorite) {
                            liveBox.query()
                                .equal(LiveStream_.isFavorite, true)
                                .equal(LiveStream_.isHidden, false)
                                .order(LiveStream_.order)
                                .build()
                                .use { it.find() }
                        } else {
                            val catId = currentChannel.remoteCategoryId
                            if (!catId.isNullOrEmpty()) {
                                liveBox.query()
                                    .equal(LiveStream_.remoteCategoryId, catId, StringOrder.CASE_INSENSITIVE)
                                    .equal(LiveStream_.isHidden, false)
                                    .order(LiveStream_.order)
                                    .build()
                                    .use { it.find() }
                            } else emptyList()
                        }
                    }.getOrDefault(emptyList())

                    // Fallback: If category query produced an empty list or doesn't contain current channel,
                    // fetch all non-hidden live channels so navigation never breaks.
                    val finalChannels = if (allChannels.none { it.id == currentChannel.id }) {
                        runCatching {
                            liveBox.query()
                                .equal(LiveStream_.isHidden, false)
                                .order(LiveStream_.order)
                                .build()
                                .use { it.find() }
                        }.getOrDefault(listOf(currentChannel))
                    } else {
                        allChannels
                    }

                    currentChannels = finalChannels
                    updateLiveNavigation(currentChannel)
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private fun findEpisodeIndex(targetId: Long): Int {
        val byId = currentEpisodes.indexOfFirst { it.id == targetId }
        if (byId >= 0) return byId
        return -1
    }

    private fun updateEpisodeNavigation(currentEp: Episode) {
        val index = findEpisodeIndex(currentEp.id)
        val hasNext = index >= 0 && index < currentEpisodes.size - 1
        _hasNextEpisode.value = hasNext
        _hasPreviousEpisode.value = index > 0
        _nextEpisode.value = if (hasNext) currentEpisodes[index + 1] else null
    }

    private fun updateLiveNavigation(currentChannel: LiveStream) {
        _hasNextEpisode.value = currentChannels.size > 1
        _hasPreviousEpisode.value = currentChannels.size > 1
        _nextEpisode.value = null
    }

    fun cancelAutoNextEpisode() {
        autoNextCancelledForStreamId = activeStreamId
        _autoNextCountdownSec.value = null
    }

    fun playNextEpisode() {
        if (type == "series") {
            val index = findEpisodeIndex(activeStreamId)
            if (index >= 0 && index < currentEpisodes.size - 1) {
                val nextEp = currentEpisodes[index + 1]
                _autoNextCountdownSec.value = null
                autoNextCancelledForStreamId = -1L
                activeStreamId = nextEp.id
                _displayTitle.value = nextEp.title
                navigateToEpisode(nextEp)
            }
        } else if (type == "live" && currentChannels.isNotEmpty()) {
            val index = currentChannels.indexOfFirst { it.id == activeStreamId }
            val nextIndex = if (index < 0 || index >= currentChannels.size - 1) 0 else index + 1
            val nextChannel = currentChannels[nextIndex]
            activeStreamId = nextChannel.id
            _displayTitle.value = nextChannel.name
            _channelLogoUrl.value = nextChannel.streamIcon
            navigateToLive(nextChannel)
        }
    }

    fun playPreviousEpisode() {
        if (type == "series") {
            val index = findEpisodeIndex(activeStreamId)
            if (index > 0) {
                val prevEp = currentEpisodes[index - 1]
                _autoNextCountdownSec.value = null
                autoNextCancelledForStreamId = -1L
                activeStreamId = prevEp.id
                _displayTitle.value = prevEp.title
                navigateToEpisode(prevEp)
            }
        } else if (type == "live" && currentChannels.isNotEmpty()) {
            val index = currentChannels.indexOfFirst { it.id == activeStreamId }
            val prevIndex = if (index <= 0) currentChannels.size - 1 else index - 1
            val prevChannel = currentChannels[prevIndex]
            activeStreamId = prevChannel.id
            _displayTitle.value = prevChannel.name
            _channelLogoUrl.value = prevChannel.streamIcon
            navigateToLive(prevChannel)
        }
    }

    private fun navigateToEpisode(episode: Episode) {
        liveAudioInjectorManager.release()
        autoResumeJob?.cancel()
        _resumePrompt.value = ResumePromptState(show = false)
        _autoNextCountdownSec.value = null
        updateEpisodeNavigation(episode)

        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) { xtreamRepository.getAccount() }
            if (account != null) {
                activeProviderId = account.id
                val url = XtreamUrlFactory.buildPlaybackUrl(
                    serverUrl = account.serverUrl,
                    username = account.username,
                    password = account.password,
                    kind = "series",
                    streamId = episode.id,
                    extension = episode.containerExtension
                )
                val allHostUrls = withContext(Dispatchers.IO) { xtreamRepository.getActiveHostUrls() }
                val accountBase = account.serverUrl.trimEnd('/') + "/"
                val fallbackUrls = allHostUrls
                    .filter { it != accountBase }
                    .map { hostUrl ->
                        XtreamUrlFactory.buildPlaybackUrl(
                            hostUrl,
                            account.username,
                            account.password,
                            "series",
                            episode.id,
                            episode.containerExtension
                        )
                    }
                val streamType = StreamType.fromContainerExtension(episode.containerExtension)

                withContext(Dispatchers.IO) {
                    val parentSeries = if (episode.seriesId != 0L) {
                        boxStore.boxFor(Series::class.java).get(episode.seriesId)
                    } else null
                    val resolvedPoster = parentSeries?.cover?.takeIf { it.isNotBlank() } ?: episode.coverUrl
                    val resolvedBackdrop = episode.coverUrl?.takeIf { it.isNotBlank() } ?: parentSeries?.backdropUrl
                    playbackHistoryRepository.recordPlayback(
                        PlaybackHistory(
                            streamId = episode.id,
                            providerId = account.id,
                            name = episode.title,
                            type = "series",
                            posterUrl = resolvedPoster,
                            backdropUrl = resolvedBackdrop,
                            seriesId = episode.seriesId,
                            seasonNumber = episode.seasonNumber,
                            episodeNumber = episode.episodeNumber
                        )
                    )
                }

                playerEngine.prepare(
                    StreamInfo(
                        streamId = episode.id,
                        name = episode.title,
                        url = url,
                        streamType = streamType,
                        isLive = false,
                        fallbackUrls = fallbackUrls
                    )
                )
                playerEngine.seekTo(0L)
                playerEngine.play()
            }
        }
    }

    private fun navigateToLive(channel: LiveStream) {
        liveAudioInjectorManager.release()
        viewModelScope.launch {
            val account = xtreamRepository.getAccount()
            if (account != null) {
                val allHostUrls = xtreamRepository.getActiveHostUrls()
                val accountBase = account.serverUrl.trimEnd('/') + "/"
                val primaryUrl = XtreamUrlFactory.buildPlaybackUrl(
                    serverUrl = account.serverUrl,
                    username = account.username,
                    password = account.password,
                    kind = "live",
                    streamId = channel.id
                )
                val fallbacks = allHostUrls
                    .filter { it != accountBase }
                    .map { hostUrl ->
                        XtreamUrlFactory.buildPlaybackUrl(hostUrl, account.username, account.password, "live", channel.id)
                    }
                Log.w("PlayerVM", "navigateToLive: ${fallbacks.size} fallbacks from ${allHostUrls.size} hosts. Account=$accountBase. Hosts=$allHostUrls")
                
                liveAudioInjectorManager.initSources(primaryUrl)
                playerEngine.prepare(StreamInfo(
                    streamId = channel.id,
                    name = channel.name,
                    url = primaryUrl,
                    streamType = StreamType.MPEG_TS,
                    isLive = true,
                    fallbackUrls = fallbacks
                ))
                playerEngine.play()
                
                updateLiveNavigation(channel)
            }
        }
    }

    private fun resolveAndPlay(targetStreamId: Long, targetTitle: String, resumeAt: Long? = null) {
        val currentStream = playerEngine.prepareStatus.value
        val currentState = playerEngine.playbackState.value
        val isAlreadyActiveLiveStream = type == "live" &&
            currentStream?.streamId == targetStreamId &&
            currentState != PlaybackState.IDLE &&
            currentState != PlaybackState.ERROR

        if (isAlreadyActiveLiveStream && currentStream != null) {
            Log.i("PlayerVM", "Instant handoff: Already streaming live channel $targetStreamId, skipping re-prepare!")
            if (liveAudioInjectorManager.availableSources.value.isEmpty() && currentStream.url.isNotEmpty()) {
                liveAudioInjectorManager.initSources(currentStream.url)
            }
            playerEngine.play()
            viewModelScope.launch(Dispatchers.IO) {
                val account = xtreamRepository.getAccount()
                if (account != null) {
                    activeProviderId = account.id
                    playbackHistoryRepository.recordPlayback(
                        PlaybackHistory(
                            streamId = targetStreamId,
                            providerId = account.id,
                            name = targetTitle,
                            type = type
                        )
                    )
                }
            }
            return
        }

        viewModelScope.launch {
            val account = withContext(Dispatchers.IO) { xtreamRepository.getAccount() }
            if (account != null) {
                activeProviderId = account.id
                var extension: String? = null
                var directUrl: String? = null
                var poster: String? = null
                var backdrop: String? = null
                var sId: Long? = null
                var seasonNum: Int? = null
                var epNum: Int? = null

                if (type == "movie" || type == "series") {
                    withContext(Dispatchers.IO) {
                        var attempts = 0
                        while (attempts < 5) {
                            when (type) {
                                "movie" -> {
                                    val movie = boxStore.boxFor(Movie::class.java).get(targetStreamId)
                                    if (movie != null) {
                                        extension = movie.containerExtension
                                        directUrl = movie.directSource
                                        poster = movie.streamIcon
                                        backdrop = movie.backdropUrl
                                        attempts = 99
                                    }
                                }
                                "series" -> {
                                    val episode = boxStore.boxFor(Episode::class.java).get(targetStreamId)
                                    if (episode != null && (episode.seriesId != 0L)) {
                                        val parentSeries = boxStore.boxFor(Series::class.java).get(episode.seriesId)
                                        extension = episode.containerExtension
                                        poster = parentSeries?.cover?.takeIf { it.isNotBlank() } ?: episode.coverUrl
                                        backdrop = episode.coverUrl?.takeIf { it.isNotBlank() } ?: parentSeries?.backdropUrl
                                        sId = episode.seriesId
                                        seasonNum = episode.seasonNumber
                                        epNum = episode.episodeNumber
                                        attempts = 99
                                    }
                                }
                            }
                            
                            if (attempts < 99) {
                                val dl = downloadManager.observeAllDownloads().first().find { 
                                    it.contentId == targetStreamId && it.contentType.name.lowercase().contains(type) 
                                }
                                if (dl != null) {
                                    extension = dl.containerExtension
                                    poster = dl.posterUrl
                                    sId = dl.seriesId
                                    seasonNum = dl.seasonNumber
                                    epNum = dl.episodeNumber
                                    attempts = 99
                                }
                            }

                            if (attempts < 99) {
                                attempts++
                                delay(200)
                            }
                        }
                    }
                }

                val url = if (!overrideUrl.isNullOrBlank()) {
                    if (overrideUrl.startsWith("/") && !overrideUrl.startsWith("file://")) "file://$overrideUrl" else overrideUrl
                } else if (!directUrl.isNullOrBlank()) {
                    directUrl
                } else {
                    XtreamUrlFactory.buildPlaybackUrl(
                        serverUrl = account.serverUrl,
                        username = account.username,
                        password = account.password,
                        kind = if (type == "series") "series" else type,
                        streamId = targetStreamId,
                        extension = extension
                    )
                }

                if (url.isNotEmpty()) {
                    val isLiveStream = (type == "live")
                    val isCatchUpStream = (type == "catchup")
                    val streamType = when {
                        isLiveStream -> StreamType.MPEG_TS
                        isCatchUpStream && url.endsWith(".m3u8", ignoreCase = true) -> StreamType.HLS
                        isCatchUpStream -> StreamType.PROGRESSIVE // Catch-Up archive files are seekable VOD recordings!
                        else -> StreamType.fromContainerExtension(extension)
                    }
                    val fallbackUrls = when {
                        isCatchUpStream -> {
                            if (startEpochSec > 0L && endEpochSec > startEpochSec) {
                                val allCandidates = withContext(Dispatchers.IO) {
                                    xtreamRepository.getCatchUpUrlCandidates(
                                        streamId = targetStreamId,
                                        startEpochSec = startEpochSec,
                                        endEpochSec = endEpochSec,
                                        rawServerStart = rawServerStart
                                    )
                                }
                                allCandidates.filter { it != url }
                            } else {
                                val allHostUrls = withContext(Dispatchers.IO) { xtreamRepository.getActiveHostUrls() }
                                XtreamUrlFactory.buildCatchUpFallbacksFromPrimary(url, allHostUrls)
                            }
                        }
                        overrideUrl.isNullOrBlank() && directUrl.isNullOrBlank() -> {
                            val allHostUrls = withContext(Dispatchers.IO) { xtreamRepository.getActiveHostUrls() }
                            val accountBase = account.serverUrl.trimEnd('/') + "/"
                            val kind = if (type == "series") "series" else type
                            allHostUrls
                                .filter { it != accountBase }
                                .map { hostUrl ->
                                    XtreamUrlFactory.buildPlaybackUrl(hostUrl, account.username, account.password, kind, targetStreamId, extension)
                                }
                        }
                        else -> emptyList()
                    }

                    liveAudioInjectorManager.release()
                    if (isLiveStream) {
                        liveAudioInjectorManager.initSources(url)
                    }

                    _audioDelayMs.value = 0L
                    _subtitleDelayMs.value = 0L

                    playerEngine.prepare(StreamInfo(
                        streamId = targetStreamId, 
                        name = targetTitle, 
                        url = url, 
                        streamType = streamType,
                        isLive = isLiveStream, // CRITICAL: false for Catch-Up so it behaves as seekable VOD without live stall resets!
                        fallbackUrls = fallbackUrls,
                        startPositionMs = resumeAt?.coerceAtLeast(0L) ?: 0L
                    ))
                    playerEngine.play()
                }

                if (type != "catchup") {
                    launch(Dispatchers.IO) {
                        playbackHistoryRepository.recordPlayback(
                            PlaybackHistory(
                                streamId = targetStreamId,
                                providerId = account.id,
                                name = targetTitle,
                                type = type,
                                posterUrl = poster,
                                backdropUrl = backdrop,
                                seriesId = sId,
                                seasonNumber = seasonNum,
                                episodeNumber = epNum
                            )
                        )
                    }
                }
            }
        }
    }

    private fun observePlayback() {
        viewModelScope.launch {
            playbackState.collectLatest { state ->
                if (state == PlaybackState.ENDED && type == "series" && _hasNextEpisode.value) {
                    if (preferenceRepository.autoPlayNextEpisode.value && autoNextCancelledForStreamId != activeStreamId) {
                        if (lastAutoAdvancedFromStreamId != activeStreamId) {
                            lastAutoAdvancedFromStreamId = activeStreamId
                            _autoNextCountdownSec.value = null
                            playNextEpisode()
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            if (type == "live") {
                withContext(Dispatchers.IO) {
                    val liveBox = boxStore.boxFor(LiveStream::class.java)
                    val channel = liveBox.get(activeStreamId)
                    if (channel != null) {
                        channel.lastWatchedAt = System.currentTimeMillis()
                        liveBox.put(channel)
                    }
                }
            }

            currentPosition.collectLatest { pos ->
                if (type != "live" && type != "catchup" && pos > 0) {
                    savePlaybackProgress(pos)

                    if (type == "series" &&
                        _hasNextEpisode.value &&
                        preferenceRepository.autoPlayNextEpisode.value &&
                        autoNextCancelledForStreamId != activeStreamId
                    ) {
                        val dur = duration.value
                        if (dur > 60_000L && pos > 15_000L) {
                            val remainingMs = dur - pos
                            if (remainingMs in 1000L..15_000L) {
                                _autoNextCountdownSec.value = ((remainingMs + 999L) / 1000L).toInt().coerceIn(1, 15)
                            } else if (remainingMs in 0L until 1000L && isPlaying.value) {
                                if (lastAutoAdvancedFromStreamId != activeStreamId) {
                                    lastAutoAdvancedFromStreamId = activeStreamId
                                    _autoNextCountdownSec.value = null
                                    playNextEpisode()
                                }
                            } else {
                                _autoNextCountdownSec.value = null
                            }
                        } else {
                            _autoNextCountdownSec.value = null
                        }
                    } else {
                        _autoNextCountdownSec.value = null
                    }
                }
            }
        }
    }

    private fun savePlaybackProgress(pos: Long) {
        if (type == "live" || type == "catchup") return
        viewModelScope.launch {
            if (activeProviderId == 0L) return@launch
            playbackHistoryRepository.updateResumePosition(
                streamId = activeStreamId,
                type = type,
                providerId = activeProviderId,
                positionMs = pos,
                durationMs = duration.value
            )
        }
    }

    fun toggleControls() {
        onUserAction()
        _showControls.value = !_showControls.value
    }

    fun togglePlayPause() {
        if (isPlaying.value) {
            playerEngine.pause()
        } else {
            playerEngine.play()
        }
    }

    fun seekTo(positionMs: Long) {
        playerEngine.seekTo(positionMs)
    }

    fun seekForward() {
        playerEngine.seekTo(currentPosition.value + 10000)
    }

    fun seekBackward() {
        playerEngine.seekTo(currentPosition.value - 10000)
    }

    fun toggleMute() {
        playerEngine.toggleMute()
        if (liveAudioInjectorManager.isInjecting.value) {
            playerEngine.setVolume(0.0f)
            liveAudioInjectorManager.setMuted(isMuted.value)
        }
    }

    fun selectAudioTrack(trackId: String) {
        playerEngine.selectAudioTrack(trackId)
    }

    fun selectSubtitleTrack(trackId: String?) {
        playerEngine.selectSubtitleTrack(trackId)
    }

    fun adjustAudioDelay(deltaMs: Long) {
        val newDelay = (_audioDelayMs.value + deltaMs).coerceIn(-15000L, 15000L)
        _audioDelayMs.value = newDelay
        playerEngine.setAudioDelay(newDelay)
    }

    fun holdVodVideoOnly(holdMs: Long) {
        if (holdMs <= 0L) {
            resetAudioDelay()
        } else {
            adjustAudioDelay(holdMs)
        }
    }

    fun resetAudioDelay() {
        _audioDelayMs.value = 0L
        playerEngine.setAudioDelay(0L)
    }

    fun adjustSubtitleDelay(deltaMs: Long) {
        val newDelay = (_subtitleDelayMs.value + deltaMs).coerceIn(-10000L, 10000L)
        _subtitleDelayMs.value = newDelay
        playerEngine.setSubtitleDelay(newDelay)
    }

    fun resetSubtitleDelay() {
        _subtitleDelayMs.value = 0L
        playerEngine.setSubtitleDelay(0L)
    }

    fun toggleAspectRatio() {
        val nextMode = when (globalPlayerState.resizeMode.value) {
            PlayerSurfaceResizeMode.FIT -> PlayerSurfaceResizeMode.FILL
            PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> PlayerSurfaceResizeMode.ZOOM
            PlayerSurfaceResizeMode.ZOOM -> PlayerSurfaceResizeMode.FIT
        }
        globalPlayerState.updateResizeMode(nextMode)
    }

    fun enterPip(activity: Activity?) {
        (activity as? MainActivity)?.enterPlayerPictureInPictureMode()
    }

    fun toggleDiagnostics() {
        _showDiagnostics.value = !_showDiagnostics.value
    }

    private var hasDisposedScreen = false

    fun claimFullScreen() {
        hasDisposedScreen = false
        Log.d("FullscreenTransition", "User requested fullscreen at elapsed=${SystemClock.elapsedRealtime()}")
        globalPlayerState.enterFullScreen(playerEngine)
    }

    fun resumeOnForeground() {
        if (_resumePrompt.value.show) {
            Log.d("PlayerVM", "resumeOnForeground ignored while resumePrompt is showing")
            return
        }
        val currentPos = currentPosition.value
        val state = playbackState.value
        Log.d("PlayerVM", "resumeOnForeground called: pos=$currentPos, state=$state, type=$type")

        if (state == PlaybackState.IDLE || state == PlaybackState.ERROR) {
            Log.i("PlayerVM", "Re-preparing playback stream on foreground return at position $currentPos")
            resolveAndPlay(activeStreamId, _displayTitle.value, resumeAt = if (currentPos > 1000) currentPos else null)
        } else if (!isPlaying.value) {
            playerEngine.play()
        }
    }

    fun retry() {
        liveAudioInjectorManager.release()
        val currentPos = currentPosition.value
        Log.i("PlayerVM", "User triggered manual retry for $activeStreamId ($type) at pos $currentPos")
        resolveAndPlay(activeStreamId, _displayTitle.value, resumeAt = if (currentPos > 1000 && type != "live") currentPos else null)
    }

    fun onPlayerScreenDisposed() {
        if (hasDisposedScreen) return
        hasDisposedScreen = true
        Log.d("FullscreenTransition", "Player screen disposed (leaving fullscreen) at elapsed=${SystemClock.elapsedRealtime()} | type=$type | from=$from")
        liveAudioInjectorManager.release()
        
        // Direct transition from FULLSCREEN to PREVIEW for Live TV only when returning to an inline live preview/guide
        // Keeps playerEngine active so the inline preview resumes seamlessly without freezing or rebuffering.
        val isReturningToLivePreview = type == "live" && (from == "live_preview" || from == "live_guide" || from == "live_portrait")
        if (isReturningToLivePreview) {
            globalPlayerState.enterPreview(playerEngine)
            playerEngine.play()
        } else {
            val activeEngineStreamId = playerEngine.prepareStatus.value?.streamId
            // Only stop and unbind if this ViewModel's stream is still the active one on the singleton PlayerEngine
            if (activeEngineStreamId == null || activeEngineStreamId == activeStreamId) {
                playerEngine.stop()
                playerEngine.clearRenderBinding()
                globalPlayerState.hide()
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        onPlayerScreenDisposed()
    }
}
