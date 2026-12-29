package com.eliteprime.app.player.playback

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class HlsPlaylistTokenInterceptorTest {

    @Test
    fun `rewritePlaylistUris converts root-relative segments and tag URIs to absolute edge URLs`() {
        val baseUrl = "http://edge1.example.me:80/live/play/TOKEN1/286042".toHttpUrl()
        val raw = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-KEY:METHOD=AES-128,URI="/keys/channel.key"
            #EXT-X-MEDIA-SEQUENCE:5843
            #EXT-X-TARGETDURATION:10
            #EXTINF:10.000000,
            /hls/7e00b016/286042_5843.ts
            #EXTINF:10.000000,
            chunk_5844.ts
            #EXTINF:10.000000,
            https://cdn.other.example/seg_5845.ts
        """.trimIndent()

        val rewritten = HlsPlaylistTokenInterceptor.rewritePlaylistUris(raw, baseUrl)

        assertTrue(rewritten.contains("""URI="http://edge1.example.me/keys/channel.key""""))
        assertTrue(rewritten.contains("http://edge1.example.me/hls/7e00b016/286042_5843.ts"))
        assertTrue(rewritten.contains("http://edge1.example.me/live/play/TOKEN1/chunk_5844.ts"))
        assertTrue(rewritten.contains("https://cdn.other.example/seg_5845.ts"))
    }

    @Test
    fun `interceptor transparently renews expired 509 ephemeral edge playlist token via origin m3u8`() {
        val interceptor = HlsPlaylistTokenInterceptor()
        val originUrl = "http://newbh4k.store/live/user/pass/286042.m3u8"
        val edge1Url = "http://edge1.example.me/live/play/TOKEN1/286042"
        val edge2Url = "http://edge2.example.me/live/play/TOKEN2/286042"
        val edge3Url = "http://edge3.example.me/live/play/TOKEN3/286042"

        val originCalls = AtomicInteger(0)
        val edge1Calls = AtomicInteger(0)

        val fakeServer = Interceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when (url) {
                originUrl -> {
                    val callNum = originCalls.incrementAndGet()
                    val (targetEdge, seq) = when (callNum) {
                        1 -> edge1Url to 5851
                        2 -> edge2Url to 5852
                        else -> edge3Url to 5853
                    }
                    val playlist = """
                        #EXTM3U
                        #EXT-X-VERSION:3
                        #EXT-X-MEDIA-SEQUENCE:$seq
                        #EXT-X-TARGETDURATION:10
                        #EXTINF:10.0,
                        /hls/hash$callNum/286042_$seq.ts
                    """.trimIndent()
                    Response.Builder()
                        .request(req.newBuilder().url(targetEdge).build())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .header("Content-Type", "application/x-mpegURL")
                        .body(playlist.toResponseBody("application/x-mpegURL".toMediaType()))
                        .build()
                }
                edge1Url -> {
                    edge1Calls.incrementAndGet()
                    // Edge token expired -> HTTP 509
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(509)
                        .message("Bandwidth Limit Exceeded")
                        .body("".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
                else -> error("Unexpected URL: $url")
            }
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor)
            .addInterceptor(fakeServer)
            .build()

        // 1. Initial request to origin .m3u8 redirects to edge1 and rewrites segment to edge1 absolute URL
        val r1 = client.newCall(Request.Builder().url(originUrl).build()).execute()
        assertEquals(200, r1.code)
        val b1 = r1.body!!.string()
        assertTrue(b1.contains("http://edge1.example.me/hls/hash1/286042_5851.ts"))
        assertEquals(1, originCalls.get())

        // 2. ExoPlayer refreshes edge1 -> edge1 returns 509 -> interceptor transparently re-fetches origin -> edge2 200 OK
        val r2 = client.newCall(Request.Builder().url(edge1Url).build()).execute()
        assertEquals(200, r2.code)
        val b2 = r2.body!!.string()
        assertTrue(b2.contains("http://edge2.example.me/hls/hash2/286042_5852.ts"))
        assertEquals(1, edge1Calls.get())
        assertEquals(2, originCalls.get())

        // 3. Subsequent refresh of edge1 skips dead edge1 completely and hits origin directly -> edge3 200 OK
        val r3 = client.newCall(Request.Builder().url(edge1Url).build()).execute()
        assertEquals(200, r3.code)
        val b3 = r3.body!!.string()
        assertTrue(b3.contains("http://edge3.example.me/hls/hash3/286042_5853.ts"))
        assertEquals(1, edge1Calls.get()) // edge1 was NOT hit again!
        assertEquals(3, originCalls.get())
    }

    @Test
    fun `isMediaSegmentOrVodUrl bypasses ts and vod segments`() {
        assertTrue(HlsPlaylistTokenInterceptor.isMediaSegmentOrVodUrl("http://edge1.me/hls/abc/286042_5843.ts".toHttpUrl()))
        assertTrue(HlsPlaylistTokenInterceptor.isMediaSegmentOrVodUrl("http://edge1.me/movie/u/p/123.mkv".toHttpUrl()))
        assertFalse(HlsPlaylistTokenInterceptor.isMediaSegmentOrVodUrl("http://newbh4k.store/live/u/p/286042.m3u8".toHttpUrl()))
        assertFalse(HlsPlaylistTokenInterceptor.isMediaSegmentOrVodUrl("http://edge1.me/live/play/TOKEN/286042".toHttpUrl()))
    }
}
