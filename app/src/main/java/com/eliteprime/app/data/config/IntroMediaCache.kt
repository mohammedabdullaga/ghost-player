package com.eliteprime.app.data.config

import android.content.Context
import android.util.Log
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Lightweight atomic disk cache for the brand's remote opening intro video so cold launches
 * play from local storage with zero buffering delay.
 *
 * - Stores at most ONE active intro video in `cacheDir/intro_media/`, automatically pruning
 *   stale videos whenever the Cloudflare Control Panel URL changes.
 * - Uses atomic `.tmp` -> rename writes so an interrupted download never produces a corrupt file.
 * - Deduplicates concurrent downloads per URL via [inFlightUrls].
 */
object IntroMediaCache {
    private const val TAG = "IntroMediaCache"
    private const val CACHE_DIR_NAME = "intro_media"
    private const val MIN_VALID_BYTES = 1_024L
    private const val MAX_VIDEO_BYTES = 50L * 1024L * 1024L

    private val inFlightUrls = ConcurrentHashMap.newKeySet<String>()

    private val fallbackClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Returns the locally cached video [File] for [mediaUrl] if present and valid, or `null`.
     * Safe and fast to call on the main thread (single stat call).
     */
    fun getCachedVideoFile(context: Context, mediaUrl: String): File? {
        val target = resolveTargetFile(context, mediaUrl)
        return if (target.exists() && target.isFile && target.length() >= MIN_VALID_BYTES) {
            target
        } else {
            null
        }
    }

    /**
     * Downloads [mediaUrl] into the local intro cache if not already cached.
     * Prunes stale cached intro videos once the new file is committed.
     */
    suspend fun prefetchVideo(
        context: Context,
        mediaUrl: String,
        okHttpClient: OkHttpClient? = null
    ): File? = withContext(Dispatchers.IO) {
        val normalizedUrl = mediaUrl.trim()
        if (normalizedUrl.isBlank()) return@withContext null

        getCachedVideoFile(context, normalizedUrl)?.let { existing ->
            return@withContext existing
        }

        if (!inFlightUrls.add(normalizedUrl)) {
            return@withContext null
        }

        val dir = cacheDir(context)
        val target = resolveTargetFile(context, normalizedUrl)
        val tmpFile = File(dir, "${target.name}.tmp")

        try {
            if (!dir.exists()) dir.mkdirs()
            if (tmpFile.exists()) tmpFile.delete()

            val client = okHttpClient ?: fallbackClient
            val request = Request.Builder()
                .url(normalizedUrl)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Intro video prefetch HTTP ${response.code} for $normalizedUrl")
                    return@withContext null
                }
                val body = response.body ?: return@withContext null
                val declaredLen = body.contentLength()
                if (declaredLen > MAX_VIDEO_BYTES) {
                    Log.w(TAG, "Intro video exceeds ${MAX_VIDEO_BYTES / (1024 * 1024)}MB cap ($declaredLen bytes)")
                    return@withContext null
                }

                var totalRead = 0L
                body.byteStream().use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            totalRead += read
                            if (totalRead > MAX_VIDEO_BYTES) {
                                Log.w(TAG, "Aborted intro video download exceeding 50MB cap")
                                return@withContext null
                            }
                            output.write(buffer, 0, read)
                        }
                        output.flush()
                    }
                }

                if (totalRead < MIN_VALID_BYTES) {
                    Log.w(TAG, "Intro video too small ($totalRead bytes); ignoring")
                    return@withContext null
                }

                if (target.exists()) target.delete()
                if (!tmpFile.renameTo(target)) {
                    tmpFile.copyTo(target, overwrite = true)
                    tmpFile.delete()
                }

                // Prune older intro videos so only the active brand intro occupies cache space
                pruneOtherFiles(dir, keepName = target.name)
                Log.i(TAG, "Cached intro video locally (${totalRead / 1024} KB): ${target.name}")
                target
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Intro video prefetch failed: ${t.message}")
            null
        } finally {
            if (tmpFile.exists()) {
                runCatching { tmpFile.delete() }
            }
            inFlightUrls.remove(normalizedUrl)
        }
    }

    /** Clears all cached intro videos (e.g., when the admin disables the opening intro). */
    fun clearAll(context: Context) {
        runCatching {
            val dir = cacheDir(context)
            if (dir.exists()) {
                dir.listFiles()?.forEach { runCatching { it.delete() } }
            }
        }
    }

    private fun cacheDir(context: Context): File = File(context.cacheDir, CACHE_DIR_NAME)

    private fun resolveTargetFile(context: Context, mediaUrl: String): File {
        val hash = sha256Short(mediaUrl.trim())
        val ext = extractSafeExtension(mediaUrl)
        return File(cacheDir(context), "intro_${hash}.$ext")
    }

    private fun pruneOtherFiles(dir: File, keepName: String) {
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.name != keepName && !file.name.endsWith(".tmp")) {
                    runCatching { file.delete() }
                }
            }
        }
    }

    private fun extractSafeExtension(url: String): String {
        val path = runCatching { url.toUri().lastPathSegment.orEmpty() }.getOrDefault("")
        val dot = path.lastIndexOf('.')
        if (dot in 1 until path.lastIndex) {
            val raw = path.substring(dot + 1).lowercase()
            if (raw in setOf("mp4", "webm", "m4v", "mov", "mkv")) {
                return raw
            }
        }
        return "mp4"
    }

    private fun sha256Short(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
