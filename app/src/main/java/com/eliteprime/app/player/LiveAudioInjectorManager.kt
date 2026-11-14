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
import com.eliteprime.app.util.VpnSecurityGuard
import dagger.hilt.android.qualifiers.ApplicationContext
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

    private var currentPrimaryStreamUrl: String? = null

    private var commentaryHoldJob: Job? = null
    private var commentaryHoldEndElapsedMs: Long = 0L

    private var primaryHoldJob: Job? = null
    private var primaryHoldEndElapsedMs: Long = 0L

    init {
        initSources(null)
    }

    fun initSources(primaryStreamUrl: String?) {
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
        cancelAllHoldJobs()
        _audioDelayMs.value = 0L

        if (url.isBlank()) {
            resetAudioToOriginal()
            return
        }

        val foundSource = _availableSources.value.find { it.streamUrl == url }
            ?: CommentaryAudioSource(id = "custom", name = "beIN Audio Channel", streamUrl = url)

        _selectedSource.value = foundSource
        playerEngine.setVolume(0.0f)
        _isInjecting.value = true

        val player = secondaryExoPlayer
        if (player != null) {
            Log.i(TAG, "Hot-swapping secondary commentary stream (audio + preview video) to: $url")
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
     * Relative Live Syncing with Cumulative Coalesced Hold & Back-Buffer Seeking:
     * - deltaMs < 0 (Clicking -): Delays the COMMENTARY STREAM (both its audio and preview video!)
     *   by [abs(deltaMs)] milliseconds. Rapid clicks accumulate into a single coalesced hold timer
     *   so early coroutines never prematurely resume the stream.
     * - deltaMs > 0 (Clicking +): If the commentary stream has enough forward RAM buffer already
     *   accumulated from a previous hold, seeks the commentary stream forward immediately; otherwise
     *   holds the ORIGINAL VIDEO STREAM for [deltaMs] milliseconds so commentary catches up.
     */
    fun adjustAudioSync(deltaMs: Long, scope: CoroutineScope = managerScope) {
        if (deltaMs == 0L) return
        val newTotalDelay = _audioDelayMs.value + deltaMs
        _audioDelayMs.value = newTotalDelay

        if (deltaMs < 0L) {
            val holdMs = kotlin.math.abs(deltaMs)
            holdCommentaryStreamInternal(holdMs)
        } else {
            val advanceMs = deltaMs
            val player = secondaryExoPlayer
            // If commentary is currently being held, reduce the remaining commentary hold first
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
                    player?.play()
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
            val bufferedAheadMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
            // If commentary player already has enough buffered video+audio in RAM (e.g. after being held),
            // we can jump forward inside the commentary buffer by up to the available safe margin,
            // and hold the primary video stream for any remainder.
            val safeSeekableMs = (bufferedAheadMs - 1500L).coerceAtLeast(0L)
            if (safeSeekableMs >= advanceMs) {
                val targetPos = player.currentPosition + advanceMs
                Log.i(TAG, "Sync [+]: Advancing commentary video+audio in RAM buffer by ${advanceMs}ms to $targetPos")
                player.seekTo(targetPos)
                player.play()
                return
            }
        }
        // Hold original video stream for advanceMs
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
        cancelAllHoldJobs()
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
     */
    fun holdPrimaryStream(holdMs: Long, scope: CoroutineScope = managerScope) {
        if (holdMs <= 0L) return
        _audioDelayMs.value += holdMs
        holdPrimaryStreamInternal(holdMs)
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
        cancelAllHoldJobs()
        stopSecondaryPlayer()
        playerEngine.setVolume(1.0f)
        playerEngine.setMuted(false)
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

        Log.i(TAG, "Initializing unified secondary commentary player (Audio + Preview Video) with 30s RAM buffer: $url")
        try {
            val renderersFactory = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink? {
                    return DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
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

            // 30-second forward RAM buffer + 15-second back-buffer for instant in-memory syncing
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    3_000,   // Min buffer: 3s
                    30_000,  // Max buffer: 30s for generous timeshift holding
                    1_500,   // Playback start buffer: 1.5s for fast channel start
                    2_000    // Re-buffer duration: 2s
                )
                .setBackBuffer(15_000, true)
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
                    volume = 1.0f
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
            playWhenReady = false
            stop()
            release()
        }
        secondaryExoPlayer = null
        _secondaryPlayerFlow.value = null
    }

    fun setMuted(muted: Boolean) {
        secondaryExoPlayer?.volume = if (muted) 0f else 1.0f
    }

    fun release() {
        cancelAllHoldJobs()
        stopSecondaryPlayer()
        _selectedSource.value = CommentaryAudioSource.defaultOriginal()
        _audioDelayMs.value = 0L
        _isInjecting.value = false
        playerEngine.setVolume(1.0f)
        playerEngine.setMuted(false)
    }
}
