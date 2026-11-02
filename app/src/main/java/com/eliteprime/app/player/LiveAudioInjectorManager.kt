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
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.video.VideoRendererEventListener
import com.eliteprime.app.data.model.CommentaryAudioSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@OptIn(UnstableApi::class)
class LiveAudioInjectorManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playerEngine: PlayerEngine
) {
    private val TAG = "LiveAudioInjector"
    private var secondaryExoPlayer: ExoPlayer? = null
    private var delayProcessor: CommentaryDelayAudioProcessor? = null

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
            val mediaItem = MediaItem.fromUri(url)
            player.setMediaItem(mediaItem)
            player.prepare()
            player.play()
        } else {
            startSecondaryPlayer(url)
        }
    }

    fun setAudioDelay(delayMs: Long) {
        _audioDelayMs.value = delayMs
        if (delayMs >= 0) {
            delayProcessor?.setDelayMs(delayMs)
        } else {
            delayProcessor?.setDelayMs(0L)
            val primaryPos = playerEngine.currentPosition.value
            val targetPos = (primaryPos + delayMs).coerceAtLeast(0L)
            secondaryExoPlayer?.seekTo(targetPos)
        }
        Log.d(TAG, "Applied audio delay: ${delayMs}ms")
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

        Log.i(TAG, "Initializing audio-only secondary commentary player: $url")
        try {
            val processor = CommentaryDelayAudioProcessor().apply {
                setDelayMs(_audioDelayMs.value.coerceAtLeast(0L))
            }
            delayProcessor = processor

            val renderersFactory = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink? {
                    return DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
                        .setAudioProcessors(arrayOf(processor))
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

            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build()

            val player = ExoPlayer.Builder(context, renderersFactory)
                .setTrackSelector(trackSelector)
                .build()
                .apply {
                    setAudioAttributes(audioAttributes, false)
                    volume = 1.0f
                    setMediaItem(MediaItem.fromUri(url))
                    prepare()
                    playWhenReady = true
                    addListener(object : Player.Listener {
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

    fun stopSecondaryPlayer() {
        secondaryExoPlayer?.run {
            playWhenReady = false
            stop()
            release()
        }
        secondaryExoPlayer = null
        delayProcessor = null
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
