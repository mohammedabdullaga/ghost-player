package com.eliteprime.app.player.sync

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * A single OCR clock observation tied to the monotonic wall-clock time when the frame was captured.
 */
data class ClockObservation(
    val totalSeconds: Int,
    val capturedAtMs: Long,
    val displayText: String
)

/**
 * A verified second-tick transition on a channel (e.g., 34:14 -> 34:15), used both to prove
 * the OCR reading is a live match clock (not a score/wall-clock) and to estimate sub-second phase.
 */
data class VerifiedTick(
    val secondsAfterTick: Int,
    val estimatedTickWallMs: Long,
    val anchorMs: Long // secondsAfterTick * 1000L - estimatedTickWallMs
)

enum class SyncFailureReason {
    NO_PRIMARY_CLOCK,
    NO_COMMENTARY_CLOCK,
    CLOCK_NOT_TICKING,
    OFFSET_TOO_LARGE
}

sealed class SyncCalculationResult {
    data class Success(
        /**
         * Incremental adjustment to pass directly to [LiveAudioInjectorManager.adjustAudioSync]:
         * - Negative (`< 0`): commentary is AHEAD of primary video -> delay commentary.
         * - Positive (`> 0`): commentary is BEHIND primary video -> advance commentary / hold primary.
         */
        val deltaMs: Long,
        val primaryDisplay: String,
        val commentaryDisplay: String,
        val primaryTicks: Int,
        val commentaryTicks: Int,
        val alreadySynced: Boolean
    ) : SyncCalculationResult()

    data class Failure(
        val reason: SyncFailureReason,
        val primaryDisplay: String? = null,
        val commentaryDisplay: String? = null,
        val measuredDeltaMs: Long? = null
    ) : SyncCalculationResult()
}

/**
 * Computes sub-second sync offset from timestamped OCR clock observations of both channels.
 *
 * Math proof:
 * For a channel whose clock ticks to `T` seconds at wall time `t`:
 *   `matchTimeMs(now) = T * 1000 + (now - t) = now + (T * 1000 - t) = now + anchor`
 * Therefore at any shared wall time `now`:
 *   `deltaMs = matchTime_primary(now) - matchTime_commentary(now) = anchor_primary - anchor_commentary`
 * - If Commentary shows 34:18 and Primary shows 34:15 -> `deltaMs = -3000ms` (delay commentary 3s).
 * - If Commentary shows 34:15 and Primary shows 34:18 -> `deltaMs = +3000ms` (advance commentary / hold primary 3s).
 */
object MatchClockSyncCalculator {
    const val ALREADY_SYNCED_THRESHOLD_MS = 250L

    /**
     * Extracts all verified forward ticks (`+1s` or `+2s` matching elapsed wall time) from a channel's samples.
     */
    fun extractVerifiedTicks(observations: List<ClockObservation>): List<VerifiedTick> {
        if (observations.size < 2) return emptyList()
        val sorted = observations.sortedBy { it.capturedAtMs }
        val ticks = mutableListOf<VerifiedTick>()

        for (i in 1 until sorted.size) {
            val prev = sorted[i - 1]
            val curr = sorted[i]
            val deltaSec = curr.totalSeconds - prev.totalSeconds
            val elapsedMs = curr.capturedAtMs - prev.capturedAtMs

            val isValidTick = when (deltaSec) {
                1 -> elapsedMs in 120L..2_200L
                2 -> elapsedMs in 900L..3_200L
                else -> false
            }

            if (isValidTick) {
                // Midpoint between the last sample of T and first sample of T+1 gives the best unbiased tick instant
                val estimatedTickWallMs = if (deltaSec == 1) {
                    (prev.capturedAtMs + curr.capturedAtMs) / 2L
                } else {
                    // For a +2s jump (missed one intermediate second), the latest tick occurred near curr - 125ms
                    curr.capturedAtMs - minOf(150L, elapsedMs / 4L)
                }
                val anchorMs = curr.totalSeconds * 1000L - estimatedTickWallMs
                ticks.add(
                    VerifiedTick(
                        secondsAfterTick = curr.totalSeconds,
                        estimatedTickWallMs = estimatedTickWallMs,
                        anchorMs = anchorMs
                    )
                )
            }
        }
        return ticks
    }

    /**
     * Computes the sync adjustment from collected observations of both channels.
     *
     * By default [maxAllowedOffsetMs] is `null` (unlimited), because live football IPTV streams
     * frequently differ by over 1 minute across broadcasters. Pass a non-null cap only when an
     * explicit upper bound is desired.
     */
    fun calculate(
        primaryObservations: List<ClockObservation>,
        commentaryObservations: List<ClockObservation>,
        maxAllowedOffsetMs: Long? = null
    ): SyncCalculationResult {
        val latestPrimary = primaryObservations.maxByOrNull { it.capturedAtMs }
        val latestCommentary = commentaryObservations.maxByOrNull { it.capturedAtMs }

        if (latestPrimary == null) {
            return SyncCalculationResult.Failure(
                reason = SyncFailureReason.NO_PRIMARY_CLOCK,
                commentaryDisplay = latestCommentary?.displayText
            )
        }
        if (latestCommentary == null) {
            return SyncCalculationResult.Failure(
                reason = SyncFailureReason.NO_COMMENTARY_CLOCK,
                primaryDisplay = latestPrimary.displayText
            )
        }

        val primaryTicks = extractVerifiedTicks(primaryObservations)
        val commentaryTicks = extractVerifiedTicks(commentaryObservations)

        if (primaryTicks.isEmpty() || commentaryTicks.isEmpty()) {
            return SyncCalculationResult.Failure(
                reason = SyncFailureReason.CLOCK_NOT_TICKING,
                primaryDisplay = latestPrimary.displayText,
                commentaryDisplay = latestCommentary.displayText
            )
        }

        val primaryAnchor = medianLong(primaryTicks.map { it.anchorMs })
        val commentaryAnchor = medianLong(commentaryTicks.map { it.anchorMs })

        val rawDeltaMs = primaryAnchor - commentaryAnchor
        // Round to nearest 100ms for clean, crisp adjustments
        val roundedDeltaMs = ((rawDeltaMs / 100.0).roundToLong()) * 100L

        if (maxAllowedOffsetMs != null && abs(roundedDeltaMs) > maxAllowedOffsetMs) {
            return SyncCalculationResult.Failure(
                reason = SyncFailureReason.OFFSET_TOO_LARGE,
                primaryDisplay = latestPrimary.displayText,
                commentaryDisplay = latestCommentary.displayText,
                measuredDeltaMs = roundedDeltaMs
            )
        }

        val alreadySynced = abs(roundedDeltaMs) < ALREADY_SYNCED_THRESHOLD_MS
        return SyncCalculationResult.Success(
            deltaMs = if (alreadySynced) 0L else roundedDeltaMs,
            primaryDisplay = latestPrimary.displayText,
            commentaryDisplay = latestCommentary.displayText,
            primaryTicks = primaryTicks.size,
            commentaryTicks = commentaryTicks.size,
            alreadySynced = alreadySynced
        )
    }

    private fun medianLong(values: List<Long>): Long {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
    }
}
