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
import com.eliteprime.app.data.repository.TheIntroDbRepository
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.data.repository.TrendingMediaRepository
import com.eliteprime.app.player.LiveAudioInjectorManager
import com.eliteprime.app.player.intro.ActiveSkipOverlay
import com.eliteprime.app.player.intro.IntroSkipEngine
import com.eliteprime.app.player.intro.ProcessedMediaSegments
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
    private val theIntroDbRepository: TheIntroDbRepository,
    private val tmdbLogoRepository: TmdbLogoRepository,
    private val trendingMediaRepository: TrendingMediaRepository,
    private val userCloudSyncRepository: com.eliteprime.app.data.repository.UserCloudSyncRepository,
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
    val autoPromptSync: Boolean = savedStateHandle.get<Boolean>("autoPromptSync") ?: false

    private val _showForeignCommentaryBanner = MutableStateFlow(false)
    val showForeignCommentaryBanner: StateFlow<Boolean> = _showForeignCommentaryBanner.asStateFlow()

    private var foreignBannerDismissed = false

    fun dismissForeignCommentaryBanner() {
        foreignBannerDismissed = true
        _showForeignCommentaryBanner.value = false
    }

    private val _displayTitle = MutableStateFlow(initialTitle)
    val title: StateFlow<String> = _displayTitle.asStateFlow()

    private val _channelLogoUrl = MutableStateFlow<String?>(null)
    val channelLogoUrl: StateFlow<String?> = _channelLogoUrl.asStateFlow()

    private val _tmdbLogoUrl = MutableStateFlow<String?>(null)
    val tmdbLogoUrl: StateFlow<String?> = _tmdbLogoUrl.asStateFlow()

    private val _episodeSubtitle = MutableStateFlow<String?>(null)
    val episodeSubtitle: StateFlow<String?> = _episodeSubtitle.asStateFlow()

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

    private val _activeSkipOverlay = MutableStateFlow<ActiveSkipOverlay?>(null)
    val activeSkipOverlay: StateFlow<ActiveSkipOverlay?> = _activeSkipOverlay.asStateFlow()

    private val _skipOverlayCountdownSec = MutableStateFlow<Int?>(null)
    val skipOverlayCountdownSec: StateFlow<Int?> = _skipOverlayCountdownSec.asStateFlow()

    private var autoNextCancelledForStreamId: Long = -1L
    private var lastAutoAdvancedFromStreamId: Long = -1L

    // TheIntroDB v4 state (VOD movies & TV episodes)
    private var processedSegments: ProcessedMediaSegments? = null
    private var introFetchedForStreamId: Long = -1L
    private var introFetchJob: Job? = null
    private val _introFetchTrigger = MutableStateFlow(0L)
    private val dismissedSkipSegmentIds = mutableSetOf<String>()
    private var activeSeriesId: Long = 0L
    private var activeSeriesName: String = ""
    private var activeSeasonNumber: Int = 0
    private var activeEpisodeNumber: Int = 0
    private var creditsCountdownJob: Job? = null
    private var creditsCountdownStreamId: Long = -1L
    private var skipAutoCountdownJob: Job? = null
    private var skipAutoCountdownSegmentId: String? = null
    private val autoActionCountdownSeconds = 3

    val preventStandby = preferenceRepository.preventStandby
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    private var currentEpisodes: List<Episode> = emptyList()
    private var currentChannels: List<LiveStream> = emptyList()
    private val _liveChannelNumber = MutableStateFlow(0)
    val liveChannelNumber: StateFlow<Int> = _liveChannelNumber.asStateFlow()
    private val _liveChannelTotal = MutableStateFlow(0)
    val liveChannelTotal: StateFlow<Int> = _liveChannelTotal.asStateFlow()
    private var activeStreamId: Long = streamId
    private var activeProviderId: Long = 0
    @Volatile private var cachedAccount: XtreamAccount? = null
    @Volatile private var cachedInitialHistory: PlaybackHistory? = null
    private var autoResumeJob: Job? = null
    private var resolvePlayJob: Job? = null
    private val seriesHydrationMutex = kotlinx.coroutines.sync.Mutex()
    private val hydratedSeriesIds = java.util.Collections.synchronizedSet(mutableSetOf<Long>())
    private val _userActionTrigger = MutableSharedFlow<Unit>(replay = 1)
    private var seekJob: Job? = null

    init {
        viewModelScope.launch {
            // Pre-initialize ExoPlayer + FfmpegAudioRenderer immediately so the ~300ms setup
            // overlaps with DB lookup and/or the Resume Prompt rather than stalling Play startup.
            playerEngine.warmUpPlayer()

            val resumePoint = loadInitialStartupData()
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
            if (type == "movie" || type == "series") {
                startTrendingWatchTracker()
                loadPlayerTmdbLogo()
            }
            observeVideoFormat()
        }
    }

    private fun loadPlayerTmdbLogo() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (type == "movie") {
                    val movie = runCatching { boxStore.boxFor(Movie::class.java).get(activeStreamId) }.getOrNull()
                    val rawTitle = movie?.name?.takeIf { it.isNotBlank() } ?: _displayTitle.value
                    val logoUrl = tmdbLogoRepository.resolveLogoForMedia(
                        streamId = activeStreamId,
                        rawTitle = rawTitle,
                        isSeries = false,
                        knownTmdbId = movie?.tmdbId?.toInt()?.takeIf { it > 0 }
                    )
                    _tmdbLogoUrl.value = logoUrl
                } else if (type == "series") {
                    var resolvedSeriesId = activeSeriesId
                    if (resolvedSeriesId == 0L) {
                        val ep = runCatching { boxStore.boxFor(Episode::class.java).get(activeStreamId) }.getOrNull()
                        resolvedSeriesId = ep?.seriesId?.takeIf { it != 0L }
                            ?: runCatching { ep?.season?.target?.seriesId ?: 0L }.getOrDefault(0L)
                    }
                    val series = if (resolvedSeriesId > 0L) {
                        runCatching { boxStore.boxFor(Series::class.java).get(resolvedSeriesId) }.getOrNull()
                    } else null
                    val rawTitle = series?.name?.takeIf { it.isNotBlank() }
                        ?: activeSeriesName.takeIf { it.isNotBlank() }
                        ?: _displayTitle.value
                    val logoUrl = tmdbLogoRepository.resolveLogoForMedia(
                        streamId = resolvedSeriesId,
                        rawTitle = rawTitle,
                        isSeries = true,
                        knownTmdbId = series?.tmdbId?.toInt()?.takeIf { it > 0 }
                    )
                    _tmdbLogoUrl.value = logoUrl
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private fun refreshEpisodeSubtitle(episodeTitle: String? = null) {
        if (type != "series") {
            _episodeSubtitle.value = null
            return
        }
        val seasonEp = when {
            activeSeasonNumber > 0 && activeEpisodeNumber > 0 -> "S${activeSeasonNumber} · E${activeEpisodeNumber}"
            activeEpisodeNumber > 0 -> "E${activeEpisodeNumber}"
            else -> null
        }
        val cleanedEp = episodeTitle?.trim()?.takeIf { candidate ->
            candidate.isNotBlank() &&
                !candidate.equals(activeSeriesName, ignoreCase = true) &&
                !candidate.equals(_displayTitle.value, ignoreCase = true)
        }
        _episodeSubtitle.value = listOfNotNull(seasonEp, cleanedEp)
            .joinToString("  •  ")
            .ifBlank { null }
    }

    private fun observeForeignCommentaryPrompt() {
        if (type != "live") {
            _showForeignCommentaryBanner.value = false
            return
        }
        viewModelScope.launch {
            combine(
                liveAudioInjectorManager.studioConfig,
                liveAudioInjectorManager.isInjecting,
                _displayTitle,
                playbackState
            ) { studioCfg, isInjecting, currentTitle, state ->
                val allowed = studioCfg.isAvailableInApp() &&
                    studioCfg.autoPromptForeignChannels &&
                    !foreignBannerDismissed &&
                    !isInjecting &&
                    state == PlaybackState.READY &&
                    (autoPromptSync || isLikelyForeignSportsChannel(currentTitle))
                allowed
            }.collect { shouldShow ->
                _showForeignCommentaryBanner.value = shouldShow
            }
        }
    }

    private fun isLikelyForeignSportsChannel(channelTitle: String): Boolean {
        val trimmed = channelTitle.trim()
        if (trimmed.isEmpty()) return false
        val hasArabicScript = trimmed.any { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' }
        if (hasArabicScript) return false
        val lower = trimmed.lowercase()
        if (lower.contains("arabic") || Regex("""\b(ar|ara)\b""").containsMatchIn(lower)) return false
        val foreignSportMarkers = listOf(
            "sky sport", "tnt sport", "bt sport", "dazn", "espn", "canal+ sport", "canal+ foot",
            "movistar", "supersport", "eurosport", "eleven sport", "polsat sport", "ziggo sport",
            "sport tv", "viaplay", "optus sport", "fox sport", "setanta", "nova sport",
            "premier sport", "bein sports en", "bein sports fr", "bein sports es", "bein sports tr"
        )
        return foreignSportMarkers.any { lower.contains(it) }
    }

    private fun startTrendingWatchTracker() {
        viewModelScope.launch {
            var trackedStreamId = activeStreamId
            var continuousPlayingSeconds = 0
            val loggedStreams = mutableSetOf<Long>()

            while (true) {
                delay(1000L)
                val currentId = activeStreamId
                if (currentId != trackedStreamId) {
                    trackedStreamId = currentId
                    continuousPlayingSeconds = 0
                }
                if (currentId <= 0L || currentId in loggedStreams) continue

                if (isPlaying.value) {
                    continuousPlayingSeconds++
                    if (continuousPlayingSeconds >= TrendingMediaRepository.CONTINUOUS_WATCH_THRESHOLD_SECONDS) {
                        loggedStreams.add(currentId)
                        logCurrentMediaToTrending(currentId)
                    }
                }
            }
        }
    }

    private fun logCurrentMediaToTrending(streamIdSnapshot: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (type == "movie") {
                    val movie = runCatching { boxStore.boxFor(Movie::class.java).get(streamIdSnapshot) }.getOrNull()
                    val rawTitle = movie?.name?.takeIf { it.isNotBlank() } ?: _displayTitle.value
                    val tmdbId = theIntroDbRepository.resolveMovieTmdbId(streamIdSnapshot, rawTitle) ?: return@launch
                    val (cleanTitle, _) = TheIntroDbRepository.cleanTitleForTmdbSearch(rawTitle)
                    trendingMediaRepository.recordWatchView(
                        tmdbId = tmdbId,
                        type = "movie",
                        title = cleanTitle.ifBlank { rawTitle },
                        posterPath = movie?.streamIcon.orEmpty()
                    )
                } else if (type == "series") {
                    var resolvedSeriesId = activeSeriesId
                    if (resolvedSeriesId == 0L) {
                        val ep = runCatching { boxStore.boxFor(Episode::class.java).get(streamIdSnapshot) }.getOrNull()
                        resolvedSeriesId = ep?.seriesId?.takeIf { it != 0L }
                            ?: runCatching { ep?.season?.target?.seriesId ?: 0L }.getOrDefault(0L)
                    }
                    val series = if (resolvedSeriesId > 0L) {
                        runCatching { boxStore.boxFor(Series::class.java).get(resolvedSeriesId) }.getOrNull()
                    } else null
                    val rawTitle = series?.name?.takeIf { it.isNotBlank() }
                        ?: activeSeriesName.takeIf { it.isNotBlank() }
                        ?: _displayTitle.value
                    val tmdbId = theIntroDbRepository.resolveSeriesTmdbId(resolvedSeriesId, rawTitle) ?: return@launch
                    val (cleanTitle, _) = TheIntroDbRepository.cleanTitleForTmdbSearch(rawTitle)
                    trendingMediaRepository.recordWatchView(
                        tmdbId = tmdbId,
                        type = "tv",
                        title = cleanTitle.ifBlank { rawTitle },
                        posterPath = series?.cover.orEmpty()
                    )
                }
            } finally {
                runCatching { boxStore.closeThreadResources() }
            }
        }
    }

    private suspend fun loadInitialStartupData(): Long? = withContext(Dispatchers.IO) {
        val account = runCatching {
            boxStore.boxFor(XtreamAccount::class.java).query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
        }.getOrNull()
        if (account != null) {
            cachedAccount = account
            activeProviderId = account.id
        }

        if (type == "live") return@withContext null

        val history = playbackHistoryRepository.getPlaybackHistory(activeStreamId, type, activeProviderId)
        cachedInitialHistory = history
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

    private fun findEpisodeLocally(
        epBox: io.objectbox.Box<Episode>,
        targetId: Long,
        seriesId: Long? = null,
        seasonNum: Int? = null,
        epNum: Int? = null
    ): Episode? {
        runCatching { epBox.get(targetId) }.getOrNull()?.let { return it }
        runCatching {
            epBox.query()
                .equal(Episode_.streamId, targetId)
                .build().use { it.findFirst() }
        }.getOrNull()?.let { return it }

        val sId = seriesId ?: 0L
        val sn = seasonNum ?: 0
        val en = epNum ?: 0
        if (sId > 0L && sn > 0 && en > 0) {
            runCatching {
                epBox.query()
                    .equal(Episode_.seriesId, sId)
                    .equal(Episode_.seasonNumber, sn.toLong())
                    .equal(Episode_.episodeNumber, en.toLong())
                    .build().use { it.findFirst() }
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun findParentSeries(seriesId: Long?, fallbackTitle: String?): Series? {
        val seriesBox = boxStore.boxFor(Series::class.java)
        val sId = seriesId ?: 0L
        if (sId > 0L) {
            runCatching { seriesBox.get(sId) }.getOrNull()?.let { return it }
        }
        val rawTitle = fallbackTitle?.trim().orEmpty()
        if (rawTitle.isBlank()) return null
        val cleaned = rawTitle
            .replace(Regex("\\s*[-–|:]?\\s*S\\d{1,2}E\\d{1,3}.*$", RegexOption.IGNORE_CASE), "")
            .trim()
        val candidates = listOf(rawTitle, cleaned).filter { it.isNotBlank() }.distinct()
        for (candidate in candidates) {
            val matched = runCatching {
                seriesBox.query()
                    .equal(Series_.name, candidate, StringOrder.CASE_INSENSITIVE)
                    .build().use { it.findFirst() }
            }.getOrNull()
            if (matched != null) return matched
        }
        return null
    }

    private suspend fun hydrateSeriesEpisodesIfNeeded(parentSeries: Series) {
        seriesHydrationMutex.lock()
        try {
            val epBox = boxStore.boxFor(Episode::class.java)
            val hasEpisodes = runCatching {
                epBox.query().equal(Episode_.seriesId, parentSeries.id).build().use { it.count() } > 0L
            }.getOrDefault(false)
            if (hasEpisodes && hydratedSeriesIds.contains(parentSeries.id)) return
            Log.i("PlayerVM", "On-demand hydrating episodes for synced series id=${parentSeries.id} (${parentSeries.name})")
            try {
                xtreamRepository.fetchSeriesDetails(parentSeries)
                hydratedSeriesIds.add(parentSeries.id)
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w("PlayerVM", "On-demand series hydration failed for id=${parentSeries.id}: ${e.message}")
            }
        } finally {
            seriesHydrationMutex.unlock()
        }
    }

    private fun loadSeriesContext() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val epBox = boxStore.boxFor(Episode::class.java)
                var currentEp: Episode? = findEpisodeLocally(
                    epBox = epBox,
                    targetId = activeStreamId,
                    seriesId = activeSeriesId.takeIf { it > 0L },
                    seasonNum = activeSeasonNumber.takeIf { it > 0 },
                    epNum = activeEpisodeNumber.takeIf { it > 0 }
                )
                if (currentEp == null) {
                    val history = runCatching {
                        playbackHistoryRepository.getPlaybackHistory(activeStreamId, "series", activeProviderId)
                    }.getOrNull()
                    val candidateSeriesId = activeSeriesId.takeIf { it > 0L } ?: history?.seriesId
                    val candidateSeason = activeSeasonNumber.takeIf { it > 0 } ?: history?.seasonNumber
                    val candidateEp = activeEpisodeNumber.takeIf { it > 0 } ?: history?.episodeNumber
                    currentEp = findEpisodeLocally(epBox, activeStreamId, candidateSeriesId, candidateSeason, candidateEp)

                    if (currentEp == null) {
                        val parentSeries = findParentSeries(candidateSeriesId, history?.name ?: _displayTitle.value)
                        if (parentSeries != null) {
                            hydrateSeriesEpisodesIfNeeded(parentSeries)
                            currentEp = findEpisodeLocally(
                                epBox = epBox,
                                targetId = activeStreamId,
                                seriesId = parentSeries.id,
                                seasonNum = candidateSeason,
                                epNum = candidateEp
                            )
                        }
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
                    val resolvedCurrent = combined.firstOrNull { it.id == currentEp.id } ?: currentEp
                    val resolvedSeasonNum = resolvedCurrent.seasonNumber.takeIf { it > 0 }
                        ?: runCatching { resolvedCurrent.season.target?.seasonNumber ?: 0 }.getOrDefault(0)
                    if (resolvedCurrent.seasonNumber <= 0 && resolvedSeasonNum > 0) {
                        resolvedCurrent.seasonNumber = resolvedSeasonNum
                    }
                    if (activeSeriesId == 0L && resolvedSeriesId != 0L) {
                        activeSeriesId = resolvedSeriesId
                    }
                    if (activeSeasonNumber <= 0 && resolvedSeasonNum > 0) {
                        activeSeasonNumber = resolvedSeasonNum
                    }
                    if (activeEpisodeNumber <= 0 && resolvedCurrent.episodeNumber > 0) {
                        activeEpisodeNumber = resolvedCurrent.episodeNumber
                    }
                    if (activeSeriesName.isBlank() && resolvedSeriesId != 0L) {
                        activeSeriesName = runCatching {
                            boxStore.boxFor(Series::class.java).get(resolvedSeriesId)?.name.orEmpty()
                        }.getOrDefault("")
                    }
                    updateEpisodeNavigation(resolvedCurrent)
                    refreshEpisodeSubtitle(resolvedCurrent.title)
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
        val idx = currentChannels.indexOfFirst { it.id == currentChannel.id }
        _liveChannelNumber.value = if (idx >= 0) idx + 1 else 0
        _liveChannelTotal.value = currentChannels.size
        _hasNextEpisode.value = currentChannels.size > 1
        _hasPreviousEpisode.value = currentChannels.size > 1
        _nextEpisode.value = null
    }

    fun cancelAutoNextEpisode() {
        autoNextCancelledForStreamId = activeStreamId
        creditsCountdownJob?.cancel()
        creditsCountdownStreamId = -1L
        _autoNextCountdownSec.value = null
    }

    fun performActiveSkipAction() {
        val action = _activeSkipOverlay.value ?: return
        cancelSkipAutoCountdown()
        when (action) {
            is ActiveSkipOverlay.SkipIntro -> {
                dismissedSkipSegmentIds.add(action.segmentId)
                _activeSkipOverlay.value = null
                playerEngine.seekTo(action.targetPositionMs)
            }
            is ActiveSkipOverlay.SkipRecap -> {
                dismissedSkipSegmentIds.add(action.segmentId)
                _activeSkipOverlay.value = null
                playerEngine.seekTo(action.targetPositionMs)
            }
            is ActiveSkipOverlay.SkipCredits -> {
                dismissedSkipSegmentIds.add(action.segmentId)
                _activeSkipOverlay.value = null
                playerEngine.seekTo(action.targetPositionMs)
            }
            is ActiveSkipOverlay.MovieEndExit -> {
                dismissedSkipSegmentIds.add(action.segmentId)
                _activeSkipOverlay.value = null
            }
        }
    }

    fun dismissActiveSkipOverlay() {
        cancelSkipAutoCountdown()
        _activeSkipOverlay.value?.let { dismissedSkipSegmentIds.add(it.segmentId) }
        _activeSkipOverlay.value = null
    }

    private fun cancelSkipAutoCountdown() {
        skipAutoCountdownJob?.cancel()
        skipAutoCountdownJob = null
        skipAutoCountdownSegmentId = null
        _skipOverlayCountdownSec.value = null
    }

    private fun resetIntroSkipState() {
        introFetchJob?.cancel()
        introFetchJob = null
        creditsCountdownJob?.cancel()
        creditsCountdownJob = null
        creditsCountdownStreamId = -1L
        cancelSkipAutoCountdown()
        processedSegments = null
        introFetchedForStreamId = -1L
        dismissedSkipSegmentIds.clear()
        _activeSkipOverlay.value = null
        _introFetchTrigger.value += 1L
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
            updateLiveNavigation(nextChannel)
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
            updateLiveNavigation(prevChannel)
            navigateToLive(prevChannel)
        }
    }

    private fun navigateToEpisode(episode: Episode) {
        liveAudioInjectorManager.release()
        resetIntroSkipState()
        autoResumeJob?.cancel()
        _resumePrompt.value = ResumePromptState(show = false)
        _autoNextCountdownSec.value = null
        val resolvedSeriesId = episode.seriesId.takeIf { it != 0L }
            ?: runCatching { episode.season.target?.seriesId ?: 0L }.getOrDefault(0L)
        val resolvedSeasonNum = episode.seasonNumber.takeIf { it > 0 }
            ?: runCatching { episode.season.target?.seasonNumber ?: 0 }.getOrDefault(0)
        activeSeriesId = resolvedSeriesId
        activeSeasonNumber = resolvedSeasonNum
        activeEpisodeNumber = episode.episodeNumber
        updateEpisodeNavigation(episode)
        refreshEpisodeSubtitle(episode.title)

        viewModelScope.launch {
            val account = cachedAccount ?: withContext(Dispatchers.IO) {
                xtreamRepository.getAccount()?.also { cachedAccount = it }
            }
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
                val allHostUrls = xtreamRepository.getActiveHostUrls()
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

                launch(Dispatchers.IO) {
                    val parentSeries = if (episode.seriesId != 0L) {
                        boxStore.boxFor(Series::class.java).get(episode.seriesId)
                    } else null
                    if (parentSeries != null && parentSeries.name.isNotBlank()) {
                        activeSeriesName = parentSeries.name
                    }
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
            }
        }
    }

    private fun navigateToLive(channel: LiveStream) {
        liveAudioInjectorManager.release()
        viewModelScope.launch {
            val plan = xtreamRepository.buildLivePlaybackPlan(channel.id)
            if (plan != null) {
                Log.w("PlayerVM", "navigateToLive(${plan.formatMode.wireValue}): ${plan.fallbackUrls.size} fallbacks for ${channel.name} -> ${plan.primaryUrl}")

                liveAudioInjectorManager.initSources(plan.primaryUrl)
                playerEngine.prepare(StreamInfo(
                    streamId = channel.id,
                    name = channel.name,
                    url = plan.primaryUrl,
                    streamType = plan.streamType,
                    isLive = true,
                    fallbackUrls = plan.fallbackUrls,
                    liveFormatMode = plan.formatMode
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

        if (isAlreadyActiveLiveStream) {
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

        resolvePlayJob?.cancel()
        resolvePlayJob = viewModelScope.launch {
            val account = cachedAccount ?: withContext(Dispatchers.IO) {
                xtreamRepository.getAccount()?.also { cachedAccount = it }
            }
            if (account != null) {
                activeProviderId = account.id
                var resolvedStreamId = targetStreamId
                var entityResolvedLocally = false
                var extension: String? = null
                var directUrl: String? = null
                var poster: String? = null
                var backdrop: String? = null
                var sId: Long? = null
                var seasonNum: Int? = null
                var epNum: Int? = null

                if (type == "live") {
                    withContext(Dispatchers.IO) {
                        val live = runCatching { boxStore.boxFor(LiveStream::class.java).get(targetStreamId) }.getOrNull()
                        if (live != null) {
                            directUrl = live.directSource?.takeIf { it.isNotBlank() }
                            poster = live.streamIcon
                            entityResolvedLocally = true
                        }
                    }
                } else if (type == "movie" || type == "series") {
                    withContext(Dispatchers.IO) {
                        val history = if (targetStreamId == streamId && cachedInitialHistory != null) {
                            cachedInitialHistory.also { cachedInitialHistory = null }
                        } else {
                            runCatching {
                                playbackHistoryRepository.getPlaybackHistory(targetStreamId, type, account.id)
                            }.getOrNull()
                        }
                        if (history != null) {
                            poster = history.posterUrl?.takeIf { it.isNotBlank() }
                            backdrop = history.backdropUrl?.takeIf { it.isNotBlank() }
                            sId = history.seriesId?.takeIf { it > 0L }
                            seasonNum = history.seasonNumber?.takeIf { it > 0 }
                            epNum = history.episodeNumber?.takeIf { it > 0 }
                        }

                        when (type) {
                            "movie" -> {
                                val movieBox = boxStore.boxFor(Movie::class.java)
                                var movie = runCatching { movieBox.get(resolvedStreamId) }.getOrNull()
                                if (movie == null) {
                                    val candidateName = history?.name?.takeIf { it.isNotBlank() } ?: targetTitle
                                    if (candidateName.isNotBlank()) {
                                        movie = runCatching {
                                            movieBox.query()
                                                .equal(Movie_.name, candidateName, StringOrder.CASE_INSENSITIVE)
                                                .build().use { it.findFirst() }
                                        }.getOrNull()
                                        if (movie != null && movie.id > 0L && movie.id != resolvedStreamId) {
                                            Log.i("PlayerVM", "Cross-device movie ID remapped: $resolvedStreamId -> ${movie.id} ($candidateName)")
                                            resolvedStreamId = movie.id
                                            activeStreamId = movie.id
                                        }
                                    }
                                }
                                if (movie != null) {
                                    extension = movie.containerExtension?.takeIf { it.isNotBlank() }
                                    directUrl = movie.directSource?.takeIf { it.isNotBlank() }
                                    poster = movie.streamIcon?.takeIf { it.isNotBlank() } ?: poster
                                    backdrop = movie.backdropUrl?.takeIf { it.isNotBlank() } ?: backdrop
                                    entityResolvedLocally = true
                                }
                            }
                            "series" -> {
                                val epBox = boxStore.boxFor(Episode::class.java)
                                var episode = findEpisodeLocally(epBox, resolvedStreamId, sId, seasonNum, epNum)
                                if (episode == null) {
                                    // Cross-device synced series: episodes aren't cached until get_series_info runs.
                                    val parentSeries = findParentSeries(sId, history?.name ?: targetTitle)
                                    if (parentSeries != null) {
                                        sId = parentSeries.id
                                        hydrateSeriesEpisodesIfNeeded(parentSeries)
                                        episode = findEpisodeLocally(
                                            epBox = epBox,
                                            targetId = resolvedStreamId,
                                            seriesId = parentSeries.id,
                                            seasonNum = seasonNum,
                                            epNum = epNum
                                        )
                                    }
                                }
                                if (episode != null) {
                                    val playbackId = episode.streamId.takeIf { it > 0L } ?: episode.id
                                    if (playbackId > 0L && playbackId != resolvedStreamId) {
                                        Log.i(
                                            "PlayerVM",
                                            "Cross-device episode ID remapped: $resolvedStreamId -> $playbackId (S${episode.seasonNumber}E${episode.episodeNumber})"
                                        )
                                        resolvedStreamId = playbackId
                                        activeStreamId = playbackId
                                    }
                                    val resolvedSeriesId = episode.seriesId.takeIf { it != 0L }
                                        ?: runCatching { episode.season.target?.seriesId ?: 0L }.getOrDefault(0L)
                                        .takeIf { it != 0L } ?: (sId ?: 0L)
                                    val resolvedSeasonNum = episode.seasonNumber.takeIf { it > 0 }
                                        ?: runCatching { episode.season.target?.seasonNumber ?: 0 }.getOrDefault(0)
                                        .takeIf { it > 0 } ?: (seasonNum ?: 0)
                                    val parentSeries = if (resolvedSeriesId != 0L) {
                                        runCatching { boxStore.boxFor(Series::class.java).get(resolvedSeriesId) }.getOrNull()
                                    } else null
                                    extension = episode.containerExtension?.takeIf { it.isNotBlank() }
                                    poster = parentSeries?.cover?.takeIf { it.isNotBlank() }
                                        ?: episode.coverUrl?.takeIf { it.isNotBlank() }
                                        ?: poster
                                    backdrop = episode.coverUrl?.takeIf { it.isNotBlank() }
                                        ?: parentSeries?.backdropUrl?.takeIf { it.isNotBlank() }
                                        ?: backdrop
                                    sId = resolvedSeriesId.takeIf { it != 0L } ?: sId
                                    seasonNum = resolvedSeasonNum.takeIf { it > 0 } ?: seasonNum
                                    epNum = episode.episodeNumber.takeIf { it > 0 } ?: epNum
                                    activeSeriesId = sId ?: 0L
                                    activeSeriesName = parentSeries?.name.orEmpty()
                                    activeSeasonNumber = seasonNum ?: 0
                                    activeEpisodeNumber = epNum ?: 0
                                    refreshEpisodeSubtitle(episode.title)
                                    entityResolvedLocally = true
                                } else {
                                    // Keep synced metadata active even if episode API hydration was offline/unavailable
                                    sId?.takeIf { it > 0L }?.let { activeSeriesId = it }
                                    seasonNum?.takeIf { it > 0 }?.let { activeSeasonNumber = it }
                                    epNum?.takeIf { it > 0 }?.let { activeEpisodeNumber = it }
                                    refreshEpisodeSubtitle()
                                }
                            }
                        }

                        if (!entityResolvedLocally) {
                            val dl = runCatching {
                                downloadManager.observeAllDownloads().first().find {
                                    it.contentId == resolvedStreamId && it.contentType.name.lowercase().contains(type)
                                }
                            }.getOrNull()
                            if (dl != null) {
                                extension = dl.containerExtension?.takeIf { it.isNotBlank() } ?: extension
                                poster = dl.posterUrl?.takeIf { it.isNotBlank() } ?: poster
                                sId = dl.seriesId ?: sId
                                seasonNum = dl.seasonNumber ?: seasonNum
                                epNum = dl.episodeNumber ?: epNum
                                activeSeriesId = sId ?: activeSeriesId
                                activeSeasonNumber = seasonNum ?: activeSeasonNumber
                                activeEpisodeNumber = epNum ?: activeEpisodeNumber
                                refreshEpisodeSubtitle()
                                entityResolvedLocally = true
                            }
                        }

                        if (extension.isNullOrBlank()) {
                            extension = userCloudSyncRepository.getCachedExtension(resolvedStreamId, type)
                                ?: userCloudSyncRepository.getCachedExtension(targetStreamId, type)
                        }
                    }
                }

                val isLiveStream = (type == "live")
                val isCatchUpStream = (type == "catchup")
                val resolvedDirectUrl = directUrl?.takeIf { it.isNotBlank() }
                val livePlan = if (isLiveStream && overrideUrl.isNullOrBlank() && resolvedDirectUrl.isNullOrBlank()) {
                    xtreamRepository.buildLivePlaybackPlan(resolvedStreamId)
                } else {
                    null
                }
                val url = when {
                    !overrideUrl.isNullOrBlank() ->
                        if (overrideUrl.startsWith("/") && !overrideUrl.startsWith("file://")) "file://$overrideUrl" else overrideUrl
                    resolvedDirectUrl != null -> resolvedDirectUrl
                    livePlan != null -> livePlan.primaryUrl
                    else -> XtreamUrlFactory.buildPlaybackUrl(
                        serverUrl = account.serverUrl,
                        username = account.username,
                        password = account.password,
                        kind = if (type == "series") "series" else type,
                        streamId = resolvedStreamId,
                        extension = extension
                    )
                }

                if (url.isNotEmpty()) {
                    val streamType = when {
                        livePlan != null -> livePlan.streamType
                        isLiveStream && url.contains(".m3u8", ignoreCase = true) -> StreamType.HLS
                        isLiveStream -> StreamType.MPEG_TS
                        isCatchUpStream && url.endsWith(".m3u8", ignoreCase = true) -> StreamType.HLS
                        isCatchUpStream -> StreamType.PROGRESSIVE // Catch-Up archive files are seekable VOD recordings!
                        else -> StreamType.fromContainerExtension(extension)
                    }
                    val liveFormatMode = when {
                        livePlan != null -> livePlan.formatMode
                        isLiveStream -> xtreamRepository.resolveEffectiveLiveStreamFormat()
                        else -> com.eliteprime.app.domain.model.LiveStreamFormatMode.AUTO
                    }
                    val fallbackUrls = when {
                        livePlan != null -> livePlan.fallbackUrls
                        isCatchUpStream -> {
                            if (startEpochSec > 0L && endEpochSec > startEpochSec) {
                                val allCandidates = withContext(Dispatchers.IO) {
                                    xtreamRepository.getCatchUpUrlCandidates(
                                        streamId = resolvedStreamId,
                                        startEpochSec = startEpochSec,
                                        endEpochSec = endEpochSec,
                                        rawServerStart = rawServerStart
                                    )
                                }
                                allCandidates.filter { it != url }
                            } else {
                                val allHostUrls = xtreamRepository.getActiveHostUrls()
                                XtreamUrlFactory.buildCatchUpFallbacksFromPrimary(url, allHostUrls)
                            }
                        }
                        overrideUrl.isNullOrBlank() && resolvedDirectUrl.isNullOrBlank() -> {
                            val allHostUrls = xtreamRepository.getActiveHostUrls()
                            val accountBase = account.serverUrl.trimEnd('/') + "/"
                            val kind = if (type == "series") "series" else type
                            buildList {
                                // If VOD/series container extension was missing or resolved only from cloud fallback,
                                // probe alternate common container extensions on the primary host first (.mkv / .mp4 / .ts).
                                if ((type == "movie" || type == "series") && (extension.isNullOrBlank() || !entityResolvedLocally)) {
                                    val primaryExt = extension?.trim()?.trimStart('.')?.lowercase().takeUnless { it.isNullOrBlank() } ?: "mp4"
                                    listOf("mkv", "mp4", "ts")
                                        .filter { it != primaryExt }
                                        .forEach { altExt ->
                                            val candidate = XtreamUrlFactory.buildPlaybackUrl(
                                                account.serverUrl, account.username, account.password, kind, resolvedStreamId, altExt
                                            )
                                            if (candidate != url) add(candidate)
                                        }
                                }
                                allHostUrls
                                    .filter { it != accountBase }
                                    .forEach { hostUrl ->
                                        add(XtreamUrlFactory.buildPlaybackUrl(hostUrl, account.username, account.password, kind, resolvedStreamId, extension))
                                    }
                            }.distinct()
                        }
                        else -> emptyList()
                    }

                    liveAudioInjectorManager.release()
                    if (isLiveStream) {
                        liveAudioInjectorManager.initSources(url)
                    } else if (type == "movie" || type == "series") {
                        resetIntroSkipState()
                    }

                    _audioDelayMs.value = 0L
                    _subtitleDelayMs.value = 0L

                    playerEngine.prepare(StreamInfo(
                        streamId = resolvedStreamId,
                        name = targetTitle,
                        url = url,
                        streamType = streamType,
                        isLive = isLiveStream, // CRITICAL: false for Catch-Up so it behaves as seekable VOD without live stall resets!
                        fallbackUrls = fallbackUrls,
                        startPositionMs = resumeAt?.coerceAtLeast(0L) ?: 0L,
                        liveFormatMode = liveFormatMode
                    ))
                    playerEngine.play()

                    if (type == "series" && currentEpisodes.isEmpty()) {
                        loadSeriesContext()
                    }
                }

                if (type != "catchup") {
                    launch(Dispatchers.IO) {
                        playbackHistoryRepository.recordPlayback(
                            PlaybackHistory(
                                streamId = resolvedStreamId,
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
                    val autoNextEnabled = preferenceRepository.autoPlayNextEpisode.value ||
                        preferenceRepository.autoSkipIntroAndNext.value
                    if (autoNextEnabled && autoNextCancelledForStreamId != activeStreamId) {
                        if (lastAutoAdvancedFromStreamId != activeStreamId) {
                            lastAutoAdvancedFromStreamId = activeStreamId
                            creditsCountdownJob?.cancel()
                            creditsCountdownStreamId = -1L
                            _autoNextCountdownSec.value = null
                            playNextEpisode()
                        }
                    }
                }
            }
        }

        // Wait until player.duration > 0 for the currently prepared stream before calling TheIntroDB v4 GET /media
        if (type == "movie" || type == "series") {
            viewModelScope.launch {
                combine(
                    duration,
                    playerEngine.prepareStatus,
                    preferenceRepository.autoSkipIntroAndNext,
                    _introFetchTrigger
                ) { dur, prepared, enabled, _ ->
                    Triple(dur, prepared, enabled)
                }.collect { (dur, prepared, enabled) ->
                    if (!enabled) {
                        if (processedSegments != null || _activeSkipOverlay.value != null || introFetchedForStreamId != -1L) {
                            resetIntroSkipState()
                        }
                        if (!preferenceRepository.autoPlayNextEpisode.value) {
                            _autoNextCountdownSec.value = null
                        }
                        return@collect
                    }

                    val targetStreamId = activeStreamId
                    val preparedId = prepared?.streamId
                    if (dur > 0L &&
                        preparedId == targetStreamId &&
                        introFetchedForStreamId != targetStreamId
                    ) {
                        introFetchedForStreamId = targetStreamId
                        triggerTheIntroDbFetch(targetStreamId, dur)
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
                if (type != "live" && type != "catchup") {
                    if (pos > 0) {
                        savePlaybackProgress(pos)
                    }
                    evaluateIntroAndCreditsAt(pos, duration.value)
                }
            }
        }
    }

    private fun triggerTheIntroDbFetch(targetStreamId: Long, durationMs: Long) {
        introFetchJob?.cancel()
        introFetchJob = viewModelScope.launch {
            val segments = when (type) {
                "movie" -> {
                    Log.i("PlayerVM", "TheIntroDB lookup (movie): streamId=$targetStreamId title='${_displayTitle.value}' dur=${durationMs}ms")
                    theIntroDbRepository.fetchMovieSegments(
                        movieStreamId = targetStreamId,
                        fallbackTitle = _displayTitle.value,
                        durationMs = durationMs
                    )
                }
                "series" -> {
                    var resolvedSeriesId = activeSeriesId
                    var resolvedSeriesName = activeSeriesName
                    var resolvedSeason = activeSeasonNumber
                    var resolvedEpisode = activeEpisodeNumber

                    // Check already-loaded episode list first (which has normalized seasonNumber)
                    val cachedEp = currentEpisodes.firstOrNull { it.id == targetStreamId }
                    if (cachedEp != null) {
                        if (resolvedSeriesId == 0L) resolvedSeriesId = cachedEp.seriesId
                        if (resolvedSeason <= 0) resolvedSeason = cachedEp.seasonNumber
                        if (resolvedEpisode <= 0) resolvedEpisode = cachedEp.episodeNumber
                    }

                    if (resolvedSeason <= 0 || resolvedEpisode <= 0 || resolvedSeriesId == 0L || resolvedSeriesName.isBlank()) {
                        withContext(Dispatchers.IO) {
                            try {
                                val ep = runCatching {
                                    boxStore.boxFor(Episode::class.java).get(targetStreamId)
                                }.getOrNull()
                                if (ep != null) {
                                    val parentSeason = runCatching { ep.season.target }.getOrNull()
                                    if (resolvedSeriesId == 0L) {
                                        resolvedSeriesId = ep.seriesId.takeIf { it != 0L }
                                            ?: parentSeason?.seriesId
                                            ?: 0L
                                    }
                                    if (resolvedSeason <= 0) {
                                        resolvedSeason = ep.seasonNumber.takeIf { it > 0 }
                                            ?: parentSeason?.seasonNumber
                                            ?: 0
                                    }
                                    if (resolvedEpisode <= 0) resolvedEpisode = ep.episodeNumber
                                    if (resolvedSeriesId != 0L && resolvedSeriesName.isBlank()) {
                                        resolvedSeriesName = runCatching {
                                            boxStore.boxFor(Series::class.java).get(resolvedSeriesId)?.name.orEmpty()
                                        }.getOrDefault("")
                                    }
                                }
                            } finally {
                                runCatching { boxStore.closeThreadResources() }
                            }
                        }
                    }

                    if (resolvedSeason <= 0 || resolvedEpisode <= 0) {
                        val title = _displayTitle.value
                        val match = Regex("""S(\d{1,2})\s*E(\d{1,3})""", RegexOption.IGNORE_CASE).find(title)
                            ?: Regex("""\b(\d{1,2})x(\d{1,3})\b""", RegexOption.IGNORE_CASE).find(title)
                            ?: Regex("""Season\s*(\d{1,2})\D+Episode\s*(\d{1,3})""", RegexOption.IGNORE_CASE).find(title)
                        if (match != null) {
                            if (resolvedSeason <= 0) resolvedSeason = match.groupValues[1].toIntOrNull() ?: resolvedSeason
                            if (resolvedEpisode <= 0) resolvedEpisode = match.groupValues[2].toIntOrNull() ?: resolvedEpisode
                        }
                    }

                    // Keep active metadata synced for subsequent checks
                    if (targetStreamId == activeStreamId) {
                        if (resolvedSeriesId != 0L) activeSeriesId = resolvedSeriesId
                        if (resolvedSeriesName.isNotBlank()) activeSeriesName = resolvedSeriesName
                        if (resolvedSeason > 0) activeSeasonNumber = resolvedSeason
                        if (resolvedEpisode > 0) activeEpisodeNumber = resolvedEpisode
                        refreshEpisodeSubtitle()
                    }

                    Log.i(
                        "PlayerVM",
                        "TheIntroDB lookup (series): streamId=$targetStreamId seriesId=$resolvedSeriesId " +
                            "series='${resolvedSeriesName.ifBlank { _displayTitle.value }}' S${resolvedSeason}E${resolvedEpisode} dur=${durationMs}ms"
                    )

                    theIntroDbRepository.fetchEpisodeSegments(
                        seriesId = resolvedSeriesId,
                        fallbackSeriesTitle = resolvedSeriesName.ifBlank { _displayTitle.value },
                        season = resolvedSeason,
                        episode = resolvedEpisode,
                        durationMs = durationMs
                    )
                }
                else -> null
            }

            if (targetStreamId == activeStreamId && preferenceRepository.autoSkipIntroAndNext.value) {
                processedSegments = segments
                evaluateIntroAndCreditsAt(currentPosition.value, durationMs)
            }
        }
    }

    private fun evaluateIntroAndCreditsAt(pos: Long, dur: Long) {
        val introEnabled = preferenceRepository.autoSkipIntroAndNext.value
        val segments = if (introEnabled) processedSegments else null

        val evaluatedOverlay = if (segments != null && pos >= 0L) {
            IntroSkipEngine.evaluateOverlay(
                segments = segments,
                positionMs = pos,
                dismissedSegmentIds = dismissedSkipSegmentIds
            )
        } else {
            null
        }
        _activeSkipOverlay.value = evaluatedOverlay

        // Auto-skip Intro / Recap / Movie Mid-Credits after a snappy 3-second countdown
        // (never auto-exit for MovieEndExit, and wait if Resume Prompt is still visible).
        if (introEnabled &&
            !_resumePrompt.value.show &&
            evaluatedOverlay != null &&
            evaluatedOverlay !is ActiveSkipOverlay.MovieEndExit
        ) {
            if (skipAutoCountdownSegmentId != evaluatedOverlay.segmentId) {
                Log.i("PlayerVM", "Triggering skip overlay ${evaluatedOverlay.segmentId} at pos=${pos}ms")
                startSkipAutoCountdown(evaluatedOverlay, activeStreamId)
            }
        } else {
            cancelSkipAutoCountdown()
        }

        if (type != "series" || !_hasNextEpisode.value || autoNextCancelledForStreamId == activeStreamId) {
            if (creditsCountdownStreamId != -1L) {
                creditsCountdownJob?.cancel()
                creditsCountdownStreamId = -1L
            }
            _autoNextCountdownSec.value = null
            return
        }

        if (dur <= 60_000L || pos <= 15_000L) {
            if (creditsCountdownStreamId != -1L) {
                creditsCountdownJob?.cancel()
                creditsCountdownStreamId = -1L
            }
            _autoNextCountdownSec.value = null
            return
        }

        val triggeredByIntroDb = introEnabled &&
            segments != null &&
            IntroSkipEngine.shouldTriggerTvNextEpisode(segments, pos)

        if (triggeredByIntroDb) {
            if (creditsCountdownStreamId != activeStreamId) {
                startCreditsAutoNextCountdown(
                    streamIdForCountdown = activeStreamId,
                    remainingMs = (dur - pos).coerceAtLeast(1_000L)
                )
            }
            return
        }

        // User sought backward before credits trigger — cancel active credits countdown
        if (creditsCountdownStreamId == activeStreamId) {
            creditsCountdownJob?.cancel()
            creditsCountdownStreamId = -1L
            _autoNextCountdownSec.value = null
        }

        // Fallback when no TheIntroDB credits exist: snappy last-3s auto-next countdown
        val fallbackAutoNextEnabled = preferenceRepository.autoPlayNextEpisode.value || introEnabled
        if (fallbackAutoNextEnabled) {
            val remainingMs = dur - pos
            val fallbackWindowMs = autoActionCountdownSeconds * 1_000L
            if (remainingMs in 1000L..fallbackWindowMs) {
                _autoNextCountdownSec.value = ((remainingMs + 999L) / 1000L)
                    .toInt()
                    .coerceIn(1, autoActionCountdownSeconds)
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
    }

    private fun startSkipAutoCountdown(overlay: ActiveSkipOverlay, streamIdForCountdown: Long) {
        skipAutoCountdownJob?.cancel()
        skipAutoCountdownSegmentId = overlay.segmentId

        skipAutoCountdownJob = viewModelScope.launch {
            var remainingSec = autoActionCountdownSeconds
            while (remainingSec > 0) {
                if (activeStreamId != streamIdForCountdown ||
                    _activeSkipOverlay.value?.segmentId != overlay.segmentId ||
                    !preferenceRepository.autoSkipIntroAndNext.value
                ) {
                    return@launch
                }
                _skipOverlayCountdownSec.value = remainingSec
                delay(1_000L)
                if (isPlaying.value) {
                    remainingSec--
                }
            }
            if (activeStreamId == streamIdForCountdown &&
                _activeSkipOverlay.value?.segmentId == overlay.segmentId &&
                preferenceRepository.autoSkipIntroAndNext.value
            ) {
                performActiveSkipAction()
            }
        }
    }

    private fun startCreditsAutoNextCountdown(streamIdForCountdown: Long, remainingMs: Long) {
        creditsCountdownJob?.cancel()
        creditsCountdownStreamId = streamIdForCountdown
        val initialSeconds = minOf(
            autoActionCountdownSeconds,
            ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        )

        creditsCountdownJob = viewModelScope.launch {
            var remainingSec = initialSeconds
            while (remainingSec > 0) {
                if (activeStreamId != streamIdForCountdown || autoNextCancelledForStreamId == streamIdForCountdown) {
                    return@launch
                }
                _autoNextCountdownSec.value = remainingSec
                delay(1_000L)
                if (isPlaying.value) {
                    remainingSec--
                }
            }
            if (activeStreamId == streamIdForCountdown &&
                autoNextCancelledForStreamId != streamIdForCountdown &&
                lastAutoAdvancedFromStreamId != streamIdForCountdown
            ) {
                lastAutoAdvancedFromStreamId = streamIdForCountdown
                creditsCountdownStreamId = -1L
                _autoNextCountdownSec.value = null
                playNextEpisode()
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
        if (resolvePlayJob?.isActive == true) {
            Log.d("PlayerVM", "resumeOnForeground skipped: initial stream resolution already in progress")
            return
        }
        val currentPos = currentPosition.value
        val state = playbackState.value
        Log.d("PlayerVM", "resumeOnForeground called: pos=$currentPos, state=$state, type=$type")

        if (state == PlaybackState.IDLE || state == PlaybackState.ERROR) {
            val resumeAt = if (type != "live" && currentPos > 1000) currentPos else null
            Log.i("PlayerVM", "Re-preparing playback stream on foreground return at position ${resumeAt ?: 0L}")
            resolveAndPlay(activeStreamId, _displayTitle.value, resumeAt = resumeAt)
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
        resetIntroSkipState()
        if (type != "live" && type != "catchup") {
            userCloudSyncRepository.notifyHistoryUpdated(immediate = true)
        }
        
        // Direct transition from FULLSCREEN to PREVIEW for Live TV only when returning to an inline live preview/guide
        // Keeps playerEngine active so the inline preview resumes seamlessly without freezing or rebuffering.
        val isReturningToLivePreview = type == "live" && (
            from == "live_preview" ||
            from == "live_guide" ||
            from == "live_portrait" ||
            from == "brand" ||
            from == "brand_portrait"
        )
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
