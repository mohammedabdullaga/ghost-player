package com.eliteprime.app.player.playback

import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.VideoFormat
import java.util.Locale

data class PlaybackBufferPolicy(
    val label: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackBufferMs: Int,
    val rebufferMs: Int,
    val targetBufferBytes: Int,
    val prioritizeTimeOverSizeThresholds: Boolean,
    val qualityReason: String = "baseline"
)

object PlaybackBufferPolicies {
    private const val DEFAULT_TARGET_BUFFER_BYTES = -1
    private const val MPEG_TS_LIVE_TARGET_BUFFER_BYTES = 16 * 1024 * 1024 // 16MB for TS to prevent RAM pressure
    private const val LARGE_LIVE_TARGET_BUFFER_BYTES = 32 * 1024 * 1024

    private const val LIVE_MIN_BUFFER_MS = 4_000 // Faster zapping for Pro mode
    private const val LIVE_MAX_BUFFER_MS = 30_000
    private const val LITE_LIVE_MIN_BUFFER_MS = 3_000 // Ultra-fast for Lite/TV Sticks
    private const val LITE_LIVE_MAX_BUFFER_MS = 15_000

    private const val VOD_MIN_BUFFER_MS = 15_000 // Fast startup on VOD
    private const val VOD_MAX_BUFFER_MS = 45_000
    private const val PLAYBACK_BUFFER_MS = 1_000 // Start rendering quickly
    private const val LITE_PLAYBACK_BUFFER_MS = 700 // Even faster for Lite mode
    private const val REBUFFER_MS = 2_500
    private const val LITE_REBUFFER_MS = 1_500 // Lower rebuffer threshold for Lite mode
    private const val VOD_PLAYBACK_BUFFER_MS = 2_000 // Start VOD within 2s instead of 5s
    private const val VOD_REBUFFER_MS = 5_000

    private const val LARGE_LIVE_MIN_BUFFER_MS = 15_000
    private const val LARGE_LIVE_MAX_BUFFER_MS = 40_000
    private const val LARGE_LIVE_PLAYBACK_BUFFER_MS = 2_500
    private const val LARGE_LIVE_REBUFFER_MS = 6_000

    private const val UHD_MIN_WIDTH = 3800
    private const val UHD_MIN_HEIGHT = 2100
    private const val HIGH_BITRATE_THRESHOLD_BPS = 12_000_000 

    fun forPlayback(
        resolvedStreamType: ResolvedStreamType,
        observedVideoFormat: VideoFormat? = null,
        streamInfo: StreamInfo? = null,
        isLiteMode: Boolean = false
    ): PlaybackBufferPolicy {
        val qualityReason = highQualityReason(streamInfo, observedVideoFormat)
        
        return when {
            resolvedStreamType.isLive && qualityReason != null -> largeLivePolicy("auto-uhd-live", qualityReason)
            resolvedStreamType.isLive -> baselineLivePolicy(resolvedStreamType, isLiteMode)
            else -> baselineVodPolicy()
        }
    }

    private fun baselineLivePolicy(resolvedStreamType: ResolvedStreamType, isLiteMode: Boolean): PlaybackBufferPolicy {
        val isMpegTs = resolvedStreamType == ResolvedStreamType.MPEG_TS_LIVE
        
        // Lite mode uses smaller buffers for faster channel switching on TV sticks
        val minBuffer = when {
            isLiteMode -> LITE_LIVE_MIN_BUFFER_MS
            isMpegTs -> 5_000 // Fast and smooth startup for MPEG-TS live
            else -> LIVE_MIN_BUFFER_MS
        }
        
        val maxBuffer = if (isLiteMode) LITE_LIVE_MAX_BUFFER_MS else if (isMpegTs) 30_000 else LIVE_MAX_BUFFER_MS
        val playbackBuffer = if (isLiteMode) LITE_PLAYBACK_BUFFER_MS else 1_000
        val rebuffer = if (isLiteMode) LITE_REBUFFER_MS else 2_000

        return PlaybackBufferPolicy(
            label = if (isLiteMode) "lite-live" else if (isMpegTs) "mpeg-ts-live" else "stable-live",
            minBufferMs = minBuffer,
            maxBufferMs = maxBuffer,
            playbackBufferMs = playbackBuffer,
            rebufferMs = rebuffer,
            targetBufferBytes = -1, // STABILITY FIX: Use C.LENGTH_UNSET (-1) to prevent size-based buffering stalls on MPEG-TS live streams
            prioritizeTimeOverSizeThresholds = true
        )
    }

    private fun largeLivePolicy(label: String, qualityReason: String): PlaybackBufferPolicy = PlaybackBufferPolicy(
        label = label,
        minBufferMs = LARGE_LIVE_MIN_BUFFER_MS,
        maxBufferMs = LARGE_LIVE_MAX_BUFFER_MS,
        playbackBufferMs = LARGE_LIVE_PLAYBACK_BUFFER_MS,
        rebufferMs = LARGE_LIVE_REBUFFER_MS,
        targetBufferBytes = LARGE_LIVE_TARGET_BUFFER_BYTES,
        prioritizeTimeOverSizeThresholds = true,
        qualityReason = qualityReason
    )

    private fun baselineVodPolicy(): PlaybackBufferPolicy = PlaybackBufferPolicy(
        label = "stable-vod",
        minBufferMs = VOD_MIN_BUFFER_MS,
        maxBufferMs = VOD_MAX_BUFFER_MS,
        playbackBufferMs = VOD_PLAYBACK_BUFFER_MS,
        rebufferMs = VOD_REBUFFER_MS,
        targetBufferBytes = DEFAULT_TARGET_BUFFER_BYTES,
        prioritizeTimeOverSizeThresholds = true
    )

    fun highQualityReason(streamInfo: StreamInfo?, observedVideoFormat: VideoFormat?): String? {
        observedVideoFormat?.let { format ->
            if (format.width >= UHD_MIN_WIDTH || format.height >= UHD_MIN_HEIGHT) return "observed-uhd"
            if (format.bitrate >= HIGH_BITRATE_THRESHOLD_BPS) return "observed-high-bitrate"
        }
        val searchable = listOfNotNull(
            streamInfo?.name,
            streamInfo?.url
        ).joinToString(" ").lowercase(Locale.ROOT)
        
        return when {
            "2160p" in searchable -> "metadata-2160p"
            "uhd" in searchable -> "metadata-uhd"
            "4k" in searchable -> "metadata-4k"
            else -> null
        }
    }
}
