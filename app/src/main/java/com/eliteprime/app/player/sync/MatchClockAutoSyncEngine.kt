package com.eliteprime.app.player.sync

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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
 * Candidate broadcast scoreboard regions in normalized video surface coordinates (0f..1f).
 *
 * Regions intentionally overlap slightly around the horizontal midpoint (`0.48f..0.52f`) so
 * Top-Center / wide broadcast scorebugs (DAZN, ESPN, UEFA, La Liga, Sky Sports, Nova Sport)
 * are never missed in a center dead zone.
 */
enum class ScoreboardCorner(val label: String, val roi: RectF) {
    TOP_LEFT("TL", RectF(0.0f, 0.0f, 0.52f, 0.26f)),
    BOTTOM_LEFT("BL", RectF(0.0f, 0.74f, 0.52f, 1.0f)),
    TOP_RIGHT("TR", RectF(0.48f, 0.0f, 1.0f, 0.26f)),
    BOTTOM_RIGHT("BR", RectF(0.48f, 0.74f, 1.0f, 1.0f))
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
 * commentary channel (Top-Left priority), verifies live ticking, and computes the sub-second
 * sync delta.
 *
 * Resource guarantees:
 * - ML Kit [TextRecognizer] is instantiated lazily ONLY when [runAutoSync] is called and
 *   always closed in a `finally` block (zero idle memory/CPU overhead).
 * - Captured bitmaps are recycled immediately after each OCR pass.
 * - Supports high-contrast retry for translucent/yellow/low-contrast scoreboards and automatic
 *   Amlogic/TV hardware-overlay blank-frame recovery via [onPrimarySurfaceBlank].
 */
class MatchClockAutoSyncEngine {
    companion object {
        private const val TAG = "MatchClockAutoSync"
        private const val MAX_SCAN_DURATION_MS = 8_500L
        private const val SAMPLE_INTERVAL_MS = 280L

        // Generous timeout for ML Kit cold-start on lower-power Android TV CPUs (e.g. Amlogic S4)
        private const val OCR_FIRST_PASS_TIMEOUT_MS = 2_500L
        private const val OCR_STEADY_TIMEOUT_MS = 1_100L

        // High enough to keep 1080p/4K broadcast clock digits >= 22px tall for reliable ML Kit OCR
        private const val DISCOVERY_MAX_W = 768
        private const val DISCOVERY_MAX_H = 320
        private const val LOCKED_MAX_W = 480
        private const val LOCKED_MAX_H = 220

        private val PRIMARY_DEFAULT_CORNERS = listOf(
            ScoreboardCorner.TOP_LEFT,
            ScoreboardCorner.BOTTOM_LEFT,
            ScoreboardCorner.TOP_RIGHT,
            ScoreboardCorner.BOTTOM_RIGHT
        )

        // All 4 corners scanned with Top-Left at #1 priority (covers 75%+ top-left + bottom/right alternative broadcasts)
        private val COMMENTARY_DEFAULT_CORNERS = listOf(
            ScoreboardCorner.TOP_LEFT,
            ScoreboardCorner.BOTTOM_LEFT,
            ScoreboardCorner.BOTTOM_RIGHT,
            ScoreboardCorner.TOP_RIGHT
        )
    }

    // In-memory hints so repeat scans / 5-min silent checks lock onto the scoreboard on frame 1
    @Volatile
    private var lastPrimaryCorner: ScoreboardCorner? = null
    @Volatile
    private var lastCommentaryCorner: ScoreboardCorner? = null

    private data class ChannelTracker(
        var discoveredCorner: ScoreboardCorner? = null,
        var lockedRoi: RectF? = null,
        var consecutiveMisses: Int = 0,
        var discoveryDiagnosticLogs: Int = 0,
        val observations: MutableList<ClockObservation> = mutableListOf()
    )

