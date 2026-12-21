package com.eliteprime.app.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Build
import android.util.Log
import android.view.View
import com.eliteprime.app.R
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.VideoFormat
import com.eliteprime.app.player.timeshift.LiveTimeshiftState
import com.eliteprime.app.util.VpnSecurityGuard
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VlcPlayerEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferenceRepository: PreferenceRepository
) : PlayerEngine {

    @Volatile private var libVLC: LibVLC? = null
    @Volatile private var mediaPlayer: MediaPlayer? = null
    @Volatile private var videoLayout: VLCVideoLayout? = null
    
    @Volatile private var pendingUrl: String? = null
    @Volatile private var isSurfaceAttached = false
    @Volatile private var attachedLayout: VLCVideoLayout? = null
    private var currentStreamInfo: StreamInfo? = null
    @Volatile private var hasAppliedInitialSubtitlePref = false
    
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var statsPollingJob: Job? = null
    private var lastDisplayedPictures = 0
    private var lastStatsTimestamp = 0L
    private val TAG = "VlcPlayerEngine"

    override val engineType: StateFlow<PlayerType> = MutableStateFlow(PlayerType.VLC).asStateFlow()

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
    override val error = _error

    private val _retryStatus = MutableStateFlow<PlayerRetryStatus?>(null)
    override val retryStatus = _retryStatus.asStateFlow()

    private var vlcReconnectJob: Job? = null
    private var vlcReconnectAttempt = 0
    private val MAX_VLC_RECONNECT_ATTEMPTS = 5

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

    override fun prepare(streamInfo: StreamInfo) {
        if (VpnSecurityGuard.isSecurityViolated(context)) {
            Log.e(TAG, "PRE-STREAM SECURITY VIOLATION: Active VPN or Packet Sniffing app detected. Blocking stream: ${streamInfo.url}")
            _playbackState.value = PlaybackState.ERROR
            _error.tryEmit(PlayerError.UnknownError("Security Policy Violation: Active VPN or Packet Sniffing application detected."))
            return
        }
        Log.d(TAG, "prepare: ${streamInfo.url}")
        currentStreamInfo = streamInfo
        _duration.value = 0L
        _currentPosition.value = if (!streamInfo.isLive && streamInfo.startPositionMs > 1000L) streamInfo.startPositionMs else 0L
        _prepareStatus.value = streamInfo
        _playbackState.value = PlaybackState.BUFFERING
        
        pendingUrl = streamInfo.url
        ensureLibInitialized()

        val layout = videoLayout
        if (layout != null) {
            // Re-attach if the layout changed (surface swap) or was torn down
            // while a previous playback was hidden.
            if (attachedLayout !== layout) {
                if (isSurfaceAttached) detachVlcViews()
                attachVlcViews(layout)
            } else if (isSurfaceAttached) {
                loadPendingUrl()
            }
        } else {
            Log.d(TAG, "prepare: Postponing loadfile until Surface is attached")
        }
    }

    private fun ensureLibInitialized() {
        if (libVLC == null) {
            val manufacturer = Build.MANUFACTURER ?: "unknown"
            val model = Build.MODEL ?: "unknown"
            val isTcl = manufacturer.contains("tcl", ignoreCase = true)
            Log.i(TAG, "Device: $manufacturer $model — VOD VLC audio strategy: ${if (isTcl) "TCL (multi-aout + SW fallback)" else "standard"}")

            Log.d(TAG, "Initializing LibVLC Context")
            val args = arrayListOf(
                // FORCE VLC NATIVE MEDIACODEC HARDWARE MODULE OVER AVCODEC/FFMPEG
                "--codec=mediacodec_ndk,mediacodec_jni,all",
                "--aout=android_audiotrack,opensles_android,audiotrack_java", // FALLBACK: TCL/MediaTek audio fix
                "--audio-resampler=soxr",    // QUALITY: Better resampling for cheap TV sticks
                "--audio-time-stretch",      // SYNC: Maintain pitch during speed changes or jitter
                "--network-caching=3000",
                "--live-caching=3000",
                "--file-caching=3000",
                "--clock-jitter=0",
                "--clock-synchro=0",
                "--drop-late-frames",
                "--skip-frames",
                "--avcodec-threads=4",
                "--no-osd"
            )
            libVLC = LibVLC(context, args)
            mediaPlayer = MediaPlayer(libVLC)
            mediaPlayer?.setVideoTitleDisplay(MediaPlayer.Position.Disable, 0)
            
            mediaPlayer?.setEventListener { event ->
                when (event.type) {
                    MediaPlayer.Event.Buffering -> {
                        if (event.buffering >= 100f) {
                             _playbackState.value = PlaybackState.READY
                        } else {
                             _playbackState.value = PlaybackState.BUFFERING
                        }
                    }
                    MediaPlayer.Event.Playing -> {
                        _playbackState.value = PlaybackState.READY
                        _isPlaying.value = true
                        _duration.value = mediaPlayer?.length ?: 0L
                        vlcReconnectAttempt = 0
                        vlcReconnectJob?.cancel()
                        _retryStatus.value = null
                        if (!hasAppliedInitialSubtitlePref) {
                            hasAppliedInitialSubtitlePref = true
                            val isLive = currentStreamInfo?.isLive == true
                            val autoArabicSub = !isLive && preferenceRepository.autoAssignArabicSubtitle.value
                            if (!autoArabicSub) {
                                mediaPlayer?.setSpuTrack(-1)
                            }
                        }
                        updateTracks()
                        updateVideoFormat()
                    }
                    MediaPlayer.Event.Paused -> _isPlaying.value = false
                    MediaPlayer.Event.Stopped -> {
                        _playbackState.value = PlaybackState.IDLE
                        _isPlaying.value = false
                    }
                    MediaPlayer.Event.EndReached -> _playbackState.value = PlaybackState.ENDED
                    MediaPlayer.Event.EncounteredError -> {
                        Log.e(TAG, "VLC Native Error encountered")
                        val fallbacks = currentStreamInfo?.fallbackUrls
                        if (!fallbacks.isNullOrEmpty()) {
                            val nextUrl = fallbacks.first()
                            Log.w(TAG, "VLC: Falling back to next host: $nextUrl (${fallbacks.size - 1} remaining)")
                            val updated = currentStreamInfo!!.copy(url = nextUrl, fallbackUrls = fallbacks.drop(1))
                            currentStreamInfo = updated
                            prepare(updated)
                            return@setEventListener
                        }

                        if (vlcReconnectAttempt < MAX_VLC_RECONNECT_ATTEMPTS) {
                            vlcReconnectAttempt++
                            val delayMs = minOf(1000L * vlcReconnectAttempt, 5000L)
                            Log.w(TAG, "VLC error: Reconnecting attempt $vlcReconnectAttempt/$MAX_VLC_RECONNECT_ATTEMPTS in ${delayMs}ms")
                            _retryStatus.value = PlayerRetryStatus(vlcReconnectAttempt, MAX_VLC_RECONNECT_ATTEMPTS, delayMs)
                            _playbackState.value = PlaybackState.BUFFERING

                            vlcReconnectJob?.cancel()
                            vlcReconnectJob = scope.launch {
                                delay(delayMs)
                                val info = currentStreamInfo ?: return@launch
                                val lastPos = _currentPosition.value.coerceAtLeast(0L)
                                Log.i(TAG, "Executing VLC auto-reconnect (attempt $vlcReconnectAttempt) at pos $lastPos")
                                prepare(info)
                                if (!info.isLive && lastPos > 1000L) {
                                    seekTo(lastPos)
                                }
                            }
                            return@setEventListener
                        }

                        _retryStatus.value = null
                        _playbackState.value = PlaybackState.ERROR
                        val crashlytics = FirebaseCrashlytics.getInstance()
                        crashlytics.setCustomKey("vlc_stream_name", currentStreamInfo?.name ?: "unknown")
                        crashlytics.setCustomKey("vlc_stream_type", currentStreamInfo?.streamType?.name ?: "unknown")
                        crashlytics.setCustomKey("vlc_is_live", currentStreamInfo?.isLive ?: false)
                        crashlytics.setCustomKey("vlc_reconnect_attempts", vlcReconnectAttempt)
                        crashlytics.log("VLC playback failed after exhausting retries for ${currentStreamInfo?.name}")
                        crashlytics.recordException(RuntimeException("VLC Native Error: playback failed for ${currentStreamInfo?.name}"))
                        _error.tryEmit(PlayerError.UnknownError(context.getString(R.string.player_error_title)))
                    }
                    MediaPlayer.Event.PositionChanged -> {
                        _currentPosition.value = (event.positionChanged * (mediaPlayer?.length ?: 0)).toLong()
                    }
                    MediaPlayer.Event.LengthChanged -> {
                        _duration.value = event.lengthChanged
                    }
                }
            }
        }
    }

    private fun loadPendingUrl() {
        val url = pendingUrl ?: return
        val startPosMs = currentStreamInfo?.startPositionMs ?: 0L
        val isLive = currentStreamInfo?.isLive == true
        val autoArabicSub = !isLive && preferenceRepository.autoAssignArabicSubtitle.value
        hasAppliedInitialSubtitlePref = false
        Log.i(TAG, "Executing load for: $url (startPosMs=$startPosMs, autoArabicSub=$autoArabicSub)")
        
        val media = Media(libVLC, Uri.parse(url))
        // Direct zero-copy MediaCodec hardware decoding on SurfaceView
        media.setHWDecoderEnabled(true, true) // HW first, SW fallback for TCL/MediaTek compatibility
        // Tune stream flags per media instance
        media.addOption(":clock-synchro=0")
        media.addOption(":network-caching=3000")
        media.addOption(":live-caching=3000")
        if (autoArabicSub) {
            media.addOption(":sub-language=ar,ara,Arabic")
        } else {
            media.addOption(":sub-track=-1")
            media.addOption(":no-sub-autodetect-file")
        }
        if (!isLive && startPosMs > 1000L) {
            val startSec = startPosMs / 1000.0
            media.addOption(":start-time=$startSec")
            _currentPosition.value = startPosMs
        }
        mediaPlayer?.media = media
        media.release()

        mediaPlayer?.play()
        pendingUrl = null
        startStatsPolling()
    }

    private fun updateTracks() {
        val audioTracks = mediaPlayer?.audioTracks
        _availableAudioTracks.value = audioTracks?.map { 
            PlayerTrack(it.id.toString(), it.name, isSelected = it.id == mediaPlayer?.audioTrack)
        } ?: emptyList()

        val spuTracks = mediaPlayer?.spuTracks
        _availableSubtitleTracks.value = spuTracks?.map { 
            PlayerTrack(it.id.toString(), it.name, isSelected = it.id == mediaPlayer?.spuTrack)
        } ?: emptyList()
    }

    private fun updateVideoFormat() {
        val player = mediaPlayer ?: return
        val track = player.currentVideoTrack ?: return
        if (track.width <= 0 || track.height <= 0) return
        
        var currentFps = if (track.frameRateDen > 0) {
            track.frameRateNum.toFloat() / track.frameRateDen
        } else {
            0f
        }
        
        var currentBitrate = track.bitrate
        try {
            val media = player.media
            if (media != null) {
                val stats = media.stats
                if (stats != null) {
                    // 1. Bitrate from Demux
                    if (stats.demuxBitrate > 0) {
                        currentBitrate = (stats.demuxBitrate * 8000000).toInt()
                    }
                    
                    // 2. Real-time FPS from displayed pictures
                    val now = System.currentTimeMillis()
                    if (lastStatsTimestamp > 0) {
                        val duration = now - lastStatsTimestamp
                        if (duration >= 1000) {
                            val frames = stats.displayedPictures - lastDisplayedPictures
                            val measuredFps = (frames * 1000f / duration)
                            Log.d(TAG, "VLC Measured FPS: $measuredFps (Frames: $frames)")
                            if (measuredFps > 0) {
                                currentFps = measuredFps
                            }
                            lastDisplayedPictures = stats.displayedPictures
                            lastStatsTimestamp = now
                        }
                    } else {
                        lastDisplayedPictures = stats.displayedPictures
                        lastStatsTimestamp = now
                    }
                }
            }
        } catch (e: Exception) {
            FirebaseCrashlytics.getInstance().recordException(e)
        }

        _videoFormat.value = VideoFormat(
            width = track.width,
            height = track.height,
            frameRate = currentFps,
            bitrate = currentBitrate,
            codec = track.codec
        )
        _playerStats.value = _playerStats.value.copy(
            width = track.width,
            height = track.height,
            videoBitrate = currentBitrate,
            videoCodec = track.codec ?: ""
        )
    }

    private fun startStatsPolling() {
        statsPollingJob?.cancel()
        statsPollingJob = scope.launch {
            while (isActive) {
                updateVideoFormat()
                delay(1000)
            }
        }
    }

    override fun play() { mediaPlayer?.play() }
    override fun pause() {
        val isLive = currentStreamInfo?.isLive == true
        if (isLive) {
            stop()
        } else {
            mediaPlayer?.pause()
        }
    }
    override fun stop() {
        vlcReconnectJob?.cancel()
        vlcReconnectAttempt = 0
        _retryStatus.value = null
        currentStreamInfo = null
        val player = mediaPlayer
        if (player != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    player.stop()
                } catch (e: Exception) {
                    Log.e(TAG, "Error stopping VLC player", e)
                    FirebaseCrashlytics.getInstance().recordException(e)
                }
            }
        }
        _playbackState.value = PlaybackState.IDLE
        _isPlaying.value = false
        pendingUrl = null
        statsPollingJob?.cancel()
    }

    override fun seekTo(positionMs: Long) { mediaPlayer?.time = positionMs }
    override fun setVolume(volume: Float) { mediaPlayer?.volume = (volume * 100).toInt() }
    override fun setMuted(muted: Boolean) { 
        _isMuted.value = muted
        mediaPlayer?.volume = if (muted) 0 else 100 
    }
    override fun toggleMute() { setMuted(!_isMuted.value) }
    override fun setAudioTrackEnabled(enabled: Boolean) {
        mediaPlayer?.volume = if (enabled && !_isMuted.value) 100 else 0
    }
    override fun setPlaybackSpeed(speed: Float) { 
        _playbackSpeed.value = speed
        mediaPlayer?.rate = speed 
    }
    
    override fun selectAudioTrack(trackId: String) { 
        mediaPlayer?.setAudioTrack(trackId.toInt())
        updateTracks()
    }
    override fun selectVideoTrack(trackId: String) { /* VLC doesn't easily support dynamic video track switching same way */ }
    override fun selectSubtitleTrack(trackId: String?) { 
        hasAppliedInitialSubtitlePref = true
        mediaPlayer?.setSpuTrack(trackId?.toInt() ?: -1)
        updateTracks()
    }
    override fun setSubtitleStyle(style: PlayerSubtitleStyle) { /* VLC uses its own styling system */ }
    override fun setAudioDelay(delayMs: Long) {
        // Unified convention: negative delayMs (- button) delays audio; positive delayMs (+ button / video hold) forwards audio / holds video.
        // LibVLC's setAudioDelay takes positive microseconds to delay audio and negative microseconds to advance audio, so negate delayMs.
        mediaPlayer?.setAudioDelay(-delayMs * 1000L)
    }
    override fun setSubtitleDelay(delayMs: Long) {
        // VLC subtitle delay is in microseconds
        mediaPlayer?.setSpuDelay(delayMs * 1000L)
    }
    override fun renewStreamUrl(streamInfo: StreamInfo) { prepare(streamInfo) }

    override fun release() {
        Log.d(TAG, "Releasing engine resources")
        val player = mediaPlayer
        val lib = libVLC
        
        mediaPlayer = null
        libVLC = null
        
        scope.launch(Dispatchers.IO) {
            try {
                player?.stop()
                player?.release()
                lib?.release()
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing VLC resources", e)
                FirebaseCrashlytics.getInstance().recordException(e)
            }
        }
        
        detachVlcViews()
        videoLayout = null
        isSurfaceAttached = false
        attachedLayout = null
    }

    override fun createRenderView(context: Context, resizeMode: PlayerSurfaceResizeMode, surfaceType: PlayerRenderSurfaceType): View {
        Log.d(TAG, "createRenderView")
        val layout = VLCVideoLayout(context)
        videoLayout = layout
        attachVlcViews(layout)
        applyAspectRatio(resizeMode)
        return layout
    }

    override fun bindRenderView(renderView: View, resizeMode: PlayerSurfaceResizeMode) {
        val layout = renderView as? VLCVideoLayout ?: return
        videoLayout = layout
        attachVlcViews(layout)
        applyAspectRatio(resizeMode)
    }

    private fun applyAspectRatio(resizeMode: PlayerSurfaceResizeMode) {
        val player = mediaPlayer ?: return
        when (resizeMode) {
            PlayerSurfaceResizeMode.FIT -> {
                // Original aspect ratio, letterboxed/pillarboxed within container, 0% cropped
                player.aspectRatio = null
                player.scale = 0f
            }
            PlayerSurfaceResizeMode.FILL, PlayerSurfaceResizeMode.MATCH_PARENT -> {
                // Stretch to fill container/screen exactly without cropping any edges (crucial for sports/scoreboards)
                val layout = videoLayout
                val w = layout?.width ?: 0
                val h = layout?.height ?: 0
                if (w > 0 && h > 0) {
                    player.scale = 0f
                    player.aspectRatio = "$w:$h"
                } else {
                    // Fallback to post when layout dimensions are measured
                    player.scale = 0f
                    player.aspectRatio = null
                    layout?.post {
                        if (videoLayout === layout && layout.width > 0 && layout.height > 0) {
                            player.scale = 0f
                            player.aspectRatio = "${layout.width}:${layout.height}"
                        }
                    }
                }
            }
            PlayerSurfaceResizeMode.ZOOM -> {
                // Uniformly zoomed/cropped to eliminate black bars
                player.aspectRatio = null
                player.scale = 1.25f
            }
        }
    }

    override fun unbindRenderView(renderView: View) {
        Log.d(TAG, "unbindRenderView")
        // Only detach if this view currently owns the surface. A stale view being released
        // (e.g. the embedded Live preview leaving composition) must not detach the
        // fullscreen GlobalPlayerHost layout that took over the surface.
        if (attachedLayout === renderView) {
            detachVlcViews()
        }
        if (videoLayout === renderView) videoLayout = null
    }

    override fun clearRenderBinding() {
        Log.d(TAG, "clearRenderBinding")
        detachVlcViews()
        videoLayout = null
    }

    override suspend fun captureVideoRegion(
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int,
        copyHandler: Handler?
    ): Bitmap? {
        val layout = attachedLayout ?: videoLayout
        return com.eliteprime.app.player.sync.VideoSurfaceFrameCapturer.captureRegion(
            renderView = layout,
            normalizedRect = normalizedRect,
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            copyHandler = copyHandler
        )
    }

    private fun attachVlcViews(layout: VLCVideoLayout) {
        if (attachedLayout === layout && isSurfaceAttached) return
        if (isSurfaceAttached && attachedLayout !== layout) {
            // Switching target layout: release the previous surface first.
            detachVlcViews()
        }
        try {
            ensureLibInitialized()
            Log.d(TAG, "Attaching views to MediaPlayer")
            mediaPlayer?.attachViews(layout, null, true, false)
            attachedLayout = layout
            isSurfaceAttached = true
            if (pendingUrl != null) {
                loadPendingUrl()
            }
        } catch (e: Exception) {
            Log.e(TAG, "attachVlcViews: Failed", e)
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }

    private fun detachVlcViews() {
        if (!isSurfaceAttached) return
        try {
            Log.d(TAG, "Detaching views from MediaPlayer")
            mediaPlayer?.detachViews()
            isSurfaceAttached = false
            attachedLayout = null
        } catch (e: Exception) {
            Log.e(TAG, "detachVlcViews: Failed", e)
            FirebaseCrashlytics.getInstance().recordException(e)
        }
    }
}
