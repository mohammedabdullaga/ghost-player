package com.eliteprime.app.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.media.MediaFormat
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.LayoutInflater
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.ExperimentalApi
import com.eliteprime.app.util.VpnSecurityGuard
import com.google.firebase.crashlytics.FirebaseCrashlytics
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderCounters
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.ForwardingRenderer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.eliteprime.app.data.remote.util.RateLimitInterceptor
import androidx.media3.exoplayer.FormatHolder
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.eliteprime.app.R
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.StreamType
import com.eliteprime.app.domain.model.VideoFormat
import com.eliteprime.app.player.playback.*
import com.eliteprime.app.player.timeshift.LiveTimeshiftState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import java.util.concurrent.atomic.AtomicInteger
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.net.ConnectException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@OptIn(UnstableApi::class, ExperimentalApi::class)
class Media3PlayerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val preferenceRepository: PreferenceRepository,
    private val globalPlayerState: GlobalPlayerState,
    private val xtreamRepository: XtreamRepository
) : PlayerEngine {

    private val TAG = "Media3PlayerEngine"
    private var exoPlayer: ExoPlayer? = null
    private var currentTrackSelector: DefaultTrackSelector? = null
    private var bandwidthMeter: DefaultBandwidthMeter? = null
    private var boundPlayerView: PlayerView? = null
    private var pendingRenderView: PlayerView? = null
    private var lastMountedPlayerView: PlayerView? = null
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var positionUpdateJob: Job? = null
    private var currentBufferPolicy: PlaybackBufferPolicy? = null
    private var dynamicLoadControl: DynamicPlaybackLoadControl? = null
    private var mediaSourceFactory: PlayerMediaSourceFactory? = null
    private val subtitleStyleController = SubtitleStyleController()
    private var prepareStartTime: Long = 0
    private val stallDetector = VideoStallDetector()
    private var playbackWatchdogJob: Job? = null
    private var isRecoveringFromStall: Boolean = false
    private var forceNextCodecReset: Boolean = false
    private var hasRenderedFirstFrame: Boolean = false
    private var playbackStarted: Boolean = false
    private var videoStallRecoveryAttempt: Int = 0
    private val ramAudioDelayProcessor = CommentaryDelayAudioProcessor(maxBufferSeconds = 300)
    @Volatile private var audioDelayOffsetUs: Long = 0L
    @Volatile private var subtitleDelayOffsetUs: Long = 0L
    
    private var framesRenderedSinceLastStats = AtomicInteger(0)
    private var lastStatsTimestamp = 0L
    
    override val engineType: StateFlow<PlayerType> = MutableStateFlow(PlayerType.EXO).asStateFlow()

    // Engine State for Recovery
    private var activeStreamType: ResolvedStreamType = ResolvedStreamType.UNKNOWN
    private var activeStreamInfo: StreamInfo? = null

    private val _playbackState = MutableStateFlow(PlaybackState.IDLE)
    override val playbackState = _playbackState.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying = _isPlaying.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    override val currentPosition = _currentPosition.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    override val duration = _duration.asStateFlow()

    private val _videoFormat = MutableStateFlow(VideoFormat(0, 0, 0f, 0))
    override val videoFormat = _videoFormat.asStateFlow()

    private val _error = MutableSharedFlow<PlayerError?>(replay = 1)
    override val error = _error.asSharedFlow()

    private val _retryStatus = MutableStateFlow<PlayerRetryStatus?>(null)
    override val retryStatus = _retryStatus.asStateFlow()

    private var networkReconnectJob: Job? = null
    private var networkReconnectAttempt = 0
    private val MAX_NETWORK_RECONNECT_ATTEMPTS = 6

    private val _playerStats = MutableStateFlow(PlayerStats())
    override val playerStats = _playerStats.asStateFlow()

    private val _availableAudioTracks = MutableStateFlow<List<PlayerTrack>>(emptyList())
    override val availableAudioTracks = _availableAudioTracks.asStateFlow()

    private val _availableSubtitleTracks = MutableStateFlow<List<PlayerTrack>>(emptyList())
    override val availableSubtitleTracks = _availableSubtitleTracks.asStateFlow()

    private val _availableVideoTracks = MutableStateFlow<List<PlayerTrack>>(emptyList())
    override val availableVideoTracks = _availableVideoTracks.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1f)
    override val playbackSpeed = _playbackSpeed.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    override val isMuted = _isMuted.asStateFlow()

    private val _timeshiftState = MutableStateFlow(LiveTimeshiftState())
    override val timeshiftState = _timeshiftState.asStateFlow()

    private val _renderSurfaceType = MutableStateFlow(PlayerRenderSurfaceType.SURFACE_VIEW)
    override val renderSurfaceType = _renderSurfaceType.asStateFlow()

    private val _prepareStatus = MutableStateFlow<StreamInfo?>(null)
    override val prepareStatus = _prepareStatus.asStateFlow()

    private data class CachedRedirectTarget(
        val resolvedUrl: String,
        val timestampMs: Long
    )
    private val redirectTargetCache = java.util.concurrent.ConcurrentHashMap<String, CachedRedirectTarget>()
    private val hlsPlaylistTokenInterceptor = HlsPlaylistTokenInterceptor()
    private val streamingClientCache = java.util.concurrent.ConcurrentHashMap<String, OkHttpClient>()
    private val REDIRECT_CACHE_TTL_MS = 10 * 60 * 1000L // 10 minutes TTL for pinned VOD 302 edge URLs

    init {
        startWatchdog()
        warmUpCodecInfoCacheAsync()
    }

    private fun warmUpCodecInfoCacheAsync() {
        scope.launch(Dispatchers.IO) {
            val commonMimeTypes = listOf(
                MimeTypes.VIDEO_H264,
                MimeTypes.VIDEO_H265,
                MimeTypes.AUDIO_AAC,
                MimeTypes.AUDIO_AC3,
                MimeTypes.AUDIO_E_AC3,
                MimeTypes.AUDIO_MPEG
            )
            for (mime in commonMimeTypes) {
                runCatching {
                    MediaCodecUtil.warmDecoderInfoCache(mime, false, false)
                }
            }
        }
    }

    override fun warmUpPlayer() {
        if (exoPlayer == null) {
            val warmPolicy = PlaybackBufferPolicies.forPlayback(ResolvedStreamType.PROGRESSIVE)
            initializePlayer(warmPolicy)
        }
    }

    private fun buildPerStreamOkHttpClient(timeoutProfile: PlayerTimeoutProfile): OkHttpClient {
        val cacheKey = "${timeoutProfile.connectTimeoutMs}:${timeoutProfile.readTimeoutMs}:${timeoutProfile.writeTimeoutMs}"
        return streamingClientCache.getOrPut(cacheKey) {
            val builder = okHttpClient.newBuilder()
                // Never run streaming video bytes through OkHttp's 16 MB API disk Cache
                .cache(null)
                .connectTimeout(timeoutProfile.connectTimeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutProfile.readTimeoutMs, TimeUnit.MILLISECONDS)
                .writeTimeout(timeoutProfile.writeTimeoutMs, TimeUnit.MILLISECONDS)

            // Strip API RateLimitInterceptor so video requests never sleep behind TMDB/Xtream metadata calls
            builder.interceptors().removeAll { it is RateLimitInterceptor }

            // Handle IPTV CDN HLS 302 redirects to short-lived tokenized edge playlists (HTTP 509/403 renewal)
            builder.interceptors().add(0, hlsPlaylistTokenInterceptor)

            // Insert 302 redirect-pinning interceptor so progressive VOD Range requests
            // jump directly to the pinned edge CDN socket without another 302 redirect round-trip.
            builder.interceptors().add(1, okhttp3.Interceptor { chain ->
                val originalRequest = chain.request()
                val originalUrl = originalRequest.url.toString()

                // Pin resolved 302 redirect target URLs for progressive VOD files (.mkv/.mp4/.avi) and Catch-Up timeshift
                // so subsequent Range requests reuse the same edge CDN server & warm keep-alive socket
                // instead of triggering a new 302 redirect to a different edge node every time.
                val isProgressiveVod = !activeStreamType.isLive &&
                    !originalUrl.contains(".m3u8", ignoreCase = true)

                val cached = if (isProgressiveVod) {
                    redirectTargetCache[originalUrl]?.takeIf {
                        System.currentTimeMillis() - it.timestampMs < REDIRECT_CACHE_TTL_MS &&
                            it.resolvedUrl != originalUrl
                    }
                } else null

                if (cached != null) {
                    val pinnedRequest = originalRequest.newBuilder()
                        .url(cached.resolvedUrl)
                        .build()
                    try {
                        val pinnedResponse = chain.proceed(pinnedRequest)
                        if (pinnedResponse.isSuccessful || pinnedResponse.code == 206) {
                            return@Interceptor pinnedResponse
                        }
                        // Edge token expired or rejected (e.g. 401/403/404/410/5xx) -> evict and fall back to original URL
                        pinnedResponse.close()
                        redirectTargetCache.remove(originalUrl)
                    } catch (e: java.io.IOException) {
                        redirectTargetCache.remove(originalUrl)
                    }
                }

                val response = chain.proceed(originalRequest)
                if (isProgressiveVod && (response.isSuccessful || response.code == 206)) {
                    val finalUrl = response.request.url.toString()
                    if (finalUrl != originalUrl) {
                        redirectTargetCache[originalUrl] = CachedRedirectTarget(
                            resolvedUrl = finalUrl,
                            timestampMs = System.currentTimeMillis()
                        )
                    }
                }
                response
            })

            builder.addNetworkInterceptor { chain ->
                val request = chain.request()
                val url = request.url.toString()
                val response = chain.proceed(request)
                val code = response.code
                if (!response.isSuccessful && !response.isRedirect) {
                    Log.e(TAG, "Primary Stream HTTP ERROR [$code] ${response.message} for $url")
                }
                response
            }
            builder.build()
        }
    }

    private fun initializePlayer(bufferPolicy: PlaybackBufferPolicy) {
        val timeoutProfile = activeStreamInfo?.let {
            PlayerTimeoutProfile.resolve(it, activeStreamType)
        } ?: PlayerTimeoutProfile.PROGRESSIVE

        // MEDIA3 1.11.0: PROVIDE HIGHER INITIAL BITRATE FOR UHD TO AVOID STARTUP FLICKER
        val initialBitrate = if (bufferPolicy.label.contains("uhd")) 15_000_000L else 2_000_000L
        val meter = DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateSupplier { initialBitrate }
            .build()
        this.bandwidthMeter = meter

        val perStreamClient = buildPerStreamOkHttpClient(timeoutProfile)

        val httpDataSourceFactory = OkHttpDataSource.Factory(perStreamClient)
            .setTransferListener(meter)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
            .setTransferListener(meter)
        mediaSourceFactory = PlayerMediaSourceFactory(context, dataSourceFactory)

        val loadControl = DynamicPlaybackLoadControl(bufferPolicy)
        dynamicLoadControl = loadControl

        val decoderMode = preferenceRepository.decoderMode.value
        val codecSelector = CapabilityAwareMediaCodecSelector(context, decoderMode)
        // FIX: DO NOT artificially prefer AAC — IPTV streams commonly use MP2, AC3, E-AC3, or Opus.
        // Forcing AAC on TCL/Haier (MediaTek) TVs causes silent audio when the HW AAC decoder
        // rejects the profile or when there is no AAC track at all.
        val newTrackSelector = DefaultTrackSelector(context)
        currentTrackSelector = newTrackSelector

        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                out.add(object : MediaCodecVideoRenderer(
                    Builder(context)
                        .setMediaCodecSelector(mediaCodecSelector)
                        .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                        .setEnableDecoderFallback(enableDecoderFallback)
                        .setEventHandler(eventHandler)
                        .setEventListener(eventListener)
                        .setMaxDroppedFramesToNotify(50)
                ) {
                    override fun canReuseCodec(
                        codecInfo: MediaCodecInfo, oldFormat: Format, newFormat: Format, isTunnelingEnabled: Boolean
                    ): DecoderReuseEvaluation {
                        var eval = super.canReuseCodec(codecInfo, oldFormat, newFormat, isTunnelingEnabled)
                        val isAmlogic = Build.HARDWARE.contains("amlogic", true) || Build.BOARD.contains("amlogic", true)
                        
                        // AGGRESSIVE: Reset for any UHD involving change
                        val isUhd = newFormat.width >= 1920 || newFormat.height >= 1080
                        
                        if (isAmlogic && (isUhd || forceNextCodecReset) && eval.result != DecoderReuseEvaluation.REUSE_RESULT_NO) {
                            Log.w(TAG, "Amlogic Stability: Forcing clean decoder")
                            forceNextCodecReset = false
                            eval = DecoderReuseEvaluation(
                                codecInfo.name, oldFormat, newFormat,
                                DecoderReuseEvaluation.REUSE_RESULT_NO,
                                eval.discardReasons or DecoderReuseEvaluation.DISCARD_REASON_VIDEO_RESOLUTION_CHANGED
                            )
                        }
                        return eval
                    }
                })
            }

            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink? {
                val baseSink = try {
                    DefaultAudioSink.Builder(context)
                        .setAudioProcessors(arrayOf(ramAudioDelayProcessor))
                        .build()
                } catch (e: Exception) {
                    super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                } ?: return null

                return object : ForwardingAudioSink(baseSink) {
                    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
                        val pos = super.getCurrentPositionUs(sourceEnded)
                        return if (pos == CURRENT_POSITION_NOT_SET) {
                            pos
                        } else {
                            // Negative audio delay (- button) is buffered directly in RAM by ramAudioDelayProcessor
                            // so the media clock continues smoothly without video freeze/drop, and advancing back (+)
                            // immediately skips the buffered RAM audio!
                            // Positive audio delay (+ button / video hold > 0) holds back the video clock while audio keeps playing.
                            val clockHoldUs = audioDelayOffsetUs.coerceAtLeast(0L)
                            (pos - clockHoldUs).coerceAtLeast(0L)
                        }
                    }
                }
            }

            override fun buildTextRenderers(
                context: Context,
                output: TextOutput,
                outputLooper: Looper,
                extensionRendererMode: Int,
                out: ArrayList<Renderer>
            ) {
                val textRenderers = ArrayList<Renderer>()
                super.buildTextRenderers(context, output, outputLooper, extensionRendererMode, textRenderers)
                for (renderer in textRenderers) {
                    out.add(object : ForwardingRenderer(renderer) {
                        override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
                            super.render((positionUs - subtitleDelayOffsetUs).coerceAtLeast(0L), elapsedRealtimeUs)
                        }
                    })
                }
            }
        }.setMediaCodecSelector(codecSelector)
         .setEnableDecoderFallback(true)
         .setExtensionRendererMode(if (decoderMode == "SOFTWARE") 
             DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER 
             else DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)

        renderersFactory.setEnableAudioOutputPlaybackParameters(true)

        val playerToRelease = exoPlayer
        exoPlayer = null
        playerToRelease?.let { old ->
            Log.d(TAG, "Synchronously releasing old player instance")
            try { 
                // CRITICAL: Unbind from view before release to prevent native crash
                boundPlayerView?.player = null
                old.stop() 
                old.release() // CRITICAL: Release synchronously to free AudioTrack slots
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing old player", e)
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }

        // Live speed control locked at 1.0f to avoid draining live MPEG-TS buffers and stuttering
        val speedControl = DefaultLivePlaybackSpeedControl.Builder()
            .setFallbackMinPlaybackSpeed(1.0f)
            .setFallbackMaxPlaybackSpeed(1.0f)
            .build()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        exoPlayer = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(newTrackSelector)
            .setLoadControl(loadControl)
            .setBandwidthMeter(meter)
            .setLivePlaybackSpeedControl(speedControl)
            .setAudioAttributes(audioAttributes, true) // FIX: Properly handle audio focus and device volume
            .build()
            .apply {
                addListener(PlayerListener())
                addAnalyticsListener(AnalyticsListenerImpl())
                playWhenReady = true
                
                setVideoFrameMetadataListener { presentationTimeUs: Long, _: Long, format: Format, _: MediaFormat? ->
                    stallDetector.onVideoFrameRendered(presentationTimeUs / 1000)
                    framesRenderedSinceLastStats.incrementAndGet()
                    val cur = _videoFormat.value
                    val w = if (format.width > 0) format.width else cur.width
                    val h = if (format.height > 0) format.height else cur.height
                    val fps = if (format.frameRate > 0) format.frameRate else cur.frameRate
                    val br = if (format.bitrate > 0) format.bitrate else cur.bitrate
                    if (w != cur.width || h != cur.height || fps != cur.frameRate || br != cur.bitrate) {
                        _videoFormat.value = VideoFormat(w, h, fps, br, format.sampleMimeType ?: cur.codec)
                        _playerStats.value = _playerStats.value.copy(width = w, height = h, videoBitrate = if (br > 0) br else _playerStats.value.videoBitrate)
                    }
                }
                
                val autoArabicSub = !activeStreamType.isLive && preferenceRepository.autoAssignArabicSubtitle.value
                val trackParamsBuilder = trackSelectionParameters.buildUpon()
                    .setPreferredAudioLanguages("ara", "ar", "eng", "en")
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !autoArabicSub)
                    // Do NOT clamp to UI viewport size: many Android TV boxes run their UI at 720p/1080p
                    // while outputting 1080p/4K over HDMI. Hardware decoder capabilities still gate selection.
                    .clearViewportSizeConstraints()
                if (autoArabicSub) {
                    trackParamsBuilder
                        .setPreferredTextLanguages("ara", "ar")
                        .setSelectUndeterminedTextLanguage(false)
                } else {
                    trackParamsBuilder.setPreferredTextLanguages()
                }
                trackSelectionParameters = trackParamsBuilder.build()
                
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
            }

        val view = boundPlayerView ?: pendingRenderView ?: lastMountedPlayerView?.takeIf { it.isAttachedToWindow }
        view?.let { 
            it.player = exoPlayer
            boundPlayerView = it
            pendingRenderView = null
        }
        currentBufferPolicy = bufferPolicy
        hasRenderedFirstFrame = false
        playbackStarted = false
        videoStallRecoveryAttempt = 0
        stallDetector.reset(0)
    }

    private fun updateMediaSourceFactory(streamInfo: StreamInfo) {
        val timeoutProfile = PlayerTimeoutProfile.resolve(streamInfo, activeStreamType)
        val meter = bandwidthMeter ?: DefaultBandwidthMeter.Builder(context)
            .setInitialBitrateSupplier { 2_000_000L }
            .build()
            .also { bandwidthMeter = it }

        val perStreamClient = buildPerStreamOkHttpClient(timeoutProfile)

        val httpDataSourceFactory = OkHttpDataSource.Factory(perStreamClient)
            .setTransferListener(meter)
        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)
            .setTransferListener(meter)
        mediaSourceFactory = PlayerMediaSourceFactory(context, dataSourceFactory)
    }

    private fun ensureRenderViewBound() {
        val player = exoPlayer ?: return
        val targetView = boundPlayerView ?: pendingRenderView ?: lastMountedPlayerView?.takeIf { it.isAttachedToWindow }
        if (targetView != null) {
            if (targetView.player !== player) {
                Log.w(TAG, "Re-attaching ExoPlayer to active PlayerView surface")
                targetView.player = player
            }
            boundPlayerView = targetView
            pendingRenderView = null
        }
    }

    override fun prepare(streamInfo: StreamInfo) {
        if (VpnSecurityGuard.isSecurityViolated(context)) {
            Log.e(TAG, "PRE-STREAM SECURITY VIOLATION: Active VPN or Packet Sniffing app detected. Blocking stream: ${streamInfo.url}")
            _playbackState.value = PlaybackState.ERROR
            _error.tryEmit(PlayerError.UnknownError("Security Policy Violation: Active VPN or Packet Sniffing application detected."))
            return
        }
        networkReconnectJob?.cancel()
        networkReconnectAttempt = 0
        _retryStatus.value = null
        _error.tryEmit(null)
        ramAudioDelayProcessor.setDelayMs(0L)
        audioDelayOffsetUs = 0L
        subtitleDelayOffsetUs = 0L
        prepareStartTime = System.currentTimeMillis()
        hlsPlaylistTokenInterceptor.clear()
        activeStreamInfo = streamInfo
        _duration.value = 0L
        _videoFormat.value = VideoFormat(0, 0, 0f, 0)
        _playerStats.value = _playerStats.value.copy(
            videoDecoderName = "Unknown",
            droppedFrames = 0,
            isHdr = false,
            colorTransfer = "SDR"
        )
        val plan = buildPlaybackPreparationPlan(streamInfo) { _playbackState.value == PlaybackState.READY }
        activeStreamType = plan.resolvedStreamType
        
        val bufferPolicy = PlaybackBufferPolicies.forPlayback(activeStreamType, _videoFormat.value, streamInfo)
        val initialPosMs = if (!activeStreamType.isLive && streamInfo.startPositionMs > 1000L) streamInfo.startPositionMs else 0L
        // STABILITY FIX: Never destroy & recreate ExoPlayer when switching between Live and VOD buffer policies!
        // Tearing down ExoPlayer while PlayerView's SurfaceView is already mounted causes hardware MediaCodec
        // native window race conditions and permanent black screens on Android TV.
        if (exoPlayer == null) {
            initializePlayer(bufferPolicy)
        } else {
            currentBufferPolicy = bufferPolicy
            dynamicLoadControl?.updatePolicy(bufferPolicy)
            updateMediaSourceFactory(streamInfo)
            hasRenderedFirstFrame = false
            playbackStarted = false
            videoStallRecoveryAttempt = 0
            stallDetector.reset(initialPosMs)
        }

        ensureRenderViewBound()
        val autoArabicSub = !activeStreamType.isLive && preferenceRepository.autoAssignArabicSubtitle.value
        currentTrackSelector?.let { selector ->
            val builder = selector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !autoArabicSub)
            if (autoArabicSub) {
                builder
                    .setPreferredTextLanguages("ara", "ar")
                    .setSelectUndeterminedTextLanguage(false)
            } else {
                builder.setPreferredTextLanguages()
            }
            selector.parameters = builder.build()
        }
        exoPlayer?.volume = if (_isMuted.value) 0.0f else 1.0f
        _prepareStatus.value = streamInfo
        Log.i(TAG, "Prepare: ${streamInfo.url} | Resolved: $activeStreamType | Policy: ${bufferPolicy.label} | StartPos: $initialPosMs")

        val mediaSource = mediaSourceFactory?.create(streamInfo, activeStreamType, plan.retryPolicy) ?: return
        _currentPosition.value = initialPosMs
        if (initialPosMs > 0L) {
            exoPlayer?.setMediaSource(mediaSource, initialPosMs)
        } else {
            exoPlayer?.setMediaSource(mediaSource)
        }
        exoPlayer?.prepare()
    }

    override fun play() {
        ensureRenderViewBound()
        exoPlayer?.play()
    }
    override fun pause() { exoPlayer?.pause() }
    private fun evictIdleStreamSockets() {
        redirectTargetCache.clear()
        hlsPlaylistTokenInterceptor.clear()
        runCatching {
            okHttpClient.dispatcher.executorService.execute {
                runCatching { okHttpClient.connectionPool.evictAll() }
            }
        }
    }

    override fun stop() {
        networkReconnectJob?.cancel()
        networkReconnectAttempt = 0
        _retryStatus.value = null
        _error.tryEmit(null)
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        evictIdleStreamSockets()
        _playbackState.value = PlaybackState.IDLE
        _isPlaying.value = false
        playbackStarted = false
        positionUpdateJob?.cancel()
    }

    override fun seekTo(positionMs: Long) {
        Log.d(TAG, "seekTo: $positionMs")
        stallDetector.reset(positionMs)
        _currentPosition.value = positionMs
        exoPlayer?.seekTo(positionMs)
    }
    override fun setVolume(volume: Float) {
        exoPlayer?.volume = volume
    }
    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        exoPlayer?.volume = if (muted) 0f else 1f
    }
    override fun toggleMute() {
        setMuted(!_isMuted.value)
    }
    override fun setAudioTrackEnabled(enabled: Boolean) {
        val selector = currentTrackSelector ?: return
        selector.parameters = selector.buildUponParameters()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !enabled)
            .build()
        exoPlayer?.volume = if (enabled && !_isMuted.value) 1.0f else 0.0f
    }
    override fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        exoPlayer?.playbackParameters = PlaybackParameters(speed)
    }

    override fun selectAudioTrack(trackId: String) { selectTrack(C.TRACK_TYPE_AUDIO, trackId) }
    override fun selectVideoTrack(trackId: String) { selectTrack(C.TRACK_TYPE_VIDEO, trackId) }
    override fun selectSubtitleTrack(trackId: String?) {
        val selector = currentTrackSelector ?: return
        if (trackId == null) {
            selector.parameters = selector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        } else {
            selector.parameters = selector.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).build()
            selectTrack(C.TRACK_TYPE_TEXT, trackId)
        }
    }

    private fun selectTrack(type: Int, id: String) {
        val player = exoPlayer ?: return
        val selector = currentTrackSelector ?: return
        for (group in player.currentTracks.groups) {
            if (group.type == type) {
                for (i in 0 until group.length) {
                    if (group.getTrackFormat(i).id == id) {
                        selector.parameters = selector.buildUponParameters()
                            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, i)).build()
                        return
                    }
                }
            }
        }
    }

    override fun setSubtitleStyle(style: PlayerSubtitleStyle) {
        subtitleStyleController.updateStyle(style)
        boundPlayerView?.let { subtitleStyleController.apply(it) }
    }

    override fun setAudioDelay(delayMs: Long) {
        if (delayMs < 0L) {
            // Delaying audio (-): hold decoded PCM audio in the RAM ring buffer by |delayMs|.
            // When the user later clicks (+) to advance audio back toward 0ms, ramAudioDelayProcessor
            // immediately skips the buffered RAM audio samples forward with zero video stutter!
            val ramHoldMs = kotlin.math.abs(delayMs)
            ramAudioDelayProcessor.setDelayMs(ramHoldMs)
            audioDelayOffsetUs = 0L
            Log.d(TAG, "setAudioDelay (RAM Buffer Delay): ${delayMs}ms (ramHold=${ramHoldMs}ms, buffered=${ramAudioDelayProcessor.getBufferedDurationMs()}ms)")
        } else {
            // Advancing audio beyond 0ms (+) or Video Hold without audio:
            // First drain/skip any remaining delayed audio in the RAM buffer, then apply positive video-clock hold.
            ramAudioDelayProcessor.setDelayMs(0L)
            audioDelayOffsetUs = delayMs * 1000L
            Log.d(TAG, "setAudioDelay (Advance / Video Hold): +${delayMs}ms (${audioDelayOffsetUs}us)")
        }
    }

    override fun setSubtitleDelay(delayMs: Long) {
        subtitleDelayOffsetUs = delayMs * 1000L
        Log.d(TAG, "setSubtitleDelay: ${delayMs}ms (${subtitleDelayOffsetUs}us)")
    }

    override fun renewStreamUrl(streamInfo: StreamInfo) {
        val lastPos = (exoPlayer?.currentPosition?.takeIf { it > 0 } ?: _currentPosition.value.takeIf { it > 0 } ?: streamInfo.startPositionMs).coerceAtLeast(0L)
        activeStreamInfo = streamInfo
        _prepareStatus.value = streamInfo
        Log.i(TAG, "renewStreamUrl: ${streamInfo.url} | isLive=${streamInfo.isLive} | resumePos=$lastPos")

        val plan = buildPlaybackPreparationPlan(streamInfo) { _playbackState.value == PlaybackState.READY }
        activeStreamType = plan.resolvedStreamType
        val mediaSource = mediaSourceFactory?.create(streamInfo, activeStreamType, plan.retryPolicy) ?: return

        ensureRenderViewBound()
        stallDetector.reset(lastPos)
        if (!activeStreamType.isLive && lastPos > 1000L) {
            exoPlayer?.setMediaSource(mediaSource, lastPos)
        } else {
            exoPlayer?.setMediaSource(mediaSource)
        }
        exoPlayer?.prepare()
        exoPlayer?.play()
    }

    override fun release() {
        playbackWatchdogJob?.cancel()
        positionUpdateJob?.cancel()
        scope.cancel()
        try {
            boundPlayerView?.player = null
            lastMountedPlayerView = null
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
            exoPlayer?.release()
            evictIdleStreamSockets()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing player", e)
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    override fun createRenderView(context: Context, resizeMode: PlayerSurfaceResizeMode, surfaceType: PlayerRenderSurfaceType): View {
        val layout = if (surfaceType == PlayerRenderSurfaceType.TEXTURE_VIEW) R.layout.player_texture else R.layout.player_surface
        val view = LayoutInflater.from(context).inflate(layout, null) as PlayerView
        return view.apply {
            useController = false
            setShutterBackgroundColor(Color.TRANSPARENT)
            setKeepContentOnPlayerReset(true)
            isFocusable = false
            isFocusableInTouchMode = false
            isClickable = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            this.resizeMode = when (resizeMode) {
                PlayerSurfaceResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                PlayerSurfaceResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        }
    }

    override fun bindRenderView(renderView: View, resizeMode: PlayerSurfaceResizeMode) {
        val playerView = renderView as? PlayerView ?: return
        lastMountedPlayerView = playerView
        
        // Dynamically apply resize mode according to user selection
        // RESIZE_MODE_FILL stretches to fill the entire screen bounds with NO edges cropped (vital for sports/football)
        // RESIZE_MODE_ZOOM scales proportionally and crops overflow
        // RESIZE_MODE_FIT fits the entire video within screen keeping original aspect ratio (black bars as needed)
        playerView.resizeMode = when (resizeMode) {
            PlayerSurfaceResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            PlayerSurfaceResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        }

        // Sync decoder-level scaling mode with the view resize mode.
        exoPlayer?.videoScalingMode = when (resizeMode) {
            PlayerSurfaceResizeMode.FIT -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            PlayerSurfaceResizeMode.ZOOM -> C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
        }

        if (exoPlayer == null) {
            pendingRenderView = playerView
            return
        }

        if (boundPlayerView !== playerView) {
            val isAmlogic = Build.HARDWARE.contains("amlogic", true)
            if (isAmlogic && activeStreamInfo?.url?.contains("hevc", true) == true) {
                forceNextCodecReset = true
            }
            PlayerView.switchTargetView(exoPlayer!!, boundPlayerView, playerView)
            boundPlayerView = playerView
        } else if (playerView.player !== exoPlayer) {
            playerView.player = exoPlayer
        }
        subtitleStyleController.apply(playerView)
    }

    override fun unbindRenderView(renderView: View) {
        if (lastMountedPlayerView === renderView) lastMountedPlayerView = null
        if (pendingRenderView === renderView) pendingRenderView = null
        if (boundPlayerView === renderView) {
            (renderView as PlayerView).player = null
            boundPlayerView = null
        }
    }

    override fun clearRenderBinding() {
        boundPlayerView?.player = null
        boundPlayerView = null
        pendingRenderView = null
    }

    override suspend fun captureVideoRegion(
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int,
        copyHandler: Handler?
    ): Bitmap? {
        val view = boundPlayerView ?: lastMountedPlayerView?.takeIf { it.isAttachedToWindow }
        return com.eliteprime.app.player.sync.VideoSurfaceFrameCapturer.captureRegion(
            renderView = view,
            normalizedRect = normalizedRect,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            copyHandler = copyHandler
        )
    }

    private inner class PlayerListener : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            _playbackState.value = when (state) {
                Player.STATE_BUFFERING -> PlaybackState.BUFFERING
                Player.STATE_READY -> {
                    val readyDur = exoPlayer?.duration ?: C.TIME_UNSET
                    _duration.value = if (readyDur != C.TIME_UNSET && readyDur > 0L) readyDur else 0L
                    updateTracks()
                    val f = exoPlayer?.videoFormat
                    val domainF = VideoFormat(
                        f?.width ?: 0, 
                        f?.height ?: 0, 
                        f?.frameRate?.takeIf { it > 0 } ?: 0f, 
                        f?.bitrate?.takeIf { it > 0 } ?: 0, 
                        f?.sampleMimeType
                    )
                    val (isHdr, colorTransferLabel) = resolveHdrInfo(f)
                    _videoFormat.value = domainF
                    _playerStats.value = _playerStats.value.copy(
                        width = domainF.width, 
                        height = domainF.height, 
                        videoCodec = domainF.codec ?: "",
                        videoBitrate = if (domainF.bitrate > 0) domainF.bitrate else _playerStats.value.videoBitrate,
                        isHdr = isHdr,
                        colorTransfer = colorTransferLabel
                    )
                    
                    globalPlayerState.updateSurfaceTypeForResolution(domainF.width, domainF.height)
                    promoteBufferIfNeeded(domainF)
                    
                    if (_isPlaying.value) {
                        playbackStarted = true
                        videoStallRecoveryAttempt = 0
                        networkReconnectAttempt = 0
                        networkReconnectJob?.cancel()
                        _retryStatus.value = null
                    }
                    startPositionUpdates()
                    
                    PlaybackState.READY
                }
                Player.STATE_ENDED -> PlaybackState.ENDED
                else -> PlaybackState.IDLE
            }
        }
        override fun onIsPlayingChanged(playing: Boolean) {
            _isPlaying.value = playing
            if (playing) {
                startPositionUpdates()
                if (_playbackState.value == PlaybackState.READY) {
                    playbackStarted = true
                    videoStallRecoveryAttempt = 0
                }
            } else {
                positionUpdateJob?.cancel()
            }
        }
        override fun onVideoSizeChanged(size: VideoSize) {
            val current = _videoFormat.value
            val newF = VideoFormat(size.width, size.height, current.frameRate, current.bitrate, current.codec)
            _videoFormat.value = newF
            promoteBufferIfNeeded(newF)
        }
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            val dur = exoPlayer?.duration ?: C.TIME_UNSET
            if (dur != C.TIME_UNSET && dur > 0L && _duration.value != dur) {
                _duration.value = dur
            }
        }
        override fun onTracksChanged(tracks: Tracks) {
            updateTracks()
        }
        override fun onPlayerError(e: PlaybackException) {
            Log.e(TAG, "Error: ${e.message}", e)
            
            val chain = generateSequence<Throwable>(e) { it.cause }.toList()
            val rootCause = chain.lastOrNull()
            
            // Behind Live Window: automatically seek to live edge and re-prepare
            if (e.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                Log.w(TAG, "Behind live window detected. Seeking to live default and retrying.")
                exoPlayer?.seekToDefaultPosition()
                exoPlayer?.prepare()
                exoPlayer?.play()
                return
            }

            if (rootCause?.message?.contains("Player stuck", ignoreCase = true) == true) {
                Log.w(TAG, "Media3 detected STUCK player (root cause). Triggering automatic recovery.")
                handleStall()
                return
            }
            
            if (chain.any { it.message?.contains("AudioTrack init failed", ignoreCase = true) == true || 
                          it.message?.contains("Audio sink error", ignoreCase = true) == true ||
                          it.message?.contains("Cannot create AudioTrack", ignoreCase = true) == true }) {
                Log.e(TAG, "CRITICAL: Audio sink initialization failed. Triggering hardware reset recovery.")
                handleStall()
                return
            }

            val hasDecoderOrSurfaceError = e.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                e.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                e.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ||
                chain.any {
                    it.message?.contains("MediaCodecVideoRenderer", ignoreCase = true) == true ||
                    it.message?.contains("Surface", ignoreCase = true) == true
                }

            if (hasDecoderOrSurfaceError && videoStallRecoveryAttempt < 2) {
                videoStallRecoveryAttempt++
                Log.w(TAG, "Hardware video decoder/surface error detected (attempt $videoStallRecoveryAttempt). Recovering cleanly.")
                forceNextCodecReset = true
                recover()
                return
            }

            val errorCategory = PlayerErrorClassifier.classify(e)
            if (errorCategory == PlaybackErrorCategory.PROVIDER_LIMIT) {
                Log.w(TAG, "onPlayerError: Provider connection limit reached (HTTP 458/460/461/462/509), attempt=$networkReconnectAttempt")
                evictIdleStreamSockets()
                if (networkReconnectAttempt == 0) {
                    networkReconnectAttempt = 1
                    val delayMs = 5_000L
                    _retryStatus.value = PlayerRetryStatus(1, 1, delayMs)
                    _playbackState.value = PlaybackState.BUFFERING
                    networkReconnectJob?.cancel()
                    networkReconnectJob = scope.launch {
                        delay(delayMs)
                        val info = activeStreamInfo ?: return@launch
                        Log.i(TAG, "Executing single delayed retry after provider connection limit for ${info.name}")
                        renewStreamUrl(info)
                    }
                    return
                }
                _retryStatus.value = null
                _playbackState.value = PlaybackState.ERROR
                _error.tryEmit(PlayerError.fromException(e))
                return
            }

            // FALLBACK HOST RETRY & AUTO RECONNECT:
            val errMsgs = chain.mapNotNull { it::class.simpleName + ": " + (it.message ?: "") }
            val hasSourceError = chain.any { cause ->
                cause is HttpDataSource.HttpDataSourceException ||
                cause is UnknownHostException ||
                cause is SocketTimeoutException ||
                cause is ConnectException ||
                cause is SocketException ||
                errMsgs.any { msg ->
                    msg.contains("HttpDataSourceException") ||
                    msg.contains("InvalidResponseCodeException") ||
                    msg.contains("Response code: 5") ||
                    msg.contains("Response code: 4") ||
                    msg.contains("Unable to connect") ||
                    msg.contains("Connection reset") ||
                    msg.contains("Source error") ||
                    msg.contains("EOFException")
                }
            }
            val fallbacks = activeStreamInfo?.fallbackUrls
            Log.w(TAG, "onPlayerError: hasSourceError=$hasSourceError fallbackCount=${fallbacks?.size ?: 0} attempt=$networkReconnectAttempt errors=$errMsgs")
            if (hasSourceError || activeStreamType.isLive) {
                // 1. Try alternate host fallback (and .m3u8 HLS fallback for live .ts) first if available
                var effectiveFallbacks = fallbacks
                if (effectiveFallbacks.isNullOrEmpty() && networkReconnectAttempt == 0) {
                    val currentUrl = activeStreamInfo?.url ?: ""
                    val allHostUrls = xtreamRepository.getActiveHostUrls()
                    Log.w(TAG, "onPlayerError: Building fallbacks from ${allHostUrls.size} hosts. Current URL=$currentUrl. Hosts=$allHostUrls")
                    effectiveFallbacks = buildList {
                        allHostUrls.forEach { hostUrl ->
                            val candidate = currentUrl.replace(Regex("https?://[^/]+"), hostUrl.trimEnd('/'))
                            if (candidate != currentUrl) add(candidate)
                        }
                        if (activeStreamType.isLive) {
                            val cleanPath = currentUrl.substringBefore('?')
                            val querySuffix = if ('?' in currentUrl) "?" + currentUrl.substringAfter('?') else ""
                            when {
                                cleanPath.endsWith(".ts", ignoreCase = true) -> {
                                    val hlsCandidate = cleanPath.dropLast(3) + ".m3u8" + querySuffix
                                    if (hlsCandidate != currentUrl) add(hlsCandidate)
                                }
                                cleanPath.endsWith(".m3u8", ignoreCase = true) -> {
                                    val tsCandidate = cleanPath.dropLast(5) + ".ts" + querySuffix
                                    if (tsCandidate != currentUrl) add(tsCandidate)
                                }
                            }
                        }
                    }.distinct()
                    Log.w(TAG, "onPlayerError: Generated ${effectiveFallbacks.size} fallback URLs: $effectiveFallbacks")
                }
                if (!effectiveFallbacks.isNullOrEmpty()) {
                    val nextUrl = effectiveFallbacks.first()
                    Log.w(TAG, "Falling back to next candidate URL: $nextUrl (${effectiveFallbacks.size - 1} remaining)")
                    val nextExt = nextUrl.substringBefore('?').substringAfterLast('.', "")
                    val nextStreamType = when {
                        nextUrl.contains(".m3u8", ignoreCase = true) -> StreamType.HLS
                        !activeStreamInfo!!.isLive -> StreamType.PROGRESSIVE
                        else -> StreamType.fromContainerExtension(nextExt)
                    }
                    val currentInfo = activeStreamInfo!!
                    val nextLiveFormatMode = when {
                        !currentInfo.isLive -> currentInfo.liveFormatMode
                        nextStreamType == StreamType.MPEG_TS -> com.eliteprime.app.domain.model.LiveStreamFormatMode.MPEG_TS
                        nextStreamType == StreamType.HLS && currentInfo.liveFormatMode == com.eliteprime.app.domain.model.LiveStreamFormatMode.M3U8 ->
                            com.eliteprime.app.domain.model.LiveStreamFormatMode.M3U8
                        nextStreamType == StreamType.HLS -> com.eliteprime.app.domain.model.LiveStreamFormatMode.HLS
                        else -> currentInfo.liveFormatMode
                    }
                    val updatedStream = currentInfo.copy(
                        url = nextUrl,
                        streamType = nextStreamType,
                        fallbackUrls = effectiveFallbacks.drop(1),
                        liveFormatMode = nextLiveFormatMode
                    )
                    activeStreamInfo = updatedStream
                    networkReconnectAttempt = 0 // Reset attempt counter when switching URL candidates
                    renewStreamUrl(updatedStream)
                    return
                }

                // 2. Automated Reconnect with Exponential Backoff
                val isTimeshift = activeStreamInfo?.url?.contains("timeshift", ignoreCase = true) == true
                val isNonLiveArchive = !activeStreamInfo!!.isLive && isTimeshift
                val isFormatOrEmptyError = errMsgs.any { 
                    it.contains("UnrecognizedInputFormatException", ignoreCase = true) ||
                    it.contains("404", ignoreCase = true) ||
                    it.contains("None of the available extractors", ignoreCase = true)
                }

                // If this is a Catch-Up archive and the server returns empty data (0 bytes) or 404,
                // do not keep looping through 6 reconnect attempts after all fallback candidates are exhausted.
                if (!isNonLiveArchive || !isFormatOrEmptyError) {
                    if (networkReconnectAttempt < MAX_NETWORK_RECONNECT_ATTEMPTS) {
                        networkReconnectAttempt++
                        val delayMs = minOf(1000L * networkReconnectAttempt, 5000L)
                        Log.w(TAG, "Scheduling network reconnect (attempt $networkReconnectAttempt/$MAX_NETWORK_RECONNECT_ATTEMPTS in ${delayMs}ms)")
                        _retryStatus.value = PlayerRetryStatus(networkReconnectAttempt, MAX_NETWORK_RECONNECT_ATTEMPTS, delayMs)
                        _playbackState.value = PlaybackState.BUFFERING

                        networkReconnectJob?.cancel()
                        networkReconnectJob = scope.launch {
                            delay(delayMs)
                            val info = activeStreamInfo ?: return@launch
                            val lastPos = (exoPlayer?.currentPosition?.takeIf { it > 0 } ?: _currentPosition.value).coerceAtLeast(0L)
                            Log.i(TAG, "Executing auto-reconnect (attempt $networkReconnectAttempt) for ${info.name} at pos $lastPos")
                            renewStreamUrl(info)
                        }
                        return
                    }
                }
            }

            // All fallbacks and retries exhausted
            _retryStatus.value = null
            _playbackState.value = PlaybackState.ERROR
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.setCustomKey("player_error_code", e.errorCode)
            crashlytics.setCustomKey("player_stream_name", activeStreamInfo?.name ?: "unknown")
            crashlytics.setCustomKey("player_stream_type", activeStreamType.name)
            crashlytics.setCustomKey("player_is_live", activeStreamInfo?.isLive ?: false)
            crashlytics.setCustomKey("player_reconnect_attempts", networkReconnectAttempt)
            crashlytics.log("Media3 exhausted retries. Last error: ${e.message}")
            crashlytics.recordException(e)
            val finalError = if (activeStreamInfo?.url?.contains("timeshift", ignoreCase = true) == true) {
                PlayerError.SourceError("Catch-up replay is unavailable on the server for this channel.")
            } else {
                PlayerError.fromException(e)
            }
            _error.tryEmit(finalError)
        }
        override fun onRenderedFirstFrame() {
            hasRenderedFirstFrame = true
            playbackStarted = true
            videoStallRecoveryAttempt = 0
            networkReconnectAttempt = 0
            networkReconnectJob?.cancel()
            _retryStatus.value = null
            _error.tryEmit(null)
        }
    }

    private fun resolveHdrInfo(format: Format?): Pair<Boolean, String> {
        if (format == null) return false to "SDR"
        val isDolbyVision = format.sampleMimeType.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true)
        val colorInfo = format.colorInfo
        val isTransferHdr = ColorInfo.isTransferHdr(colorInfo)
        val label = when {
            isDolbyVision -> "Dolby Vision"
            colorInfo?.colorTransfer == C.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
            colorInfo?.colorTransfer == C.COLOR_TRANSFER_HLG -> "HDR (HLG)"
            isTransferHdr -> "HDR"
            else -> "SDR"
        }
        return (isDolbyVision || isTransferHdr) to label
    }

    private inner class AnalyticsListenerImpl : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            Log.i(TAG, "Video decoder initialized: $decoderName (${initializationDurationMs}ms)")
            _playerStats.value = _playerStats.value.copy(videoDecoderName = decoderName)
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            Log.i(TAG, "Audio decoder initialized: $decoderName (${initializationDurationMs}ms)")
            _playerStats.value = _playerStats.value.copy(audioDecoderName = decoderName)
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long
        ) {
            if (droppedFrames > 0) {
                _playerStats.value = _playerStats.value.copy(
                    droppedFrames = _playerStats.value.droppedFrames + droppedFrames
                )
            }
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?
        ) {
            val current = _videoFormat.value
            val fps = if (format.frameRate > 0) format.frameRate else current.frameRate
            val br = if (format.bitrate > 0) format.bitrate else if (format.peakBitrate > 0) format.peakBitrate else current.bitrate
            val w = if (format.width > 0) format.width else current.width
            val h = if (format.height > 0) format.height else current.height
            val (isHdr, colorTransferLabel) = resolveHdrInfo(format)
            Log.d(TAG, "Format changed: ${w}x${h} @ $fps fps, bitrate=$br, color=$colorTransferLabel")
            _videoFormat.value = VideoFormat(
                width = w,
                height = h,
                frameRate = fps,
                bitrate = br,
                codec = format.sampleMimeType ?: current.codec
            )
            _playerStats.value = _playerStats.value.copy(
                width = w,
                height = h,
                videoCodec = format.sampleMimeType ?: _playerStats.value.videoCodec,
                videoBitrate = if (br > 0) br else _playerStats.value.videoBitrate,
                isHdr = isHdr,
                colorTransfer = colorTransferLabel
            )
        }

        override fun onBandwidthEstimate(
            eventTime: AnalyticsListener.EventTime,
            totalLoadTimeMs: Int,
            totalBytesLoaded: Long,
            bitrateEstimate: Long
        ) {
            if (bitrateEstimate > 0) {
                val br = bitrateEstimate.toInt()
                val current = _videoFormat.value
                if (current.bitrate <= 0) {
                    _videoFormat.value = current.copy(bitrate = br)
                }
            }
        }

        override fun onAudioInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?
        ) {
            val codec = format.sampleMimeType ?: format.codecs ?: "Unknown"
            val decoderName = format.sampleMimeType ?: format.codecs ?: "Unknown"
            val sampleRate = format.sampleRate
            val channelCount = format.channelCount
            Log.d(TAG, "Audio format changed: codec=$codec decoder=$decoderName sampleRate=$sampleRate channels=$channelCount")
            _playerStats.value = _playerStats.value.copy(
                audioCodec = codec,
                audioDecoderName = decoderName
            )
        }
    }

    private fun updateTracks() {
        val tracks = exoPlayer?.currentTracks ?: return
        _availableAudioTracks.value = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO }.flatMap { g ->
            (0 until g.length).map { i ->
                val f = g.getTrackFormat(i)
                PlayerTrack(f.id ?: i.toString(), f.label ?: f.language ?: "Audio ${i+1}", f.language, g.isTrackSelected(i))
            }
        }
        _availableSubtitleTracks.value = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.flatMap { g ->
            (0 until g.length).map { i ->
                val f = g.getTrackFormat(i)
                PlayerTrack(f.id ?: i.toString(), f.label ?: f.language ?: "Subtitle ${i+1}", f.language, g.isTrackSelected(i))
            }
        }
    }

    private fun startPositionUpdates() {
        positionUpdateJob?.cancel()
        positionUpdateJob = scope.launch {
            while (isActive) {
                val player = exoPlayer
                if (player != null) {
                    val currentPos = player.currentPosition
                    _currentPosition.value = currentPos
                    val knownDur = player.duration
                    if (knownDur != C.TIME_UNSET && knownDur > 0L && _duration.value != knownDur) {
                        _duration.value = knownDur
                    }
                    val buffered = player.bufferedPosition - currentPos
                    
                    // Periodic Format Refresh for LIVE streams
                    val f = player.videoFormat
                    if (f != null) {
                        val currentF = _videoFormat.value
                        if (f.width != currentF.width || f.height != currentF.height || 
                            (f.frameRate > 0 && f.frameRate != currentF.frameRate) || 
                            (f.bitrate > 0 && f.bitrate != currentF.bitrate)) {
                            
                            val domainF = VideoFormat(
                                f.width, f.height, 
                                f.frameRate.takeIf { it > 0 } ?: currentF.frameRate,
                                f.bitrate.takeIf { it > 0 } ?: currentF.bitrate,
                                f.sampleMimeType
                            )
                            _videoFormat.value = domainF
                        }
                    }

                    val currentMeterBitrate = bandwidthMeter?.bitrateEstimate?.toInt() ?: 0
                    val playerBitrate = player.videoFormat?.bitrate ?: 0
                    
                    val now = System.currentTimeMillis()
                    if (lastStatsTimestamp > 0) {
                        val duration = now - lastStatsTimestamp
                        if (duration >= 1000) {
                            val frames = framesRenderedSinceLastStats.getAndSet(0)
                            val roundedFps = kotlin.math.round(frames * 1000f / duration)
                            if (roundedFps > 0) {
                                val currentF = _videoFormat.value
                                if (currentF.frameRate != roundedFps) {
                                    _videoFormat.value = currentF.copy(frameRate = roundedFps)
                                }
                            }
                            lastStatsTimestamp = now
                        }
                    } else {
                        lastStatsTimestamp = now
                    }

                    _playerStats.value = _playerStats.value.copy(
                        bufferedDurationMs = buffered,
                        videoBitrate = if (currentMeterBitrate > 100_000) currentMeterBitrate else if (playerBitrate > 0) playerBitrate else _playerStats.value.videoBitrate
                    )
                }
                delay(1000)
            }
        }
    }

    private fun startWatchdog() {
        playbackWatchdogJob?.cancel()
        playbackWatchdogJob = scope.launch {
            while (isActive) {
                val player = exoPlayer
                if (player != null && !isRecoveringFromStall) {
                    val currentPos = player.currentPosition
                    val stalled = stallDetector.shouldReportStall(
                        playbackState = _playbackState.value,
                        isPlaying = _isPlaying.value,
                        playbackStarted = playbackStarted,
                        currentPositionMs = currentPos,
                        bufferedDurationMs = _playerStats.value.bufferedDurationMs,
                        playWhenReady = player.playWhenReady,
                        recoverBufferingStalls = activeStreamType.isLive,
                        recoverReadyStalls = shouldRecoverReadyStalls(activeStreamType),
                        recoverPositionAdvancingReadyStalls = shouldRecoverPositionAdvancingReadyStalls(activeStreamType),
                        recoverFrameSilentReadyStalls = shouldRecoverFrameSilentReadyStalls(activeStreamType)
                    )
                    
                    if (shouldFallbackTextureView(player)) {
                        Log.w(TAG, "TextureView fallback triggered. Switching to SURFACE_VIEW.")
                        globalPlayerState.setSurfaceType(PlayerRenderSurfaceType.SURFACE_VIEW)
                    }

                    if (stalled) {
                        handleStall()
                    }
                }
                delay(2000)
            }
        }
    }
    
    private fun shouldFallbackTextureView(player: ExoPlayer): Boolean {
        if (_renderSurfaceType.value != PlayerRenderSurfaceType.TEXTURE_VIEW) return false
        if (hasRenderedFirstFrame) return false
        val elapsed = System.currentTimeMillis() - prepareStartTime
        if (elapsed < 9000L) return false
        
        val state = _playbackState.value
        if (state == PlaybackState.READY || (state == PlaybackState.BUFFERING && _playerStats.value.bufferedDurationMs > 4000L)) {
            return true
        }
        return false
    }

    private fun handleStall() {
        val info = activeStreamInfo ?: return
        videoStallRecoveryAttempt++
        val state = _playbackState.value
        val bufferedMs = _playerStats.value.bufferedDurationMs
        
        Log.e(TAG, "STALL DETECTED! State=$state | Pos=${_currentPosition.value} | Buf=$bufferedMs | Attempt=$videoStallRecoveryAttempt")

        // If playback is READY with >3s buffered in RAM, the network is fine and the
        // hardware video decoder/surface pipeline itself is wedged; skip soft reconnect
        // and immediately re-initialize the hardware player instance.
        val isHardwareDecoderWedged = state == PlaybackState.READY && bufferedMs > 3000L
        if (!isHardwareDecoderWedged && shouldReconnectLiveStall(state, activeStreamType, videoStallRecoveryAttempt)) {
            Log.w(TAG, "Reconnecting live stall, attempt $videoStallRecoveryAttempt")
            prepare(info)
            return
        }
        
        Log.e(TAG, "Hard hardware reset for stall, attempt $videoStallRecoveryAttempt")
        recover()
    }

    private fun recover() {
        val info = activeStreamInfo ?: return
        val pos = (exoPlayer?.currentPosition?.takeIf { it > 0 } ?: _currentPosition.value).coerceAtLeast(0L)
        val view = boundPlayerView ?: lastMountedPlayerView?.takeIf { it.isAttachedToWindow }
        Log.w(TAG, "Initiating recovery at position: $pos")
        scope.launch {
            isRecoveringFromStall = true
            try {
                if (exoPlayer == null) {
                    initializePlayer(currentBufferPolicy ?: PlaybackBufferPolicies.forPlayback(activeStreamType, _videoFormat.value, info))
                } else {
                    exoPlayer?.stop()
                    view?.let {
                        it.player = null
                        it.player = exoPlayer
                        boundPlayerView = it
                    }
                }
                renewStreamUrl(info)
            } finally {
                isRecoveringFromStall = false
                stallDetector.reset(pos)
            }
        }
    }

    private fun promoteBufferIfNeeded(observed: VideoFormat) {
        // STABILITY FIX: Never recreate or tear down the player mid-stream during playback.
        // Doing so drops surface buffers and causes endless black screen and buffering loops.
        val info = activeStreamInfo ?: return
        val next = PlaybackBufferPolicies.forPlayback(activeStreamType, observed, info)
        if (currentBufferPolicy?.label != next.label) {
            Log.i(TAG, "Buffer policy updated silently: ${currentBufferPolicy?.label} -> ${next.label}")
            currentBufferPolicy = next
        }
    }
}
