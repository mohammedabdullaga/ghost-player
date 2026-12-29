package com.eliteprime.app.domain.model

data class StreamInfo(
    val streamId: Long,
    val name: String,
    val url: String,
    val streamType: StreamType = StreamType.UNKNOWN,
    val title: String? = null,
    val userAgent: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val isLive: Boolean = false,
    val fallbackUrls: List<String> = emptyList(),
    val startPositionMs: Long = 0L,
    val liveFormatMode: LiveStreamFormatMode = LiveStreamFormatMode.AUTO
)

enum class StreamType {
    HLS,
    DASH,
    SMOOTH_STREAMING,
    MPEG_TS,
    PROGRESSIVE,
    RTSP,
    UNKNOWN;

    companion object {
        fun fromContainerExtension(ext: String?): StreamType {
            return when (ext?.trim()?.removePrefix(".")?.lowercase()) {
                "ts" -> MPEG_TS
                "m3u8" -> HLS
                "mpd" -> DASH
                "ism", "isml" -> SMOOTH_STREAMING
                "mp4", "mkv", "avi", "mov", "mp3", "aac", "m4a", "flv", "webm" -> PROGRESSIVE
                else -> UNKNOWN
            }
        }
    }
}

enum class DecoderMode {
    AUTO,
    HARDWARE,
    SOFTWARE,
    COMPATIBILITY
}

enum class PlayerSurfaceMode {
    AUTO,
    SURFACE_VIEW,
    TEXTURE_VIEW
}

enum class VodHttpProtocolMode {
    COMPATIBILITY_HTTP1,
    AUTO
}

enum class LiveStreamFormatMode(val wireValue: String) {
    AUTO("auto"),
    HLS("hls"),
    M3U8("m3u8"),
    MPEG_TS("ts");

    companion object {
        fun fromPreference(raw: String?): LiveStreamFormatMode {
            return when (raw?.trim()?.uppercase()) {
                "HLS" -> HLS
                "M3U8" -> M3U8
                "MPEG_TS", "TS" -> MPEG_TS
                else -> AUTO
            }
        }

        fun fromPanelDefault(
            raw: String?,
            fallback: LiveStreamFormatMode = HLS
        ): LiveStreamFormatMode {
            return when (raw?.trim()?.lowercase()) {
                "hls" -> HLS
                "m3u8" -> M3U8
                "ts", "mpeg_ts", "mpegts", "mpeg-ts" -> MPEG_TS
                else -> fallback
            }
        }
    }
}
