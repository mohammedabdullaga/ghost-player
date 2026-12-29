package com.eliteprime.app.player

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.ui.PlayerView
import com.eliteprime.app.R
import com.eliteprime.app.data.config.CloudflareConfigRepository
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.player.sync.MatchClockAutoSyncEngine
import com.eliteprime.app.player.sync.ScoreboardCorner
import com.eliteprime.app.player.sync.SyncCalculationResult
import com.eliteprime.app.player.sync.SyncFailureReason
import com.eliteprime.app.player.sync.SyncSessionRamCache
import com.eliteprime.app.player.sync.VideoSurfaceFrameCapturer
import com.eliteprime.app.util.VpnSecurityGuard
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

sealed class AutoSyncUiState {
    data object Idle : AutoSyncUiState()
    data class Scanning(
        val message: String,
        val primaryClock: String? = null,
        val primaryCorner: ScoreboardCorner? = null,
        val commentaryClock: String? = null
    ) : AutoSyncUiState()
    data class Success(val message: String, val deltaMs: Long) : AutoSyncUiState()
    data class Error(val message: String) : AutoSyncUiState()
}

@Singleton
@OptIn(UnstableApi::class)
class LiveAudioInjectorManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerEngine: PlayerEngine,
    private val okHttpClient: OkHttpClient,
    private val cloudflareConfigRepository: CloudflareConfigRepository
) {
    companion object {
        private const val TAG = "LiveAudioInjector"
        private const val MAX_SILENT_SINGLE_JUMP_MS = 180_000L
        private const val MAX_SECONDARY_ERROR_RETRIES = 3
        private const val SILENT_SURFACE_BIND_TIMEOUT_MS = 2_500L
        private const val RESTORE_READY_TIMEOUT_MS = 12_000L
    }

    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var secondaryExoPlayer: ExoPlayer? = null
    private var boundPreviewView: PlayerView? = null
    private var silentCaptureView: PlayerView? = null

    private val _secondaryPlayerFlow = MutableStateFlow<ExoPlayer?>(null)
    val secondaryPlayerFlow: StateFlow<ExoPlayer?> = _secondaryPlayerFlow.asStateFlow()

    private val _selectedSource = MutableStateFlow<CommentaryAudioSource>(CommentaryAudioSource.defaultOriginal())
    val selectedSource: StateFlow<CommentaryAudioSource> = _selectedSource.asStateFlow()

    private val _audioDelayMs = MutableStateFlow(0L)
    val audioDelayMs: StateFlow<Long> = _audioDelayMs.asStateFlow()

    private val _isInjecting = MutableStateFlow(false)
    val isInjecting: StateFlow<Boolean> = _isInjecting.asStateFlow()

    private val _availableSources = MutableStateFlow<List<CommentaryAudioSource>>(emptyList())
    val availableSources: StateFlow<List<CommentaryAudioSource>> = _availableSources.asStateFlow()

    private val _activeHoldStatus = MutableStateFlow<String?>(null)
    val activeHoldStatus: StateFlow<String?> = _activeHoldStatus.asStateFlow()

    private val _autoSyncState = MutableStateFlow<AutoSyncUiState>(AutoSyncUiState.Idle)
    val autoSyncState: StateFlow<AutoSyncUiState> = _autoSyncState.asStateFlow()

    /**
     * Set to `true` ONLY while a silent background OCR re-sync needs a hidden TextureView
     * because the visible Sync Studio dialog is closed. Stays `false` during normal playback
     * so there is zero idle GPU/video decode overhead.
     */
    private val _isSilentCaptureSurfaceNeeded = MutableStateFlow(false)
    val isSilentCaptureSurfaceNeeded: StateFlow<Boolean> = _isSilentCaptureSurfaceNeeded.asStateFlow()

    /**
     * Automatically switches to `true` for the active commentary session if the device's
     * SurfaceView hardware video overlay plane (e.g. Amlogic S4) returns pure-black frames
     * to PixelCopy, enabling crisp TextureView OCR capture without repeated screen blinks.
     */
    private val _preferTextureViewForSync = MutableStateFlow(false)
    val preferTextureViewForSync: StateFlow<Boolean> = _preferTextureViewForSync.asStateFlow()

    private var currentPrimaryStreamUrl: String? = null

    private var commentaryHoldJob: Job? = null
    private var commentaryHoldEndElapsedMs: Long = 0L

    private var primaryHoldJob: Job? = null
    private var primaryHoldEndElapsedMs: Long = 0L

    private var autoSyncJob: Job? = null
    private var autoSyncClearJob: Job? = null
    private var periodicSilentSyncJob: Job? = null
    private var silentSyncRunJob: Job? = null
    private var postBufferResyncJob: Job? = null
    private var restoreCachedSessionJob: Job? = null
    private var secondaryReconnectJob: Job? = null

    private var pausedSecondaryForPrimaryBuffer: Boolean = false
    private var primaryBufferStartElapsedMs: Long = 0L
    private var secondaryHasReachedReady: Boolean = false
    private var secondaryBufferStartElapsedMs: Long = 0L
    private var secondaryErrorRetryCount: Int = 0

    private val autoSyncEngine = MatchClockAutoSyncEngine()
    private val syncSessionCache = SyncSessionRamCache()
    private val commentaryRamDelayProcessor = CommentaryDelayAudioProcessor(maxBufferSeconds = 300)

    private val _studioConfig = MutableStateFlow(com.eliteprime.app.domain.model.BrandCommentaryStudioConfig())
    val studioConfig: StateFlow<com.eliteprime.app.domain.model.BrandCommentaryStudioConfig> = _studioConfig.asStateFlow()

    private val _isCommentaryStudioEnabled = MutableStateFlow(true)
    val isCommentaryStudioEnabled: StateFlow<Boolean> = _isCommentaryStudioEnabled.asStateFlow()

    init {
        applyCommentaryConfig(cloudflareConfigRepository.currentConfig())
        observeCloudflareCommentaryConfig()
        observePrimaryPlaybackForBufferSync()
    }

    private fun observeCloudflareCommentaryConfig() {
        managerScope.launch {
            cloudflareConfigRepository.brandConfig.collect { config ->
                applyCommentaryConfig(config)
            }
        }
    }

    private fun applyCommentaryConfig(config: com.eliteprime.app.domain.model.BrandConfig) {
        val prevConfig = _studioConfig.value
        val nextStudio = config.commentaryStudio.sanitized()
        _studioConfig.value = nextStudio
        _isCommentaryStudioEnabled.value = nextStudio.enabled
        val updatedSources = CommentaryAudioSource.fromBrandConfig(config)
        _availableSources.value = updatedSources

        // Immediately stop active commentary injection if admin disables the Studio from the panel
        if (!nextStudio.enabled && _isInjecting.value) {
            Log.i(TAG, "Commentary Studio disabled from Control Panel — restoring original audio")
            resetAudioToOriginal()
            return
        }

        val currentSelected = _selectedSource.value
        if (!currentSelected.isDefault) {
            val matching = updatedSources.find { it.streamUrl == currentSelected.streamUrl }
            if (matching != null && matching != currentSelected) {
                _selectedSource.value = matching
            }
        }

        if (_isInjecting.value &&
            (prevConfig.periodicResyncMinutes != nextStudio.periodicResyncMinutes ||
                prevConfig.autoSyncEnabled != nextStudio.autoSyncEnabled)
        ) {
            startPeriodicSilentSyncLoop()
        }
    }

    fun refreshCommentarySourcesFromPanel(forceRefresh: Boolean = false) {
        cloudflareConfigRepository.triggerBackgroundRefresh(
            forceRefresh = forceRefresh,
            ttlMs = CloudflareConfigRepository.FOREGROUND_REFRESH_TTL_MS
        )
    }

    fun initSources(primaryStreamUrl: String?) {
        val prevKey = SyncSessionRamCache.canonicalChannelKey(currentPrimaryStreamUrl)
        val newKey = SyncSessionRamCache.canonicalChannelKey(primaryStreamUrl)
        if (prevKey != newKey) {
            autoSyncEngine.clearCornerHint()
        }
        currentPrimaryStreamUrl = primaryStreamUrl
        applyCommentaryConfig(cloudflareConfigRepository.currentConfig())
        refreshCommentarySourcesFromPanel(forceRefresh = false)

        restoreCachedSessionJob?.cancel()
        if (!primaryStreamUrl.isNullOrBlank() && _isCommentaryStudioEnabled.value) {
            maybeRestoreCachedSession(primaryStreamUrl)
        }
    }

    /**
     * Restores the cached commentary source + sync offset from RAM when a user returns
     * to a live channel they had previously synced within the match window.
     */
    private fun maybeRestoreCachedSession(primaryStreamUrl: String) {
        val cached = syncSessionCache.get(primaryStreamUrl, SystemClock.elapsedRealtime()) ?: return
        if (cached.commentaryUrl.isBlank()) return
        if (!_isCommentaryStudioEnabled.value) return
        val stillConfigured = _availableSources.value.any { !it.isDefault && it.streamUrl == cached.commentaryUrl }
        if (!stillConfigured) return

        autoSyncEngine.setCornerHint(cached.primaryCorner)
        Log.i(
            TAG,
            "Found RAM-cached sync session for ${cached.primaryChannelKey}: " +
                "source=${cached.commentaryName}, offset=${cached.audioOffsetMs}ms, corner=${cached.primaryCorner}"
        )

        restoreCachedSessionJob = managerScope.launch {
            try {
                // Wait for the primary live channel to start playing before attaching commentary
                val primaryReady = withTimeoutOrNull(RESTORE_READY_TIMEOUT_MS) {
                    playerEngine.playbackState.first { it == PlaybackState.READY }
                    true
                } ?: false

                if (!primaryReady) return@launch
                if (SyncSessionRamCache.canonicalChannelKey(currentPrimaryStreamUrl) != cached.primaryChannelKey) return@launch
                if (_isInjecting.value) return@launch // User already manually picked a source

                Log.i(TAG, "Auto-restoring RAM-cached commentary '${cached.commentaryName}' for ${cached.primaryChannelKey}")
                switchAudioSourceInternal(cached.commentaryUrl, preserveCache = true)

                // Wait for secondary commentary stream to reach READY before applying cached offset
                val secondaryReady = waitForSecondaryReady(RESTORE_READY_TIMEOUT_MS)
                if (!secondaryReady) return@launch
                if (SyncSessionRamCache.canonicalChannelKey(currentPrimaryStreamUrl) != cached.primaryChannelKey) return@launch
                if (!_isInjecting.value || _selectedSource.value.streamUrl != cached.commentaryUrl) return@launch

                if (cached.audioOffsetMs != 0L) {
                    Log.i(TAG, "Re-applying RAM-cached sync offset: ${cached.audioOffsetMs}ms")
                    adjustAudioSyncInternal(
                        deltaMs = cached.audioOffsetMs,
                        silent = true,
                        updateCache = false
                    )
                }

                // Wait for any applied hold to finish, then silently fine-tune against any live-edge shift
                waitForActiveHoldsToFinish()
                if (_isInjecting.value && SyncSessionRamCache.canonicalChannelKey(currentPrimaryStreamUrl) == cached.primaryChannelKey) {
                    scheduleSilentResync(delayMs = 2_500L, reason = "post-restore")
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Failed restoring RAM-cached sync session: ${e.message}")
            }
        }
    }

    /**
     * Observes the primary video player's buffering/error transitions so that:
     * 1. When the primary video buffers, commentary pauses immediately in RAM (preserving exact sync!).
     * 2. When the primary video recovers after a long stall or error reconnect, a silent OCR drift check runs.
     */
    private fun observePrimaryPlaybackForBufferSync() {
        managerScope.launch {
            var lastState = playerEngine.playbackState.value
            playerEngine.playbackState.collect { newState ->
                if (_isInjecting.value && secondaryExoPlayer != null) {
                    val now = SystemClock.elapsedRealtime()
                    val isIntentionalPrimaryHold = primaryHoldJob?.isActive == true && primaryHoldEndElapsedMs > now

                    when (newState) {
                        PlaybackState.BUFFERING -> {
                            if (!isIntentionalPrimaryHold) {
                                if (primaryBufferStartElapsedMs == 0L) {
                                    primaryBufferStartElapsedMs = now
                                }
                                val sec = secondaryExoPlayer
                                if (sec != null && sec.playWhenReady && commentaryHoldJob?.isActive != true) {
                                    sec.pause()
                                    pausedSecondaryForPrimaryBuffer = true
                                    Log.i(TAG, "Primary stream buffering — pausing commentary in RAM to keep sync locked")
                                }
                            }
                        }

                        PlaybackState.READY -> {
                            val stallMs = if (primaryBufferStartElapsedMs > 0L) {
                                (now - primaryBufferStartElapsedMs).coerceAtLeast(0L)
                            } else {
                                0L
                            }
                            primaryBufferStartElapsedMs = 0L

                            if (pausedSecondaryForPrimaryBuffer) {
                                pausedSecondaryForPrimaryBuffer = false
                                if (commentaryHoldJob?.isActive != true) {
                                    secondaryExoPlayer?.play()
                                    Log.i(TAG, "Primary stream ready after ${stallMs}ms — resumed commentary in lockstep")
                                }
                            }

                            if (lastState == PlaybackState.ERROR || stallMs >= 2_000L) {
                                scheduleSilentResync(
                                    delayMs = 3_000L,
                                    reason = if (lastState == PlaybackState.ERROR) "primary-error-recover" else "primary-buffer-${stallMs}ms"
                                )
                            }
                        }

                        PlaybackState.ERROR -> {
                            if (secondaryExoPlayer?.playWhenReady == true && commentaryHoldJob?.isActive != true) {
                                secondaryExoPlayer?.pause()
                                pausedSecondaryForPrimaryBuffer = true
                            }
                        }

                        else -> Unit
                    }
                } else {
                    pausedSecondaryForPrimaryBuffer = false
                    primaryBufferStartElapsedMs = 0L
                }
                lastState = newState
            }
        }
    }

    /**
     * Binds the zoomed commentary preview [PlayerView] directly to [secondaryExoPlayer]
     * so that the commentary preview video and commentary audio are 100% locked to the
     * exact same ExoPlayer instance, buffer, and pause/hold timeline.
     */
    fun bindPreviewPlayerView(playerView: PlayerView) {
        val player = secondaryExoPlayer
        boundPreviewView?.player = null
        if (silentCaptureView != null && silentCaptureView !== playerView) {
            silentCaptureView?.player = null
        }
        boundPreviewView = playerView
        if (player != null) {
            playerView.player = player
        }
    }

    fun unbindPreviewPlayerView(playerView: PlayerView) {
        if (boundPreviewView === playerView) {
            playerView.player = null
            boundPreviewView = null
        }
    }

    /**
     * Binds the temporary invisible TextureView used ONLY during 5-minute silent background
     * drift checks when the visible Sync Studio dialog is closed.
     */
    fun bindSilentCaptureView(playerView: PlayerView) {
        silentCaptureView = playerView
        val player = secondaryExoPlayer ?: return
        // Never steal the surface if the user has the visible Sync Studio dialog open
        if (boundPreviewView != null) return
        if (playerView.player !== player) {
            playerView.player = player
        }
    }

    fun unbindSilentCaptureView(playerView: PlayerView) {
        if (silentCaptureView === playerView) {
            if (boundPreviewView == null) {
                playerView.player = null
            }
            silentCaptureView = null
        }
    }

    fun switchAudioSource(url: String) {
        restoreCachedSessionJob?.cancel()
        switchAudioSourceInternal(url, preserveCache = false)
    }

    private fun switchAudioSourceInternal(url: String, preserveCache: Boolean) {
        cancelAutoSync()
        cancelSilentSyncJobs()
        cancelAllHoldJobs()
        secondaryReconnectJob?.cancel()
        commentaryRamDelayProcessor.setDelayMs(0L)
        playerEngine.setAudioDelay(0L)
        _audioDelayMs.value = 0L

        if (url.isBlank()) {
            resetAudioToOriginal()
            return
        }

        val foundSource = _availableSources.value.find { it.streamUrl == url }
            ?: CommentaryAudioSource(id = "custom", name = "beIN Audio Channel", streamUrl = url)

        _selectedSource.value = foundSource
        playerEngine.setMuted(false)
        playerEngine.setAudioTrackEnabled(false)
        _isInjecting.value = true
        secondaryHasReachedReady = false
        secondaryBufferStartElapsedMs = 0L
        secondaryErrorRetryCount = 0
        pausedSecondaryForPrimaryBuffer = false

        val player = secondaryExoPlayer
        if (player != null) {
            Log.i(TAG, "Hot-swapping secondary commentary stream (audio + preview video) to: $url")
            player.volume = if (playerEngine.isMuted.value) 0.0f else 1.0f
            val mediaSource = createMediaSource(url)
            player.setMediaSource(mediaSource)
            player.prepare()
            player.play()
            boundPreviewView?.let { view ->
                if (view.player !== player) {
                    view.player = player
                }
            }
        } else {
            startSecondaryPlayer(url)
        }

        if (!preserveCache) {
            persistCurrentSyncSession()
        }
        startPeriodicSilentSyncLoop()
    }

    /**
     * Relative Live Syncing with RAM Buffer & Cumulative Coalesced Hold.
     */
    fun adjustAudioSync(deltaMs: Long, scope: CoroutineScope = managerScope) {
        adjustAudioSyncInternal(deltaMs = deltaMs, silent = false, updateCache = true)
    }

    private fun adjustAudioSyncInternal(
        deltaMs: Long,
        silent: Boolean,
        updateCache: Boolean
    ) {
        if (deltaMs == 0L) return
        val newTotalDelay = _audioDelayMs.value + deltaMs
        _audioDelayMs.value = newTotalDelay

        val player = secondaryExoPlayer
        if (!_isInjecting.value || player == null) {
            // Original Audio Channel: use the in-memory PCM RAM ring buffer & video clock hold on PlayerEngine!
            playerEngine.setAudioDelay(newTotalDelay)
            return
        }

        if (updateCache) {
            persistCurrentSyncSession()
        }

        if (deltaMs < 0L) {
            val holdMs = abs(deltaMs)
            // 1. If primary video stream is currently being held (from an earlier +), reduce primary hold first!
            val now = SystemClock.elapsedRealtime()
            if (primaryHoldJob?.isActive == true && primaryHoldEndElapsedMs > now) {
                val remainingPrimary = primaryHoldEndElapsedMs - now
                if (holdMs < remainingPrimary) {
                    primaryHoldEndElapsedMs -= holdMs
                    return
                } else {
                    val leftoverDelay = holdMs - remainingPrimary
                    primaryHoldJob?.cancel()
                    primaryHoldEndElapsedMs = 0L
                    _activeHoldStatus.value = null
                    playerEngine.play()
                    if (leftoverDelay <= 0L) return
                    holdCommentaryStreamInternal(leftoverDelay, silent = silent)
                    return
                }
            }
            holdCommentaryStreamInternal(holdMs, silent = silent)
        } else {
            val advanceMs = deltaMs
            // 1. If commentary is currently paused in an active hold countdown, reduce the remaining hold first
            val now = SystemClock.elapsedRealtime()
            if (commentaryHoldJob?.isActive == true && commentaryHoldEndElapsedMs > now) {
                val remaining = commentaryHoldEndElapsedMs - now
                if (advanceMs < remaining) {
                    commentaryHoldEndElapsedMs -= advanceMs
                    return
                } else {
                    val leftoverAdvance = advanceMs - remaining
                    commentaryHoldJob?.cancel()
                    commentaryHoldEndElapsedMs = 0L
                    _activeHoldStatus.value = null
                    player.play()
                    if (leftoverAdvance <= 0L) return
                    applyPositiveSync(leftoverAdvance, silent = silent)
                    return
                }
            }
            applyPositiveSync(advanceMs, silent = silent)
        }
    }

    private fun applyPositiveSync(advanceMs: Long, silent: Boolean = false) {
        val player = secondaryExoPlayer
        if (player != null) {
            // 1. First recover any delayed audio stored in the commentary PCM RAM ring-buffer
            val currentPcmDelay = commentaryRamDelayProcessor.getDelayMs()
            val pcmRecoverableMs = minOf(currentPcmDelay, advanceMs)
            if (pcmRecoverableMs > 0L) {
                val updatedPcmDelay = currentPcmDelay - pcmRecoverableMs
                commentaryRamDelayProcessor.setDelayMs(updatedPcmDelay)
                Log.i(TAG, "Sync [+]: Instantly advanced commentary in PCM RAM buffer by ${pcmRecoverableMs}ms (remaining RAM delay: ${updatedPcmDelay}ms)")
            }
            val remainingAfterPcm = advanceMs - pcmRecoverableMs
            if (remainingAfterPcm <= 0L) {
                return
            }

            // 2. Next, jump forward inside the commentary ExoPlayer's 3-minute RAM media buffer!
            val bufferedAheadMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
            val availableRamJumpMs = (bufferedAheadMs - 100L).coerceAtLeast(0L)
            if (availableRamJumpMs > 0L) {
                val seekAdvanceMs = minOf(availableRamJumpMs, remainingAfterPcm)
                val targetPos = player.currentPosition + seekAdvanceMs
                Log.i(TAG, "Sync [+]: Advancing commentary video+audio in RAM buffer by ${seekAdvanceMs}ms (bufferedAhead=${bufferedAheadMs}ms) to $targetPos")
                player.seekTo(targetPos)
                player.play()
                val leftoverForPrimaryHold = remainingAfterPcm - seekAdvanceMs
                if (leftoverForPrimaryHold > 50L) {
                    holdPrimaryStreamInternal(leftoverForPrimaryHold, silent = silent)
                }
                return
            }

            // 3. Only if commentary is already at the live buffer tip, hold the primary video stream
            holdPrimaryStreamInternal(remainingAfterPcm, silent = silent)
            return
        }
        // Fallback: Hold original video stream
        holdPrimaryStreamInternal(advanceMs, silent = silent)
    }

    private fun holdCommentaryStreamInternal(additionalHoldMs: Long, silent: Boolean = false) {
        val player = secondaryExoPlayer ?: return
        val now = SystemClock.elapsedRealtime()
        commentaryHoldEndElapsedMs = if (commentaryHoldJob?.isActive == true && commentaryHoldEndElapsedMs > now) {
            commentaryHoldEndElapsedMs + additionalHoldMs
        } else {
            now + additionalHoldMs
        }

        player.pause()
        commentaryHoldJob?.cancel()
        commentaryHoldJob = managerScope.launch {
            while (isActive) {
                val remaining = commentaryHoldEndElapsedMs - SystemClock.elapsedRealtime()
                if (remaining <= 0L) break
                if (!silent) {
                    val sec = String.format(java.util.Locale.US, "%.1f", remaining / 1000f)
                    _activeHoldStatus.value = context.getString(R.string.live_audio_hold_commentary, sec)
                }
                delay(minOf(remaining, 100L))
            }
            commentaryHoldEndElapsedMs = 0L
            if (!silent) {
                _activeHoldStatus.value = null
            }
            if (!pausedSecondaryForPrimaryBuffer) {
                secondaryExoPlayer?.play()
            }
            Log.i(TAG, "Sync [-]: Resumed commentary video+audio after ${if (silent) "silent " else ""}hold (Total Offset: ${_audioDelayMs.value}ms)")
        }
    }

    private fun holdPrimaryStreamInternal(additionalHoldMs: Long, silent: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        primaryHoldEndElapsedMs = if (primaryHoldJob?.isActive == true && primaryHoldEndElapsedMs > now) {
            primaryHoldEndElapsedMs + additionalHoldMs
        } else {
            now + additionalHoldMs
        }

        playerEngine.pause()
        primaryHoldJob?.cancel()
        primaryHoldJob = managerScope.launch {
            while (isActive) {
                val remaining = primaryHoldEndElapsedMs - SystemClock.elapsedRealtime()
                if (remaining <= 0L) break
                if (!silent) {
                    val sec = String.format(java.util.Locale.US, "%.1f", remaining / 1000f)
                    _activeHoldStatus.value = context.getString(R.string.live_audio_hold_match, sec)
                }
                delay(minOf(remaining, 100L))
            }
            primaryHoldEndElapsedMs = 0L
            if (!silent) {
                _activeHoldStatus.value = null
            }
            playerEngine.play()
            Log.i(TAG, "Sync [+]: Resumed primary video stream after ${if (silent) "silent " else ""}hold (Total Offset: ${_audioDelayMs.value}ms)")
        }
    }

    fun setAudioDelay(delayMs: Long, scope: CoroutineScope? = null) {
        val delta = delayMs - _audioDelayMs.value
        adjustAudioSync(delta, scope ?: managerScope)
    }

    /**
     * Snaps both streams back to the live edge (0s offset).
     */
    fun resetSync() {
        cancelAutoSync()
        cancelAllHoldJobs()
        commentaryRamDelayProcessor.setDelayMs(0L)
        playerEngine.setAudioDelay(0L)
        _audioDelayMs.value = 0L
        playerEngine.play()
        secondaryExoPlayer?.let { player ->
            try {
                player.seekToDefaultPosition()
            } catch (_: Exception) {}
            player.play()
        }
        if (_isInjecting.value) {
            persistCurrentSyncSession()
        }
        Log.i(TAG, "Sync reset to 0s live edge. Resumed both original video and commentary streams.")
    }

    /**
     * Pauses/holds the primary live video stream for [holdMs] milliseconds (OBS Studio style timeshift),
     * allowing delayed live audio commentary feeds to catch up perfectly.
     */
    fun holdPrimaryStream(holdMs: Long, scope: CoroutineScope = managerScope) {
        if (holdMs <= 0L) {
            clearPrimaryHold()
            return
        }
        _audioDelayMs.value += holdMs
        if (_isInjecting.value) {
            persistCurrentSyncSession()
        }
        holdPrimaryStreamInternal(holdMs)
    }

    /**
     * Immediately clears any active video hold and resumes live playback.
     */
    fun clearPrimaryHold() {
        val now = SystemClock.elapsedRealtime()
        if (primaryHoldJob?.isActive == true && primaryHoldEndElapsedMs > now) {
            val remaining = primaryHoldEndElapsedMs - now
            _audioDelayMs.value -= remaining
        }
        primaryHoldJob?.cancel()
        primaryHoldJob = null
        primaryHoldEndElapsedMs = 0L

        if (commentaryHoldJob?.isActive != true) {
            _activeHoldStatus.value = null
        }
        playerEngine.play()
        if (_isInjecting.value) {
            persistCurrentSyncSession()
        }
        Log.i(TAG, "Cleared active primary video hold and resumed stream.")
    }

    private fun cancelAllHoldJobs() {
        commentaryHoldJob?.cancel()
        commentaryHoldJob = null
        commentaryHoldEndElapsedMs = 0L

        primaryHoldJob?.cancel()
        primaryHoldJob = null
        primaryHoldEndElapsedMs = 0L

        _activeHoldStatus.value = null
    }

    fun resetAudioToOriginal() {
        // Explicit user opt-out: remove this channel from the RAM sync cache
        syncSessionCache.remove(currentPrimaryStreamUrl)
        restoreCachedSessionJob?.cancel()
        cancelAutoSync()
        cancelSilentSyncJobs()
        cancelAllHoldJobs()
        secondaryReconnectJob?.cancel()
        commentaryRamDelayProcessor.setDelayMs(0L)
        stopSecondaryPlayer()
        playerEngine.setAudioDelay(0L)
        playerEngine.setMuted(false)
        playerEngine.setAudioTrackEnabled(true)
        playerEngine.setVolume(1.0f)
        _selectedSource.value = CommentaryAudioSource.defaultOriginal()
        _audioDelayMs.value = 0L
        _isInjecting.value = false
        _preferTextureViewForSync.value = false
        pausedSecondaryForPrimaryBuffer = false
        primaryBufferStartElapsedMs = 0L
        Log.i(TAG, "Reset audio to original feed and cleared channel from RAM sync cache.")
    }

    private fun startSecondaryPlayer(url: String) {
        stopSecondaryPlayer()
        if (url.isBlank()) return

        if (VpnSecurityGuard.isSecurityViolated(context)) {
            Log.e(TAG, "PRE-STREAM SECURITY VIOLATION: Active VPN or Packet Sniffing app detected. Blocking commentary stream: $url")
            resetAudioToOriginal()
            return
        }

        Log.i(TAG, "Initializing unified secondary commentary player (Audio + Preview Video) with 180s RAM buffer: $url")
        try {
            val renderersFactory = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink? {
                    return DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
                        .setAudioProcessors(arrayOf(commentaryRamDelayProcessor))
                        .build()
                }
            }
                .setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

            val trackSelector = DefaultTrackSelector(context).apply {
                parameters = buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .setMaxVideoSizeSd()
                    .build()
            }

            // Continuous 3-minute RAM buffer so ExoPlayer keeps buffering commentary into RAM
            // during `-` delay holds or primary-stream buffering pauses.
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    180_000,
                    180_000,
                    1_000,
                    1_500
                )
                .setBackBuffer(30_000, true)
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build()

            val player = ExoPlayer.Builder(context, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .build()
                .apply {
                    setAudioAttributes(audioAttributes, false)
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                    volume = if (playerEngine.isMuted.value) 0.0f else 1.0f
                    val mediaSource = createMediaSource(url)
                    setMediaSource(mediaSource)
                    prepare()
                    playWhenReady = true
                    addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            Log.d(TAG, "Secondary commentary playbackState=$playbackState, isPlaying=$isPlaying")
                            val now = SystemClock.elapsedRealtime()
                            val isIntentionalPause = (commentaryHoldJob?.isActive == true && commentaryHoldEndElapsedMs > now) ||
                                pausedSecondaryForPrimaryBuffer

                            when (playbackState) {
                                Player.STATE_BUFFERING -> {
                                    if (secondaryHasReachedReady && !isIntentionalPause && secondaryBufferStartElapsedMs == 0L) {
                                        secondaryBufferStartElapsedMs = now
                                    }
                                }

                                Player.STATE_READY -> {
                                    secondaryHasReachedReady = true
                                    secondaryErrorRetryCount = 0
                                    if (secondaryBufferStartElapsedMs > 0L) {
                                        val stallMs = (now - secondaryBufferStartElapsedMs).coerceAtLeast(0L)
                                        secondaryBufferStartElapsedMs = 0L
                                        if (!isIntentionalPause && stallMs >= 450L) {
                                            // Catch up inside commentary's RAM buffer if burst data arrived
                                            val bufferedAheadMs = (bufferedPosition - currentPosition).coerceAtLeast(0L)
                                            if (bufferedAheadMs > 800L) {
                                                val catchUpMs = minOf(stallMs, bufferedAheadMs - 400L)
                                                if (catchUpMs >= 250L) {
                                                    Log.i(TAG, "Secondary commentary recovered after ${stallMs}ms buffer — skipping ahead ${catchUpMs}ms in RAM")
                                                    seekTo(currentPosition + catchUpMs)
                                                }
                                            }
                                            if (stallMs >= 1_500L) {
                                                scheduleSilentResync(
                                                    delayMs = 3_000L,
                                                    reason = "commentary-buffer-${stallMs}ms"
                                                )
                                            }
                                        }
                                    }
                                }

                                else -> Unit
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            Log.e(TAG, "Secondary commentary player error: ${error.message}", error)
                            val crashlytics = FirebaseCrashlytics.getInstance()
                            crashlytics.setCustomKey("commentary_name", _selectedSource.value.name)
                            crashlytics.setCustomKey("commentary_url", _selectedSource.value.streamUrl)
                            crashlytics.log("Secondary commentary player error: ${error.message}")
                            crashlytics.recordException(error)

                            scheduleSecondaryAutoReconnect()
                        }
                    })
                }
            secondaryExoPlayer = player
            _secondaryPlayerFlow.value = player
            boundPreviewView?.let { view ->
                view.player = player
            } ?: silentCaptureView?.let { view ->
                if (_isSilentCaptureSurfaceNeeded.value) {
                    view.player = player
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start secondary commentary player", e)
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    private fun scheduleSecondaryAutoReconnect() {
        if (!_isInjecting.value) return
        val streamUrl = _selectedSource.value.streamUrl
        if (streamUrl.isBlank()) return
        if (secondaryErrorRetryCount >= MAX_SECONDARY_ERROR_RETRIES) {
            Log.w(TAG, "Secondary commentary reached max reconnect attempts ($MAX_SECONDARY_ERROR_RETRIES)")
            return
        }
        secondaryErrorRetryCount++
        val attempt = secondaryErrorRetryCount
        val delayMs = 1_500L * attempt

        secondaryReconnectJob?.cancel()
        secondaryReconnectJob = managerScope.launch {
            delay(delayMs)
            if (!_isInjecting.value || _selectedSource.value.streamUrl != streamUrl) return@launch
            val player = secondaryExoPlayer ?: return@launch
            Log.i(TAG, "Auto-reconnecting secondary commentary stream (attempt $attempt/$MAX_SECONDARY_ERROR_RETRIES)")
            secondaryHasReachedReady = false
            secondaryBufferStartElapsedMs = 0L
            player.setMediaSource(createMediaSource(streamUrl))
            player.prepare()
            player.play()

            val ready = waitForSecondaryReady(RESTORE_READY_TIMEOUT_MS)
            if (ready && _isInjecting.value && _selectedSource.value.streamUrl == streamUrl) {
                val cachedOffset = syncSessionCache.get(currentPrimaryStreamUrl, SystemClock.elapsedRealtime())?.audioOffsetMs ?: 0L
                if (cachedOffset != 0L) {
                    Log.i(TAG, "Re-applying cached offset (${cachedOffset}ms) after secondary reconnect")
                    _audioDelayMs.value = 0L
                    adjustAudioSyncInternal(cachedOffset, silent = true, updateCache = false)
                    waitForActiveHoldsToFinish()
                }
                scheduleSilentResync(delayMs = 2_500L, reason = "commentary-reconnect")
            }
        }
    }

    private fun createMediaSource(url: String): androidx.media3.exoplayer.source.MediaSource {
        val httpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("IPTVSmartersPlayer")

        val extractorsFactory = DefaultExtractorsFactory()
            .setTsExtractorMode(TsExtractor.MODE_SINGLE_PMT)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
                    or DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
                    or DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
            )
            .setDisableArtworkMetadata(true)

        val mediaItem = MediaItem.fromUri(url)
        return DefaultMediaSourceFactory(httpDataSourceFactory, extractorsFactory)
            .createMediaSource(mediaItem)
    }

    fun stopSecondaryPlayer() {
        boundPreviewView?.player = null
        silentCaptureView?.player = null
        secondaryExoPlayer?.run {
            try {
                playWhenReady = false
                stop()
                release()
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping/releasing secondary commentary player", e)
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
        secondaryExoPlayer = null
        _secondaryPlayerFlow.value = null
        secondaryHasReachedReady = false
        secondaryBufferStartElapsedMs = 0L
    }

    fun setMuted(muted: Boolean) {
        secondaryExoPlayer?.volume = if (muted) 0f else 1.0f
    }

    /**
     * Toggles on-demand ML Kit match-clock Auto Sync.
     */
    fun toggleAutoSync() {
        if (!_studioConfig.value.enabled || !_studioConfig.value.autoSyncEnabled) return
        if (autoSyncJob?.isActive == true) {
            cancelAutoSync()
            return
        }
        startAutoSync()
    }

    fun startAutoSync() {
        if (!_studioConfig.value.enabled || !_studioConfig.value.autoSyncEnabled) return
        if (!_isInjecting.value || secondaryExoPlayer == null || boundPreviewView == null) {
            showTransientAutoSyncState(
                AutoSyncUiState.Error(context.getString(R.string.auto_sync_select_channel_first))
            )
            return
        }

        if (hasActiveHold()) {
            showTransientAutoSyncState(
                AutoSyncUiState.Error(context.getString(R.string.auto_sync_wait_hold))
            )
            return
        }

        silentSyncRunJob?.cancel()
        postBufferResyncJob?.cancel()
        autoSyncClearJob?.cancel()
        autoSyncJob?.cancel()
        _autoSyncState.value = AutoSyncUiState.Scanning(
            message = context.getString(R.string.auto_sync_scanning)
        )

        autoSyncJob = managerScope.launch {
            try {
                val result = autoSyncEngine.runAutoSync(
                    capturePrimary = { roi, maxW, maxH, copyHandler ->
                        playerEngine.captureVideoRegion(roi, maxW, maxH, copyHandler)
                    },
                    captureCommentary = { roi, maxW, maxH, copyHandler ->
                        VideoSurfaceFrameCapturer.captureRegion(
                            renderView = boundPreviewView,
                            normalizedRect = roi,
                            maxWidth = maxW,
                            maxHeight = maxH,
                            copyHandler = copyHandler
                        )
                    },
                    onPrimarySurfaceBlank = {
                        activateTextureViewFallbackIfNeeded()
                    },
                    onProgress = { progress ->
                        val pLabel = progress.primaryClock?.let { clock ->
                            val cornerTag = progress.primaryCorner?.label?.let { " ($it)" } ?: ""
                            "$clock$cornerTag"
                        } ?: "…"
                        val cLabel = progress.commentaryClock ?: "…"
                        _autoSyncState.value = AutoSyncUiState.Scanning(
                            message = context.getString(R.string.auto_sync_progress, pLabel, cLabel),
                            primaryClock = progress.primaryClock,
                            primaryCorner = progress.primaryCorner,
                            commentaryClock = progress.commentaryClock
                        )
                    }
                )

                when (result) {
                    is SyncCalculationResult.Success -> {
                        val effectiveDeltaMs = result.deltaMs + commentaryRamDelayProcessor.getDelayMs()
                        val effectiveAlreadySynced = abs(effectiveDeltaMs) < com.eliteprime.app.player.sync.MatchClockSyncCalculator.ALREADY_SYNCED_THRESHOLD_MS
                        if (effectiveAlreadySynced) {
                            persistCurrentSyncSession()
                            showTransientAutoSyncState(
                                AutoSyncUiState.Success(
                                    message = context.getString(
                                        R.string.auto_sync_already_synced,
                                        result.primaryDisplay,
                                        result.commentaryDisplay
                                    ),
                                    deltaMs = 0L
                                )
                            )
                        } else {
                            adjustAudioSyncInternal(
                                deltaMs = effectiveDeltaMs,
                                silent = false,
                                updateCache = true
                            )
                            val sign = if (effectiveDeltaMs > 0L) "+" else ""
                            val formattedSec = "$sign${String.format(java.util.Locale.US, "%.1f", effectiveDeltaMs / 1000f)}"
                            showTransientAutoSyncState(
                                AutoSyncUiState.Success(
                                    message = context.getString(
                                        R.string.auto_sync_applied,
                                        formattedSec,
                                        result.primaryDisplay,
                                        result.commentaryDisplay
                                    ),
                                    deltaMs = effectiveDeltaMs
                                )
                            )
                        }
                    }

                    is SyncCalculationResult.Failure -> {
                        val errorMsg = when (result.reason) {
                            SyncFailureReason.NO_PRIMARY_CLOCK ->
                                context.getString(R.string.auto_sync_err_no_primary)
                            SyncFailureReason.NO_COMMENTARY_CLOCK ->
                                context.getString(R.string.auto_sync_err_no_commentary)
                            SyncFailureReason.CLOCK_NOT_TICKING ->
                                context.getString(R.string.auto_sync_err_not_ticking)
                            SyncFailureReason.OFFSET_TOO_LARGE -> {
                                val deltaSec = String.format(
                                    java.util.Locale.US,
                                    "%.1f",
                                    abs(result.measuredDeltaMs ?: 0L) / 1000f
                                )
                                context.getString(
                                    R.string.auto_sync_err_offset_large,
                                    deltaSec,
                                    result.primaryDisplay ?: "?",
                                    result.commentaryDisplay ?: "?"
                                )
                            }
                        }
                        showTransientAutoSyncState(AutoSyncUiState.Error(errorMsg))
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "AutoSync coroutine error", e)
                FirebaseCrashlytics.getInstance().recordException(e)
                showTransientAutoSyncState(
                    AutoSyncUiState.Error(context.getString(R.string.auto_sync_err_no_primary))
                )
            }
        }
    }

    /**
     * Runs a periodic silent clock check according to the Control Panel interval while
     * commentary injection is active so long matches stay locked without manual intervention.
     */
    private fun startPeriodicSilentSyncLoop() {
        periodicSilentSyncJob?.cancel()
        val config = _studioConfig.value
        val intervalMinutes = config.periodicResyncMinutes
        if (!config.enabled || !config.autoSyncEnabled || intervalMinutes <= 0) {
            return
        }
        val intervalMs = intervalMinutes.toLong() * 60_000L
        periodicSilentSyncJob = managerScope.launch {
            while (isActive && _isInjecting.value) {
                delay(intervalMs)
                if (!isActive || !_isInjecting.value) break
                val liveCfg = _studioConfig.value
                if (!liveCfg.enabled || !liveCfg.autoSyncEnabled || liveCfg.periodicResyncMinutes <= 0) break
                runSilentAutoSync(reason = "periodic-${liveCfg.periodicResyncMinutes}m")
            }
        }
    }

    private fun scheduleSilentResync(delayMs: Long, reason: String) {
        if (!_isInjecting.value) return
        val cfg = _studioConfig.value
        if (!cfg.enabled || !cfg.autoSyncEnabled) return
        postBufferResyncJob?.cancel()
        postBufferResyncJob = managerScope.launch {
            delay(delayMs)
            if (!isActive || !_isInjecting.value) return@launch
            runSilentAutoSync(reason = reason)
        }
    }

    /**
     * Executes an invisible, non-intrusive OCR drift check without touching [_autoSyncState]
     * or showing any UI overlay. If the Sync Studio dialog is closed, transiently mounts a
     * hidden 2dp TextureView to sample commentary frames for ~3 seconds, then releases it.
     */
    private fun runSilentAutoSync(reason: String) {
        if (!_isInjecting.value || secondaryExoPlayer == null) return
        val cfg = _studioConfig.value
        if (!cfg.enabled || !cfg.autoSyncEnabled) return
        if (autoSyncJob?.isActive == true || silentSyncRunJob?.isActive == true) return
        if (hasActiveHold() || pausedSecondaryForPrimaryBuffer) return
        if (playerEngine.playbackState.value != PlaybackState.READY || !playerEngine.isPlaying.value) return
        if (secondaryExoPlayer?.playbackState != Player.STATE_READY) return

        silentSyncRunJob = managerScope.launch {
            var mountedTempSurface = false
            try {
                Log.i(TAG, "Starting silent background AutoSync check (reason=$reason)")

                if (boundPreviewView == null) {
                    mountedTempSurface = true
                    _isSilentCaptureSurfaceNeeded.value = true
                    val bound = withTimeoutOrNull(SILENT_SURFACE_BIND_TIMEOUT_MS) {
                        while (silentCaptureView == null && boundPreviewView == null) {
                            delay(50L)
                        }
                        // Give ExoPlayer a brief moment to push a decoded video frame to the TextureView
                        delay(450L)
                        true
                    } ?: false
                    if (!bound || (boundPreviewView == null && silentCaptureView == null)) {
                        Log.d(TAG, "Silent AutoSync ($reason) skipped: no commentary capture surface available")
                        return@launch
                    }
                }

                val result = autoSyncEngine.runAutoSync(
                    capturePrimary = { roi, maxW, maxH, copyHandler ->
                        playerEngine.captureVideoRegion(roi, maxW, maxH, copyHandler)
                    },
                    captureCommentary = { roi, maxW, maxH, copyHandler ->
                        val view = boundPreviewView ?: silentCaptureView
                        VideoSurfaceFrameCapturer.captureRegion(
                            renderView = view,
                            normalizedRect = roi,
                            maxWidth = maxW,
                            maxHeight = maxH,
                            copyHandler = copyHandler
                        )
                    },
                    onPrimarySurfaceBlank = {
                        activateTextureViewFallbackIfNeeded()
                    }
                )

                if (!_isInjecting.value || autoSyncJob?.isActive == true || hasActiveHold()) {
                    return@launch
                }

                val driftThresholdMs = _studioConfig.value.driftThresholdMs.toLong()
                when (result) {
                    is SyncCalculationResult.Success -> {
                        val effectiveDeltaMs = result.deltaMs + commentaryRamDelayProcessor.getDelayMs()
                        if (abs(effectiveDeltaMs) in driftThresholdMs..MAX_SILENT_SINGLE_JUMP_MS) {
                            Log.i(
                                TAG,
                                "Silent AutoSync ($reason): correcting drift by ${effectiveDeltaMs}ms " +
                                    "(primary=${result.primaryDisplay}, commentary=${result.commentaryDisplay})"
                            )
                            adjustAudioSyncInternal(
                                deltaMs = effectiveDeltaMs,
                                silent = true,
                                updateCache = true
                            )
                        } else {
                            Log.i(
                                TAG,
                                "Silent AutoSync ($reason): already in sync (drift=${effectiveDeltaMs}ms, " +
                                    "primary=${result.primaryDisplay}, commentary=${result.commentaryDisplay})"
                            )
                            persistCurrentSyncSession()
                        }
                    }

                    is SyncCalculationResult.Failure -> {
                        // Silently skip during replays, commercials, or halftime — never show error UI
                        Log.d(TAG, "Silent AutoSync ($reason) skipped: ${result.reason}")
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.w(TAG, "Silent AutoSync ($reason) failed silently: ${e.message}")
            } finally {
                if (mountedTempSurface) {
                    _isSilentCaptureSurfaceNeeded.value = false
                    if (boundPreviewView == null) {
                        silentCaptureView?.player = null
                    }
                }
            }
        }
    }

    private suspend fun activateTextureViewFallbackIfNeeded(): Boolean {
        if (_preferTextureViewForSync.value) return false
        Log.i(TAG, "Switching primary render view to TextureView for hardware-overlay compatible OCR")
        _preferTextureViewForSync.value = true
        // Wait for PlayerRenderView to swap to TextureView and render the first frame
        delay(850L)
        return true
    }

    private suspend fun waitForSecondaryReady(timeoutMs: Long): Boolean {
        val start = SystemClock.elapsedRealtime()
        while (SystemClock.elapsedRealtime() - start < timeoutMs) {
            val player = secondaryExoPlayer ?: return false
            if (player.playbackState == Player.STATE_READY) return true
            if (player.playbackState == Player.STATE_ENDED) return false
            delay(100L)
        }
        return false
    }

    private suspend fun waitForActiveHoldsToFinish() {
        while (hasActiveHold()) {
            delay(150L)
        }
    }

    private fun hasActiveHold(): Boolean {
        val now = SystemClock.elapsedRealtime()
        return (primaryHoldJob?.isActive == true && primaryHoldEndElapsedMs > now) ||
            (commentaryHoldJob?.isActive == true && commentaryHoldEndElapsedMs > now)
    }

    private fun persistCurrentSyncSession() {
        val primaryUrl = currentPrimaryStreamUrl
        val source = _selectedSource.value
        if (!primaryUrl.isNullOrBlank() && _isInjecting.value && source.streamUrl.isNotBlank()) {
            syncSessionCache.put(
                primaryStreamUrl = primaryUrl,
                commentaryUrl = source.streamUrl,
                commentaryName = source.name,
                audioOffsetMs = _audioDelayMs.value,
                primaryCorner = autoSyncEngine.getCornerHint(),
                nowElapsedMs = SystemClock.elapsedRealtime()
            )
        }
    }

    private fun cancelSilentSyncJobs() {
        periodicSilentSyncJob?.cancel()
        periodicSilentSyncJob = null
        silentSyncRunJob?.cancel()
        silentSyncRunJob = null
        postBufferResyncJob?.cancel()
        postBufferResyncJob = null
        _isSilentCaptureSurfaceNeeded.value = false
    }

    fun cancelAutoSync() {
        autoSyncJob?.cancel()
        autoSyncJob = null
        autoSyncClearJob?.cancel()
        autoSyncClearJob = null
        if (_autoSyncState.value !is AutoSyncUiState.Idle) {
            _autoSyncState.value = AutoSyncUiState.Idle
        }
    }

    private fun showTransientAutoSyncState(state: AutoSyncUiState) {
        _autoSyncState.value = state
        autoSyncClearJob?.cancel()
        autoSyncClearJob = managerScope.launch {
            delay(6_000L)
            if (_autoSyncState.value === state) {
                _autoSyncState.value = AutoSyncUiState.Idle
            }
        }
    }

    /**
     * Releases active playback resources when leaving the channel or closing the player,
     * while intentionally PRESERVING [syncSessionCache] in RAM so returning to this channel
     * automatically restores the commentary stream and sync offset.
     */
    fun release() {
        if (_isInjecting.value) {
            persistCurrentSyncSession()
        }
        restoreCachedSessionJob?.cancel()
        restoreCachedSessionJob = null
        secondaryReconnectJob?.cancel()
        secondaryReconnectJob = null
        cancelAutoSync()
        cancelSilentSyncJobs()
        cancelAllHoldJobs()
        stopSecondaryPlayer()
        _selectedSource.value = CommentaryAudioSource.defaultOriginal()
        _audioDelayMs.value = 0L
        _isInjecting.value = false
        _preferTextureViewForSync.value = false
        pausedSecondaryForPrimaryBuffer = false
        primaryBufferStartElapsedMs = 0L
        playerEngine.setMuted(false)
        playerEngine.setAudioTrackEnabled(true)
        playerEngine.setVolume(1.0f)
    }
}
