package com.eliteprime.app.player.sync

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
 * and TextureView (Commentary PiP preview player).
 *
 * Uses hardware-accelerated PixelCopy with direct source-rect cropping on API 26+ so 4K
 * streams never allocate or copy full-screen bitmaps, and TextureView.getBitmap() at SD
 * dimensions for the secondary commentary preview.
 */
@OptIn(UnstableApi::class)
object VideoSurfaceFrameCapturer {
    private const val TAG = "VideoFrameCapturer"
    private const val PIXEL_COPY_TIMEOUT_MS = 450L
    private const val TEXTURE_CAPTURE_WIDTH = 640
    private const val TEXTURE_CAPTURE_HEIGHT = 360

    /**
     * Captures only [normalizedRect] (0f..1f in both axes) from the video surface hosted inside
     * [renderView], scaling the output down to fit within [maxWidth] x [maxHeight].
     */
    suspend fun captureRegion(
        renderView: View?,
        normalizedRect: RectF,
        maxWidth: Int = 384,
        maxHeight: Int = 144,
        copyHandler: Handler? = null
    ): Bitmap? {
        if (renderView == null) return null

        val surfaceCandidate = findVideoSurface(renderView) ?: return null
        return when (surfaceCandidate) {
            is TextureView -> captureFromTextureView(surfaceCandidate, normalizedRect, maxWidth, maxHeight)
            is SurfaceView -> captureFromSurfaceView(surfaceCandidate, normalizedRect, maxWidth, maxHeight, copyHandler)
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
                // Capture at modest SD dimensions directly from the SurfaceTexture (ignores parent scaleX/Y zoom)
                textureView.getBitmap(TEXTURE_CAPTURE_WIDTH, TEXTURE_CAPTURE_HEIGHT)
            } catch (e: Exception) {
                Log.w(TAG, "TextureView.getBitmap failed: ${e.message}")
                null
            }
        } ?: return null

        return withContext(Dispatchers.Default) {
            try {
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
        val (viewW, viewH, surfaceValid) = withContext(Dispatchers.Main.immediate) {
            val valid = surfaceView.isAttachedToWindow &&
                surfaceView.width > 0 &&
                surfaceView.height > 0 &&
                surfaceView.holder?.surface?.isValid == true
            Triple(surfaceView.width, surfaceView.height, valid)
        }
        if (!surfaceValid) return null

        val ownThread = if (copyHandler == null) createCopyThread() else null
        val handler = copyHandler ?: ownThread!!.second

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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

                if (result == PixelCopy.SUCCESS) {
                    destBitmap
                } else {
                    if (!destBitmap.isRecycled) destBitmap.recycle()
                    if (result != null && result != PixelCopy.SUCCESS) {
                        Log.w(TAG, "PixelCopy(srcRect) failed with code=$result")
                    }
                    null
                }
            } else {
                // API 25 fallback: copy into small 640x360 buffer, then crop on Default dispatcher
                val fullBitmap = Bitmap.createBitmap(TEXTURE_CAPTURE_WIDTH, TEXTURE_CAPTURE_HEIGHT, Bitmap.Config.ARGB_8888)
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
                            Log.w(TAG, "PixelCopy(API 25) threw: ${e.message}")
                            if (cont.isActive) cont.resume(PixelCopy.ERROR_UNKNOWN)
                        }
                    }
                }
                if (result == PixelCopy.SUCCESS) {
                    withContext(Dispatchers.Default) {
                        try {
                            cropAndScale(fullBitmap, normalizedRect, maxWidth, maxHeight)
                        } finally {
                            if (!fullBitmap.isRecycled) fullBitmap.recycle()
                        }
                    }
                } else {
                    if (!fullBitmap.isRecycled) fullBitmap.recycle()
                    null
                }
            }
        } finally {
            ownThread?.first?.quitSafely()
        }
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
        if (srcW <= maxW && srcH <= maxH) {
            return srcW.coerceAtLeast(1) to srcH.coerceAtLeast(1)
        }
        val scale = minOf(maxW.toFloat() / srcW.toFloat(), maxH.toFloat() / srcH.toFloat())
        val dstW = (srcW * scale).roundToInt().coerceAtLeast(16)
        val dstH = (srcH * scale).roundToInt().coerceAtLeast(16)
        return dstW to dstH
    }
}
