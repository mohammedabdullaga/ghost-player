package com.eliteprime.app.player.sync

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Lightweight, zero-extra-decoder frame capturer for both SurfaceView (Primary 4K/HD player)
 * and TextureView (Commentary PiP preview / silent sync capture / TV overlay fallback).
 *
 * Includes multi-strategy capture with blank-frame detection:
 * 1. Direct SurfaceView PixelCopy(srcRect) on API 26+ (fastest, zero full-screen copy).
 * 2. Full SurfaceView PixelCopy + crop fallback (handles driver srcRect bugs on TV SoCs).
 * 3. Activity Window PixelCopy fallback (captures SurfaceFlinger output when direct SurfaceView copy fails).
 * 4. Reports [lastSurfaceCaptureReturnedBlank] when all SurfaceView strategies return pure black
 *    (e.g., Amlogic hardware video plane overlays), allowing the sync manager to seamlessly
 *    switch to TextureView for crisp frame capture.
 */
@OptIn(UnstableApi::class)
object VideoSurfaceFrameCapturer {
    private const val TAG = "VideoFrameCapturer"
    private const val PIXEL_COPY_TIMEOUT_MS = 650L
    private const val TEXTURE_CAPTURE_WIDTH = 960
    private const val TEXTURE_CAPTURE_HEIGHT = 540
    private const val FULL_SURFACE_FALLBACK_WIDTH = 1280
    private const val FULL_SURFACE_FALLBACK_HEIGHT = 720
    private const val MIN_OCR_BITMAP_HEIGHT = 160

    private enum class SurfaceCopyStrategy {
        SURFACE_RECT,
        SURFACE_FULL,
        WINDOW_RECT
    }

    @Volatile
    private var preferredSurfaceStrategy: SurfaceCopyStrategy = SurfaceCopyStrategy.SURFACE_RECT

    /**
     * Set to `true` when a valid attached SurfaceView returned pure-black frames across all
     * PixelCopy strategies (common on Amlogic/Rockchip/MediaTek hardware video overlay planes).
     */
    @Volatile
    var lastSurfaceCaptureReturnedBlank: Boolean = false
        private set

    fun resetSessionHints() {
        preferredSurfaceStrategy = SurfaceCopyStrategy.SURFACE_RECT
        lastSurfaceCaptureReturnedBlank = false
    }

    /**
     * Captures only [normalizedRect] (0f..1f in both axes) from the video surface hosted inside
     * [renderView], preserving crisp digit resolution for ML Kit OCR within [maxWidth] x [maxHeight].
     */
    suspend fun captureRegion(
        renderView: View?,
        normalizedRect: RectF,
        maxWidth: Int = 768,
        maxHeight: Int = 320,
        copyHandler: Handler? = null
    ): Bitmap? {
        if (renderView == null) return null

        val surfaceCandidate = findVideoSurface(renderView)
        if (surfaceCandidate == null) {
            Log.w(TAG, "No SurfaceView or TextureView found inside ${renderView.javaClass.simpleName}")
            return null
        }

        return when (surfaceCandidate) {
            is TextureView -> {
                lastSurfaceCaptureReturnedBlank = false
                captureFromTextureView(surfaceCandidate, normalizedRect, maxWidth, maxHeight)
            }
            is SurfaceView -> {
                captureFromSurfaceView(surfaceCandidate, normalizedRect, maxWidth, maxHeight, copyHandler)
            }
            else -> null
        }
    }

    /**
     * Creates a dedicated background HandlerThread for PixelCopy callbacks so frame copying
     * never blocks the Main UI thread during an Auto Sync burst.
     */
    fun createCopyThread(): Pair<HandlerThread, Handler> {
        val thread = HandlerThread("MlSyncPixelCopy").apply { start() }
        return thread to Handler(thread.looper)
    }

