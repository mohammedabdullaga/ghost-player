package com.eliteprime.app.data.remote

import com.eliteprime.app.domain.model.LiveStreamFormatMode
import com.eliteprime.app.domain.model.StreamType
import org.junit.Assert.assertEquals
import org.junit.Test

class XtreamUrlFactoryTest {

    @Test
    fun `buildLivePlaybackPlan for HLS uses m3u8 primary and cross-host then ts fallbacks`() {
        val plan = XtreamUrlFactory.buildLivePlaybackPlan(
            serverUrl = "http://primary.example.com/",
            username = "alice",
            password = "secret",
            streamId = 42L,
            formatMode = LiveStreamFormatMode.HLS,
            alternateHostUrls = listOf(
                "http://primary.example.com",
                "http://backup1.example.com/",
                "http://backup2.example.com"
            )
        )

        assertEquals(LiveStreamFormatMode.HLS, plan.formatMode)
        assertEquals(StreamType.HLS, plan.streamType)
        assertEquals("http://primary.example.com/live/alice/secret/42.m3u8", plan.primaryUrl)
        assertEquals(
            listOf(
                "http://backup1.example.com/live/alice/secret/42.m3u8",
                "http://backup2.example.com/live/alice/secret/42.m3u8",
                "http://primary.example.com/live/alice/secret/42.ts",
                "http://backup1.example.com/live/alice/secret/42.ts",
                "http://backup2.example.com/live/alice/secret/42.ts"
            ),
            plan.fallbackUrls
        )
    }

    @Test
    fun `buildLivePlaybackPlan for M3U8 preserves M3U8 mode with m3u8 primary and ts fallbacks`() {
        val plan = XtreamUrlFactory.buildLivePlaybackPlan(
            serverUrl = "http://primary.example.com",
            username = "bob",
            password = "pw",
            streamId = 99L,
            formatMode = LiveStreamFormatMode.M3U8,
            alternateHostUrls = listOf("http://backup.example.com")
        )

        assertEquals(LiveStreamFormatMode.M3U8, plan.formatMode)
        assertEquals(StreamType.HLS, plan.streamType)
        assertEquals("http://primary.example.com/live/bob/pw/99.m3u8", plan.primaryUrl)
        assertEquals(
            listOf(
                "http://backup.example.com/live/bob/pw/99.m3u8",
                "http://primary.example.com/live/bob/pw/99.ts",
                "http://backup.example.com/live/bob/pw/99.ts"
            ),
            plan.fallbackUrls
        )
    }

    @Test
    fun `buildLivePlaybackPlan for MPEG_TS uses ts primary and m3u8 fallbacks`() {
        val plan = XtreamUrlFactory.buildLivePlaybackPlan(
            serverUrl = "http://primary.example.com",
            username = "charlie",
            password = "pw",
            streamId = 7L,
            formatMode = LiveStreamFormatMode.MPEG_TS,
            alternateHostUrls = listOf("http://backup.example.com")
        )

        assertEquals(LiveStreamFormatMode.MPEG_TS, plan.formatMode)
        assertEquals(StreamType.MPEG_TS, plan.streamType)
        assertEquals("http://primary.example.com/live/charlie/pw/7.ts", plan.primaryUrl)
        assertEquals(
            listOf(
                "http://backup.example.com/live/charlie/pw/7.ts",
                "http://primary.example.com/live/charlie/pw/7.m3u8",
                "http://backup.example.com/live/charlie/pw/7.m3u8"
            ),
            plan.fallbackUrls
        )
    }

    @Test
    fun `buildLivePlaybackPlan for AUTO defaults to HLS`() {
        val plan = XtreamUrlFactory.buildLivePlaybackPlan(
            serverUrl = "http://primary.example.com",
            username = "dana",
            password = "pw",
            streamId = 15L,
            formatMode = LiveStreamFormatMode.AUTO
        )

        assertEquals(LiveStreamFormatMode.HLS, plan.formatMode)
        assertEquals(StreamType.HLS, plan.streamType)
        assertEquals("http://primary.example.com/live/dana/pw/15.m3u8", plan.primaryUrl)
        assertEquals(
            listOf("http://primary.example.com/live/dana/pw/15.ts"),
            plan.fallbackUrls
        )
    }
}
