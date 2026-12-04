package com.eliteprime.app.player.intro

import com.eliteprime.app.data.remote.TheIntroDbResponse
import com.eliteprime.app.data.remote.TheIntroDbSegment

/**
 * Validated, normalized media timestamp segment in milliseconds.
 */
data class NormalizedSegment(
    val startMs: Long,
    val endMs: Long,
    val hasExplicitEnd: Boolean
)

/**
 * Processed TheIntroDB v4 segments for a single playback item, including
 * IPTV stream drift detection results.
 */
data class ProcessedMediaSegments(
    val isTvEpisode: Boolean,
    val isDriftDetected: Boolean = false,
    val intros: List<NormalizedSegment> = emptyList(),
    val recaps: List<NormalizedSegment> = emptyList(),
    val credits: List<NormalizedSegment> = emptyList(),
    val previews: List<NormalizedSegment> = emptyList(),
    val tvNextEpisodeTriggerMs: Long? = null
)

/**
 * Active overlay action to present to the user at the current playback position.
 */
sealed class ActiveSkipOverlay {
    abstract val segmentId: String

    data class SkipIntro(
        override val segmentId: String,
        val targetPositionMs: Long
    ) : ActiveSkipOverlay()

    data class SkipRecap(
        override val segmentId: String,
        val targetPositionMs: Long
    ) : ActiveSkipOverlay()

    data class SkipCredits(
        override val segmentId: String,
        val targetPositionMs: Long
    ) : ActiveSkipOverlay()

    data class MovieEndExit(
        override val segmentId: String
    ) : ActiveSkipOverlay()
}

/**
 * Pure domain engine implementing TheIntroDB v4 normalization, 3-second lead-in
 * for short intros/recaps, multi-credits movie handling, and the IPTV stream drift guard.
 */
object IntroSkipEngine {
    const val MIN_SEGMENT_DURATION_MS = 2_000L
    const val INTRO_RECAP_LEAD_IN_MS = 3_000L
    const val DRIFT_MAX_CREDITS_OVERSHOOT_MS = 180_000L
    const val DRIFT_MAX_CREDITS_TAIL_MS = 240_000L
    const val DRIFT_TV_FALLBACK_LEAD_MS = 45_000L

    /**
     * Normalizes and validates a raw v4 segment against [playerDurationMs].
     *
     * Rules:
     * - Ignore segments where both start_ms == null && end_ms == null.
     * - start = start_ms ?: 0L
     * - end = end_ms ?: playerDurationMs
     * - Ignore invalid/placeholder segments (e.g. 0 -> 0) where end <= start or (end - start) < 2000ms.
     */
    fun normalizeSegment(
        raw: TheIntroDbSegment,
        playerDurationMs: Long
    ): NormalizedSegment? {
        if (playerDurationMs <= 0L) return null
        if (raw.startMs == null && raw.endMs == null) return null

        val start = raw.startMs ?: 0L
        val end = raw.endMs ?: playerDurationMs

        if (start < 0L) return null
        if (start >= playerDurationMs) return null

        val clampedEnd = minOf(end, playerDurationMs)
        if (clampedEnd <= start) return null
        if ((clampedEnd - start) < MIN_SEGMENT_DURATION_MS) return null

        return NormalizedSegment(
            startMs = start,
            endMs = clampedEnd,
            hasExplicitEnd = raw.endMs != null
        )
    }

    /**
     * Processes a raw [TheIntroDbResponse] with the IPTV stream drift sanity check.
     *
     * Note on IPTV trimmed-outro rips:
     * Many IPTV MKV encodes trim 20–60s of end credits/network bumpers at EOF while keeping
     * the recap and intro at the beginning of the episode intact. We therefore only flag severe
     * cut drift (and suppress intro/recap) when credits overshoot duration by more than
     * [DRIFT_MAX_CREDITS_OVERSHOOT_MS] (3 min) or trail EOF by more than [DRIFT_MAX_CREDITS_TAIL_MS] (4 min).
     * For minor end-credits overshoot (0 < creditsStart - duration <= 3 min), we preserve intro/recap
     * and fall back TV Next Episode to `playerDurationMs - 45_000L`.
     */
    fun processResponse(
        response: TheIntroDbResponse,
        playerDurationMs: Long,
        isTvEpisode: Boolean
    ): ProcessedMediaSegments {
        if (playerDurationMs <= 0L) {
            return ProcessedMediaSegments(isTvEpisode = isTvEpisode)
        }

        val rawCredits = response.credits.orEmpty()
        // Identify the first meaningful credits start time before clamping/discarding out-of-range
        // segments so the drift guard catches credits starting past playerDurationMs.
        val firstCreditsStartMs = rawCredits
            .firstOrNull { seg ->
                if (seg.startMs == null && seg.endMs == null) return@firstOrNull false
                val start = seg.startMs ?: 0L
                val end = seg.endMs
                start >= 0L && (end == null || (end - start) >= MIN_SEGMENT_DURATION_MS)
            }
            ?.let { it.startMs ?: 0L }

        val creditsExceedsDuration = firstCreditsStartMs != null && firstCreditsStartMs > playerDurationMs
        val isSevereOvershoot = firstCreditsStartMs != null &&
            (firstCreditsStartMs - playerDurationMs) > DRIFT_MAX_CREDITS_OVERSHOOT_MS
        val isExcessiveTail = firstCreditsStartMs != null &&
            (playerDurationMs - firstCreditsStartMs) > DRIFT_MAX_CREDITS_TAIL_MS

        val isDriftDetected = isSevereOvershoot || isExcessiveTail

        val normalizedIntros = if (isDriftDetected) {
            emptyList()
        } else {
            response.intro.orEmpty()
                .mapNotNull { normalizeSegment(it, playerDurationMs) }
                .sortedBy { it.startMs }
        }

        val normalizedRecaps = if (isDriftDetected) {
            emptyList()
        } else {
            response.recap.orEmpty()
                .mapNotNull { normalizeSegment(it, playerDurationMs) }
                .sortedBy { it.startMs }
        }

        val normalizedCredits = rawCredits
            .mapNotNull { normalizeSegment(it, playerDurationMs) }
            .sortedBy { it.startMs }

        val normalizedPreviews = response.preview.orEmpty()
            .mapNotNull { normalizeSegment(it, playerDurationMs) }
            .sortedBy { it.startMs }

        val tvNextTriggerMs = if (isTvEpisode) {
            when {
                isDriftDetected || creditsExceedsDuration -> {
                    if (playerDurationMs > DRIFT_TV_FALLBACK_LEAD_MS) {
                        playerDurationMs - DRIFT_TV_FALLBACK_LEAD_MS
                    } else {
                        null
                    }
                }
                else -> normalizedCredits.firstOrNull()?.startMs
            }
        } else {
            null
        }

        return ProcessedMediaSegments(
            isTvEpisode = isTvEpisode,
            isDriftDetected = isDriftDetected,
            intros = normalizedIntros,
            recaps = normalizedRecaps,
            credits = normalizedCredits,
            previews = normalizedPreviews,
            tvNextEpisodeTriggerMs = tvNextTriggerMs
        )
    }