    private fun findVideoSurface(view: View): View? {
        if (view is PlayerView) {
            val inner = view.videoSurfaceView
            if (inner is SurfaceView || inner is TextureView) {
                return inner
            }
        }
        if (view is SurfaceView || view is TextureView) {
            return view
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findVideoSurface(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    private suspend fun captureFromTextureView(
        textureView: TextureView,
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        val fullBitmap = withContext(Dispatchers.Main.immediate) {
            if (!textureView.isAvailable || textureView.width <= 0 || textureView.height <= 0) {
                return@withContext null
            }
            try {
                // Capture directly from SurfaceTexture at crisp 960x540 (ignores parent zoom/alpha)
                textureView.getBitmap(TEXTURE_CAPTURE_WIDTH, TEXTURE_CAPTURE_HEIGHT)
            } catch (e: Exception) {
                Log.w(TAG, "TextureView.getBitmap failed: ${e.message}")
                null
            }
        } ?: return null

        return withContext(Dispatchers.Default) {
            try {
                if (isBitmapBlank(fullBitmap)) {
                    Log.w(TAG, "TextureView.getBitmap returned blank/black frame")
                    return@withContext null
                }
                cropAndScale(fullBitmap, normalizedRect, maxWidth, maxHeight)
            } finally {
                if (!fullBitmap.isRecycled) {
                    fullBitmap.recycle()
                }
            }
        }
    }

    private suspend fun captureFromSurfaceView(
        surfaceView: SurfaceView,
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int,
        copyHandler: Handler?
    ): Bitmap? {
        data class SurfaceSnapshot(
            val viewW: Int,
            val viewH: Int,
            val valid: Boolean,
            val locX: Int,
            val locY: Int,
            val activity: Activity?
        )

        val snap = withContext(Dispatchers.Main.immediate) {
            val valid = surfaceView.isAttachedToWindow &&
                surfaceView.width > 0 &&
                surfaceView.height > 0 &&
                surfaceView.holder?.surface?.isValid == true
            val loc = IntArray(2)
            if (valid) {
                surfaceView.getLocationInWindow(loc)
            }
            SurfaceSnapshot(
                viewW = surfaceView.width,
                viewH = surfaceView.height,
                valid = valid,
                locX = loc[0],
                locY = loc[1],
                activity = findActivity(surfaceView.context)
            )
        }
        if (!snap.valid) return null

        val ownThread = if (copyHandler == null) createCopyThread() else null
        val handler = copyHandler ?: ownThread!!.second

        return try {
            val orderedStrategies = buildList {
                add(preferredSurfaceStrategy)
                for (s in SurfaceCopyStrategy.entries) {
                    if (s != preferredSurfaceStrategy) add(s)
                }
            }

            var sawBlankFrame = false
            for (strategy in orderedStrategies) {
                val bmp = when (strategy) {
                    SurfaceCopyStrategy.SURFACE_RECT -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            copySurfaceSubRect(surfaceView, snap.viewW, snap.viewH, normalizedRect, maxWidth, maxHeight, handler)
                        } else {
                            null
                        }
                    }
                    SurfaceCopyStrategy.SURFACE_FULL -> {
                        copySurfaceFullAndCrop(surfaceView, normalizedRect, maxWidth, maxHeight, handler)
                    }
                    SurfaceCopyStrategy.WINDOW_RECT -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && snap.activity?.window != null) {
                            copyWindowSubRect(
                                activity = snap.activity,
                                locX = snap.locX,
                                locY = snap.locY,
                                viewW = snap.viewW,
                                viewH = snap.viewH,
                                normalizedRect = normalizedRect,
                                maxWidth = maxWidth,
                                maxHeight = maxHeight,
                                handler = handler
                            )
                        } else {
                            null
                        }
                    }
                }

                if (bmp != null) {
                    val blank = withContext(Dispatchers.Default) { isBitmapBlank(bmp) }
                    if (!blank) {
                        if (preferredSurfaceStrategy != strategy) {
                            Log.i(TAG, "Switched SurfaceView capture strategy to $strategy (${bmp.width}x${bmp.height})")
                            preferredSurfaceStrategy = strategy
                        }
                        lastSurfaceCaptureReturnedBlank = false
                        return bmp
                    } else {
                        sawBlankFrame = true
                        Log.w(TAG, "SurfaceView capture strategy $strategy returned pure-black frame")
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }

            lastSurfaceCaptureReturnedBlank = true
            Log.w(TAG, "All SurfaceView PixelCopy strategies failed or returned blank (sawBlank=$sawBlankFrame)")
            null
        } finally {
            ownThread?.first?.quitSafely()
        }
    }

    private suspend fun copySurfaceSubRect(
        surfaceView: SurfaceView,
        viewW: Int,
        viewH: Int,
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int,
        handler: Handler
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val srcRect = normalizedToPixelRect(normalizedRect, viewW, viewH) ?: return null
        val (dstW, dstH) = computeTargetSize(srcRect.width(), srcRect.height(), maxWidth, maxHeight)
        val destBitmap = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)

        val result = withTimeoutOrNull(PIXEL_COPY_TIMEOUT_MS) {
            suspendCancellableCoroutine<Int> { cont ->
                try {
                    PixelCopy.request(
                        surfaceView,
                        srcRect,
                        destBitmap,
                        { copyResult ->
                            if (cont.isActive) cont.resume(copyResult)
                        },
                        handler
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "PixelCopy(srcRect) threw: ${e.message}")
                    if (cont.isActive) cont.resume(PixelCopy.ERROR_UNKNOWN)
                }
            }
        }

        return if (result == PixelCopy.SUCCESS) {
            destBitmap
        } else {
            if (!destBitmap.isRecycled) destBitmap.recycle()
            Log.w(TAG, "PixelCopy(srcRect) failed code=$result")
            null
        }
    }