    /**
     * Executes an on-demand 2.5–8.5 second clock discovery & tick-tracking burst on both channels.
     *
     * @param onPrimarySurfaceBlank Optional recovery hook invoked ONCE if the primary SurfaceView
     *   returns pure-black frames across all PixelCopy strategies (e.g., Amlogic HW video overlay).
     *   Returns `true` if a TextureView fallback was activated and the scan should continue.
     */
    suspend fun runAutoSync(
        capturePrimary: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?,
        captureCommentary: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?,
        onPrimarySurfaceBlank: (suspend () -> Boolean)? = null,
        onProgress: (AutoSyncProgress) -> Unit = {}
    ): SyncCalculationResult = withContext(Dispatchers.Default) {
        VideoSurfaceFrameCapturer.resetSessionHints()
        val (copyThread, copyHandler) = VideoSurfaceFrameCapturer.createCopyThread()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

        val primaryTracker = ChannelTracker()
        val commentaryTracker = ChannelTracker()

        val primaryCornerOrder = buildPrimaryCornerOrder()
        val commentaryCornerOrder = buildCommentaryCornerOrder()
        var startElapsedMs = SystemClock.elapsedRealtime()
        var ocrWarmupDone = false
        var attemptedSurfaceFallback = false

        try {
            while (coroutineContext.isActive) {
                val loopStartMs = SystemClock.elapsedRealtime()
                val elapsedTotalMs = loopStartMs - startElapsedMs
                if (elapsedTotalMs >= MAX_SCAN_DURATION_MS) break

                val ocrTimeoutMs = if (ocrWarmupDone) OCR_STEADY_TIMEOUT_MS else OCR_FIRST_PASS_TIMEOUT_MS

                // 1. Sample Primary (foreign) channel with multi-corner discovery + tight ROI lock
                val primaryGotAnyBitmap = sampleChannel(
                    channelName = "Primary",
                    tracker = primaryTracker,
                    cornerOrder = primaryCornerOrder,
                    recognizer = recognizer,
                    copyHandler = copyHandler,
                    ocrTimeoutMs = ocrTimeoutMs,
                    capture = capturePrimary
                )
                if (primaryGotAnyBitmap) ocrWarmupDone = true

                // If primary SurfaceView returned pure-black frames (e.g., Amlogic S4 HW overlay plane),
                // invoke the self-healing TextureView fallback once and reset the scan timer cleanly.
                if (!primaryGotAnyBitmap &&
                    !attemptedSurfaceFallback &&
                    primaryTracker.observations.isEmpty() &&
                    VideoSurfaceFrameCapturer.lastSurfaceCaptureReturnedBlank &&
                    onPrimarySurfaceBlank != null
                ) {
                    attemptedSurfaceFallback = true
                    Log.w(TAG, "Primary SurfaceView returned blank frames; activating TextureView sync fallback")
                    val switched = onPrimarySurfaceBlank.invoke()
                    if (switched) {
                        VideoSurfaceFrameCapturer.resetSessionHints()
                        startElapsedMs = SystemClock.elapsedRealtime()
                        continue
                    }
                }

                // 2. Sample Commentary channel with Top-Left #1 priority across all 4 corners + tight ROI lock
                val commentaryGotAnyBitmap = sampleChannel(
                    channelName = "Commentary",
                    tracker = commentaryTracker,
                    cornerOrder = commentaryCornerOrder,
                    recognizer = recognizer,
                    copyHandler = copyHandler,
                    ocrTimeoutMs = if (ocrWarmupDone) OCR_STEADY_TIMEOUT_MS else OCR_FIRST_PASS_TIMEOUT_MS,
                    capture = captureCommentary
                )
                if (commentaryGotAnyBitmap) ocrWarmupDone = true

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

                // Remember scoreboard corners for fast repeat & 5-min silent scans
                primaryTracker.discoveredCorner?.let { lastPrimaryCorner = it }
                commentaryTracker.discoveredCorner?.let { lastCommentaryCorner = it }

                // Early exit once both channels have strong tick confirmation (~2.2-3.2s typical!)
                val hasStrongLock = pTicks >= 2 && cTicks >= 2
                val hasAcceptableLock = pTicks >= 1 && cTicks >= 1 && elapsedTotalMs >= 2_800L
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

    fun getCornerHint(): ScoreboardCorner? = lastPrimaryCorner

    fun setCornerHint(corner: ScoreboardCorner?) {
        lastPrimaryCorner = corner
    }

    fun clearCornerHint() {
        lastPrimaryCorner = null
        lastCommentaryCorner = null
    }

    private fun buildPrimaryCornerOrder(): List<ScoreboardCorner> {
        val hint = lastPrimaryCorner ?: return PRIMARY_DEFAULT_CORNERS
        return listOf(hint) + PRIMARY_DEFAULT_CORNERS.filter { it != hint }
    }

    private fun buildCommentaryCornerOrder(): List<ScoreboardCorner> {
        val hint = lastCommentaryCorner ?: return COMMENTARY_DEFAULT_CORNERS
        return listOf(hint) + COMMENTARY_DEFAULT_CORNERS.filter { it != hint }
    }

    /**
     * Returns `true` if at least one non-null bitmap was captured during this sampling cycle.
     */
    private suspend fun sampleChannel(
        channelName: String,
        tracker: ChannelTracker,
        cornerOrder: List<ScoreboardCorner>,
        recognizer: TextRecognizer,
        copyHandler: Handler,
        ocrTimeoutMs: Long,
        capture: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?
    ): Boolean {
        // Fast path: if we already locked onto the clock's tight ROI or corner, scan ONLY that patch!
        val currentRoi = tracker.lockedRoi ?: tracker.discoveredCorner?.roi
        if (currentRoi != null) {
            val isLocked = tracker.lockedRoi != null
            val maxW = if (isLocked) LOCKED_MAX_W else DISCOVERY_MAX_W
            val maxH = if (isLocked) LOCKED_MAX_H else DISCOVERY_MAX_H
            val outcome = captureAndRecognize(
                channelName = channelName,
                regionTag = if (isLocked) "LOCKED" else tracker.discoveredCorner?.label ?: "ROI",
                roi = currentRoi,
                maxW = maxW,
                maxH = maxH,
                recognizer = recognizer,
                copyHandler = copyHandler,
                ocrTimeoutMs = ocrTimeoutMs,
                allowContrastRetry = !isLocked || tracker.consecutiveMisses >= 1,
                logDiagnostics = false,
                capture = capture
            )
            if (outcome.reading != null) {
                tracker.consecutiveMisses = 0
                tracker.observations.add(outcome.reading.observation)
                if (!isLocked && outcome.reading.lockedRoi != null) {
                    tracker.lockedRoi = outcome.reading.lockedRoi
                }
                return outcome.hadBitmap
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
                return outcome.hadBitmap
            }
        }

        // Discovery cascade: test candidate corners in priority order until we locate the match clock
        var anyBitmap = false
        val shouldLog = tracker.discoveryDiagnosticLogs < 2
        if (shouldLog) tracker.discoveryDiagnosticLogs++

        for (corner in cornerOrder) {
            if (!coroutineContext.isActive) return anyBitmap
            val outcome = captureAndRecognize(
                channelName = channelName,
                regionTag = corner.label,
                roi = corner.roi,
                maxW = DISCOVERY_MAX_W,
                maxH = DISCOVERY_MAX_H,
                recognizer = recognizer,
                copyHandler = copyHandler,
                ocrTimeoutMs = ocrTimeoutMs,
                allowContrastRetry = true,
                logDiagnostics = shouldLog,
                capture = capture
            )
            if (outcome.hadBitmap) anyBitmap = true
            if (outcome.reading != null) {
                tracker.discoveredCorner = corner
                tracker.lockedRoi = outcome.reading.lockedRoi
                tracker.consecutiveMisses = 0
                tracker.observations.add(outcome.reading.observation)
                Log.i(TAG, "$channelName clock discovered in ${corner.name}: ${outcome.reading.observation.displayText}")
                return true
            }
        }
        return anyBitmap
    }

    private data class CaptureRecognitionResult(
        val observation: ClockObservation,
        val lockedRoi: RectF?
    )

    private data class CaptureAttemptOutcome(
        val hadBitmap: Boolean,
        val reading: CaptureRecognitionResult?
    )

    private suspend fun captureAndRecognize(
        channelName: String,
        regionTag: String,
        roi: RectF,
        maxW: Int,
        maxH: Int,
        recognizer: TextRecognizer,
        copyHandler: Handler,
        ocrTimeoutMs: Long,
        allowContrastRetry: Boolean,
        logDiagnostics: Boolean,
        capture: suspend (roi: RectF, maxW: Int, maxH: Int, copyHandler: Handler) -> Bitmap?
    ): CaptureAttemptOutcome {
        val capturedAtMs = SystemClock.elapsedRealtime()
        val bitmap = capture(roi, maxW, maxH, copyHandler) ?: return CaptureAttemptOutcome(false, null)

        return try {
            val bmpW = bitmap.width
            val bmpH = bitmap.height
            if (bmpW <= 0 || bmpH <= 0) return CaptureAttemptOutcome(false, null)

            // Pass 1: Direct ML Kit OCR on original captured bitmap
            val rawParsed = runOcrPass(bitmap, recognizer, ocrTimeoutMs, logDiagnostics, "$channelName/$regionTag")
            val parsed = rawParsed ?: if (allowContrastRetry) {
                // Pass 2: High-contrast grayscale enhancement for yellow/translucent/low-contrast scorebugs
                val enhanced = createHighContrastBitmap(bitmap)
                try {
                    runOcrPass(enhanced, recognizer, ocrTimeoutMs, false, "$channelName/$regionTag-HC")
                } finally {
                    if (!enhanced.isRecycled) enhanced.recycle()
                }
            } else {
                null
            }

            if (parsed == null) {
                return CaptureAttemptOutcome(true, null)
            }

            val lockedRoi = parsed.bounds?.let { bounds ->
                computeTightLockedRoi(roi, bounds, bmpW, bmpH)
            }

            CaptureAttemptOutcome(
                hadBitmap = true,
                reading = CaptureRecognitionResult(
                    observation = ClockObservation(
                        totalSeconds = parsed.totalSeconds,
                        capturedAtMs = capturedAtMs,
                        displayText = parsed.displayText
                    ),
                    lockedRoi = lockedRoi
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "OCR pass error ($channelName/$regionTag): ${e.message}")
            CaptureAttemptOutcome(true, null)
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    private suspend fun runOcrPass(
        bitmap: Bitmap,
        recognizer: TextRecognizer,
        timeoutMs: Long,
        logDiagnostics: Boolean,
        tag: String
    ): ParsedMatchClock? {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText: Text = withTimeoutOrNull(timeoutMs) {
            recognizer.process(image).await()
        } ?: run {
            Log.w(TAG, "ML Kit OCR timed out after ${timeoutMs}ms on $tag (${bitmap.width}x${bitmap.height})")
            return null
        }

        val fragments = extractFragments(visionText)
        val parsed = MatchClockParser.parseBestClock(fragments)
        if (logDiagnostics && parsed == null) {
            val preview = visionText.text.replace("\n", " | ").take(120)
            Log.d(TAG, "OCR miss on $tag (${bitmap.width}x${bitmap.height}): raw='$preview'")
        }
        return parsed
    }

    /**
     * Generates a grayscale high-contrast copy of the scoreboard patch to make low-contrast
     * broadcast overlays (e.g. white text on bright yellow/cyan/translucent bars) crisp for OCR.
     */
    private fun createHighContrastBitmap(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val gray = ColorMatrix().apply { setSaturation(0f) }
        val contrast = 1.65f
        val translate = (-0.5f * contrast + 0.5f) * 255f
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        gray.postConcat(contrastMatrix)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(gray)
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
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
        val padX = maxOf(0.06f, boxW * 0.70f)
        val padY = maxOf(0.045f, boxH * 0.75f)

        var left = (normLeft - padX).coerceIn(0f, 1f)
        var right = (normRight + padX).coerceIn(0f, 1f)
        var top = (normTop - padY).coerceIn(0f, 1f)
        var bottom = (normBottom + padY).coerceIn(0f, 1f)

        // Enforce a safe minimum crop window so ML Kit always has enough context around the digits
        val minW = 0.18f
        val minH = 0.12f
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