    /**
     * Evaluates which skip/credits overlay button should be visible at [positionMs].
     *
     * - Intro & Recap use a 3-second lead-in: [maxOf(0L, start - 3000L), end).
     * - Movies check EVERY valid credits segment:
     *   - end_ms != null -> SkipCredits (seek to end_ms for post-credits scene)
     *   - end_ms == null -> MovieEndExit (non-intrusive Back / Exit button; never auto-exits)
     * - TV credits are handled separately via [shouldTriggerTvNextEpisode].
     */
    fun evaluateOverlay(
        segments: ProcessedMediaSegments,
        positionMs: Long,
        dismissedSegmentIds: Set<String> = emptySet()
    ): ActiveSkipOverlay? {
        if (positionMs < 0L) return null

        val matchingRecap = segments.recaps.firstOrNull { seg ->
            val windowStart = maxOf(0L, seg.startMs - INTRO_RECAP_LEAD_IN_MS)
            val id = recapId(seg)
            positionMs in windowStart until seg.endMs && id !in dismissedSegmentIds
        }

        val matchingIntro = segments.intros.firstOrNull { seg ->
            val windowStart = maxOf(0L, seg.startMs - INTRO_RECAP_LEAD_IN_MS)
            val id = introId(seg)
            positionMs in windowStart until seg.endMs && id !in dismissedSegmentIds
        }

        if (matchingRecap != null && matchingIntro != null) {
            // If recap and intro lead-in overlap, show Recap until Intro actually begins.
            return if (positionMs < matchingIntro.startMs) {
                ActiveSkipOverlay.SkipRecap(recapId(matchingRecap), matchingRecap.endMs)
            } else {
                ActiveSkipOverlay.SkipIntro(introId(matchingIntro), matchingIntro.endMs)
            }
        }
        if (matchingIntro != null) {
            return ActiveSkipOverlay.SkipIntro(introId(matchingIntro), matchingIntro.endMs)
        }
        if (matchingRecap != null) {
            return ActiveSkipOverlay.SkipRecap(recapId(matchingRecap), matchingRecap.endMs)
        }

        if (!segments.isTvEpisode) {
            for (seg in segments.credits) {
                if (positionMs in seg.startMs until seg.endMs) {
                    if (seg.hasExplicitEnd) {
                        val id = creditsSkipId(seg)
                        if (id !in dismissedSegmentIds) {
                            return ActiveSkipOverlay.SkipCredits(id, seg.endMs)
                        }
                    } else {
                        val id = creditsExitId(seg)
                        if (id !in dismissedSegmentIds) {
                            return ActiveSkipOverlay.MovieEndExit(id)
                        }
                    }
                }
            }
        }

        return null
    }

    /**
     * Returns true when a TV episode has reached its credits/drift Next Episode trigger.
     */
    fun shouldTriggerTvNextEpisode(
        segments: ProcessedMediaSegments,
        positionMs: Long
    ): Boolean {
        val triggerMs = segments.tvNextEpisodeTriggerMs ?: return false
        return segments.isTvEpisode && positionMs >= triggerMs
    }

    private fun introId(seg: NormalizedSegment) = "intro:${seg.startMs}:${seg.endMs}"
    private fun recapId(seg: NormalizedSegment) = "recap:${seg.startMs}:${seg.endMs}"
    private fun creditsSkipId(seg: NormalizedSegment) = "credits_skip:${seg.startMs}:${seg.endMs}"
    private fun creditsExitId(seg: NormalizedSegment) = "credits_exit:${seg.startMs}"
}