    private suspend fun copySurfaceFullAndCrop(
        surfaceView: SurfaceView,
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int,
        handler: Handler
    ): Bitmap? {
        val fullBitmap = Bitmap.createBitmap(
            FULL_SURFACE_FALLBACK_WIDTH,
            FULL_SURFACE_FALLBACK_HEIGHT,
            Bitmap.Config.ARGB_8888
        )
        val result = withTimeoutOrNull(PIXEL_COPY_TIMEOUT_MS) {
            suspendCancellableCoroutine<Int> { cont ->
                try {
                    PixelCopy.request(
                        surfaceView,
                        fullBitmap,
                        { copyResult ->
                            if (cont.isActive) cont.resume(copyResult)
                        },
                        handler
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "PixelCopy(full) threw: ${e.message}")
                    if (cont.isActive) cont.resume(PixelCopy.ERROR_UNKNOWN)
                }
            }
        }
        return if (result == PixelCopy.SUCCESS) {
            withContext(Dispatchers.Default) {
                try {
                    cropAndScale(fullBitmap, normalizedRect, maxWidth, maxHeight)
                } finally {
                    if (!fullBitmap.isRecycled) fullBitmap.recycle()
                }
            }
        } else {
            if (!fullBitmap.isRecycled) fullBitmap.recycle()
            Log.w(TAG, "PixelCopy(full) failed code=$result")
            null
        }
    }

    private suspend fun copyWindowSubRect(
        activity: Activity,
        locX: Int,
        locY: Int,
        viewW: Int,
        viewH: Int,
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int,
        handler: Handler
    ): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val localRect = normalizedToPixelRect(normalizedRect, viewW, viewH) ?: return null
        val window = activity.window ?: return null
        val decor = window.decorView
        val winW = decor.width
        val winH = decor.height
        if (winW <= 0 || winH <= 0) return null

        val winRect = Rect(
            (locX + localRect.left).coerceIn(0, winW - 1),
            (locY + localRect.top).coerceIn(0, winH - 1),
            (locX + localRect.right).coerceIn(1, winW),
            (locY + localRect.bottom).coerceIn(1, winH)
        )
        if (winRect.width() < 8 || winRect.height() < 8) return null

