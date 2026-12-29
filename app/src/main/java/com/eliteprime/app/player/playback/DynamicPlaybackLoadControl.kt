package com.eliteprime.app.player.playback

import androidx.media3.common.C
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId
import androidx.media3.exoplayer.source.TrackGroupArray
import androidx.media3.exoplayer.trackselection.ExoTrackSelection
import androidx.media3.exoplayer.upstream.Allocator
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * Dynamic LoadControl that delegates allocator and track-selection lifecycle to [DefaultLoadControl]
 * while allowing live policy switches between VOD (fast 500ms startup + deep 50s buffer) and
 * Live TV / 4K Live without recreating the underlying ExoPlayer instance.
 */
@UnstableApi
class DynamicPlaybackLoadControl(
    initialPolicy: PlaybackBufferPolicy
) : LoadControl {

    @Volatile
    private var activePolicy: PlaybackBufferPolicy = initialPolicy

    private val isLoadingByPlayer = ConcurrentHashMap<PlayerId, Boolean>()

    private val delegate: DefaultLoadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(
            15_000,
            50_000,
            500,
            1_500
        )
        .setTargetBufferBytes(C.LENGTH_UNSET)
        .setPrioritizeTimeOverSizeThresholds(true)
        .setBackBuffer(0, false) // STABILITY FIX: Disable back buffer for 4K RAM safety
        .build()

    fun updatePolicy(policy: PlaybackBufferPolicy) {
        activePolicy = policy
    }

    fun currentPolicy(): PlaybackBufferPolicy = activePolicy

    override fun onPrepared(playerId: PlayerId) {
        isLoadingByPlayer[playerId] = false
        delegate.onPrepared(playerId)
    }

    override fun onTracksSelected(
        parameters: LoadControl.Parameters,
        trackGroups: TrackGroupArray,
        trackSelections: Array<out ExoTrackSelection?>
    ) {
        delegate.onTracksSelected(parameters, trackGroups, trackSelections)
    }

    override fun onStopped(playerId: PlayerId) {
        isLoadingByPlayer.remove(playerId)
        delegate.onStopped(playerId)
    }

    override fun onReleased(playerId: PlayerId) {
        isLoadingByPlayer.remove(playerId)
        delegate.onReleased(playerId)
    }

    override fun getAllocator(playerId: PlayerId): Allocator = delegate.getAllocator(playerId)

    override fun getBackBufferDurationUs(playerId: PlayerId): Long = delegate.getBackBufferDurationUs(playerId)

    override fun retainBackBufferFromKeyframe(playerId: PlayerId): Boolean = delegate.retainBackBufferFromKeyframe(playerId)

    override fun shouldContinuePreloading(
        playerId: PlayerId,
        timeline: Timeline,
        mediaPeriodId: MediaPeriodId,
        bufferedDurationUs: Long
    ): Boolean = delegate.shouldContinuePreloading(playerId, timeline, mediaPeriodId, bufferedDurationUs)

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        val policy = activePolicy
        var minBufferUs = Util.msToUs(policy.minBufferMs.toLong())
        val maxBufferUs = Util.msToUs(policy.maxBufferMs.toLong())
        if (parameters.playbackSpeed > 1f) {
            val scaledMin = Util.getMediaDurationForPlayoutDuration(minBufferUs, parameters.playbackSpeed)
            minBufferUs = min(scaledMin, maxBufferUs)
        }
        minBufferUs = max(minBufferUs, 500_000L)

        val targetBytes = policy.targetBufferBytes
        val targetBytesReached = targetBytes > 0 &&
            delegate.getAllocator(parameters.playerId).totalBytesAllocated >= targetBytes

        var loading = isLoadingByPlayer[parameters.playerId] ?: false
        if (parameters.bufferedDurationUs < minBufferUs) {
            loading = policy.prioritizeTimeOverSizeThresholds || !targetBytesReached
        } else if (parameters.bufferedDurationUs >= maxBufferUs || targetBytesReached) {
            loading = false
        }
        isLoadingByPlayer[parameters.playerId] = loading
        return loading
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        val policy = activePolicy
        val bufferedDurationUs = Util.getPlayoutDurationForMediaDuration(
            parameters.bufferedDurationUs,
            parameters.playbackSpeed
        )
        var minBufferDurationUs = Util.msToUs(
            (if (parameters.rebuffering) policy.rebufferMs else policy.playbackBufferMs).toLong()
        )
        if (parameters.targetLiveOffsetUs != C.TIME_UNSET) {
            minBufferDurationUs = min(parameters.targetLiveOffsetUs / 2L, minBufferDurationUs)
        }
        return minBufferDurationUs <= 0L || bufferedDurationUs >= minBufferDurationUs
    }
}
