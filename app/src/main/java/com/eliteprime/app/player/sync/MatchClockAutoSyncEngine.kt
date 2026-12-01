package com.eliteprime.app.player.sync

import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext

/**
 * Candidate broadcast scoreboard corners in normalized video surface coordinates (0f..1f).
 *
 * Foreign broadcasts place the match clock in Top-Left, Bottom-Left, or Top-Right (occasionally
 * Bottom-Right), whereas Arabic commentary feeds (beIN / STARZPLAY) are almost always Top-Left.
 * Because PixelCopy reads directly from the primary SurfaceView buffer, Bottom-Left and
 * Bottom-Right remain cleanly readable even while the Studio overlay sits at the bottom of the screen.
 */
enum class ScoreboardCorner(val label: String, val roi: RectF) {
    TOP_LEFT("TL", RectF(0.0f, 0.0f, 0.44f, 0.24f)),
    BOTTOM_LEFT("BL", RectF(0.0f, 0.76f, 0.44f, 1.0f)),
    TOP_RIGHT("TR", RectF(0.56f, 0.0f, 1.0f, 0.24f)),
    BOTTOM_RIGHT("BR", RectF(0.56f, 0.76f, 1.0f, 1.0f))
}

data class AutoSyncProgress(
    val primaryClock: String? = null,
    val primaryCorner: ScoreboardCorner? = null,
    val commentaryClock: String? = null,
    val primaryTicks: Int = 0,
    val commentaryTicks: Int = 0
)

/**
 * Lightweight, strictly on-demand ML Kit OCR coordinator that reads the live match clock
 * from both the primary video channel (with automatic multi-corner discovery) and the
 * commentary preview channel (fixed Top-Left priority), verifies live ticking, and
 * computes the sub-second sync delta.
 *
 * Resource guarantees:
 * - ML Kit [TextRecognizer] is instantiated lazily ONLY when [runAutoSync] is called and
 *   always closed in a `finally` block (zero idle memory/CPU overhead).
 * - Only tiny corner/locked bitmaps (<= 384x144, then <= 220x88 once locked) are copied
 *   and recycled immediately after each OCR pass.
 * - Never runs in the background; terminates in ~2.2-5.0s or immediately on cancellation.
 */
class MatchClockAutoSyncEngine {
    companion object {
        private const val TAG = "MatchClockAutoSync"
        private const val MAX_SCAN_DURATION_MS = 5_200L
        private const val SAMPLE_INTERVAL_MS = 260L
        private const val OCR_TIMEOUT_MS = 500L

        private const val DISCOVERY_MAX_W = 384
        private const val DISCOVERY_MAX_H = 144
        private const val LOCKED_MAX_W = 224
        private const val LOCKED_MAX_H = 96

        private val PRIMARY_DEFAULT_CORNERS = listOf(
            ScoreboardCorner.TOP_LEFT,
            ScoreboardCorner.BOTTOM_LEFT,
            ScoreboardCorner.TOP_RIGHT,
            ScoreboardCorner.BOTTOM_RIGHT
        )

        // beIN & STARZPLAY are consistently Top-Left; keep Top-Right only as a fast safety fallback
        private val COMMENTARY_CORNERS = listOf(
            ScoreboardCorner.TOP_LEFT,
            ScoreboardCorner.TOP_RIGHT
        )
    }

    // In-memory hint so repeat scans on the same foreign channel lock onto its corner on frame 1
    @Volatile
    private var lastPrimaryCorner: ScoreboardCorner? = null

    private data class ChannelTracker(
        var discoveredCorner: ScoreboardCorner? = null,
        var lockedRoi: RectF? = null,
        var consecutiveMisses: Int = 0,
        val observations: MutableList<ClockObservation> = mutableListOf()
    )

