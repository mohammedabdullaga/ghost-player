package com.eliteprime.app.player.playback

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import com.eliteprime.app.domain.model.StreamInfo
import com.eliteprime.app.domain.model.StreamType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class PlaybackBufferPoliciesTest {

    @Test
    fun `vod progressive stream uses fast-start 500ms buffer and deep 50s max buffer`() {
        val policy = PlaybackBufferPolicies.forPlayback(ResolvedStreamType.PROGRESSIVE)

        assertEquals("stable-vod", policy.label)
        assertEquals(500, policy.playbackBufferMs)
        assertEquals(1_500, policy.rebufferMs)
        assertEquals(15_000, policy.minBufferMs)
        assertEquals(50_000, policy.maxBufferMs)
    }

    @Test
    fun `standard live stream uses fast 650ms startup buffer`() {
        val policy = PlaybackBufferPolicies.forPlayback(ResolvedStreamType.MPEG_TS_LIVE)

        assertEquals("mpeg-ts-live", policy.label)
        assertEquals(650, policy.playbackBufferMs)
        assertEquals(2_000, policy.rebufferMs)
    }

    @Test
    fun `uhd live stream uses 1200ms startup buffer and 12s min buffer`() {
        val stream = StreamInfo(
            streamId = 100L,
            name = "beIN Sports 4K UHD",
            url = "http://example.com/live/u/p/100.ts",
            streamType = StreamType.MPEG_TS,
            isLive = true
        )
        val policy = PlaybackBufferPolicies.forPlayback(ResolvedStreamType.MPEG_TS_LIVE, null, stream)

        assertEquals("auto-uhd-live", policy.label)
        assertEquals(1_200, policy.playbackBufferMs)
        assertEquals(3_000, policy.rebufferMs)
        assertEquals(12_000, policy.minBufferMs)
    }

    @Test
    fun `dynamic load control applies new vod 500ms threshold after switching from 4k live`() {
        val uhdLive = PlaybackBufferPolicies.forPlayback(
            ResolvedStreamType.MPEG_TS_LIVE,
            null,
            StreamInfo(1L, "Sky Sports 4K", "http://example.com/1.ts", StreamType.MPEG_TS, isLive = true)
        )
        val vod = PlaybackBufferPolicies.forPlayback(ResolvedStreamType.PROGRESSIVE)

        val loadControl = DynamicPlaybackLoadControl(uhdLive)
        val paramsAt600Ms = LoadControl.Parameters(
            PlayerId.UNSET,
            Timeline.EMPTY,
            MediaPeriodId(Any()),
            0L,
            600_000L, // 600ms buffered
            1.0f,
            true,
            false,
            C.TIME_UNSET,
            0L
        )

        // Under 4K Live (1200ms threshold), 600ms is NOT enough to start playback
        assertFalse(loadControl.shouldStartPlayback(paramsAt600Ms))

        // After switching to VOD (500ms threshold), 600ms IS enough to start immediately
        loadControl.updatePolicy(vod)
        assertTrue(loadControl.shouldStartPlayback(paramsAt600Ms))
    }
}