        val (dstW, dstH) = computeTargetSize(winRect.width(), winRect.height(), maxWidth, maxHeight)
        val destBitmap = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)

        val result = withTimeoutOrNull(PIXEL_COPY_TIMEOUT_MS) {
            suspendCancellableCoroutine<Int> { cont ->
                try {
                    PixelCopy.request(
                        window,
                        winRect,
                        destBitmap,
                        { copyResult ->
                            if (cont.isActive) cont.resume(copyResult)
                        },
                        handler
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "PixelCopy(window) threw: ${e.message}")
                    if (cont.isActive) cont.resume(PixelCopy.ERROR_UNKNOWN)
                }
            }
        }

        return if (result == PixelCopy.SUCCESS) {
            destBitmap
        } else {
            if (!destBitmap.isRecycled) destBitmap.recycle()
            Log.w(TAG, "PixelCopy(window) failed code=$result")
            null
        }
    }

    private fun findActivity(context: Context?): Activity? {
        var ctx = context
        var depth = 0
        while (ctx is ContextWrapper && depth < 10) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
            depth++
        }
        return null
    }

    /**
     * Ultra-fast 8x6 grid luminance check (<0.05ms) to detect opaque/uncomposited black frames
     * returned by hardware video overlay planes on Amlogic/Rockchip/MediaTek TV devices.
     */
    internal fun isBitmapBlank(bitmap: Bitmap): Boolean {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return true
        val cols = 8
        val rows = 6
        var maxLuma = 0
        for (r in 1..rows) {
            val y = ((h * r) / (rows + 1)).coerceIn(0, h - 1)
            for (c in 1..cols) {
                val x = ((w * c) / (cols + 1)).coerceIn(0, w - 1)
                val px = bitmap.getPixel(x, y)
                val red = (px shr 16) and 0xFF
                val green = (px shr 8) and 0xFF
                val blue = px and 0xFF
                val luma = (red * 299 + green * 587 + blue * 114) / 1000
                if (luma > maxLuma) maxLuma = luma
                if (maxLuma > 10) return false
            }
        }
        return true
    }

    private fun cropAndScale(
        source: Bitmap,
        normalizedRect: RectF,
        maxWidth: Int,
        maxHeight: Int
    ): Bitmap? {
        val rect = normalizedToPixelRect(normalizedRect, source.width, source.height) ?: return null
        val cropped = try {
            Bitmap.createBitmap(source, rect.left, rect.top, rect.width(), rect.height())
        } catch (e: Exception) {
            Log.w(TAG, "Bitmap crop failed: ${e.message}")
            return null
        }

        val (dstW, dstH) = computeTargetSize(cropped.width, cropped.height, maxWidth, maxHeight)
        if (dstW == cropped.width && dstH == cropped.height) {
            return cropped
        }

        return try {
            val scaled = Bitmap.createScaledBitmap(cropped, dstW, dstH, true)
            if (scaled !== cropped && !cropped.isRecycled) {
                cropped.recycle()
            }
            scaled
        } catch (e: Exception) {
            Log.w(TAG, "Bitmap scale failed: ${e.message}")
            cropped
        }
    }

    private fun normalizedToPixelRect(normalized: RectF, width: Int, height: Int): Rect? {
        if (width <= 0 || height <= 0) return null
        val left = (normalized.left.coerceIn(0f, 1f) * width).roundToInt().coerceIn(0, width - 1)
        val top = (normalized.top.coerceIn(0f, 1f) * height).roundToInt().coerceIn(0, height - 1)
        val right = (normalized.right.coerceIn(0f, 1f) * width).roundToInt().coerceIn(left + 1, width)
        val bottom = (normalized.bottom.coerceIn(0f, 1f) * height).roundToInt().coerceIn(top + 1, height)
        if (right - left < 8 || bottom - top < 8) return null
        return Rect(left, top, right, bottom)
    }

    private fun computeTargetSize(srcW: Int, srcH: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return 16 to 16
        // Upscale small SD/locked crops up to 2x so ML Kit digits stay >= 20px tall
        if (srcH < MIN_OCR_BITMAP_HEIGHT && srcW < maxW && srcH < maxH) {
            val upscale = minOf(
                2.0f,
                maxW.toFloat() / srcW.toFloat(),
                maxH.toFloat() / srcH.toFloat(),
                MIN_OCR_BITMAP_HEIGHT.toFloat() / srcH.toFloat()
            ).coerceAtLeast(1.0f)
            return (srcW * upscale).roundToInt().coerceAtLeast(16) to
                (srcH * upscale).roundToInt().coerceAtLeast(16)
        }
        if (srcW <= maxW && srcH <= maxH) {
            return srcW.coerceAtLeast(16) to srcH.coerceAtLeast(16)
        }
        val scale = minOf(maxW.toFloat() / srcW.toFloat(), maxH.toFloat() / srcH.toFloat())
        val dstW = (srcW * scale).roundToInt().coerceAtLeast(16)
        val dstH = (srcH * scale).roundToInt().coerceAtLeast(16)
        return dstW to dstH
    }
}