    /**
     * Executes an on-demand 2-5 second clock discovery & tick-tracking burst on both channels.
     */
    suspend fun runAutoSync(
        capturePrimary: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?,
        captureCommentary: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?,
        onProgress: (AutoSyncProgress) -> Unit = {}
    ): SyncCalculationResult = withContext(Dispatchers.Default) {
        val (copyThread, copyHandler) = VideoSurfaceFrameCapturer.createCopyThread()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        val primaryTracker = ChannelTracker()
        val commentaryTracker = ChannelTracker()

        val primaryCornerOrder = buildPrimaryCornerOrder()
        val startElapsedMs = SystemClock.elapsedRealtime()

        try {
            while (coroutineContext.isActive) {
                val loopStartMs = SystemClock.elapsedRealtime()
                val elapsedTotalMs = loopStartMs - startElapsedMs
                if (elapsedTotalMs >= MAX_SCAN_DURATION_MS) break

                // 1. Sample Primary (foreign) channel with multi-corner discovery + tight ROI lock
                sampleChannel(
                    channelName = "Primary",
                    tracker = primaryTracker,
                    cornerOrder = primaryCornerOrder,
                    recognizer = recognizer,
                    copyHandler = copyHandler,
                    capture = capturePrimary
                )

                // 2. Sample Commentary (beIN/STARZPLAY) channel with Top-Left priority + tight ROI lock
                sampleChannel(
                    channelName = "Commentary",
                    tracker = commentaryTracker,
                    cornerOrder = COMMENTARY_CORNERS,
                    recognizer = recognizer,
                    copyHandler = copyHandler,
                    capture = captureCommentary
                )

                val pTicks = MatchClockSyncCalculator.extractVerifiedTicks(primaryTracker.observations).size
                val cTicks = MatchClockSyncCalculator.extractVerifiedTicks(commentaryTracker.observations).size

                onProgress(
                    AutoSyncProgress(
                        primaryClock = primaryTracker.observations.lastOrNull()?.displayText,
                        primaryCorner = primaryTracker.discoveredCorner,
                        commentaryClock = commentaryTracker.observations.lastOrNull()?.displayText,
                        primaryTicks = pTicks,
                        commentaryTicks = cTicks
                    )
                )

                // Remember foreign channel's scoreboard corner for fast repeat scans
                primaryTracker.discoveredCorner?.let { lastPrimaryCorner = it }

                // Early exit once both channels have strong tick confirmation (~2.2-2.8s typical!)
                val hasStrongLock = pTicks >= 2 && cTicks >= 2
                val hasAcceptableLock = pTicks >= 1 && cTicks >= 1 && elapsedTotalMs >= 2_600L
                if (hasStrongLock || hasAcceptableLock) {
                    Log.i(TAG, "Early exit at ${elapsedTotalMs}ms (primaryTicks=$pTicks, commentaryTicks=$cTicks)")
                    break
                }

                val loopElapsed = SystemClock.elapsedRealtime() - loopStartMs
                val sleepMs = (SAMPLE_INTERVAL_MS - loopElapsed).coerceAtLeast(40L)
                delay(sleepMs)
            }

            val result = MatchClockSyncCalculator.calculate(
                primaryObservations = primaryTracker.observations,
                commentaryObservations = commentaryTracker.observations
            )
            Log.i(
                TAG,
                "AutoSync finished in ${SystemClock.elapsedRealtime() - startElapsedMs}ms -> $result " +
                    "(primaryCorner=${primaryTracker.discoveredCorner}, primarySamples=${primaryTracker.observations.size}, " +
                    "commentarySamples=${commentaryTracker.observations.size})"
            )
            result
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "AutoSync failed with unexpected error", e)
            FirebaseCrashlytics.getInstance().apply {
                log("MatchClockAutoSyncEngine error: ${e.message}")
                recordException(e)
            }
            SyncCalculationResult.Failure(SyncFailureReason.NO_PRIMARY_CLOCK)
        } finally {
            runCatching { recognizer.close() }
            runCatching { copyThread.quitSafely() }
        }
    }

    fun clearCornerHint() {
        lastPrimaryCorner = null
    }

    private fun buildPrimaryCornerOrder(): List<ScoreboardCorner> {
        val hint = lastPrimaryCorner ?: return PRIMARY_DEFAULT_CORNERS
        return listOf(hint) + PRIMARY_DEFAULT_CORNERS.filter { it != hint }
    }

    private suspend fun sampleChannel(
        channelName: String,
        tracker: ChannelTracker,
        cornerOrder: List<ScoreboardCorner>,
        recognizer: TextRecognizer,
        copyHandler: Handler,
        capture: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?
    ) {
        // Fast path: if we already locked onto the clock's tight ROI or corner, scan ONLY that small patch!
        val currentRoi = tracker.lockedRoi ?: tracker.discoveredCorner?.roi
        if (currentRoi != null) {
            val isLocked = tracker.lockedRoi != null
            val maxW = if (isLocked) LOCKED_MAX_W else DISCOVERY_MAX_W
            val maxH = if (isLocked) LOCKED_MAX_H else DISCOVERY_MAX_H
            val reading = captureAndRecognize(currentRoi, maxW, maxH, recognizer, copyHandler, capture)
            if (reading != null) {
                tracker.consecutiveMisses = 0
                tracker.observations.add(reading.observation)
                if (!isLocked && reading.lockedRoi != null) {
                    tracker.lockedRoi = reading.lockedRoi
                }
                return
            } else {
                tracker.consecutiveMisses++
                if (isLocked && tracker.consecutiveMisses >= 2) {
                    // Scoreboard may have shifted slightly (e.g. card/goal graphic); widen back to corner
                    tracker.lockedRoi = null
                    tracker.consecutiveMisses = 0
                } else if (!isLocked && tracker.consecutiveMisses >= 2) {
                    // Corner lost clock; re-enable full corner cascade on next cycle
                    tracker.discoveredCorner = null
                    tracker.consecutiveMisses = 0
                }
                return
            }
        }

        // Discovery cascade: test candidate corners in priority order until we locate the match clock
        for (corner in cornerOrder) {
            if (!coroutineContext.isActive) return
            val reading = captureAndRecognize(
                roi = corner.roi,
                maxW = DISCOVERY_MAX_W,
                maxH = DISCOVERY_MAX_H,
                recognizer = recognizer,
                copyHandler = copyHandler,
                capture = capture
            )
            if (reading != null) {
                tracker.discoveredCorner = corner
                tracker.lockedRoi = reading.lockedRoi
                tracker.consecutiveMisses = 0
                tracker.observations.add(reading.observation)
                Log.d(TAG, "$channelName clock discovered in ${corner.name}: ${reading.observation.displayText}")
                return
            }
        }
    }

    private data class CaptureRecognitionResult(
        val observation: ClockObservation,
        val lockedRoi: RectF?
    )

    private suspend fun captureAndRecognize(
        roi: RectF,
        maxW: Int,
        maxH: Int,
        recognizer: TextRecognizer,
        copyHandler: Handler,
        capture: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?
    ): CaptureRecognitionResult? {
        val capturedAtMs = SystemClock.elapsedRealtime()
        val bitmap = capture(roi, maxW, maxH, copyHandler) ?: return null

        return try {
            val bmpW = bitmap.width
            val bmpH = bitmap.height
            if (bmpW <= 0 || bmpH <= 0) return null

            val image = InputImage.fromBitmap(bitmap, 0)
            val visionText: Text = withTimeoutOrNull(OCR_TIMEOUT_MS) {
                recognizer.process(image).await()
            } ?: return null

            val fragments = extractFragments(visionText)
            val parsed = MatchClockParser.parseBestClock(fragments) ?: return null

            val lockedRoi = parsed.bounds?.let { bounds ->
                computeTightLockedRoi(roi, bounds, bmpW, bmpH)
            }

            CaptureRecognitionResult(
                observation = ClockObservation(
                    totalSeconds = parsed.totalSeconds,
                    capturedAtMs = capturedAtMs,
                    displayText = parsed.displayText
                ),
                lockedRoi = lockedRoi
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "OCR pass error: ${e.message}")
            null
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private fun extractFragments(visionText: Text): List<OcrTextFragment> {
        val result = mutableListOf<OcrTextFragment>()
        for (block in visionText.textBlocks) {
            for (line in block.lines) {
                val lineBox = line.boundingBox?.let { OcrBounds(it.left, it.top, it.right, it.bottom) }
                // Prefer individual element bounds if an element contains the clock, else line text
                for (element in line.elements) {
                    val elBox = element.boundingBox?.let { OcrBounds(it.left, it.top, it.right, it.bottom) }
                    result.add(OcrTextFragment(element.text, elBox ?: lineBox))
                }
                result.add(OcrTextFragment(line.text, lineBox))
            }
        }
        return result
    }

    private fun computeTightLockedRoi(
        parentRoi: RectF,
        bounds: OcrBounds,
        bmpW: Int,
        bmpH: Int
    ): RectF? {
        if (bmpW <= 0 || bmpH <= 0) return null
        val parentW = parentRoi.width()
        val parentH = parentRoi.height()

        val normLeft = parentRoi.left + (bounds.left.toFloat() / bmpW) * parentW
        val normTop = parentRoi.top + (bounds.top.toFloat() / bmpH) * parentH
        val normRight = parentRoi.left + (bounds.right.toFloat() / bmpW) * parentW
        val normBottom = parentRoi.top + (bounds.bottom.toFloat() / bmpH) * parentH

        val boxW = (normRight - normLeft).coerceAtLeast(0.02f)
        val boxH = (normBottom - normTop).coerceAtLeast(0.02f)

        // Add generous padding so split stoppage clocks (+02:15) or minor scoreboard shifts stay inside
        val padX = maxOf(0.055f, boxW * 0.65f)
        val padY = maxOf(0.04f, boxH * 0.70f)

        var left = (normLeft - padX).coerceIn(0f, 1f)
        var right = (normRight + padX).coerceIn(0f, 1f)
        var top = (normTop - padY).coerceIn(0f, 1f)
        var bottom = (normBottom + padY).coerceIn(0f, 1f)

        // Enforce a safe minimum crop window so ML Kit always has enough context around the digits
        val minW = 0.16f
        val minH = 0.10f
        if (right - left < minW) {
            val center = (left + right) / 2f
            left = (center - minW / 2f).coerceIn(0f, 1f - minW)
            right = (left + minW).coerceAtMost(1f)
        }
        if (bottom - top < minH) {
            val center = (top + bottom) / 2f
            top = (center - minH / 2f).coerceIn(0f, 1f - minH)
            bottom = (top + minH).coerceAtMost(1f)
        }

        return RectF(left, top, right, bottom)
    }
}
