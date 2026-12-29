package com.eliteprime.app.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Handler
import android.view.View
import androidx.media3.common.text.Cue
import com.eliteprime.app.domain.model.*
import com.eliteprime.app.player.playback.PlaybackErrorCategory
import com.eliteprime.app.player.playback.PlayerErrorClassifier
import com.eliteprime.app.player.timeshift.LiveTimeshiftState
import com.eliteprime.app.player.timeshift.TimeshiftConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.common.util.UnstableApi
import androidx.annotation.OptIn

const val PLAYER_TRACK_AUTO_ID = "__auto__"

enum class PlayerType {
    VLC, EXO
}

enum class PlayerRenderSurfaceType {
    AUTO, SURFACE_VIEW, TEXTURE_VIEW
}

data class PlayerTrack(
    val id: String,
    val label: String,
    val language: String? = null,
    val isSelected: Boolean = false,
    val bitrate: Int = 0,
    val width: Int = 0,
    val height: Int = 0
)

interface PlayerEngine {
    val engineType: StateFlow<PlayerType>
    val playbackState: StateFlow<PlaybackState>
    val isPlaying: StateFlow<Boolean>
    val currentPosition: StateFlow<Long>
    val duration: StateFlow<Long>
    val videoFormat: StateFlow<VideoFormat>
    val error: Flow<PlayerError?>
    val retryStatus: StateFlow<PlayerRetryStatus?>
    val playerStats: StateFlow<PlayerStats>

    val availableAudioTracks: StateFlow<List<PlayerTrack>>
    val availableSubtitleTracks: StateFlow<List<PlayerTrack>>
    val availableVideoTracks: StateFlow<List<PlayerTrack>>
    val playbackSpeed: StateFlow<Float>
    val isMuted: StateFlow<Boolean>
    val timeshiftState: StateFlow<LiveTimeshiftState>
    val renderSurfaceType: StateFlow<PlayerRenderSurfaceType>
    val prepareStatus: StateFlow<StreamInfo?>

    fun warmUpPlayer() {}
    fun prepare(streamInfo: StreamInfo)
    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun setVolume(volume: Float)
    fun setMuted(muted: Boolean)
    fun toggleMute()
    fun setAudioTrackEnabled(enabled: Boolean) {}
    fun setPlaybackSpeed(speed: Float)
    fun selectAudioTrack(trackId: String)
    fun selectVideoTrack(trackId: String)
    fun selectSubtitleTrack(trackId: String?)
    fun setSubtitleStyle(style: PlayerSubtitleStyle)
    fun setAudioDelay(delayMs: Long) {}
    fun setSubtitleDelay(delayMs: Long) {}
    fun renewStreamUrl(streamInfo: StreamInfo)
    fun release()

    fun createRenderView(
        context: Context,
        resizeMode: PlayerSurfaceResizeMode = PlayerSurfaceResizeMode.FIT,
        surfaceType: PlayerRenderSurfaceType = PlayerRenderSurfaceType.AUTO
    ): View
    
    fun bindRenderView(renderView: View, resizeMode: PlayerSurfaceResizeMode)
    fun unbindRenderView(renderView: View)
    fun clearRenderBinding()

    /**
     * Captures a small cropped region directly from the active video surface for lightweight
     * on-demand ML Kit match clock OCR without disturbing hardware SurfaceView playback.
     */
    suspend fun captureVideoRegion(
        normalizedRect: RectF,
        maxWidth: Int = 384,
        maxHeight: Int = 144,
        copyHandler: Handler? = null
    ): Bitmap? = null
}

data class PlayerRetryStatus(
    val attempt: Int,
    val maxAttempts: Int,
    val delayMs: Long
)

enum class PlayerSurfaceResizeMode {
    FIT, FILL, ZOOM, MATCH_PARENT
}

enum class PlaybackState {
    IDLE, BUFFERING, READY, ENDED, ERROR
}

data class PlayerStats(
    val videoCodec: String = "Unknown",
    val audioCodec: String = "Unknown",
    val videoDecoderName: String = "Unknown",
    val audioDecoderName: String = "Unknown",
    val videoBitrate: Int = 0,
    val droppedFrames: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val bufferedDurationMs: Long = 0,
    val isHdr: Boolean = false,
    val colorTransfer: String = "SDR"
)

sealed class PlayerError(val message: String) {
    class NetworkError(message: String) : PlayerError(message)
    class SourceError(message: String) : PlayerError(message)
    class DecoderError(message: String) : PlayerError(message)
    class ProviderLimitError(message: String) : PlayerError(message)
    class UnknownError(message: String) : PlayerError(message)

    companion object {
        @OptIn(UnstableApi::class)
        fun fromException(e: Throwable): PlayerError {
            val category = PlayerErrorClassifier.classify(e)
            val chain = generateSequence(e) { it.cause }.toList()
            val msg = when {
                chain.any { it.message?.contains("None of the available extractors", ignoreCase = true) == true } ->
                    "Server returned an empty or unsupported media stream."
                category == PlaybackErrorCategory.PROVIDER_LIMIT ->
                    "Account in use on another device (max connections reached)."
                category == PlaybackErrorCategory.NETWORK -> buildNetworkErrorMessage(chain)
                category == PlaybackErrorCategory.HTTP_AUTH -> "Access denied (HTTP 401/403)."
                category == PlaybackErrorCategory.HTTP_SERVER -> "Server error."
                category == PlaybackErrorCategory.DECODER -> "Codec or decoder error."
                category == PlaybackErrorCategory.EMPTY_RESPONSE -> "Stream unavailable or empty response from server."
                else -> e.message ?: "Unknown playback error"
            }
            return when (category) {
                PlaybackErrorCategory.PROVIDER_LIMIT -> ProviderLimitError(msg)
                PlaybackErrorCategory.NETWORK,
                PlaybackErrorCategory.HTTP_SERVER,
                PlaybackErrorCategory.HTTP_AUTH -> NetworkError(msg)
                PlaybackErrorCategory.SOURCE_MALFORMED,
                PlaybackErrorCategory.LIVE_WINDOW -> SourceError(msg)
                PlaybackErrorCategory.DECODER -> DecoderError(msg)
                else -> UnknownError(msg)
            }
        }

        private fun buildNetworkErrorMessage(chain: List<Throwable>): String = when {
            chain.any { it is SocketTimeoutException } -> "Connection timed out."
            chain.any { it is UnknownHostException } -> "Server not found."
            chain.any { it is ConnectException } -> "Could not connect to server."
            else -> "Network error."
        }
    }
}
