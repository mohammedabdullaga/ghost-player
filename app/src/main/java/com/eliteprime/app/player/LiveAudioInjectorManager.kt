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
import com.eliteprime.app.data.model.CommentaryAudioSource
import com.eliteprime.app.player.sync.MatchClockAutoSyncEngine
import com.eliteprime.app.player.sync.ScoreboardCorner
import com.eliteprime.app.player.sync.SyncCalculationResult
import com.eliteprime.app.player.sync.SyncFailureReason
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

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
    private val okHttpClient: OkHttpClient
) {
    private val TAG = "LiveAudioInjector"
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var secondaryExoPlayer: ExoPlayer? = null
    private var boundPreviewView: PlayerView? = null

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

    private var currentPrimaryStreamUrl: String? = null

    private var commentaryHoldJob: Job? = null
    private var commentaryHoldEndElapsedMs: Long = 0L

    private var primaryHoldJob: Job? = null
    private var primaryHoldEndElapsedMs: Long = 0L

    private var autoSyncJob: Job? = null
    private var autoSyncClearJob: Job? = null
    private val autoSyncEngine = MatchClockAutoSyncEngine()

    private val commentaryRamDelayProcessor = CommentaryDelayAudioProcessor(maxBufferSeconds = 300)

    init {
        initSources(null)
    }

    fun initSources(primaryStreamUrl: String?) {
        if (currentPrimaryStreamUrl != primaryStreamUrl) {
            autoSyncEngine.clearCornerHint()
        }
        currentPrimaryStreamUrl = primaryStreamUrl
        _availableSources.value = CommentaryAudioSource.createTestSources(primaryStreamUrl)
    }

    /**
     * Binds the zoomed commentary preview [PlayerView] directly to [secondaryExoPlayer]
     * so that the commentary preview video and commentary audio are 100% locked to the
     * exact same ExoPlayer instance, buffer, and pause/hold timeline.
     */
    fun bindPreviewPlayerView(playerView: PlayerView) {
        val player = secondaryExoPlayer
        if (boundPreviewView !== playerView) {
            if (player != null) {
                PlayerView.switchTargetView(player, boundPreviewView, playerView)
            }
            boundPreviewView = playerView
        } else if (player != null && playerView.player !== player) {
            playerView.player = player
        }
    }

    fun unbindPreviewPlayerView(playerView: PlayerView) {
        if (boundPreviewView === playerView) {
            playerView.player = null
            boundPreviewView = null
        }
    }

    fun switchAudioSource(url: String) {
        cancelAutoSync()
        cancelAllHoldJobs()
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
    }

    /**
     * Relative Live Syncing with RAM Buffer & Cumulative Coalesced Hold:
     * - When Original Audio is active (!_isInjecting.value):
     *   Delegates directly to [playerEngine.setAudioDelay], which uses the PCM RAM ring-buffer
     *   for negative offsets (Delay `-`) and instant RAM pointer skip when advancing back (`+`),
     *   or holds the video clock for positive offsets (`+` beyond 0s) while audio continues playing!
     * - When External Commentary Stream is active (_isInjecting.value):
     *   - deltaMs < 0 (Clicking `-`): Delays the COMMENTARY STREAM (both its audio and preview video)
     *     by [abs(deltaMs)] milliseconds while keeping the network loader buffering in RAM.
     *   - deltaMs > 0 (Clicking `+`):
     *     1. If a commentary hold timer is still counting down, reduces/cancels that hold timer first.
     *     2. If the commentary stream has buffered data ahead in RAM (from an earlier `-` delay),
     *        immediately seeks the commentary stream forward in RAM by up to the available buffer
     *        (with zero artificial safety margin block) so the audio & preview jump ahead instantly!
     *     3. For any remaining positive advance beyond the commentary's live edge, holds the primary
     *        video stream so commentary stays ahead.
     */
    fun adjustAudioSync(deltaMs: Long, scope: CoroutineScope = managerScope) {
        if (deltaMs == 0L) return
        val newTotalDelay = _audioDelayMs.value + deltaMs
        _audioDelayMs.value = newTotalDelay

        val player = secondaryExoPlayer
        if (!_isInjecting.value || player == null) {
            // Original Audio Channel: use the in-memory PCM RAM ring buffer & video clock hold on PlayerEngine!
            playerEngine.setAudioDelay(newTotalDelay)
            return
        }

        if (deltaMs < 0L) {
            val holdMs = kotlin.math.abs(deltaMs)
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
                    holdCommentaryStreamInternal(leftoverDelay)
                    return
                }
            }
            holdCommentaryStreamInternal(holdMs)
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
                    applyPositiveSync(leftoverAdvance)
                    return
                }
            }
            applyPositiveSync(advanceMs)
        }
    }

    private fun applyPositiveSync(advanceMs: Long) {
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
            // Because DefaultLoadControl has minBufferMs = 180_000, ExoPlayer continuously buffers the live HTTP
            // commentary stream into RAM while paused during a "-" hold (even > 1-3 minutes), so bufferedAheadMs
            // holds the delayed video+audio in RAM and we can seek forward immediately!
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
                    holdPrimaryStreamInternal(leftoverForPrimaryHold)
                }
                return
            }

            // 3. Only if commentary is already at the live buffer tip, hold the primary video stream
            holdPrimaryStreamInternal(remainingAfterPcm)
            return
        }
        // Fallback: Hold original video stream
        holdPrimaryStreamInternal(advanceMs)
    }

    private fun holdCommentaryStreamInternal(additionalHoldMs: Long) {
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
                val sec = String.format(java.util.Locale.US, "%.1f", remaining / 1000f)
                _activeHoldStatus.value = context.getString(R.string.live_audio_hold_commentary, sec)
                delay(minOf(remaining, 100L))
            }
            commentaryHoldEndElapsedMs = 0L
            _activeHoldStatus.value = null
            secondaryExoPlayer?.play()
            Log.i(TAG, "Sync [-]: Resumed commentary video+audio after coalesced hold (Total Offset: ${_audioDelayMs.value}ms)")
        }
    }

    private fun holdPrimaryStreamInternal(additionalHoldMs: Long) {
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
                val sec = String.format(java.util.Locale.US, "%.1f", remaining / 1000f)
                _activeHoldStatus.value = context.getString(R.string.live_audio_hold_match, sec)
                delay(minOf(remaining, 100L))
            }
            primaryHoldEndElapsedMs = 0L
            _activeHoldStatus.value = null
            playerEngine.play()
            Log.i(TAG, "Sync [+]: Resumed primary video stream after coalesced hold (Total Offset: ${_audioDelayMs.value}ms)")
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
        Log.i(TAG, "Sync reset to 0s live edge. Resumed both original video and commentary streams.")
    }

    /**
     * Pauses/holds the primary live video stream for [holdMs] milliseconds (OBS Studio style timeshift),
     * allowing delayed live audio commentary feeds to catch up perfectly.
     * Pass [holdMs] <= 0L to clear/cancel any active video hold immediately.
     */
    fun holdPrimaryStream(holdMs: Long, scope: CoroutineScope = managerScope) {
        if (holdMs <= 0L) {
            clearPrimaryHold()
            return
        }
        _audioDelayMs.value += holdMs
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
        cancelAutoSync()
        cancelAllHoldJobs()
        commentaryRamDelayProcessor.setDelayMs(0L)
        stopSecondaryPlayer()
        playerEngine.setAudioDelay(0L)
        playerEngine.setMuted(false)
        playerEngine.setAudioTrackEnabled(true)
        playerEngine.setVolume(1.0f)
        _selectedSource.value = CommentaryAudioSource.defaultOriginal()
        _audioDelayMs.value = 0L
        _isInjecting.value = false
        Log.i(TAG, "Reset audio to original feed.")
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

            // Continuous 3-minute RAM buffer (minBufferMs = 180_000, maxBufferMs = 180_000):
            // Crucial! In Media3 DefaultLoadControl, when a player is paused (during a `-` delay hold),
            // it ONLY continues downloading the live stream into RAM up to `minBufferMs`!
            // Live football streams frequently differ by 60-120s+ across broadcasters, so keeping a
            // 180s SD buffer keeps the commentary socket alive across long holds and lets `+` seek
            // forward instantly inside RAM while preserving 1.0s startup speed.
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    180_000, // Min buffer: 3 min so ExoPlayer continues buffering into RAM while paused on >1m holds
                    180_000, // Max buffer: 3 min for multi-minute in-memory timeshift holding
                    1_000,   // Playback start buffer: 1.0s for fast channel start
                    1_500    // Re-buffer duration: 1.5s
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
                        }
                        override fun onPlayerError(error: PlaybackException) {
                            Log.e(TAG, "Secondary commentary player error: ${error.message}", error)
                            val crashlytics = FirebaseCrashlytics.getInstance()
                            crashlytics.setCustomKey("commentary_name", _selectedSource.value.name)
                            crashlytics.setCustomKey("commentary_url", _selectedSource.value.streamUrl)
                            crashlytics.log("Secondary commentary player error: ${error.message}")
                            crashlytics.recordException(error)
                        }
                    })
                }
            secondaryExoPlayer = player
            _secondaryPlayerFlow.value = player
            boundPreviewView?.let { view ->
                view.player = player
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start secondary commentary player", e)
            FirebaseCrashlytics.getInstance().recordException(e)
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
    }

    fun setMuted(muted: Boolean) {
        secondaryExoPlayer?.volume = if (muted) 0f else 1.0f
    }

    /**
     * Toggles on-demand ML Kit match-clock Auto Sync.
     * - If idle: runs a short 2-5s OCR burst across both video surfaces (with multi-corner
     *   discovery for foreign primary channels and Top-Left priority for beIN/STARZPLAY),
     *   verifies live second ticks, and applies the exact sub-second offset via [adjustAudioSync].
     * - If already scanning: cancels immediately and releases all OCR resources.
     */
    fun toggleAutoSync() {
        if (autoSyncJob?.isActive == true) {
            cancelAutoSync()
            return
        }
        startAutoSync()
    }

    fun startAutoSync() {
        if (!_isInjecting.value || secondaryExoPlayer == null || boundPreviewView == null) {
            showTransientAutoSyncState(
                AutoSyncUiState.Error(context.getString(R.string.auto_sync_select_channel_first))
            )
            return
        }

        val now = SystemClock.elapsedRealtime()
        val hasActiveHold = (primaryHoldJob?.isActive == true && primaryHoldEndElapsedMs > now) ||
            (commentaryHoldJob?.isActive == true && commentaryHoldEndElapsedMs > now)
        if (hasActiveHold) {
            showTransientAutoSyncState(
                AutoSyncUiState.Error(context.getString(R.string.auto_sync_wait_hold))
            )
            return
        }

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
                        if (result.alreadySynced) {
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
                            adjustAudioSync(result.deltaMs)
                            val sign = if (result.deltaMs > 0L) "+" else ""
                            val formattedSec = "$sign${String.format(java.util.Locale.US, "%.1f", result.deltaMs / 1000f)}"
                            showTransientAutoSyncState(
                                AutoSyncUiState.Success(
                                    message = context.getString(
                                        R.string.auto_sync_applied,
                                        formattedSec,
                                        result.primaryDisplay,
                                        result.commentaryDisplay
                                    ),
                                    deltaMs = result.deltaMs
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
                                    kotlin.math.abs(result.measuredDeltaMs ?: 0L) / 1000f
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

    fun release() {
        cancelAutoSync()
        cancelAllHoldJobs()
        stopSecondaryPlayer()
        _selectedSource.value = CommentaryAudioSource.defaultOriginal()
        _audioDelayMs.value = 0L
        _isInjecting.value = false
        playerEngine.setMuted(false)
        playerEngine.setAudioTrackEnabled(true)
        playerEngine.setVolume(1.0f)
    }
}
