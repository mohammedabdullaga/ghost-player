package com.eliteprime.app.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.eliteprime.app.util.VpnSecurityGuard
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import com.eliteprime.app.data.model.CommentaryAudioSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    private var secondaryExoPlayer: ExoPlayer? = null

    private val _selectedSource = MutableStateFlow<CommentaryAudioSource>(CommentaryAudioSource.defaultOriginal())
    val selectedSource: StateFlow<CommentaryAudioSource> = _selectedSource.asStateFlow()

    private val _audioDelayMs = MutableStateFlow(0L)
    val audioDelayMs: StateFlow<Long> = _audioDelayMs.asStateFlow()

    private val _isInjecting = MutableStateFlow(false)
    val isInjecting: StateFlow<Boolean> = _isInjecting.asStateFlow()

    private val _availableSources = MutableStateFlow<List<CommentaryAudioSource>>(emptyList())
    val availableSources: StateFlow<List<CommentaryAudioSource>> = _availableSources.asStateFlow()

    private var currentPrimaryStreamUrl: String? = null

    init {
        initSources(null)
    }

    fun initSources(primaryStreamUrl: String?) {
        currentPrimaryStreamUrl = primaryStreamUrl
        _availableSources.value = CommentaryAudioSource.createTestSources(primaryStreamUrl)
    }

    fun switchAudioSource(url: String) {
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
            Log.i(TAG, "Hot-swapping secondary commentary stream to: $url")
            val mediaSource = createMediaSource(url)
            player.setMediaSource(mediaSource)
            player.prepare()
            player.play()
        } else {
            startSecondaryPlayer(url)
        }
    }

    /**
     * Live HLS Audio Syncing:
     * - delayMs > 0: Delay commentary audio by pausing the secondary player briefly or seeking backward.
     * - delayMs < 0: Forward commentary audio by seeking forward on the secondary player.
     */
    fun setAudioDelay(delayMs: Long, scope: CoroutineScope? = null) {
        _audioDelayMs.value = delayMs
        val player = secondaryExoPlayer
        if (player != null) {
            val currentPos = player.currentPosition.coerceAtLeast(0L)
            val targetPos = (currentPos + delayMs).coerceAtLeast(0L)

            if (delayMs > 0 && scope != null) {
                scope.launch {
                    Log.i(TAG, "Delaying commentary audio by pausing secondary stream for ${delayMs}ms...")
                    player.pause()
                    kotlinx.coroutines.delay(delayMs.coerceAtMost(5000L))
                    player.play()
                }
            } else {
                player.seekTo(targetPos)
            }
            Log.i(TAG, "Applied live audio sync offset: ${delayMs}ms | currentPos=$currentPos | targetPos=$targetPos")
        }
    }

    /**
     * Pauses/holds the primary live video stream for [holdMs] milliseconds (OBS Studio style timeshift),
     * allowing delayed live audio commentary feeds to catch up perfectly.
     */
    fun holdPrimaryStream(holdMs: Long, scope: CoroutineScope) {
        scope.launch {
            Log.i(TAG, "Holding primary video stream for ${holdMs}ms...")
            playerEngine.pause()
            kotlinx.coroutines.delay(holdMs)
            playerEngine.play()
            Log.i(TAG, "Resumed primary video stream after ${holdMs}ms hold.")
        }
    }

    fun resetAudioToOriginal() {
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

        Log.i(TAG, "Initializing audio-only secondary commentary player with 5s RAM buffer: $url")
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

                override fun buildVideoRenderers(
                    context: Context,
                    extensionRendererMode: Int,
                    mediaCodecSelector: MediaCodecSelector,
                    enableDecoderFallback: Boolean,
                    eventHandler: android.os.Handler,
                    eventListener: VideoRendererEventListener,
                    allowedVideoJoiningTimeMs: Long,
                    out: ArrayList<Renderer>
                ) {
                    // Audio-only: Zero video decoders allocated
                }
            }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)

            val trackSelector = DefaultTrackSelector(context).apply {
                parameters = buildUponParameters()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .build()
            }

            // 5 to 15 second RAM buffer for instant 0ms memory syncing
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    5_000,   // Min buffer: 5s
                    15_000,  // Max buffer: 15s
                    2_000,   // Playback start buffer: 2s
                    3_000    // Re-buffer duration: 3s
                )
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
        secondaryExoPlayer?.run {
            playWhenReady = false
            stop()
            release()
        }
        secondaryExoPlayer = null
    }

    fun setMuted(muted: Boolean) {
        secondaryExoPlayer?.volume = if (muted) 0f else 1.0f
    }

    fun release() {
        stopSecondaryPlayer()
        _selectedSource.value = CommentaryAudioSource.defaultOriginal()
        _audioDelayMs.value = 0L
        _isInjecting.value = false
        playerEngine.setVolume(1.0f)
        playerEngine.setMuted(false)
    }
}
