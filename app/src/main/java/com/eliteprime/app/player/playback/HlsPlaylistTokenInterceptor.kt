package com.eliteprime.app.player.playback

import android.util.Log
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.util.concurrent.ConcurrentHashMap

/**
 * Handles Xtream / IPTV CDN HLS streams whose origin `.m3u8` URL (e.g. `/live/u/p/id.m3u8`)
 * issues a 302 redirect to a short-lived tokenized edge playlist URL (e.g. `/live/play/<token>/id`)
 * that expires after a few seconds with HTTP 509/403/401/410.
 *
 * When Media3's `DefaultHlsPlaylistTracker` refreshes the post-redirect ephemeral URL:
 * 1. If the edge token expires (HTTP 509/401/403/404/410/458/460/461/462), this interceptor
 *    transparently re-requests the origin `.m3u8` URL to obtain a fresh edge token without
 *    triggering a player error or stall, and marks the dead token URL so subsequent refreshes
 *    skip the expired edge immediately.
 * 2. Rewrites relative segment/tag URIs inside `#EXTM3U` responses to absolute URLs on the
 *    actual edge host that served the playlist so segments always download from the matching edge.
 */
class HlsPlaylistTokenInterceptor : Interceptor {

    private val ephemeralToOriginUrl = ConcurrentHashMap<String, String>()
    private val expiredEphemeralUrls = ConcurrentHashMap.newKeySet<String>()

    fun clear() {
        ephemeralToOriginUrl.clear()
        expiredEphemeralUrls.clear()
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val originalRequest = chain.request()
        val originalUrl = originalRequest.url.toString()

        // Fast bypass for media segments and progressive VOD files so zero video bytes are buffered.
        if (isMediaSegmentOrVodUrl(originalRequest.url)) {
            return chain.proceed(originalRequest)
        }

        // If this ephemeral edge playlist URL has already expired once, go straight to the origin .m3u8 URL.
        if (expiredEphemeralUrls.contains(originalUrl)) {
            val originUrl = ephemeralToOriginUrl[originalUrl]
            if (!originUrl.isNullOrBlank() && originUrl != originalUrl) {
                val refreshedRequest = originalRequest.newBuilder().url(originUrl).build()
                val refreshedResponse = chain.proceed(refreshedRequest)
                return rewriteIfHlsPlaylist(
                    response = refreshedResponse,
                    originUrl = originUrl,
                    aliasUrl = originalUrl
                )
            }
        }

        val response = chain.proceed(originalRequest)
        val mappedOrigin = ephemeralToOriginUrl[originalUrl]

        if (response.code in TOKEN_EXPIRED_STATUS_CODES &&
            !mappedOrigin.isNullOrBlank() &&
            mappedOrigin != originalUrl
        ) {
            runCatching {
                Log.i(
                    TAG,
                    "HLS edge playlist token expired (HTTP ${response.code}); refreshing via origin .m3u8"
                )
            }
            response.close()
            expiredEphemeralUrls.add(originalUrl)
            val refreshedRequest = originalRequest.newBuilder().url(mappedOrigin).build()
            val refreshedResponse = chain.proceed(refreshedRequest)
            return rewriteIfHlsPlaylist(
                response = refreshedResponse,
                originUrl = mappedOrigin,
                aliasUrl = originalUrl
            )
        }

        return rewriteIfHlsPlaylist(
            response = response,
            originUrl = mappedOrigin ?: originalUrl,
            aliasUrl = null
        )
    }

    private fun rewriteIfHlsPlaylist(
        response: Response,
        originUrl: String,
        aliasUrl: String?
    ): Response {
        if (!response.isSuccessful) return response
        val body = response.body ?: return response
        val contentLength = body.contentLength()
        if (contentLength > MAX_PLAYLIST_BYTES) return response

        val contentType = response.header("Content-Type")?.lowercase().orEmpty()
        val finalHttpUrl = response.request.url
        val finalUrl = finalHttpUrl.toString()
        val looksLikeHls =
            contentType.contains("mpegurl") ||
                contentType.contains("m3u") ||
                originUrl.contains(".m3u8", ignoreCase = true) ||
                finalUrl.contains(".m3u8", ignoreCase = true)

        if (!looksLikeHls) return response

        val rawText = body.string()
        val mediaType = body.contentType()

        if (!rawText.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("#EXTM3U")) {
            return response.newBuilder()
                .body(rawText.toResponseBody(mediaType))
                .build()
        }

        if (finalUrl != originUrl) {
            ephemeralToOriginUrl[finalUrl] = originUrl
            if (!aliasUrl.isNullOrBlank() && aliasUrl != originUrl) {
                ephemeralToOriginUrl[aliasUrl] = originUrl
            }
        }

        val rewritten = rewritePlaylistUris(rawText, finalHttpUrl)
        return response.newBuilder()
            .removeHeader("Content-Length")
            .body(rewritten.toResponseBody(mediaType))
            .build()
    }

    companion object {
        private const val TAG = "HlsTokenInterceptor"
        private const val MAX_PLAYLIST_BYTES = 1_048_576L // 1 MB safety cap

        private val TOKEN_EXPIRED_STATUS_CODES = setOf(401, 403, 404, 410, 458, 460, 461, 462, 509)

        private val MEDIA_SEGMENT_EXTENSIONS = listOf(
            ".ts", ".m4s", ".mp4", ".mkv", ".avi", ".mov",
            ".aac", ".mp3", ".m4a", ".webm", ".flv", ".vtt", ".srt"
        )

        private val TAG_URI_REGEX = Regex("""URI="([^"]+)"""")

        internal fun isMediaSegmentOrVodUrl(url: HttpUrl): Boolean {
            val path = url.encodedPath.lowercase()
            return MEDIA_SEGMENT_EXTENSIONS.any { path.endsWith(it) }
        }

        /**
         * Resolves relative segment lines and `URI="..."` attributes in an `#EXTM3U` playlist
         * against [baseUrl] so Media3 fetches every segment from the exact edge server that
         * generated the playlist.
         */
        internal fun rewritePlaylistUris(playlistText: String, baseUrl: HttpUrl): String {
            val hasCrLf = playlistText.contains("\r\n")
            val lineBreak = if (hasCrLf) "\r\n" else "\n"
            val lines = playlistText.split("\r\n", "\n")
            val rewrittenLines = lines.map { line ->
                val trimmed = line.trim()
                when {
                    trimmed.isEmpty() -> line
                    trimmed.startsWith("#") -> {
                        if (trimmed.contains("URI=\"")) {
                            TAG_URI_REGEX.replace(line) { match ->
                                val rawUri = match.groupValues[1]
                                val resolved = resolveRelativeOrKeep(rawUri, baseUrl)
                                "URI=\"$resolved\""
                            }
                        } else {
                            line
                        }
                    }
                    else -> resolveRelativeOrKeep(trimmed, baseUrl)
                }
            }
            return rewrittenLines.joinToString(lineBreak)
        }

        private fun resolveRelativeOrKeep(rawUri: String, baseUrl: HttpUrl): String {
            if (rawUri.startsWith("http://", ignoreCase = true) ||
                rawUri.startsWith("https://", ignoreCase = true) ||
                rawUri.startsWith("data:", ignoreCase = true)
            ) {
                return rawUri
            }
            return baseUrl.resolve(rawUri)?.toString() ?: rawUri
        }
    }
}
